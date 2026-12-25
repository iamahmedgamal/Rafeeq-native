import contextlib
import importlib.util
import io
import os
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

    def test_a_failed_chunk_download_is_could_not_verify_not_a_mismatch(self):
        """25 December 2026: a chunk that could not be downloaded came back as a plain problem line, printed as
        `MISMATCH <file>: download failed` and exited 1 - the same sentence and the same code as a chunk whose bytes
        really disagree with the published digest. A network wobble was indistinguishable from a bad bundle."""
        root = self.fixture()
        cwd = os.getcwd()
        try:
            # A day whose chunk is not in the bundle, so this run tries to fetch it, and a host that cannot answer.
            victim = sorted((root / 'app/src/main/assets/data/transportPrices/bus').glob('bus-*.json'))[0]
            victim.unlink()
            os.chdir(root)
            spec = importlib.util.spec_from_file_location('syncprices_under_test', SCRIPT)
            module = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(module)
            module.BUS_URL = 'http://127.0.0.1:9/bus/'
            out = io.StringIO()
            argv = sys.argv
            sys.argv = ['sync-prices-files.py', '--from', str(root / 'index.json')]
            try:
                with contextlib.redirect_stdout(out):
                    code = module.main()
            finally:
                sys.argv = argv
            printed = out.getvalue()
            self.assertEqual(code, 3, printed)
            self.assertIn('COULD NOT VERIFY', printed)
            self.assertNotIn('MISMATCH', printed)
        finally:
            os.chdir(cwd)
            shutil.rmtree(root, ignore_errors=True)

    def test_an_unreadable_index_is_could_not_verify_not_a_failure(self):
        """25 December 2026: a timeout, a DNS failure, a TLS error or a body that is not JSON raised out of urlopen
        and the process exited 1, so the gate went red on a network wobble as if the tree disagreed with the
        published index. It now answers 3 - "could not verify" - with a sentence, and the workflow step keeps that
        apart from a real disagreement."""
        root = self.fixture()
        try:
            result = subprocess.run(
                [sys.executable, str(SCRIPT), '--check', '--url', 'http://127.0.0.1:9/index.json'],
                cwd=root, check=False, capture_output=True, text=True, timeout=120)
            output = result.stdout + result.stderr
            self.assertEqual(result.returncode, 3, output)
            self.assertIn('could not read the published index', output)
            self.assertNotIn('Traceback', output)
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
