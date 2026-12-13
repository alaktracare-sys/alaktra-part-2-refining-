import asyncio
import json
from fastapi import APIRouter, HTTPException, Request
from fastapi.responses import StreamingResponse
from pydantic import BaseModel
from typing import Optional
from database import get_db

router = APIRouter(prefix="/notifications", tags=["notifications"])

class RegisterTokenRequest(BaseModel):
    user_id: Optional[int] = None
    fcm_token: str
    device_info: Optional[str] = ""
    clear_user: bool = False

@router.post("/register-token")
def register_device_token(data: RegisterTokenRequest):
    if not data.fcm_token or not data.fcm_token.strip():
        raise HTTPException(status_code=400, detail="Invalid FCM token")
    
    token = data.fcm_token.strip()
    conn = get_db()
    try:
        cursor = conn.cursor()
        if data.clear_user:
            cursor.execute("""
                INSERT INTO user_device_tokens (user_id, fcm_token, device_info, updated_at)
                VALUES (NULL, ?, ?, datetime('now'))
                ON CONFLICT(fcm_token) DO UPDATE SET
                    user_id = NULL,
                    device_info = EXCLUDED.device_info,
                    updated_at = datetime('now')
            """, (token, data.device_info or ""))
        else:
            cursor.execute("""
                INSERT INTO user_device_tokens (user_id, fcm_token, device_info, updated_at)
                VALUES (?, ?, ?, datetime('now'))
                ON CONFLICT(fcm_token) DO UPDATE SET
                    user_id = COALESCE(EXCLUDED.user_id, user_device_tokens.user_id),
                    device_info = EXCLUDED.device_info,
                    updated_at = datetime('now')
            """, (data.user_id, token, data.device_info or ""))
        conn.commit()
        return {"status": "success", "message": "Device token updated"}
    finally:
        conn.close()

@router.get("/history")
def get_notification_history(user_id: Optional[int] = None):
    if user_id is None:
        return []
    conn = get_db()
    try:
        cursor = conn.cursor()
        cursor.execute("""
            SELECT n.id, n.title, n.message, n.recipient_type,
                   n.target_user_ids, n.target_usernames, n.sent_count, n.created_at
            FROM sent_notifications n
            INNER JOIN notification_deliveries d
                ON d.notification_id = n.id AND d.user_id = ?
            WHERE COALESCE(n.is_delivered, 0) = 0
              AND d.delivered_at IS NULL
            ORDER BY n.id DESC
            LIMIT 50
        """, (user_id,))
        return [dict(r) for r in cursor.fetchall()]
    finally:
        conn.close()


def _fetch_notifications_since(last_id: int, user_id: Optional[int]):
    if user_id is None:
        return []
    conn = get_db()
    try:
        cursor = conn.cursor()
        cursor.execute("""
            SELECT n.id, n.title, n.message, n.recipient_type,
                   n.target_user_ids, n.target_usernames, n.sent_count, n.created_at
            FROM sent_notifications n
            WHERE n.id > ?
              AND (
                  n.recipient_type = 'all'
                  OR EXISTS (
                      SELECT 1 FROM notification_deliveries d
                      WHERE d.notification_id = n.id AND d.user_id = ?
                  )
              )
            ORDER BY n.id ASC
            LIMIT 50
        """, (last_id, user_id))
        return [dict(r) for r in cursor.fetchall()]
    finally:
        conn.close()


def _fetch_latest_notification_id() -> int:
    conn = get_db()
    try:
        row = conn.execute("SELECT COALESCE(MAX(id), 0) AS max_id FROM sent_notifications").fetchone()
        return int(row["max_id"]) if row else 0
    finally:
        conn.close()


@router.get("/stream")
async def stream_notifications(
    request: Request,
    user_id: Optional[int] = None,
    since_id: Optional[int] = None,
):
    """Lightweight Server-Sent Events stream pushing new undelivered notifications within ~2s."""
    last_event_id = request.headers.get("last-event-id")
    if since_id is not None:
        cursor_id = max(0, int(since_id))
    elif last_event_id and last_event_id.isdigit():
        cursor_id = int(last_event_id)
    else:
        cursor_id = _fetch_latest_notification_id()

    async def event_generator():
        nonlocal cursor_id
        yield f"event: ready\ndata: {json.dumps({'latest_id': cursor_id})}\n\n"
        ticks_since_keepalive = 0
        while True:
            if await request.is_disconnected():
                break
            try:
                new_items = await asyncio.to_thread(_fetch_notifications_since, cursor_id, user_id)
                for item in new_items:
                    item_id = int(item["id"])
                    if item_id > cursor_id:
                        cursor_id = item_id
                    payload = json.dumps(item)
                    yield f"id: {item_id}\nevent: notification\ndata: {payload}\n\n"
                    ticks_since_keepalive = 0
            except Exception:
                pass

            ticks_since_keepalive += 1
            if ticks_since_keepalive >= 12:
                ticks_since_keepalive = 0
                yield ": keepalive\n\n"

            await asyncio.sleep(2.0)

    return StreamingResponse(
        event_generator(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "Connection": "keep-alive",
            "X-Accel-Buffering": "no",
        },
    )
