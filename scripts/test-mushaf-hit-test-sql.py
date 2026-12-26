#!/usr/bin/env python3
"""Run the production glyph and line-box SQL with text args, as Android rawQuery does."""
import pathlib
import re
import sqlite3
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app/src/main/java/eg/rafeeq/app/mushaf/MushafAyahinfo.kt"

def production_queries():
    hit_test = SOURCE.read_text(encoding="utf-8").split("override fun hitTest(page: Int", 1)[1]
    chunks = re.findall(r'db\.rawQuery\(\s*(.*?)\s*,\s*arrayOf\(', hit_test, re.S)
    assert len(chunks) >= 2
    return ["".join(re.findall(r'"([^"]*)"', query)) for query in chunks[:2]]

class MushafHitTestSql(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.executescript("""
            CREATE TABLE glyphs(
                page_number INTEGER, sura_number INTEGER, ayah_number INTEGER, line_number INTEGER,
                min_x REAL, max_x REAL, min_y REAL, max_y REAL
            );
            INSERT INTO glyphs VALUES
                (1,1,2,1,100,120,30,80),
                (1,1,2,1,180,200,30,80),
                (1,1,3,1,220,240,30,80),
                (1,1,4,2,100,120,120,150),
                (2,2,1,1,100,120,30,80),
                (1,1,5,3,200,100,250,200);
        """)
        self.glyph, self.line = production_queries()

    def tearDown(self):
        self.db.close()

    def matches(self, query, page, x, y):
        args = (str(page), str(float(x)), str(float(x)), str(float(y)), str(float(y)))
        return [tuple(row[:2]) for row in self.db.execute(query, args)]

    def test_glyph_at_exact_coordinate_and_adjacent_verse(self):
        self.assertEqual([(1, 2)], self.matches(self.glyph, 1, 110, 50))
        self.assertEqual([(1, 3)], self.matches(self.glyph, 1, 230, 50))
        self.assertEqual([(2, 1)], self.matches(self.glyph, 2, 110, 50))

    def test_inter_word_gap_resolves_with_line_fallback(self):
        self.assertEqual([], self.matches(self.glyph, 1, 150, 50))
        self.assertEqual([(1, 2)], self.matches(self.line, 1, 150, 50))

    def test_blank_paper_and_wrong_page_never_guess(self):
        for query in (self.glyph, self.line):
            self.assertEqual([], self.matches(query, 1, 210, 50))
            self.assertEqual([], self.matches(query, 1, 110, 100))
            self.assertEqual([], self.matches(query, 3, 110, 50))

    def test_inverted_bounds_are_normalized(self):
        self.assertEqual([(1, 5)], self.matches(self.glyph, 1, 150, 225))
        self.assertEqual([(1, 5)], self.matches(self.line, 1, 150, 225))

if __name__ == "__main__":
    unittest.main()
