"""Offline checks for the local smoke-test helpers."""
from email import policy
from email.parser import BytesParser
from pathlib import Path
import runpy
import unittest

SMOKE = runpy.run_path(str(Path(__file__).with_name("smoke-business-e2e.py")))


class SmokeHelpersTest(unittest.TestCase):
    def test_local_urls(self):
        self.assertEqual(SMOKE["local_url"]("http://127.0.0.1:5000/"), "http://127.0.0.1:5000")
        self.assertEqual(SMOKE["local_url"]("http://[::1]:5000"), "http://[::1]:5000")
        for url in ("https://example.com", "http://localhost.example.com",
                    "http://user:password@localhost", "http://localhost?token=x"):
            with self.subTest(url=url), self.assertRaises(ValueError):
                SMOKE["local_url"](url)

    def test_multipart_contains_json_and_pdf(self):
        raw, content_type = SMOKE["multipart"]({"type": "TRANSPORTEUR"})
        message = BytesParser(policy=policy.default).parsebytes(
            ("Content-Type: " + content_type + "\r\n\r\n").encode() + raw)
        parts = list(message.iter_parts())
        self.assertEqual([p.get_param("name", header="content-disposition") for p in parts],
                         ["registration", "document"])
        self.assertEqual(parts[0].get_content_type(), "application/json")
        self.assertEqual(parts[1].get_content_type(), "application/pdf")
        self.assertTrue(parts[1].get_payload(decode=True).startswith(b"%PDF-"))


if __name__ == "__main__":
    unittest.main()
