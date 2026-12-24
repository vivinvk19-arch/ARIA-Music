"""Private ARIA assistant service. Run behind an HTTPS reverse proxy."""
import google_login
import hmac
import json
import os
import re
import threading
import time
import urllib.request
import urllib.error
from collections import deque
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

KEY = os.getenv("GEMINI_API_KEY", "")
TOKEN = os.getenv("ARIA_ACCESS_TOKEN", "")
MODEL = os.getenv("GEMINI_MODEL", "")

def assistant_configured():
    return bool(KEY and TOKEN and MODEL)

# Google profile verification can be staged independently, without a Gemini project.
# A partial configuration must fail closed, rather than silently using a missing token.
if any((KEY, TOKEN, MODEL)) and (
    not assistant_configured()
    or not re.fullmatch(r"[!-~]{32,256}", TOKEN)
    or not re.fullmatch(r"[A-Za-z0-9._-]+", MODEL)
):
    raise ValueError("Set all three Gemini settings with a strong access token and a valid model, or leave them all unset")
LIMIT = deque()
DAILY = deque()
DAILY_MAX = max(1, min(100, int(os.getenv("ARIA_DAILY_LIMIT", "60"))))
LOCK = threading.Lock()

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

class Handler(BaseHTTPRequestHandler):
    timeout = 20
    def reply(self, code, data):
        body = json.dumps(data).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def authorized(self):
        return assistant_configured() and hmac.compare_digest(self.headers.get("Authorization", "").encode("utf-8"), ("Bearer " + TOKEN).encode("utf-8"))

    def do_GET(self):
        if self.path == "/session":
            if not assistant_configured():
                return self.reply(503, {"error": "AI assistant not configured"})
            return self.reply(200, {"authorized": True}) if self.authorized() else self.reply(401, {"error": "unauthorized"})
        self.reply(200 if self.path == "/health" else 404, {"status": "ok" if self.path == "/health" else "not found"})

    def do_POST(self):
        if self.path in ("/google/challenge", "/google/verify"):
            try:
                length = int(self.headers.get("Content-Length", "0"))
                if not 0 < length <= 16384:
                    return self.reply(400, {"error": "invalid request"})
                payload = json.loads(self.rfile.read(length))
                code, result = google_login.challenge() if self.path == "/google/challenge" else google_login.verify(payload)
                return self.reply(code, result)
            except (ValueError, TypeError):
                return self.reply(400, {"error": "invalid request"})
        if self.path != "/assistant":
            return self.reply(404, {"error": "not found"})
        if not assistant_configured():
            return self.reply(503, {"error": "AI assistant not configured"})
        if not self.authorized():
            return self.reply(401, {"error": "unauthorized"})
        with LOCK:
            now = time.monotonic()
            while LIMIT and now - LIMIT[0] > 60:
                LIMIT.popleft()
            while DAILY and now - DAILY[0] > 86400:
                DAILY.popleft()
            if len(LIMIT) >= 10 or len(DAILY) >= DAILY_MAX:
                return self.reply(429, {"error": "rate limit"})
            LIMIT.append(now)
            DAILY.append(now)
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if not 0 < length <= 8192:
                return self.reply(400, {"error": "invalid request"})
            try:
                prompt = json.loads(self.rfile.read(length))["prompt"]
            except (ValueError, TypeError, KeyError):
                return self.reply(400, {"error": "invalid request"})
            if not isinstance(prompt, str) or not 0 < len(prompt) <= 1000:
                return self.reply(400, {"error": "invalid prompt"})
            instruction = ("You are a music recommendation assistant. Return only JSON with reply (short music-related answer) "
                           "and queries (array of at most 8 short song or artist search phrases, no URLs, no IDs). "
                           "For playlists suggest actual song title plus artist. For unrelated requests return an empty queries array.")
            data = {"systemInstruction": {"parts": [{"text": instruction}]},
                    "contents": [{"parts": [{"text": prompt}]}],
                    "generationConfig": {"responseMimeType": "application/json", "maxOutputTokens": 1024}}
            request = urllib.request.Request(
                "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL + ":generateContent",
                data=json.dumps(data).encode(),
                headers={"Content-Type": "application/json", "x-goog-api-key": KEY}, method="POST")
            opener = urllib.request.build_opener(NoRedirect())
            with opener.open(request, timeout=25) as response:
                raw_response = response.read(262145)
                if len(raw_response) > 262144:
                    return self.reply(502, {"error": "AI response too large"})
                result = json.loads(raw_response)
            raw = result["candidates"][0]["content"]["parts"][0]["text"]
            parsed = json.loads(raw)
            if not isinstance(parsed, dict) or not isinstance(parsed.get("reply"), str) or not isinstance(parsed.get("queries"), list):
                return self.reply(502, {"error": "Invalid AI response"})
            queries = []
            for candidate in parsed["queries"][:8]:
                if not isinstance(candidate, str):
                    continue
                phrase = candidate.strip()[:150]
                if not phrase or re.search(r"https?://|www\.", phrase, flags=re.I) or phrase in queries:
                    continue
                queries.append(phrase)
            self.reply(200, {"reply": parsed["reply"][:1000], "queries": queries})
        except urllib.error.HTTPError as error:
            # Never forward the provider's body or headers, which may contain private information.
            status = 429 if error.code == 429 else 502
            error.close()
            self.reply(status, {"error": "AI quota unavailable" if status == 429 else "AI unavailable"})
        except Exception:
            self.reply(502, {"error": "AI unavailable"})

if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", int(os.getenv("PORT", "8080"))), Handler).serve_forever()
