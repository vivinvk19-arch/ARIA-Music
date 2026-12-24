"""Tests run locally against a loopback server. No requests to Gemini."""
import http.client
import io
import json
import urllib.error
import os
import threading
import subprocess
import sys
import unittest
from unittest.mock import MagicMock, patch

os.environ["GEMINI_API_KEY"] = "test-not-a-real-key"
os.environ["GEMINI_MODEL"] = "test-model"
os.environ["ARIA_ACCESS_TOKEN"] = "test-token-" + "a" * 32
os.environ["ARIA_DAILY_LIMIT"] = "2"
import aria_ai

class PrivateBackendTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = aria_ai.ThreadingHTTPServer(("127.0.0.1", 0), aria_ai.Handler)
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join()

    def setUp(self):
        aria_ai.LIMIT.clear()
        aria_ai.DAILY.clear()
        aria_ai.google_login.PENDING.clear()
        aria_ai.google_login.ISSUED.clear()
        # All upstream requests must be mocked, even when a test fails.
        self.upstream = patch("aria_ai.urllib.request.build_opener", side_effect=AssertionError("no real network"))
        self.upstream.start()
        self.addCleanup(self.upstream.stop)

    def request(self, method, path, data=None, authorized=False):
        client = http.client.HTTPConnection("127.0.0.1", self.server.server_port, timeout=3)
        try:
            headers = {"Authorization": "Bearer " + aria_ai.TOKEN} if authorized else {}
            client.request(method, path, body=data, headers=headers)
            response = client.getresponse()
            payload = json.loads(response.read())
            self.last_payload = payload
            return response.status
        finally:
            client.close()

    def test_google_http_verify_and_replay_never_grants_assistant_access(self):
        with patch.dict(os.environ, {"ARIA_GOOGLE_WEB_CLIENT_ID": "test.apps.googleusercontent.com"}):
            self.assertEqual(200, self.request("POST", "/google/challenge", b"{}"))
            nonce = self.last_payload["nonce"]
            body = json.dumps({"nonce": nonce, "idToken": "fake-token"}).encode()
            with patch.object(aria_ai.google_login, "google_claims", return_value={
                "nonce": nonce, "email_verified": True, "sub": "stable-id", "email": "user@example.test"
            }) as verify:
                self.assertEqual(200, self.request("POST", "/google/verify", body))
                self.assertEqual("stable-id", self.last_payload["subject"])
                self.assertNotIn("idToken", self.last_payload)
                self.assertEqual(401, self.request("POST", "/google/verify", body))
                verify.assert_called_once_with("fake-token", "test.apps.googleusercontent.com")
            self.assertEqual(401, self.request("POST", "/assistant", b'{"prompt":"music"}'))
            self.assertEqual(0, len(aria_ai.DAILY))

    def test_google_http_rejects_email_only_and_unconfigured(self):
        with patch.dict(os.environ, {"ARIA_GOOGLE_WEB_CLIENT_ID": ""}):
            self.assertEqual(503, self.request("POST", "/google/challenge", b"{}"))
        with patch.dict(os.environ, {"ARIA_GOOGLE_WEB_CLIENT_ID": "test.apps.googleusercontent.com"}):
            self.assertEqual(400, self.request("POST", "/google/verify", b'{"email":"user@example.test"}'))
            self.assertEqual(400, self.request("POST", "/google/verify", b'x'))
            self.assertEqual(400, self.request("POST", "/google/verify", b'x' * 16385))

    def test_google_only_startup_and_no_assistant_access(self):
        env = os.environ.copy()
        for name in ("GEMINI_API_KEY", "GEMINI_MODEL", "ARIA_ACCESS_TOKEN"):
            env.pop(name, None)
        process = subprocess.run(
            [sys.executable, "-c", "import aria_ai; assert not aria_ai.assistant_configured()"],
            env=env, capture_output=True, timeout=5
        )
        self.assertEqual(0, process.returncode)
        env["GEMINI_MODEL"] = "test-model"
        process = subprocess.run(
            [sys.executable, "-c", "import aria_ai"], env=env, capture_output=True, timeout=5
        )
        self.assertNotEqual(0, process.returncode)
        with patch.multiple(aria_ai, KEY="", TOKEN="", MODEL=""), patch.dict(
            os.environ, {"ARIA_GOOGLE_WEB_CLIENT_ID": "test.apps.googleusercontent.com"}
        ):
            self.assertEqual(200, self.request("GET", "/health"))
            self.assertEqual(503, self.request("GET", "/session"))
            self.assertEqual(503, self.request("POST", "/assistant", b'{"prompt":"music"}', True))
            self.assertEqual(200, self.request("POST", "/google/challenge", b"{}"))
            nonce = self.last_payload["nonce"]
            with patch.object(aria_ai.google_login, "google_claims", return_value={
                "nonce": nonce, "email_verified": True, "sub": "stable-id", "email": "user@example.test"
            }):
                body = json.dumps({"nonce": nonce, "idToken": "fake-token"}).encode()
                self.assertEqual(200, self.request("POST", "/google/verify", body))
                self.assertEqual("stable-id", self.last_payload["subject"])
            self.assertEqual(0, len(aria_ai.DAILY))

    def test_session_requires_authorization(self):
        self.assertEqual(401, self.request("GET", "/session"))
        self.assertEqual(200, self.request("GET", "/session", authorized=True))
        self.assertEqual(0, len(aria_ai.DAILY))

    def test_assistant_rejects_anonymous(self):
        self.assertEqual(401, self.request("POST", "/assistant", b'{}'))

    def test_invalid_prompt(self):
        self.assertEqual(400, self.request("POST", "/assistant", b'{}', True))

    def test_daily_limit(self):
        with patch("aria_ai.urllib.request.build_opener", side_effect=AssertionError("no real network")):
            self.assertEqual(502, self.request("POST", "/assistant", b'{"prompt":"music"}', True))
            self.assertEqual(502, self.request("POST", "/assistant", b'{"prompt":"music"}', True))
            self.assertEqual(429, self.request("POST", "/assistant", b'{"prompt":"music"}', True))

    def fake_response(self, content):
        envelope = {"candidates": [{"content": {"parts": [{"text": content}]}}]}
        opener = MagicMock()
        opener.open.return_value = io.BytesIO(json.dumps(envelope).encode())
        return opener

    def test_success_and_query_filtering(self):
        content = json.dumps({"reply": "Try these songs", "queries": ["Song A Artist", "Song A Artist", "", 42, "https://example.com/a", "Song B Artist"]})
        opener = self.fake_response(content)
        with patch("aria_ai.urllib.request.build_opener", return_value=opener):
            self.assertEqual(200, self.request("POST", "/assistant", b'{"prompt":"music"}', True))
        self.assertEqual({"reply": "Try these songs", "queries": ["Song A Artist", "Song B Artist"]}, self.last_payload)
        request = opener.open.call_args.args[0]
        self.assertTrue(request.full_url.startswith("https://generativelanguage.googleapis.com/"))
        self.assertNotIn(aria_ai.KEY, request.full_url)
        self.assertEqual(aria_ai.KEY, request.get_header("X-goog-api-key"))

    def test_malformed_model_response(self):
        for content in ("not json", '{"reply":[],"queries":"bad"}'):
            with patch("aria_ai.urllib.request.build_opener", return_value=self.fake_response(content)):
                self.assertEqual(502, self.request("POST", "/assistant", b'{"prompt":"music"}', True))

    def test_upstream_quota_error_is_safe(self):
        opener = MagicMock()
        opener.open.side_effect = urllib.error.HTTPError("https://example.com", 429, "quota", {}, io.BytesIO(b"private upstream details"))
        with patch("aria_ai.urllib.request.build_opener", return_value=opener):
            self.assertEqual(429, self.request("POST", "/assistant", b'{"prompt":"music"}', True))
        self.assertEqual({"error": "AI quota unavailable"}, self.last_payload)

    def test_unauthorized_never_consumes_quota(self):
        self.assertEqual(401, self.request("POST", "/assistant", b'{"prompt":"music"}'))
        self.assertEqual(0, len(aria_ai.DAILY))

if __name__ == "__main__":
    unittest.main()
