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
        assertEquals(11, presets.size)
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
        assertEquals(5, old.available.size)
        val fallback = old.resolve(FilmSimulation.GOLDEN_MEMORY, "daylight")
        assertEquals(FilmSimulation.STANDARD, fallback.profile)
        assertTrue(fallback.controls.isEmpty())
        assertEquals("auto", fallback.whiteBalance)
        assertNull(fallback.kelvin)
    }

    @Test fun incompleteHalHidesRecipesAndStillResetsSupportedControls() {
        val partial = full.copy(levels = mapOf("contrast" to allLevels))
        assertEquals(5, partial.available.size)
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
        assertEquals(listOf(1, 2, 3, 4), software.map { it.software })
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
}
