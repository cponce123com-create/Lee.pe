"""Verify a release signature against the configured public certificate fingerprint."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys


def normalized_fingerprint(value):
    result = value.replace(":", "").lower()
    if not re.fullmatch(r"[0-9a-f]{64}", result):
        raise ValueError("Expected a SHA-256 certificate fingerprint")
    return result


def verify_output(output, expected):
    signers = re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F:]+)", output)
    if len(signers) != 1 or normalized_fingerprint(signers[0]) != normalized_fingerprint(expected):
        raise ValueError("Release signer does not match the persistent certificate")


def verify_bundle(bundle, expected):
    verifier = Path(__file__).with_name("VerifyBundle.java")
    subprocess.run(
        ["java", str(verifier), str(bundle), normalized_fingerprint(expected)],
        check=True, stderr=subprocess.PIPE, env={k: os.environ[k] for k in ("PATH", "JAVA_HOME") if k in os.environ},
    )


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main():
    from verify_debug_apk import verify

    directory = Path(sys.argv[1])
    report = directory / "signing.json"
    report.unlink(missing_ok=True)
    expected = normalized_fingerprint(os.environ.get("LEE_PE_SIGNING_CERT_SHA256", ""))
    bundles = list((directory.parents[1] / "bundle" / "release").glob("*.aab"))
    if len(bundles) != 1:
        raise ValueError("Expected exactly one release AAB")
    apks = list(directory.glob("*.apk"))
    if len(apks) != 1:
        raise ValueError("Expected exactly one release APK")
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    candidates = list((sdk / "build-tools").glob("*/apksigner"))
    if not candidates:
        raise ValueError("Android SDK apksigner is not installed")
    signer = max(candidates, key=lambda p: tuple(int(n) for n in re.findall(r"\d+", p.parent.name)))
    output = subprocess.check_output([str(signer), "verify", "--verbose", "--print-certs", str(apks[0])], text=True)
    verify_output(output, expected)
    version = verify(apks[0], "release")
    verify_bundle(bundles[0], expected)
    provenance = {
        **version,
        "apk": apks[0].name,
        "apk_sha256": sha256(apks[0]),
        "aab": bundles[0].name,
        "aab_sha256": sha256(bundles[0]),
        "certificate_sha256": expected,
        "commit": os.environ.get("GITHUB_SHA"),
    }
    report.write_text(json.dumps(provenance, indent=2) + "\n")
    print("Release signature verified against the configured persistent certificate")


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        if error.stderr:
            sys.stderr.buffer.write(error.stderr)
        raise
