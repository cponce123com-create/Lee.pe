from pathlib import Path
import secrets
import shutil
import tempfile
import unittest
from unittest.mock import patch

import setup_upload_key as setup


class SigningSetupTest(unittest.TestCase):
    def test_rejects_existing_configuration(self):
        for names in [(setup.NAMES[0], ""), ("", setup.FINGERPRINT)]:
            with patch.object(setup, "github", side_effect=names):
                with self.assertRaises(ValueError):
                    setup.check_remote()

    def test_secrets_use_input_not_arguments(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "fixture"
            path.write_bytes(b"fixture")
            password = secrets.token_hex(16)
            fingerprint = "f" * 64
            responses = ["", ""] + [""] * 5 + ["\n".join(setup.NAMES), fingerprint]
            with patch.object(setup, "github", side_effect=responses) as gh:
                setup.configure(path, password, fingerprint)
            writes = [call for call in gh.call_args_list if call.args[:2] == ("secret", "set")]
            self.assertEqual(len(writes), 4)
            for call in writes:
                self.assertNotIn(password, call.args)
                self.assertTrue(call.kwargs["data"])

    @unittest.skipUnless(shutil.which("keytool"), "JDK required")
    def test_temporary_certificate_and_overwrite_guard(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "fixture.p12"
            password = secrets.token_hex(16)
            setup.generate(path, password)
            fingerprint = setup.certificate(path, password)
            self.assertRegex(fingerprint, "^[0-9a-f]{64}$")
            with self.assertRaises(ValueError):
                setup.generate(path, password)
            with self.assertRaises(ValueError):
                setup.certificate(path, secrets.token_hex(16))
            self.assertEqual(setup.certificate(path, password), fingerprint)
