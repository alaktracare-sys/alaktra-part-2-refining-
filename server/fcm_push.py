"""
Firebase Cloud Messaging (FCM v1) helper for Alaktra admin & direct push notifications.
Gracefully degrades to DB-only history if firebase-admin or credentials JSON are absent
so admin_server.py remains runnable in standalone/stdlib environments.
"""
from __future__ import annotations

import glob
import os
import re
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


def is_valid_fcm_token(token: str | None) -> bool:
    if not token:
        return False
    t = token.strip()
    if len(t) < 40 or _UUID_RE.fullmatch(t):
        return False
    return True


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
    uid_list = [int(u) for u in target_user_ids]

    if recipient_type == "selected" and uid_list:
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
    data_payload = {
        "notification_id": str(notification_id),
        "title": str(title),
        "message": str(message),
        "type": payload_type,
    }

    total_sent = 0
    total_failed = 0
    dead_tokens: list[str] = []

    # FCM send_each_for_multicast supports up to 500 tokens per batch
    for i in range(0, len(valid_tokens), 500):
        batch = valid_tokens[i : i + 500]
        msg = messaging.MulticastMessage(
            data=data_payload,
            tokens=batch,
            android=messaging.AndroidConfig(
                priority="high",
                ttl=86400,
            ),
        )
        batch_resp = messaging.send_each_for_multicast(msg)
        total_sent += batch_resp.success_count
        total_failed += batch_resp.failure_count
        for tok, send_resp in zip(batch, batch_resp.responses):
            if not send_resp.success and send_resp.exception is not None:
                exc_name = type(send_resp.exception).__name__
                exc_code = getattr(send_resp.exception, "code", "") or ""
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
        "fcm_sent": total_sent,
        "fcm_failed": total_failed,
        "fcm_skipped": skipped,
        "fcm_pruned": len(dead_tokens),
        "fcm_error": None,
    }
