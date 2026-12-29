"""Static guards for the EK-GC200 instrument and its display preference."""
import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1] / "app/src/main"
NS = "{http://schemas.android.com/apk/res/android}"
APP = "{http://schemas.android.com/apk/res-auto}"


class InstrumentLayoutTest(unittest.TestCase):
    def setUp(self):
        self.layout = ET.parse(ROOT / "res/layout/activity_viewfinder.xml").getroot()
        self.ids = {el.get(NS + "id", "").removeprefix("@+id/"): el
                    for el in self.layout.iter() if el.get(NS + "id")}

    def test_touch_targets(self):
        lcd = self.ids["instrument"]
        expected = ["btn_film", "row_shutter", "row_aperture", "row_iso", "meter"]
        self.assertEqual([el.get(NS + "id").removeprefix("@+id/") for el in lcd], expected)
        for key in expected[:-1]:
            self.assertEqual(self.ids[key].get(NS + "clickable"), "true")
        self.assertIn(self.ids["btn_advance"], list(self.ids["panel"]))
        self.assertIn(self.ids["exposure_wheel"], list(self.ids["panel"]))
        self.assertEqual(self.ids["exposure_wheel"].get(NS + "visibility"), "gone")
        self.assertEqual(self.ids["viewfinder"].get(NS + "layout_width"), "wrap_content")

    def test_nominal_gc2_height_budget(self):
        def dp(el, attr):
            return float(el.get(NS + attr, "0dp").removesuffix("dp"))
        panel, lcd, wheel = (self.ids[k] for k in ("panel", "instrument", "exposure_wheel"))
        for manual in (False, True):
            for adjustable in (False, True):
                fixed = dp(panel, "paddingTop") + dp(panel, "paddingBottom")
                for child in panel:
                    if child is lcd or child is wheel:
                        continue
                    if child is self.ids["btn_advance"] and not manual:
                        continue
                    fixed += sum(dp(child, a) for a in ("layout_height", "layout_marginTop", "layout_marginBottom"))
                remaining = 360 - fixed
                weight = float(lcd.get(NS + "layout_weight"))
                if adjustable:
                    total = weight + float(wheel.get(NS + "layout_weight"))
                    instrument = remaining * weight / total
                    self.assertGreaterEqual(remaining - instrument, 50)
                else:
                    instrument = remaining
                row_height = (instrument - 2 * dp(lcd, "padding")
                              - dp(self.ids["btn_film"], "layout_height")
                              - dp(self.ids["meter"], "layout_height")) / 3
                self.assertGreaterEqual(row_height, 24)

    def test_preference(self):
        prefs = ET.parse(ROOT / "res/xml/preferences.xml").getroot()
        choices = [el for el in prefs.iter() if el.get(APP + "key") == "lcd_style"]
        self.assertEqual(len(choices), 1)
        self.assertEqual(choices[0].get(APP + "defaultValue"), "olive")
        arrays = ET.parse(ROOT / "res/values/arrays.xml").getroot()
        values = arrays.find("string-array[@name='lcd_style_values']")
        self.assertEqual([el.text for el in values], ["olive", "amber"])

    def test_resource_xml(self):
        for path in (ROOT / "res").rglob("*.xml"):
            ET.parse(path)


if __name__ == "__main__":
    unittest.main()
