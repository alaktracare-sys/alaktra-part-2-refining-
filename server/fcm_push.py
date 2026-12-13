"""
Firebase Cloud Messaging (FCM v1) helper for Alaktra admin & direct push notifications.
Gracefully degrades to DB-only history if firebase-admin or credentials JSON are absent
so admin_server.py remains runnable in standalone/stdlib environments.
"""
from __future__ import annotations

import glob
import json
import os
import re
import sys
import threading
from typing import Iterable

BASE_DIR = os.path.dirname(os.path.abspath(__file__))

_UUID_RE = re.compile(
    r"^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
)

_INIT_LOCK = threading.Lock()
_FIREBASE_READY = False
_FIREBASE_ERROR: str | None = None
_RESOLVED_CRED_PATH: str | None = None
_CHANNEL_ID = "alaktra_admin_notifications"


def is_valid_fcm_token(token: str | None) -> bool:
    if not token:
        return False
    t = token.strip()
    if len(t) < 40 or _UUID_RE.fullmatch(t):
        return False
    return True


def _ensure_venv_site_packages() -> None:
    """If admin_server.py was launched with system Python, also check server/venv site-packages."""
    candidates: list[str] = []
    for root in (BASE_DIR, os.path.dirname(BASE_DIR)):
        for venv_name in ("venv", ".venv"):
            venv_dir = os.path.join(root, venv_name)
            if os.path.isdir(venv_dir):
                candidates.extend(glob.glob(os.path.join(venv_dir, "lib", "python*", "site-packages")))
                win_sp = os.path.join(venv_dir, "Lib", "site-packages")
                if os.path.isdir(win_sp):
                    candidates.append(win_sp)
    for sp in candidates:
        if os.path.isdir(sp) and sp not in sys.path:
            sys.path.append(sp)


def _is_service_account_json(path: str) -> bool:
    if not os.path.isfile(path):
        return False
    try:
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)
        return (
            isinstance(data, dict)
            and data.get("type") == "service_account"
            and bool(data.get("private_key"))
            and bool(data.get("client_email"))
        )
    except Exception:
        return False


def _find_credentials_path() -> str | None:
    env_path = (
        os.getenv("FIREBASE_CREDENTIALS_PATH")
        or os.getenv("GOOGLE_APPLICATION_CREDENTIALS")
        or ""
    ).strip()
    if env_path:
        cand = env_path if os.path.isabs(env_path) else os.path.join(BASE_DIR, env_path)
        if os.path.isfile(cand):
            return cand

    default_path = os.path.join(BASE_DIR, "firebase-service-account.json")
    if os.path.isfile(default_path):
        return default_path

    matches = sorted(glob.glob(os.path.join(BASE_DIR, "*firebase-adminsdk*.json")))
    for m in matches:
        if os.path.isfile(m):
            return m

    for search_dir in (BASE_DIR, os.path.dirname(BASE_DIR)):
        for cand in sorted(glob.glob(os.path.join(search_dir, "*.json"))):
            if os.path.basename(cand) in ("google-services.json", "admin_settings.json", "metadata.json"):
                continue
            if _is_service_account_json(cand):
                return cand
    return None


def _ensure_initialized() -> tuple[bool, str | None]:
    global _FIREBASE_READY, _FIREBASE_ERROR, _RESOLVED_CRED_PATH
    with _INIT_LOCK:
        if _FIREBASE_READY:
            return True, None
        try:
            import firebase_admin  # type: ignore
            from firebase_admin import credentials  # type: ignore
        except ImportError:
            _ensure_venv_site_packages()
            try:
                import firebase_admin  # type: ignore
                from firebase_admin import credentials  # type: ignore
            except ImportError:
                _FIREBASE_ERROR = "firebase-admin package not installed (run: pip install firebase-admin)"
                return False, _FIREBASE_ERROR

        cred_path = _find_credentials_path()
        if not cred_path:
            _FIREBASE_ERROR = (
                "Service account JSON not found in server/ "
                "(place firebase-service-account.json or set FIREBASE_CREDENTIALS_PATH in .env)"
            )
            return False, _FIREBASE_ERROR

        try:
            if not firebase_admin._apps:
                cred = credentials.Certificate(cred_path)
                firebase_admin.initialize_app(cred)
            _RESOLVED_CRED_PATH = cred_path
            _FIREBASE_READY = True
            _FIREBASE_ERROR = None
            return True, None
        except Exception as exc:
            _FIREBASE_ERROR = f"Firebase init failed: {exc}"
            return False, _FIREBASE_ERROR


def get_fcm_status() -> dict:
    ready, err = _ensure_initialized()
    return {
        "enabled": ready,
        "error": err,
        "credentials_file": os.path.basename(_RESOLVED_CRED_PATH) if _RESOLVED_CRED_PATH else None,
    }


def send_fcm_push(
    db_conn,
    *,
    title: str,
    message: str,
    recipient_type: str,
    target_user_ids: Iterable[int],
    notification_id: int,
) -> dict:
    ready, err = _ensure_initialized()
    notif_row = db_conn.execute(
        "SELECT COALESCE(is_delivered, 0) AS is_delivered FROM sent_notifications WHERE id = ?",
        (int(notification_id),),
    ).fetchone()
    if notif_row and int(notif_row["is_delivered"] or 0) == 1:
        return {
            "fcm_enabled": ready,
            "fcm_target_tokens": 0,
            "fcm_sent": 0,
            "fcm_failed": 0,
            "fcm_skipped": 0,
            "fcm_error": "Already marked delivered for all intended recipients",
        }

    uid_list = [int(u) for u in target_user_ids]

    delivery_rows = db_conn.execute(
        "SELECT COUNT(*) AS c FROM notification_deliveries WHERE notification_id = ?",
        (int(notification_id),),
    ).fetchone()
    has_delivery_rows = bool(delivery_rows and int(delivery_rows["c"] or 0) > 0)

    if has_delivery_rows:
        rows = db_conn.execute(
            """SELECT DISTINCT t.fcm_token
               FROM user_device_tokens t
               INNER JOIN notification_deliveries d
                   ON d.user_id = t.user_id
               WHERE d.notification_id = ?
                 AND d.delivered_at IS NULL""",
            (int(notification_id),),
        ).fetchall()
    elif recipient_type == "selected" and uid_list:
        placeholders = ",".join("?" for _ in uid_list)
        rows = db_conn.execute(
            f"SELECT DISTINCT fcm_token FROM user_device_tokens WHERE user_id IN ({placeholders})",
            uid_list,
        ).fetchall()
    else:
        rows = db_conn.execute("SELECT DISTINCT fcm_token FROM user_device_tokens").fetchall()

    raw_tokens = [r["fcm_token"] for r in rows if r["fcm_token"]]
    valid_tokens = [t.strip() for t in raw_tokens if is_valid_fcm_token(t)]
    skipped = len(raw_tokens) - len(valid_tokens)

    if not ready:
        return {
            "fcm_enabled": False,
            "fcm_sent": 0,
            "fcm_failed": 0,
            "fcm_skipped": skipped,
            "fcm_error": err,
        }

    if not valid_tokens:
        return {
            "fcm_enabled": True,
            "fcm_sent": 0,
            "fcm_failed": 0,
            "fcm_skipped": skipped,
            "fcm_error": None,
        }

    from firebase_admin import messaging  # type: ignore

    payload_type = "admin_direct" if recipient_type == "selected" else "admin_broadcast"
    clean_title = str(title).strip() or "Alaktra"
    clean_message = str(message).strip()
    notif_tag = f"alaktra_notif_{notification_id}"
    data_payload = {
        "notification_id": str(notification_id),
        "title": clean_title,
        "message": clean_message,
        "type": payload_type,
    }

    total_sent = 0
    total_failed = 0
    dead_tokens: list[str] = []
    failure_reasons: list[str] = []

    # Send BOTH notification + data payloads with high priority AndroidConfig so Google Play Services
    # displays the heads-up notification immediately even when the app is killed, swiped away, or OEM-restricted.
    for i in range(0, len(valid_tokens), 500):
        batch = valid_tokens[i : i + 500]
        msg = messaging.MulticastMessage(
            notification=messaging.Notification(
                title=clean_title,
                body=clean_message,
            ),
            data=data_payload,
            tokens=batch,
            android=messaging.AndroidConfig(
                priority="high",
                ttl=86400,
                notification=messaging.AndroidNotification(
                    title=clean_title,
                    body=clean_message,
                    channel_id=_CHANNEL_ID,
                    color="#00E5B0",
                    tag=notif_tag,
                    priority="max",
                    visibility="public",
                    default_sound=True,
                    default_vibrate_timings=True,
                ),
            ),
        )
        try:
            batch_resp = messaging.send_each_for_multicast(msg)
        except Exception as exc:
            total_failed += len(batch)
            failure_reasons.append(f"{type(exc).__name__}: {exc}")
            continue

        total_sent += batch_resp.success_count
        total_failed += batch_resp.failure_count
        for tok, send_resp in zip(batch, batch_resp.responses):
            if not send_resp.success and send_resp.exception is not None:
                exc_name = type(send_resp.exception).__name__
                exc_code = getattr(send_resp.exception, "code", "") or ""
                exc_msg = str(send_resp.exception)
                if len(failure_reasons) < 3:
                    failure_reasons.append(f"{exc_name}: {exc_msg}")
                if (
                    exc_name in ("UnregisteredError", "SenderIdMismatchError")
                    or "UNREGISTERED" in str(exc_code).upper()
                    or "NOT_FOUND" in str(exc_code).upper()
                ):
                    dead_tokens.append(tok)

    if dead_tokens:
        for dead in dead_tokens:
            db_conn.execute("DELETE FROM user_device_tokens WHERE fcm_token = ?", (dead,))
        db_conn.commit()

    return {
        "fcm_enabled": True,
        "fcm_target_tokens": len(valid_tokens),
        "fcm_sent": total_sent,
        "fcm_failed": total_failed,
        "fcm_skipped": skipped,
        "fcm_pruned": len(dead_tokens),
        "fcm_error": "; ".join(failure_reasons) if failure_reasons else None,
    }
