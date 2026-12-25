import json
import pathlib
import subprocess
import sys
import tempfile
import unittest

SCRIPT = pathlib.Path(__file__).with_name('price-publish-sanity.py')


def day(rows, complete=...):
    entry = {"rows": rows, "files": []}
    if complete is not ...:
        entry["complete"] = complete
    return entry


def index(newest, previous=1000):
    """Two train days and two bus days, the same shape in both, so one assertion covers the whole run."""
    trains = {"2026-12-24": day(previous, True), "2026-12-25": newest}
    buses = {"2026-12-24": day(previous, True), "2026-12-25": newest}
    return {"meta": {"sets": {"trainsByDate": trains, "busesByDate": buses}}}


class PublishSanity(unittest.TestCase):
    """What a published day with no `complete` flag is allowed to mean.

    25 December 2026: `days_of` read the flag as `entry.get("complete") is not False`. In Python `None is not False`
    is True, so a day that published no flag at all was treated as complete, and the drop floor - the one rule that
    refuses a publish - was applied on the strength of a field that was not there. Absence is now its own state:
    printed as unknown, and the row floor is not applied to it.
    """

    def run_script(self, payload=None, args=None):
        with tempfile.TemporaryDirectory() as tmp:
            if payload is None:
                cmd = [sys.executable, str(SCRIPT)] + (args or [])
            else:
                path = pathlib.Path(tmp) / 'index.json'
                path.write_text(json.dumps(payload), encoding='utf-8')
                cmd = [sys.executable, str(SCRIPT), '--from', str(path)] + (args or [])
            return subprocess.run(cmd, check=False, capture_output=True, text=True, timeout=120)

    def test_a_missing_complete_flag_is_unknown_not_complete(self):
        # 100 rows against the day before's 1000 is a tenth: under the old reading this was "claims complete and
        # dropped" and the gate refused the publish. Nobody claimed anything.
        result = self.run_script(index(day(100)))
        output = result.stdout + result.stderr
        self.assertEqual(result.returncode, 0, output)
        self.assertIn('carries no `complete` flag', output)
        self.assertNotIn('claims complete', output)

    def test_a_complete_flag_of_false_is_reported_and_passes(self):
        result = self.run_script(index(day(100, False)))
        output = result.stdout + result.stderr
        self.assertEqual(result.returncode, 0, output)
        self.assertIn('INCOMPLETE', output)
        self.assertNotIn('carries no `complete` flag', output)

    def test_complete_true_with_a_sudden_drop_still_fails(self):
        result = self.run_script(index(day(100, True)))
        output = result.stdout + result.stderr
        self.assertEqual(result.returncode, 1, output)
        self.assertIn('claims complete', output)

    def test_complete_true_with_a_small_drop_warns_and_passes(self):
        result = self.run_script(index(day(600, True)))
        output = result.stdout + result.stderr
        self.assertEqual(result.returncode, 0, output)
        self.assertIn('worth seeing', output)

    def test_an_unreadable_index_is_could_not_verify_not_a_refusal(self):
        result = self.run_script(None, ['--url', 'http://127.0.0.1:9/index.json'])
        output = result.stdout + result.stderr
        self.assertEqual(result.returncode, 3, output)
        self.assertIn('could not read the published index', output)
        self.assertNotIn('Traceback', output)


if __name__ == '__main__':
    unittest.main()
