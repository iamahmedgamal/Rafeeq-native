#!/usr/bin/env python3
"""Record actual signed AAB identity and verify the independently trusted Play upload certificate."""
import argparse
import hashlib
import json
import os
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"
APP_ID = "eg.rafeeq.app"


def read_identity(xml):
    root = ET.fromstring(xml)
    if root.tag != "manifest" or root.attrib.get("package") != APP_ID:
        raise ValueError("AAB manifest package is not " + APP_ID)
    code = root.attrib.get(ANDROID + "versionCode", "")
    if not re.fullmatch(r"[1-9][0-9]*", code):
        raise ValueError("AAB versionCode absent or invalid")
    name = root.attrib.get(ANDROID + "versionName", "")
    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]{0,100}", name):
        raise ValueError("AAB versionName absent or unsafe for artifact name")
    return APP_ID, int(code), name


def normalize_pin(value):
    pin = re.sub(r"[\s:]", "", value).lower()
    if not re.fullmatch(r"[0-9a-f]{64}", pin):
        raise ValueError("Expected a SHA-256 certificate fingerprint (64 hexadecimal digits)")
    return pin


def validate_upload_certificate(certificate_text, trusted_pin):
    patterns = re.findall(r"^\s*SHA256:\s*([0-9a-fA-F:]+)\s*$", certificate_text, re.MULTILINE)
    if not patterns:
        raise ValueError("No actual AAB signer SHA-256 fingerprint read")
    # First certificate in the signer chain is the signing certificate.
    actual = normalize_pin(patterns[0])
    signers = re.findall(r"^\s*Signer #\d+:", certificate_text, re.MULTILINE)
    if len(signers) > 1:
        raise ValueError("Multiple AAB signers; compare against a single trusted upload key")
    if not trusted_pin.strip():
        return actual, "unverified"
    if actual != normalize_pin(trusted_pin):
        raise ValueError("AAB signer does not match trusted Play Upload key certificate")
    return actual, "verified"


def digest(path):
    h = hashlib.sha256()
    with pathlib.Path(path).open("rb") as handle:
        for block in iter(lambda: handle.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("bundle", "manifest", "certificate", "index", "commit", "output"):
        parser.add_argument("--" + name, required=True)
    args = parser.parse_args(argv)
    try:
        package, code, name = read_identity(pathlib.Path(args.manifest).read_text(encoding="utf-8"))
        actual, status = validate_upload_certificate(
            pathlib.Path(args.certificate).read_text(encoding="utf-8"),
            os.environ.get("PLAY_UPLOAD_CERT_SHA256", ""),
        )
        value = {
            "channel": "play",
            "packageName": package,
            "versionCode": code,
            "versionName": name,
            "commit": args.commit,
            "bundleSha256": digest(args.bundle),
            "transportPriceIndexSha256": digest(args.index),
            "uploadCertificateSha256": actual,
            "uploadCertificateStatus": status,
        }
        pathlib.Path(args.output).write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8")
    except (OSError, ValueError, ET.ParseError) as exc:
        print(f"::error::{exc}", file=sys.stderr)
        return 1
    if status != "verified":
        print("::warning::No trusted Play Console Upload key fingerprint configured; signed AAB is NOT upload-certificate verified.")
    else:
        print("AAB signer matches the independently configured Play Upload key certificate.")
    print(f"AAB manifest: {package} / versionName={name} / versionCode={code}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
