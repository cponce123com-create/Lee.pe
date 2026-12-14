import hashlib
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import tempfile
import zipfile
from verify_release_signing import verify_bundle, sha256
import unittest
from verify_release_signing import normalized_fingerprint, verify_output


class ReleaseSigningTest(unittest.TestCase):
    def test_accepts_only_expected_certificate(self):
        expected = "ab" * 32
        verify_output("Signer #1 certificate SHA-256 digest: " + expected, expected)
        with self.assertRaises(ValueError):
            verify_output("Signer #1 certificate SHA-256 digest: " + "cd" * 32, expected)

    def test_rejects_unsigned_or_multiple_signers(self):
        expected = "ab" * 32
        for output in ["", "Signer #1 certificate SHA-256 digest: " + expected + "\nSigner #2 certificate SHA-256 digest: " + expected]:
            with self.assertRaises(ValueError):
                verify_output(output, expected)

    def test_accepts_keytool_colon_format(self):
        self.assertEqual("ab" * 32, normalized_fingerprint(":".join(["AB"] * 32)))

    def test_rejects_missing_or_malformed_fingerprint(self):
        for value in ["", "ab", "g" * 64]:
            with self.assertRaises(ValueError):
                normalized_fingerprint(value)


class BundleTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        cls.root = Path(tmp.name)
        env = dict(os.environ, TEST_STORE_PASS=secrets.token_hex(16))
        store = ["-keystore", str(cls.root / "test.p12"), "-storepass:env", "TEST_STORE_PASS"]
        subprocess.run(["keytool", "-genkeypair", "-alias", "test", "-dname", "CN=Test",
                        "-keyalg", "RSA", *store], check=True, env=env)
        cert = subprocess.check_output(["keytool", "-exportcert", "-alias", "test", *store], env=env)
        cls.fingerprint = hashlib.sha256(cert).hexdigest()
        cls.bundle = cls.root / "sample.aab"
        with zipfile.ZipFile(cls.bundle, "w") as archive:
            for name in ("BundleConfig.pb", "base/manifest/AndroidManifest.xml", "base/dex/classes.dex"):
                archive.writestr(name, b"fixture")
        signer = ["jarsigner"] if shutil.which("jarsigner") else [
            "java", "-m", "jdk.jartool/sun.security.tools.jarsigner.Main"]
        subprocess.run([*signer, *store, str(cls.bundle), "test"], check=True, env=env)

    def test_signed_bundle(self):
        verify_bundle(self.bundle, self.fingerprint)
        self.assertEqual(sha256(self.bundle), hashlib.sha256(self.bundle.read_bytes()).hexdigest())

    def test_wrong_key(self):
        with self.assertRaises(subprocess.CalledProcessError):
            verify_bundle(self.bundle, "ab" * 32)

    def test_unsigned_addition(self):
        path = shutil.copy(self.bundle, self.root / "extra.aab")
        with zipfile.ZipFile(path, "a") as archive:
            archive.writestr("META-INF/extra.txt", b"unexpected")
        with self.assertRaises(subprocess.CalledProcessError):
            verify_bundle(path, self.fingerprint)

    def test_modified_payload(self):
        path = self.root / "modified.aab"
        with zipfile.ZipFile(self.bundle) as src, zipfile.ZipFile(path, "w") as dst:
            for name in src.namelist():
                dst.writestr(name, b"changed" if name.endswith(".dex") else src.read(name))
        with self.assertRaises(subprocess.CalledProcessError):
            verify_bundle(path, self.fingerprint)


if __name__ == "__main__":
    unittest.main()
