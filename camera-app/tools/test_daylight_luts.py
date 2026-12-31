"""Daylight regression tests use synthetic RGB samples only."""
import hashlib
import unittest

import numpy as np

import audit_print_luts as audit
import daylight_luts as daylight


class DaylightTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.catalog = audit.read_catalog()

    def test_rc5_prefix_and_new_ids(self):
        tables = list(self.catalog.values())
        old = b"".join(table.tobytes() for _, table in tables[:93])
        self.assertEqual(hashlib.sha256(old).hexdigest(),
                         "b492ee7f669f4b29468099156f272e1da90b418b2f2fdf2c010d9f6d5b0d4900")
        for i, key in enumerate(("gold200", "portra400", "c200"), 98):
            row, table = self.catalog[key+"daylight"]
            self.assertEqual(row[0], str(i))
            self.assertEqual(row[4], "daylight:"+key)
            parent = self.catalog[key+"print"][1]
            self.assertEqual(table.tobytes(), daylight.bake_daylight(key, parent.tobytes()))
            self.assertFalse(np.array_equal(table, parent))

    def test_headroom_and_neutrals(self):
        for key in daylight.CURVES:
            table = self.catalog[key+"daylight"][1]
            parent = self.catalog[key+"print"][1]
            self.assertGreaterEqual(table.min(), 7)
            self.assertLessEqual(table.max(), 247)
            self.assertEqual(audit.diagnostics(table)["neutral_luma_reversals_gt_1"], 0)
            np.testing.assert_array_equal(table[0], parent[0])
            for y in range(256):
                r, g, b = daylight.knot(key, y, y, y)
                self.assertEqual(r, g)
                self.assertEqual(g, b)

    def test_color_directions(self):
        patches = np.array([[128,128,128], [50,140,230], [200,145,115],
                            [70,130,55]], np.uint8)
        def change(key):
            old, new = [audit.interpolate(self.catalog[key+suffix][1], patches).astype(int)
                        for suffix in ("print", "daylight")]
            return new-old
        gold, portra, c200 = map(change, ("gold200", "portra400", "c200"))
        np.testing.assert_array_equal(gold[0], [0,0,0])
        self.assertGreater(gold[1,2], gold[1,0])
        self.assertGreater(portra[2,2], portra[2,0])
        self.assertLess(c200[3,0], c200[3,2])
        self.assertTrue((c200[0] < 0).all())
