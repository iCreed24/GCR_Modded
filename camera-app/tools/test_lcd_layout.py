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
        expected = ["row_shutter", "row_aperture", "row_iso", "meter"]
        self.assertEqual([el.get(NS + "id").removeprefix("@+id/") for el in lcd], expected)
        self.assertIn(self.ids["btn_film"], list(self.ids["panel"]))
        self.assertEqual(self.ids["btn_film"].get(NS + "clickable"), "true")
        for key in expected[:-1]:
            self.assertEqual(self.ids[key].get(NS + "clickable"), "true")
        self.assertIn(self.ids["btn_advance"], list(self.ids["panel"]))
        self.assertIn(self.ids["exposure_wheel"], list(self.ids["panel"]))
        self.assertEqual(self.ids["exposure_wheel"].get(NS + "visibility"), "gone")
        self.assertEqual(self.ids["viewfinder"].get(NS + "layout_width"), "wrap_content")

    def test_film_wind_next_to_cartridge(self):
        children = list(self.ids["panel"])
        self.assertEqual(children.index(self.ids["btn_advance"]), children.index(self.ids["btn_film"]) + 1)
        self.assertLess(children.index(self.ids["btn_advance"]), children.index(self.ids["instrument"]))
        self.assertEqual(self.ids["btn_advance"].get(NS+"layout_height"), "42dp")
        self.assertEqual(self.ids["btn_advance"].get(NS+"visibility"), "gone")

    def test_roll_panel_and_submenu_chrome(self):
        ui = ROOT / "java/com/simoneluconi/gccamera/ui"
        panel = (ui / "RollPanel.kt").read_text()
        self.assertIn("LinearLayout.LayoutParams(-1,0,1f)", panel)
        self.assertIn("root.addView(footer", panel)
        self.assertIn("for(i in 0 until roll.capacity)", panel)
        self.assertIn("roll.developed", panel)
        source = (ui / "ViewfinderActivity.kt").read_text()
        for name in ("showRollLab", "loadRoll", "showRoll", "showRollMaintenance",
                     "confirmFinishRoll", "confirmDiscard", "confirmResolveBlocked",
                     "showRecipeActions", "renameRecipe", "confirmDeleteRecipe"):
            method = source.split("private fun "+name+"(",1)[1].split("\n    private fun ",1)[0]
            self.assertIn("RollPanel(", method, name)
            self.assertNotIn("CameraMenu(", method, name)
        self.assertIn("RollPanel(activity", (ui / "FilmLibraryDialog.kt").read_text())
        self.assertIn("RollPanel(activity", (ui / "RollArchiveDialog.kt").read_text())

    def test_fixed_camera_back_and_independent_photo_orientation(self):
        source=(ROOT / "java/com/simoneluconi/gccamera/ui/ViewfinderActivity.kt").read_text()
        sensor=(ROOT / "java/com/simoneluconi/gccamera/sensors/OrientationSensor.kt").read_text()
        for obsolete in ("placePanel(", "rotateUi(", "uiRotation", "hud.rotation", "ui_rotation"):
            self.assertNotIn(obsolete,source)
        self.assertNotIn("onUiRotation",sensor)
        self.assertIn("bucket(roll, exifOrientation)",sensor)
        self.assertIn("shutterOrientation = orientation.exifOrientation",source)
        self.assertIn("captureOrientation = orientation.exifOrientation",source)
        self.assertIn("FinderGeometry.imageRect(vf.width,vf.height,band,0)",source)
        manifest=ET.parse(ROOT / "AndroidManifest.xml")
        for activity in manifest.findall(".//activity"):
            if activity.get(NS+"name","").endswith(("ViewfinderActivity","SettingsActivity")):
                self.assertEqual("landscape",activity.get(NS+"screenOrientation"))
        root=ET.parse(ROOT / "res/layout/activity_viewfinder.xml").getroot()
        self.assertEqual(["@+id/viewfinder","@+id/panel"],[e.get(NS+"id") for e in root][:2])

    def test_nominal_gc2_height_budget(self):
        def dp(el, attr):
            return float(el.get(NS + attr, "0dp").removesuffix("dp"))
        panel, lcd, wheel = (self.ids[k] for k in ("panel", "instrument", "exposure_wheel"))
        self.assertEqual(dp(lcd, "layout_height"), 0)
        self.assertEqual(dp(wheel, "layout_height"), 0)
        lcd_weight = float(lcd.get(NS + "layout_weight"))
        wheel_weight = float(wheel.get(NS + "layout_weight"))
        for manual in (False, True):
            fixed = dp(panel, "paddingTop") + dp(panel, "paddingBottom")
            for child in panel:
                if child is wheel or child is lcd:
                    continue
                if child is self.ids["btn_advance"] and not manual:
                    continue
                fixed += sum(dp(child, a) for a in ("layout_height", "layout_marginTop", "layout_marginBottom"))
            available = 360 - fixed
            for adjustable in (False, True):
                instrument = available * lcd_weight / (lcd_weight + wheel_weight) if adjustable else available
                if adjustable:
                    self.assertGreaterEqual(available-instrument, 50, "visible wheel height")
                else:
                    self.assertEqual(instrument, available, "inactive wheel leaves no gap")
                row_height = (instrument - 2 * dp(lcd, "padding")
                              - dp(self.ids["meter"], "layout_height")) / 3
                self.assertGreaterEqual(row_height, 24)

    def test_inactive_wheel_collapses(self):
        source = (ROOT / "java/com/simoneluconi/gccamera/ui/ViewfinderActivity.kt").read_text()
        self.assertIn("exposureWheel.visibility=if(selected!=null) View.VISIBLE else View.GONE", source)

    def test_control_and_hud_styles(self):
        panel_ids = [el.get(NS + "id") for el in self.ids["panel"]]
        self.assertLess(panel_ids.index("@+id/btn_film"), panel_ids.index("@+id/instrument"))
        self.assertLess(panel_ids.index("@+id/exposure_wheel"), panel_ids.index("@+id/mode"))
        self.assertEqual(self.ids["label_settings"].tag, "TextView")
        self.assertEqual(self.ids["label_settings"].get(NS + "text"), "@string/panel_menu")
        self.assertEqual(self.ids["status"].get(NS + "layout_height"), "28dp")
        self.assertEqual(ET.parse(ROOT / "res/drawable/panel_button_bg.xml").getroot().tag, "selector")

    def test_finder_image_and_status(self):
        image = self.ids["finder_image"]
        self.assertEqual([el.get(NS+"id") for el in image],
                         ["@+id/preview", "@+id/film_preview", "@+id/review", "@+id/overlay"])
        for key in ("preview", "film_preview", "review", "overlay"):
            self.assertEqual(self.ids[key].get(NS+"layout_width"), "match_parent")
            self.assertEqual(self.ids[key].get(NS+"layout_height"), "match_parent")
        self.assertEqual(self.ids["status"].get(NS+"layout_gravity"), "bottom")
        self.assertIn(self.ids["status"], list(self.ids["hud"]))

    def test_preference(self):
        prefs = ET.parse(ROOT / "res/xml/preferences.xml").getroot()
        choices = [el for el in prefs.iter() if el.get(APP + "key") == "lcd_style"]
        self.assertEqual(len(choices), 1)
        self.assertEqual(choices[0].get(APP + "defaultValue"), "olive")
        arrays = ET.parse(ROOT / "res/values/arrays.xml").getroot()
        values = arrays.find("string-array[@name='lcd_style_values']")
        self.assertEqual([el.text for el in values], ["olive", "amber"])
        finder = [el for el in prefs.iter() if el.get(APP+"key")=="finder_color"]
        self.assertEqual(len(finder),1)
        self.assertEqual(finder[0].get(APP+"defaultValue"),"green")
        colors=arrays.find("string-array[@name='finder_color_values']")
        self.assertEqual([el.text for el in colors],["green","amber","red"])

    def test_resource_xml(self):
        for path in (ROOT / "res").rglob("*.xml"):
            ET.parse(path)


if __name__ == "__main__":
    unittest.main()
