import contextlib
import datetime
import importlib.util
import io
import json
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile
import unittest
import urllib.request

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

    def check_offline(self, root, *extra, check=True, from_index=True):
        """The same `--check`, in-process, with every network call refused by a stub.

        27 December 2026: the runner and a laptop disagreed on the same commit. `_publish_new_bus_day` names a chunk
        the bundle has not got, so the gate went to the host for it - and once a real file carried that name, one
        machine downloaded it and called the day a MISMATCH while the other saw a refused connection and called it
        unverifiable. A test that reaches the network is a test that answers differently tomorrow. The stub raises
        ConnectionRefusedError for every request, so the only question left is how the gate classifies what it
        cannot read.
        """
        cwd = os.getcwd()
        real_urlopen = urllib.request.urlopen
        try:
            os.chdir(root)
            spec = importlib.util.spec_from_file_location('syncprices_offline', SCRIPT)
            module = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(module)

            def refuse(*args, **kwargs):
                raise ConnectionRefusedError('offline stub: this test must not reach the network')

            urllib.request.urlopen = refuse
            out = io.StringIO()
            argv = sys.argv
            args = ['sync-prices-files.py']
            if check:
                args.append('--check')
            if from_index:
                args += ['--from', str(root / 'index.json')]
            args += list(extra)
            sys.argv = args
            try:
                with contextlib.redirect_stdout(out):
                    code = module.main()
            finally:
                sys.argv = argv
            return code, out.getvalue()
        finally:
            urllib.request.urlopen = real_urlopen
            os.chdir(cwd)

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
        try:
            # A day whose chunk is not in the bundle, so this run tries to fetch it, and a host that cannot answer.
            victim = sorted((root / 'app/src/main/assets/data/transportPrices/bus').glob('bus-*.json'))[0]
            victim.unlink()
            code, printed = self.check_offline(root, check=False)
            self.assertEqual(code, 3, printed)
            self.assertIn('COULD NOT VERIFY', printed)
            self.assertNotIn('MISMATCH', printed)
        finally:
            shutil.rmtree(root, ignore_errors=True)

    def _publish_new_bus_day(self, root, day, complete, hours_ago=1):
        """Writes `day` into the live index the way the nightly publisher does: both copies, a chunk the bundle has
        not got, the flag the publisher would set, and a publish time `hours_ago` hours back."""
        path = root / 'index.json'
        index = json.loads(path.read_text(encoding='utf-8'))
        # The day this row is copied from has to be one the tree actually carries: the published
        # snapshot rolls older days off (26 Dec 2026 dropped 24 and 25), and a hard-coded date made
        # these three tests fail with KeyError on a tree that was correct.
        by_date = index['meta']['sets']['busesByDate']
        common = [day for day in index['buses']['sets'] if day in by_date]
        last = max(common) if common else max(index['buses']['sets'])
        when = (datetime.datetime.now(datetime.timezone.utc)
                - datetime.timedelta(hours=hours_ago)).strftime('%Y-%m-%dT%H:%M:%S.000Z')
        top = dict(index['buses']['sets'][last])
        top.update({'travelDate': day, 'complete': complete, 'rows': 3, 'total': 3,
                    'origins': ['bus-1227-go-bus-01.json'], 'readFinishedAt': when, 'fetchedAtIso': when})
        meta = dict(by_date.get(last, {}))
        meta.update({'travelDate': day, 'complete': complete, 'rows': 3, 'total': 3,
                     'files': ['bus-1227-go-bus-01.json'], 'readFinishedAt': when, 'fetchedAtIso': when})
        index['buses']['sets'][day] = top
        index['meta']['sets']['busesByDate'][day] = meta
        path.write_text(json.dumps(index, ensure_ascii=False), encoding='utf-8')

    def test_a_day_still_being_published_is_could_not_verify_not_a_mismatch(self):
        """25 December 2026: the nightly publish writes a day before it marks it complete, so every push made inside
        that window saw files the bundle did not carry yet and the gate went red with nothing wrong in the tree. The
        newest published day that is not marked complete is a publish in flight: 3, not 1."""
        root = self.fixture()
        try:
            self._publish_new_bus_day(root, '2026-12-27', False)
            code, printed = self.check_offline(root)
            self.assertEqual(code, 3, printed)
            self.assertIn('IN FLIGHT', printed)
        finally:
            shutil.rmtree(root, ignore_errors=True)

    def test_a_day_unmarked_for_half_a_day_is_a_stuck_publisher_not_a_publish_in_flight(self):
        """The in-flight allowance is bounded (main, 25 Dec): if the newest day is still unmarked 13 hours after it was
        written, nobody is coming - the gate must go red instead of staying green over a tree that falls behind."""
        root = self.fixture()
        try:
            self._publish_new_bus_day(root, '2026-12-27', False, hours_ago=13)
            code, printed = self.check_offline(root)
            self.assertEqual(code, 1, printed)
        finally:
            shutil.rmtree(root, ignore_errors=True)

    def test_an_older_unmarked_day_is_in_flight_too(self):
        """27 December 2026 (main, from the web agent's finding): the allowance was computed for `max(by_date)` only,
        so an unmarked day with a newer unmarked day above it stayed a MISMATCH - the gate went red on the runner
        over a tree that disagreed with nothing, because today's publish had already written tomorrow's header."""
        root = self.fixture()
        try:
            self._publish_new_bus_day(root, '2026-12-27', False)
            self._publish_new_bus_day(root, '2026-12-28', False)
            code, printed = self.check_offline(root)
            self.assertEqual(code, 3, printed)
            self.assertIn('IN FLIGHT', printed)
            self.assertNotIn('MISMATCH', printed)
        finally:
            shutil.rmtree(root, ignore_errors=True)

    def test_the_release_window_narrows_the_in_flight_allowance(self):
        """The release path passes --in-flight-hours 3 (main, 27 Dec 2026): a day written two hours ago is still
        "being published" for the nightly sync, and already stale for a build that puts prices in people's hands."""
        root = self.fixture()
        try:
            self._publish_new_bus_day(root, '2026-12-27', False, hours_ago=2)
            code, printed = self.check_offline(root)
            self.assertEqual(code, 3, printed)
            code, printed = self.check_offline(root, '--in-flight-hours', '1')
            self.assertEqual(code, 1, printed)
        finally:
            shutil.rmtree(root, ignore_errors=True)

    def test_a_complete_new_day_that_differs_is_still_a_mismatch(self):
        """The in-flight allowance must not soften a real difference: a day the publisher marks complete, carrying
        files the bundle has not got, is 1 exactly as before."""
        root = self.fixture()
        try:
            self._publish_new_bus_day(root, '2026-12-27', True)
            code, printed = self.check_offline(root)
            self.assertEqual(code, 1, printed)
        finally:
            shutil.rmtree(root, ignore_errors=True)

    def test_an_unreadable_index_is_could_not_verify_not_a_failure(self):
        """25 December 2026: a timeout, a DNS failure, a TLS error or a body that is not JSON raised out of urlopen
        and the process exited 1, so the gate went red on a network wobble as if the tree disagreed with the
        published index. It now answers 3 - "could not verify" - with a sentence, and the workflow step keeps that
        apart from a real disagreement."""
        root = self.fixture()
        try:
            code, output = self.check_offline(root, '--url', 'https://stub.invalid/index.json', from_index=False)
            self.assertEqual(code, 3, output)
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
