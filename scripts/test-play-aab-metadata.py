#!/usr/bin/env python3
import importlib.util
import pathlib
import unittest

spec = importlib.util.spec_from_file_location("aab_metadata", pathlib.Path(__file__).with_name("play-aab-metadata.py"))
metadata = importlib.util.module_from_spec(spec)
spec.loader.exec_module(metadata)
XML = '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="eg.rafeeq.app" android:versionCode="486" android:versionName="2.12.0"/>'
PIN = "a1" * 32
CERT = "Signer #1:\nCertificate #1:\n    SHA256: " + ":".join(["A1"] * 32) + "\n"


class MetadataTest(unittest.TestCase):
    def test_manifest_identity(self):
        self.assertEqual(metadata.read_identity(XML), ("eg.rafeeq.app", 486, "2.12.0"))

    def test_bad_manifest_and_token_rejected(self):
        for xml in (XML.replace("eg.rafeeq.app", "other.app"),
                    XML.replace('android:versionCode="486"', ""),
                    XML.replace('android:versionName="2.12.0"', 'android:versionName="../unsafe"')):
            with self.subTest(xml=xml), self.assertRaises(ValueError):
                metadata.read_identity(xml)

    def test_missing_pin_is_explicitly_unverified(self):
        self.assertEqual(metadata.validate_upload_certificate(CERT, ""), (PIN, "unverified"))

    def test_matching_pin_from_console(self):
        self.assertEqual(metadata.validate_upload_certificate(CERT, ":".join(["A1"]*32)), (PIN, "verified"))

    def test_mismatch_and_bad_pin_fail(self):
        for pin in ("bb"*32, "bad-pin"):
            with self.subTest(pin=pin), self.assertRaises(ValueError):
                metadata.validate_upload_certificate(CERT, pin)

    def test_no_actual_signer_fails(self):
        with self.assertRaises(ValueError):
            metadata.validate_upload_certificate("no certificate", PIN)


if __name__ == "__main__":
    unittest.main()
