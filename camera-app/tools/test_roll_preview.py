"""Source guards for preview-only access. Device decoding needs the Android runtime."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1] / "app/src/main/java/com/simoneluconi/gccamera"


class PreviewGuards(unittest.TestCase):
    def test_streams_are_reopened_and_bounded(self):
        src = (ROOT / "storage/RollImage.kt").read_text()
        self.assertNotIn("decodeFileDescriptor", src)
        self.assertIn("decoder.setTargetSampleSize", src)
        self.assertIn("inSampleSize=sample", src)
        self.assertEqual(2, src.count("open().use {BitmapFactory.decodeStream"))
        self.assertIn("open().use {ExifInterface", src)
        self.assertIn("require(limit in 1..1280)", src)

    def test_read_only_recovery(self):
        src = (ROOT / "storage/FilmLab.kt").read_text()
        lookup = src.split("internal fun previewUri", 1)[1].split("fun viewDeveloped", 1)[0]
        for required in ("?.ready==true", "frame.committed", "frame.id,true,frame.imprintDate,frame.rollId",
                         "!it.pending", "matches(it.uri)", "singleOrNull()"):
            self.assertIn(required, lookup)
        for mutation in ("store.mark", "resolver.update", "delete(", "media.publish", "writeSynced"):
            self.assertNotIn(mutation, lookup)
        for path in ("ui/RollViewer.kt", "storage/RollExport.kt"):
            self.assertIn("lab.previewUri(frame)", (ROOT / path).read_text())
