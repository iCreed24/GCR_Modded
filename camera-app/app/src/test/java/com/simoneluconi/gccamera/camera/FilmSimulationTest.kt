package com.simoneluconi.gccamera.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilmSimulationTest {
    private val allLevels = setOf("-2", "-1", "0", "1", "2")
    private val full = FilmCapabilities(
        listOf("sharpness", "contrast", "saturation").associateWith { allLevels },
        setOf("auto", "daylight", "kelvin"), 3000, 10000, 100,
    )

    @Test fun stableIdsAndValidRecipes() {
        val presets = FilmSimulation.entries
        assertEquals(12, presets.size)
        assertEquals(presets.size, presets.map { it.id }.toSet().size)
        assertEquals(presets.size, presets.map { Triple(it.levels, it.kelvin, it.software) }.toSet().size)
        for (preset in presets) {
            assertEquals(preset, FilmSimulation.of(preset.id))
            assertTrue(full.supports(preset))
            assertTrue(preset.levels.values.all { it in allLevels })
        }
        assertEquals(FilmSimulation.STANDARD, FilmSimulation.of(null))
        assertEquals(FilmSimulation.STANDARD, FilmSimulation.of("unknown"))
    }

    @Test fun neutralResetAndManualWhiteBalance() {
        val golden = full.resolve(FilmSimulation.GOLDEN_MEMORY, "auto")
        assertEquals(FilmSimulation.GOLDEN_MEMORY, golden.profile)
        assertEquals("kelvin", golden.whiteBalance)
        assertEquals(6500, golden.kelvin)
        val reset = full.resolve(FilmSimulation.STANDARD, "auto")
        assertEquals(mapOf("sharpness" to "0", "contrast" to "0", "saturation" to "0"), reset.controls)
        assertEquals("auto", reset.whiteBalance)
        assertNull(reset.kelvin)
        val manual = full.resolve(FilmSimulation.CINEMA_NIGHT, "daylight")
        assertEquals("daylight", manual.whiteBalance)
        assertNull(manual.kelvin)
        // Explicit Kelvin switches to a neutral 5500, not the preceding recipe's 4300.
        assertEquals(5500, full.resolve(FilmSimulation.CINEMA_NIGHT, "kelvin").kelvin)
    }

    @Test fun oldHalGetsNoUnsupportedParameters() {
        val old = FilmCapabilities(emptyMap(), setOf("auto"), null, null, null)
        assertEquals(6, old.available.size)
        val fallback = old.resolve(FilmSimulation.GOLDEN_MEMORY, "daylight")
        assertEquals(FilmSimulation.STANDARD, fallback.profile)
        assertTrue(fallback.controls.isEmpty())
        assertEquals("auto", fallback.whiteBalance)
        assertNull(fallback.kelvin)
    }

    @Test fun incompleteHalHidesRecipesAndStillResetsSupportedControls() {
        val partial = full.copy(levels = mapOf("contrast" to allLevels))
        assertEquals(6, partial.available.size)
        assertEquals(mapOf("contrast" to "0"), partial.resolve(FilmSimulation.DOCUMENTARY, "auto").controls)
        val noKelvin = full.copy(whiteBalances = setOf("auto", "daylight"))
        assertFalse(noKelvin.supports(FilmSimulation.GOLDEN_MEMORY))
        assertFalse(noKelvin.supports(FilmSimulation.CINEMA_NIGHT))
        assertTrue(noKelvin.supports(FilmSimulation.VIVID_SLIDE))
        assertFalse(full.copy(kelvinStep = 0).supportsKelvin(6500))
        assertEquals("auto", full.copy(kelvinStep = 0).resolve(FilmSimulation.STANDARD, "kelvin").whiteBalance)
        assertFalse(full.copy(kelvinMin = 7000).supportsKelvin(6500))
        assertFalse(full.supportsKelvin(6550))
    }

    @Test fun softwareProfilesUseNeutralIspAndStableRendererIds() {
        val software = FilmSimulation.entries.filter { it.software != 0 }
        assertEquals(listOf(1, 2, 3, 4, 5), software.map { it.software })
        for (profile in software) {
            val selected = full.resolve(profile, "auto")
            assertEquals(profile, selected.profile)
            assertTrue(selected.controls.values.all { it == "0" })
            assertNull(selected.kelvin)
        }
    }

    @Test fun captureSnapshotIsIndependentOfNextSelection() {
        val shot = full.resolve(FilmSimulation.GOLDEN_MEMORY, "auto")
        val next = full.resolve(FilmSimulation.DOCUMENTARY, "auto")
        assertEquals(FilmSimulation.GOLDEN_MEMORY, shot.profile)
        assertEquals(6500, shot.kelvin)
        assertEquals(FilmSimulation.DOCUMENTARY, next.profile)
        assertNull(next.kelvin)
    }

    @Test fun recipesRoundTripAndRejectMalformedSettings() {
        val custom = FilmRecipe(4, -4, 3, 2, -2, 1, -3, 4, 6500)
        assertEquals(custom, FilmRecipe.decode(custom.encode()))
        val analog = custom.copy(organic=1, halation=2, bloom=3, softness=4, vignette=1)
        assertEquals(analog, FilmRecipe.decode(analog.encode()))
        assertEquals(custom, FilmRecipe.decode("1,4,-4,3,2,-2,1,-3,4,6500"))
        assertEquals(13, analog.nativeValues().size)
        assertEquals(FilmRecipe(), FilmRecipe.decode("2,0,0,0,0,0,0,0,0,2,0,0,0,0,0"))
        for (bad in listOf(null, "", "9,0,0,0,0,0,0,0,0,0", "1,${FilmLutCatalog.LAST+1},0,0,0,0,0,0,0,0",
            "1,0,5,0,0,0,0,0,0,0", "1,0,0,0,0,0,0,0,-1,0", "1,0,0,0,0,0,0,0,x,0", "1,0,0,0,0,0,0,0,0,1000")) {
            assertEquals(FilmRecipe(), FilmRecipe.decode(bad))
        }
    }

    @Test fun customKelvinIsCapabilityGatedAndManualWbWins() {
        val recipe = FilmRecipe(kelvin = 6500)
        assertEquals(6500, full.resolve(FilmSimulation.CUSTOM, "auto", recipe).kelvin)
        assertNull(full.resolve(FilmSimulation.CUSTOM, "daylight", recipe).kelvin)
        assertNull(full.resolve(FilmSimulation.CUSTOM, "auto", recipe.copy(kelvin = 6550)).kelvin)
        assertNull(full.copy(kelvinStep = 0).resolve(FilmSimulation.CUSTOM, "auto", recipe).kelvin)
    }

    @Test fun customSnapshotIncludesEverySettingAndDoesNotChangePresets() {
        val first = FilmRecipe(base = 1, contrast = 3, grain = 2)
        val selection = full.resolve(FilmSimulation.CUSTOM, "daylight", first)
        val second = full.resolve(FilmSimulation.CUSTOM, "daylight", first.copy(contrast = -3))
        assertEquals(first, selection.recipe)
        assertEquals("daylight", selection.whiteBalance)
        assertTrue(selection.controls.values.all { it == "0" })
        assertFalse(selection.look == second.look)
        assertNull(full.resolve(FilmSimulation.MONO_CLASSIC, "auto", first).recipe)
    }
}
