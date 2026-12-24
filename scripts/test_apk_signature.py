"""Offline APK signature negative checks using only disposable CI signing material."""
import pathlib
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile


def run(*args):
    return subprocess.run([str(arg) for arg in args], check=True, capture_output=True, text=True).stdout


def fingerprint(apksigner, apk):
    output = run(apksigner, "verify", "--verbose", "--print-certs", apk)
    digests = set(re.findall(r"certificate SHA-256 digest:\s*([0-9a-fA-F]{64})", output))
    if not digests:
        raise RuntimeError("No signing certificate digest found")
    return {digest.lower() for digest in digests}


def package_line(aapt, apk):
    return next(line for line in run(aapt, "dump", "badging", apk).splitlines()
                if line.startswith("package:"))


def corrupt_payload(source, target):
    # Flip one byte in an actual ZIP entry, not an unprotected ZIP comment.
    shutil.copyfile(source, target)
    with zipfile.ZipFile(target) as archive:
        entry = next(item for item in archive.infolist() if item.compress_size > 0 and not item.is_dir())
    with open(target, "r+b") as binary:
        binary.seek(entry.header_offset)
        header = binary.read(30)
        if len(header) != 30 or header[:4] != b"PK\x03\x04":
            raise RuntimeError("Unexpected ZIP local header")
        name_length, extra_length = struct.unpack_from("<HH", header, 26)
        offset = entry.header_offset + 30 + name_length + extra_length + entry.compress_size // 2
        binary.seek(offset)
        original = binary.read(1)
        if not original:
            raise RuntimeError("Cannot locate APK payload")
        binary.seek(offset)
        binary.write(bytes([original[0] ^ 1]))


def check(apksigner, aapt, apk):
    original_signers = fingerprint(apksigner, apk)
    original_package = package_line(aapt, apk)
    with tempfile.TemporaryDirectory(prefix="aria-apk-negative-") as temp:
        temp = pathlib.Path(temp)
        tampered = temp / "tampered.apk"
        corrupt_payload(apk, tampered)
        invalid = subprocess.run([str(apksigner), "verify", str(tampered)], capture_output=True)
        if invalid.returncode == 0:
            raise RuntimeError("Modified APK unexpectedly passed signature verification")
        print("PASS: modified APK payload rejected by apksigner", flush=True)

        # Deliberately sign a copy with a throwaway certificate. This is not an app signing key.
        keystore = temp / "throwaway.p12"
        replacement = temp / "different-signer.apk"
        password = "disposable-ci-test"
        run("keytool", "-genkeypair", "-storetype", "PKCS12", "-keystore", keystore,
            "-storepass", password, "-keypass", password, "-alias", "test-only", "-keyalg", "RSA",
            "-keysize", "2048", "-validity", "1", "-dname", "CN=ARIA CI negative test", "-noprompt")
        run(apksigner, "sign", "--ks", keystore, "--ks-key-alias", "test-only",
            "--ks-pass", f"pass:{password}", "--key-pass", f"pass:{password}",
            "--out", replacement, apk)
        replacement_signers = fingerprint(apksigner, replacement)
        if package_line(aapt, replacement) != original_package:
            raise RuntimeError("Re-signed copy did not preserve package and version")
        if original_signers & replacement_signers:
            raise RuntimeError("Disposable signing identity matched original")
        print("PASS: valid but differently signed APK has the same package/version and different certificate", flush=True)
    # Confirm the original artifact is still intact before upload.
    if fingerprint(apksigner, apk) != original_signers:
        raise RuntimeError("Original APK signing identity changed")


if __name__ == "__main__":
    if len(sys.argv) != 4:
        raise SystemExit("usage: test_apk_signature.py APKSIGNER AAPT APK")
    check(*sys.argv[1:])
