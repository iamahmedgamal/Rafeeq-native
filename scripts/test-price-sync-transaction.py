import hashlib
import importlib.util
import io
import json
import pathlib
import sys
import tempfile
import unittest
from unittest.mock import patch

SCRIPT = pathlib.Path(__file__).with_name("sync-prices-files.py")
spec = importlib.util.spec_from_file_location("prices", SCRIPT)
prices = importlib.util.module_from_spec(spec)
spec.loader.exec_module(prices)

OLD = b'[{"fare":10}]'
NEW = b'[{"fare":20}]'


def checksum(blob):
    return hashlib.sha256(blob).hexdigest()


def fixture(day, marker, payload, bus_payload=None):
    train_name = f"train-{marker}.json"
    bus_name = f"bus-{marker}.json"
    train = {"name": train_name, "rows": 1, "sha256": checksum(payload)}
    train_origin = {"file": train_name, "rows": 1, "sha256": checksum(payload)}
    bus = {"file": bus_name, "rows": 1, "sha256": checksum(bus_payload or payload)}
    return {
        "meta": {"sets": {
            "trainsByDate": {day: {"rows": 1, "files": [train], "complete": True}},
            "busesByDate": {day: {"rows": 1, "files": [bus], "complete": True}},
        }},
        "trains": {"total": 1, "origins": [train_origin]},
        "buses": {"total": 1, "dates": [day], "sets": {
            day: {"total": 1, "origins": [bus], "complete": True}
        }},
    }


class PriceSyncTransaction(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = pathlib.Path(self.temp.name)
        self.data = self.root / "assets" / "data"
        self.data.mkdir(parents=True)
        self.index = self.data / "transportPrices.index.json"
        self.bus = self.data / "transportPrices" / "bus"
        self.train = self.data / "transportPrices" / "train"
        self.bus.mkdir(parents=True)
        self.train.mkdir()
        self.index.write_text(json.dumps(fixture("2026-12-24", "old", OLD)))
        (self.bus / "bus-old.json").write_bytes(OLD)
        (self.train / "train-old.json").write_bytes(OLD)
        self.live = self.root / "live.json"

    def snapshot(self):
        return {str(p.relative_to(self.data)): p.read_bytes()
                for p in self.data.rglob("*") if p.is_file()}

    def run_sync(self, index, serve):
        self.live.write_text(json.dumps(index))
        with patch.multiple(prices, LOCAL=self.index, BUS_DIR=self.bus, TRAIN_DIR=self.train), \
             patch.object(sys, "argv", [str(SCRIPT), "--from", str(self.live)]), \
             patch.object(prices.urllib.request, "urlopen", side_effect=serve):
            return prices.main()

    def test_rejected_late_chunk_leaves_old_index_and_all_chunks_unchanged(self):
        prior = self.snapshot()
        live = fixture("2026-12-25", "new", NEW)
        def serve(req, **kwargs):
            # Train transformation succeeds; bus response has wrong checksum.
            return io.BytesIO(NEW if "/train/" in req.full_url else OLD)
        self.assertEqual(self.run_sync(live, serve), 1)
        self.assertEqual(self.snapshot(), prior)

    def test_unavailable_late_chunk_leaves_old_index_and_all_chunks_unchanged(self):
        prior = self.snapshot()
        live = fixture("2026-12-25", "new", NEW)
        def serve(req, **kwargs):
            if "/bus/" in req.full_url:
                raise OSError("synthetic interrupted download")
            return io.BytesIO(NEW)
        # The verifier may also identify a real index mismatch, but neither
        # outcome may expose a partly downloaded snapshot.
        self.assertIn(self.run_sync(live, serve), (1, 3))
        self.assertEqual(self.snapshot(), prior)

    def test_good_candidate_promotes_index_and_chunks(self):
        live = fixture("2026-12-25", "new", NEW)
        self.assertEqual(self.run_sync(live, lambda *a, **k: io.BytesIO(NEW)), 0)
        self.assertFalse((self.bus / "bus-old.json").exists())
        self.assertFalse((self.train / "train-old.json").exists())
        self.assertEqual((self.bus / "bus-new.json").read_bytes(), NEW)
        self.assertEqual((self.train / "train-new.json").read_bytes(), NEW)
        self.assertIn("2026-12-25", json.loads(self.index.read_text())["buses"]["sets"])

    def test_train_names_cannot_escape_dataset(self):
        with patch.object(prices, "TRAIN_DIR", self.train), \
             patch.object(prices.urllib.request, "urlopen") as fetch:
            result = prices.fetch_train_chunk("invalid/name.json", 1, checksum(NEW), False)
        self.assertIn("invalid train chunk filename", result)
        fetch.assert_not_called()


if __name__ == "__main__":
    unittest.main()
