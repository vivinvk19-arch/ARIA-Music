"""Optional Google profile verification. No account data or tokens are persisted."""
import os
import re
import secrets
import threading
import time
from collections import deque

LOCK = threading.Lock()
PENDING = {}
MAX_PENDING = 200
TTL = 300
CHALLENGE_LIMIT = 60
CHALLENGE_WINDOW = 60
ISSUED = deque()
VERIFY_SLOTS = threading.BoundedSemaphore(4)

def client_id():
    value = os.getenv("ARIA_GOOGLE_WEB_CLIENT_ID", "")
    return value if re.fullmatch(r"[A-Za-z0-9_-]+\.apps\.googleusercontent\.com", value) else ""

def challenge():
    if not client_id():
        return 503, {"error": "Google sign-in not configured"}
    with LOCK:
        now = time.monotonic()
        for key in list(PENDING):
            if now - PENDING[key] > TTL:
                del PENDING[key]
        while ISSUED and now - ISSUED[0] >= CHALLENGE_WINDOW:
            ISSUED.popleft()
        if len(PENDING) >= MAX_PENDING or len(ISSUED) >= CHALLENGE_LIMIT:
            return 429, {"error": "try again later"}
        nonce = secrets.token_urlsafe(32)
        PENDING[nonce] = now
        ISSUED.append(now)
    return 200, {"nonce": nonce}

def google_claims(token, audience):
    # Import on demand: the existing offline assistant remains available without this dependency.
    from google.auth.transport.requests import Request
    from google.oauth2 import id_token
    class BoundedRequest(Request):
        def __call__(self, *args, **kwargs):
            kwargs["timeout"] = 10
            return super().__call__(*args, **kwargs)
    return id_token.verify_oauth2_token(token, BoundedRequest(), audience)

def verify(payload):
    audience = client_id()
    if not audience:
        return 503, {"error": "Google sign-in not configured"}
    if not isinstance(payload, dict):
        return 400, {"error": "invalid request"}
    nonce, token = payload.get("nonce"), payload.get("idToken")
    if not isinstance(nonce, str) or not re.fullmatch(r"[A-Za-z0-9_-]{43}", nonce) or not isinstance(token, str) or not 0 < len(token) <= 12000:
        return 400, {"error": "invalid request"}
    if not VERIFY_SLOTS.acquire(blocking=False):
        return 429, {"error": "try again later"}
    try:
        with LOCK:
            started = PENDING.pop(nonce, None)
        if started is None or time.monotonic() - started > TTL:
            return 401, {"error": "invalid or expired challenge"}
        claims = google_claims(token, audience)
        # The library verifies signature, expiry, issuer and audience. Bind to the single-use nonce.
        if claims.get("nonce") != nonce or claims.get("email_verified") is not True:
            raise ValueError("unverified")
        subject, email = claims.get("sub"), claims.get("email")
        if not isinstance(subject, str) or not 0 < len(subject) <= 255 or not isinstance(email, str) or not 0 < len(email) <= 320:
            raise ValueError("invalid claims")
        name = claims.get("name", "")
        return 200, {"subject": subject, "email": email, "name": name[:200] if isinstance(name, str) else ""}
    except Exception:
        return 401, {"error": "Google identity could not be verified"}
    finally:
        VERIFY_SLOTS.release()
