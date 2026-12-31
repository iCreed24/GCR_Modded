"""Host tests for LUT audit, exact interpolation and non-destructive print prototype."""
import hashlib
import json
import tempfile
import zipfile
from pathlib import Path
import unittest

import numpy as np
import audit_print_luts as audit


def scalar(table, rgb):
    # Independent scalar implementation of the C++ reference tetra rule.
    axes = [1, 13, 169]
    coords = [(int(v) * 12 * 256 + 127) // 255 for v in rgb]
    indices = [min(v // 256, 11) for v in coords]
    frac = [v - i * 256 for v, i in zip(coords, indices)]
    order = sorted(range(3), key=lambda i: -frac[i])
    p = sum(a * b for a, b in zip(indices, axes))
    a, d, c = [frac[i] for i in order]
    taps = [p, p + axes[order[0]], p + axes[order[0]] + axes[order[1]], p + 183]
    weights = [256 - a, a - d, d - c, c]
    return [(sum(int(table[t, i]) * w for t, w in zip(taps, weights)) + 128) >> 8
            for i in range(3)]


class PrintLutTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.catalog = audit.read_catalog()
        cls.gold = cls.catalog["gold200"][1]

    def test_catalog_identity_and_count(self):
        self.assertEqual(len(self.catalog), 100)
        self.assertEqual(hashlib.sha256(self.gold.tobytes()).hexdigest(),
                         "d1fce1cb9e2310eab7064b13f06cc900832b084b609f65b58be4d49250bb47c9")

    def test_interpolation_scalar_parity_all_stocks(self):
        rng = np.random.default_rng(74)
        rgb = np.concatenate([rng.integers(0, 256, (128, 3), dtype=np.uint8),
                              np.repeat(np.arange(256, dtype=np.uint8)[:, None], 3, axis=1)])
        for _, table in self.catalog.values():
            np.testing.assert_array_equal(audit.interpolate(table, rgb),
                                          [scalar(table, p) for p in rgb])

    def test_cube_endpoints_and_order(self):
        rng = np.random.default_rng(17)
        table = rng.integers(0, 256, (13**3, 3), dtype=np.uint8)
        np.testing.assert_array_equal(audit.interpolate(table, np.array([[0, 0, 0], [255, 0, 0],
            [0, 255, 0], [0, 0, 255], [255, 255, 255]], dtype=np.uint8)),
            table[[0, 12, 156, 2028, 2196]])

    def test_print_preserves_original_and_channel_differences(self):
        before = self.gold.copy()
        out = audit.prototype(self.gold)
        np.testing.assert_array_equal(self.gold, before)
        diff = out.astype(np.int16) - before
        self.assertTrue(np.all(diff >= 0))
        np.testing.assert_array_equal(diff[:, 0], diff[:, 1])
        np.testing.assert_array_equal(diff[:, 1], diff[:, 2])
        self.assertLessEqual(out.max(), 247)

    def test_print_never_darkens_or_clips_high_values(self):
        rgb = np.array([[255, 12, 18], [248, 2, 2], [246, 220, 0], [0, 0, 0]], dtype=np.uint8)
        out = audit.print_tone(rgb)
        np.testing.assert_array_equal(out[:2], rgb[:2])
        self.assertLessEqual(out[2].max(), 247)
        np.testing.assert_array_equal(out[3], rgb[3])
        self.assertTrue(np.all(out >= rgb))

    def test_gold_tonal_targets(self):
        old, new = audit.diagnostics(self.gold), audit.diagnostics(audit.prototype(self.gold))
        self.assertEqual(old["black_luma"], new["black_luma"])
        self.assertGreaterEqual(new["midtone_luma"] - old["midtone_luma"], 10)
        self.assertTrue(225 <= new["white_luma"] <= 235)
        self.assertEqual(new["neutral_luma_reversals_gt_1"], 0)
        self.assertEqual(new["nodes_any_high_pct"], 0)

    def test_verified_gold_roll_and_recipe_gate(self):
        from test_roll_color import jpeg
        recipe = "1,74,0,0,0,0,0,0,1,0"
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "roll.zip"
            def write(value):
                frame = {"frame": 1, "captureId": "synthetic", "style": 5,
                         "recipe": recipe, "imprintDate": None}
                with zipfile.ZipFile(path, "w") as z:
                    for field, folder in (("negative", "negatives"), ("developed", "developed")):
                        data = jpeg((100, 100, 100))
                        name = folder + "/01.jpg"
                        frame.update({field: name, field + "Bytes": len(data),
                                      field + "Sha256": hashlib.sha256(data).hexdigest()})
                        z.writestr(name, data)
                    z.writestr("manifest.json", json.dumps({"format": "gc2-roll-backup-2",
                        "stock": "Kodak Gold 200", "recipeId": "stock:gold200",
                        "recipe": value, "frames": [frame]}))
            write(recipe)
            result = audit.evaluate_gold_roll(path)["frames"][0]
            self.assertEqual(result["sample_count"], 48)
            self.assertGreater(result["prototype_lut_p05_p50_p95_p99"][1],
                               result["baseline_lut_p05_p50_p95_p99"][1])
            write("modified")
            with self.assertRaisesRegex(ValueError, "unmodified Gold"):
                audit.evaluate_gold_roll(path)

    def test_print_assets_are_append_only(self):
        tables = list(self.catalog.values())
        original = b"".join(t.tobytes() for _, t in tables[:79])
        self.assertEqual(hashlib.sha256(original).hexdigest(),
                         "5c03a94949eff484dfa3015a0e2d15e88b9b19ddc6f5214481bbb8ccff5c1397")
        for i, (row, table) in enumerate(tables[79:93]):
            src, before = tables[65+i]
            self.assertEqual(row[1], src[1] + "print")
            self.assertEqual(row[4], "print:" + src[1])
            np.testing.assert_array_equal(table, audit.prototype(before))
            self.assertEqual(audit.diagnostics(table)["neutral_luma_reversals_gt_1"], 0)
            self.assertLessEqual(table.max(), 247)
        self.assertEqual(self.catalog["gold200print"][0][-1],
                         "3d57f1425636d56e84a20f7add46ddbf89dc8ca8e9d30790cf4ba157c14294a8")

    def test_bake_accuracy(self):
        error = audit.interpolation_error(self.gold, audit.prototype(self.gold))
        self.assertLessEqual(error["max_error"], 2)
        self.assertLessEqual(error["p99_absolute_error"], 1)


if __name__ == "__main__":
    unittest.main()
