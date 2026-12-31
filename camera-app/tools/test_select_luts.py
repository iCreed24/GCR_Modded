"""Reproducibility and response checks for Select, using no personal photos."""
import hashlib
import unittest

import numpy as np

import audit_print_luts as audit
import select_luts as select


class SelectTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tables = audit.read_catalog()

    def test_prefix_and_rebuild(self):
        raw = b"".join(t.tobytes() for _, t in list(self.tables.values())[:96])
        self.assertEqual(hashlib.sha256(raw).hexdigest(),
                         "7daa9f968e465dfa373cfa6517aa6566ffbd025deb4f98812897f958b242d6f4")
        for base, (key, profile) in enumerate(select.PROFILES.items(), 101):
            row, table = self.tables[key+"select"]
            self.assertEqual(int(row[0]), base)
            self.assertEqual(row[4], "select:"+key)
            parent = self.tables[profile[0]][1]
            self.assertEqual(table.tobytes(), select.bake_select(key, parent.tobytes()))
            self.assertGreaterEqual(table.min(), 8)
            self.assertLessEqual(table.max(), 244)

    def test_neutral_response(self):
        for key, (parent, *_) in select.PROFILES.items():
            table = self.tables[key+"select"][1]
            self.assertLessEqual(np.ptp(table[-1]), 1)
            self.assertLess(audit.luma(table[-1]), audit.luma(self.tables[parent][1][-1]))
            self.assertEqual(audit.diagnostics(table)["neutral_luma_reversals_gt_1"], 0)
            ramp = [select.knot(key, i, i, i)[0] for i in range(8,245)]
            self.assertTrue(np.all(np.diff(ramp) >= 0))
            self.assertLessEqual(max(np.diff(ramp)), 2)

    def test_warm_hues_shadows_and_color_separation(self):
        patches = np.array([[200,145,115], [110,73,58], [18,34,74],
                            [70,130,55], [50,140,230]], dtype=np.uint8)
        for key, (parent, *_) in select.PROFILES.items():
            def chroma(name):
                return np.ptp(audit.interpolate(self.tables[name][1], patches), axis=1)
            before, after = chroma(parent), chroma(key+"select")
            self.assertTrue(np.all(after[:3] < before[:3]))
            if key == "c200":
                self.assertGreater(after[3], before[3])
            if key == "gold200":
                self.assertGreater(after[4], before[4])

    def test_reject_malformed_tables(self):
        with self.assertRaises(ValueError):
            select.bake_select("gold200", b"")
