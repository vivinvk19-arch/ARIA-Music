import os
import unittest
from unittest.mock import patch
import google_login as login

class GoogleLoginTest(unittest.TestCase):
    def setUp(self):
        login.PENDING.clear()
        self.env = patch.dict(os.environ, {"ARIA_GOOGLE_WEB_CLIENT_ID": "test.apps.googleusercontent.com"})
        self.env.start()
        self.addCleanup(self.env.stop)

    def test_unconfigured(self):
        with patch.dict(os.environ, {"ARIA_GOOGLE_WEB_CLIENT_ID": ""}):
            self.assertEqual(503, login.challenge()[0])

    def test_verified_identity_and_replay(self):
        code, payload = login.challenge()
        self.assertEqual(200, code)
        nonce = payload["nonce"]
        with patch.object(login, "google_claims", return_value={"nonce": nonce, "email_verified": True, "sub": "stable-id", "email": "user@example.test"}):
            body = {"nonce": nonce, "idToken": "placeholder"}
            self.assertEqual("stable-id", login.verify(body)[1]["subject"])
            self.assertEqual(401, login.verify(body)[0])

    def test_wrong_nonce_and_unverified_email(self):
        for claims in ({"nonce": "wrong", "email_verified": True}, {"email_verified": False}):
            nonce = login.challenge()[1]["nonce"]
            with patch.object(login, "google_claims", return_value=claims):
                self.assertEqual(401, login.verify({"nonce": nonce, "idToken": "placeholder"})[0])

    def test_forged_token_and_email_only_rejected(self):
        nonce = login.challenge()[1]["nonce"]
        self.assertEqual(400, login.verify({"nonce": nonce, "email": "user@example.test"})[0])
        with patch.object(login, "google_claims", side_effect=ValueError("invalid signature")):
            self.assertEqual(401, login.verify({"nonce": nonce, "idToken": "forged"})[0])

    def test_expired_challenge(self):
        nonce = login.challenge()[1]["nonce"]
        login.PENDING[nonce] -= login.TTL + 1
        self.assertEqual(401, login.verify({"nonce": nonce, "idToken": "placeholder"})[0])
