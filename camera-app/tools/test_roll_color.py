"""Synthetic fixtures test analysis without claiming any real GC2 calibration."""
import hashlib
import io
import json
import tempfile
import unittest
import zipfile
from pathlib import Path

from PIL import Image
from analyze_roll_color import analyze_archive, analyze_pair


def jpeg(rgb, size=(64, 48), orientation=1):
    out = io.BytesIO()
    exif = Image.Exif()
    exif[274] = orientation
    Image.new("RGB", size, rgb).save(out, "JPEG", quality=100, subsampling=0, exif=exif)
    return out.getvalue()


def fixture(path, original, developed, *, invalid_hash=False, extra=False,
            missing=False, date=False):
    frame = {"frame": 1, "captureId": "test-capture",
             "imprintDate": "26.12.29" if date else None}
    with zipfile.ZipFile(path, "w") as z:
        for field, folder, data in (("negative", "negatives", original),
                                    ("developed", "developed", developed)):
            if missing and field == "developed":
                frame.update({field: None, field + "Bytes": 0, field + "Sha256": None})
                continue
            name = folder + "/01.jpg"
            frame.update({field: name, field + "Bytes": len(data),
                          field + "Sha256": "0" * 64 if invalid_hash else hashlib.sha256(data).hexdigest()})
            z.writestr(name, data)
        z.writestr("manifest.json", json.dumps({"format": "gc2-roll-backup-2",
                                                "stock": "Synthetic", "frames": [frame]}))
        if extra:
            z.writestr("../unsafe.jpg", original)


class RollColorTests(unittest.TestCase):
    def test_identical(self):
        data = jpeg((110, 110, 110))
        result = analyze_pair(data, data)
        self.assertEqual(result["median_absolute_rgb_delta_8bit"], 0)
        self.assertEqual(result["tone_bins"][0]["median_shift"], 0)

    def test_warm_neutral_shift(self):
        result = analyze_pair(jpeg((128, 128, 128)), jpeg((160, 128, 96)))
        n = result["near_neutral_pixels"]
        self.assertAlmostEqual(n["developed_median_r_minus_g"], 32, delta=2)
        self.assertAlmostEqual(n["developed_median_b_minus_g"], -32, delta=2)

    def test_clipping(self):
        result = analyze_pair(jpeg((128, 128, 128)), jpeg((255, 255, 255)))
        self.assertEqual(result["developed"]["all_channels_high_pct"], 100)
        self.assertEqual(result["original"]["any_channel_high_pct"], 0)

    def test_rotation(self):
        result = analyze_pair(jpeg((128, 128, 128), orientation=6),
                              jpeg((128, 128, 128), size=(48, 64)))
        self.assertEqual(result["display_size"], [48, 64])
        self.assertEqual(result["median_absolute_rgb_delta_8bit"], 0)

    def test_dimensions_rejected(self):
        with self.assertRaisesRegex(ValueError, "dimensions"):
            analyze_pair(jpeg((128, 128, 128)), jpeg((128, 128, 128), size=(10, 10)))

    def test_date_crop(self):
        result = analyze_pair(jpeg((128, 128, 128)), jpeg((128, 128, 128)), True)
        self.assertEqual(result["sample_count"], 64 * int(48 * .85))

    def test_archive_integrity_and_missing(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d) / "test.zip"
            a, b = jpeg((128, 128, 128)), jpeg((140, 140, 140))
            fixture(p, a, b)
            self.assertEqual(analyze_archive(p)["paired_count"], 1)
            fixture(p, a, b, missing=True)
            self.assertEqual(analyze_archive(p)["unpaired"], [{"frame": 1, "missing": "developed"}])
            fixture(p, a, b, invalid_hash=True)
            with self.assertRaisesRegex(ValueError, "SHA-256"):
                analyze_archive(p)
            fixture(p, a, b, extra=True)
            with self.assertRaisesRegex(ValueError, "Unexpected ZIP"):
                analyze_archive(p)


if __name__ == "__main__":
    unittest.main()
