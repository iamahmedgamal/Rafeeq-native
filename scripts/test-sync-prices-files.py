import pathlib
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parent.parent
SCRIPT = pathlib.Path(__file__).with_name('sync-prices-files.py')
DATA = ROOT / 'app/src/main/assets/data'


class PricesFileGate(unittest.TestCase):
    """The gate has to see a chunk whose bytes changed, not only one whose row count did.

    21 December 2026: 96 of 200 bus chunks were re-serialised copies of the published files, so every one of them
    failed its published sha256 while `--check` reported success — it counted rows. A gate that passes a bundle
    with a wrong digest is worse than no gate, because the next person trusts it.
    """

    def fixture(self):
        root = pathlib.Path(tempfile.mkdtemp())
        shutil.copytree(DATA / 'transportPrices', root / 'app/src/main/assets/data/transportPrices')
        # The bundle carries its own copy of the index, and --from supplies the same file as the "live" one, so the
        # gate runs on local bytes and never reaches the network.
        shutil.copy2(DATA / 'transportPrices.index.json', root / 'app/src/main/assets/data/transportPrices.index.json')
        shutil.copy2(DATA / 'transportPrices.index.json', root / 'index.json')
        return root

    def check(self, root):
        return subprocess.run(
            [sys.executable, str(SCRIPT), '--check', '--from', str(root / 'index.json')],
            cwd=root, check=False, capture_output=True, text=True)

    def test_a_clean_bundle_passes(self):
        root = self.fixture()
        try:
            result = self.check(root)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        finally:
            shutil.rmtree(root, ignore_errors=True)

    def test_one_changed_bus_byte_fails_the_gate(self):
        root = self.fixture()
        try:
            target = sorted((root / 'app/src/main/assets/data/transportPrices/bus').glob('bus-*.json'))[0]
            target.write_bytes(target.read_bytes() + b' ')
            result = self.check(root)
            output = result.stdout + result.stderr
            self.assertNotEqual(result.returncode, 0, 'the gate passed a chunk whose bytes no longer match the published digest')
            self.assertIn(target.name, output)
        finally:
            shutil.rmtree(root, ignore_errors=True)

    def test_one_changed_train_byte_fails_the_gate(self):
        root = self.fixture()
        try:
            target = sorted((root / 'app/src/main/assets/data/transportPrices/train').glob('train-*.json'))[0]
            target.write_bytes(target.read_bytes() + b' ')
            result = self.check(root)
            self.assertNotEqual(result.returncode, 0, 'the gate passed a train chunk whose bytes changed')
            self.assertIn(target.name, result.stdout + result.stderr)
        finally:
            shutil.rmtree(root, ignore_errors=True)


if __name__ == '__main__':
    unittest.main()
