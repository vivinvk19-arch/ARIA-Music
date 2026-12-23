"""Private ARIA assistant service. Run behind an HTTPS reverse proxy."""
import hmac
import json
import os
import re
import threading
import time
import urllib.request
from collections import deque
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

KEY = os.environ["GEMINI_API_KEY"]
TOKEN = os.environ["ARIA_ACCESS_TOKEN"]
MODEL = os.environ["GEMINI_MODEL"]
if len(TOKEN) < 32 or not re.fullmatch(r"[A-Za-z0-9._-]+", MODEL):
    raise ValueError("Set a strong access token and a valid Gemini model")
LIMIT = deque()
LOCK = threading.Lock()

class Handler(BaseHTTPRequestHandler):
    def reply(self, code, data):
        body = json.dumps(data).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        self.reply(200 if self.path == "/health" else 404, {"status": "ok" if self.path == "/health" else "not found"})

    def do_POST(self):
        if self.path != "/assistant":
            return self.reply(404, {"error": "not found"})
        if not hmac.compare_digest(self.headers.get("Authorization", ""), "Bearer " + TOKEN):
            return self.reply(401, {"error": "unauthorized"})
        with LOCK:
            now = time.monotonic()
            while LIMIT and now - LIMIT[0] > 60:
                LIMIT.popleft()
            if len(LIMIT) >= 10:
                return self.reply(429, {"error": "rate limit"})
            LIMIT.append(now)
        try:
            length = int(self.headers.get("Content-Length", "0"))
            if not 0 < length <= 8192:
                return self.reply(400, {"error": "invalid request"})
            prompt = json.loads(self.rfile.read(length))["prompt"]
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
            with urllib.request.urlopen(request, timeout=25) as response:
                result = json.load(response)
            raw = result["candidates"][0]["content"]["parts"][0]["text"]
            parsed = json.loads(raw)
            queries = [q.strip()[:150] for q in parsed.get("queries", [])[:8] if isinstance(q, str) and q.strip()]
            self.reply(200, {"reply": str(parsed.get("reply", ""))[:1000], "queries": queries})
        except Exception:
            self.reply(502, {"error": "AI unavailable"})

if __name__ == "__main__":
    ThreadingHTTPServer(("0.0.0.0", int(os.getenv("PORT", "8080"))), Handler).serve_forever()
