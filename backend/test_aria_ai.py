"""Tests run locally against a loopback server. No requests to Gemini."""
import http.client
import os
import threading
import unittest
from unittest.mock import patch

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

    def request(self, method, path, data=None, authorized=False):
        client = http.client.HTTPConnection("127.0.0.1", self.server.server_port, timeout=3)
        try:
            headers = {"Authorization": "Bearer " + aria_ai.TOKEN} if authorized else {}
            client.request(method, path, body=data, headers=headers)
            response = client.getresponse()
            response.read()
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

if __name__ == "__main__":
    unittest.main()
