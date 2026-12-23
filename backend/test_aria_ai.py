"""Tests run locally against a loopback server. No requests to Gemini."""
import http.client
import io
import json
import urllib.error
import os
import threading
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
