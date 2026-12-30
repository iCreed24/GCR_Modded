package com.simoneluconi.gccamera.camera

import org.junit.Assert.*
import org.junit.Test

class FilmPreviewQualityTest {
    private fun window(q: FilmPreviewQuality, ms: Long, start: Long): Boolean {
        var changed = false
        repeat(16) { if (q.observe(true, false, ms, start + it * 60L)) changed = true }
        return changed
    }

    @Test fun physicalHoldOverridesBothReductionsUntilRelease() {
        val q = FilmPreviewQuality()
        assertTrue(window(q, 80, 0))
        repeat(48) {
            assertEquals(2, q.step(true, false, true))
            assertFalse(q.observe(true, false, 12, 8000L + it * 60L, true))
        }
        assertEquals(3, q.step(true, false, false))
        for (lut in listOf(false, true)) {
            assertEquals(2, q.step(lut, true, true))
            assertEquals(3, q.step(lut, true, false))
        }
        assertFalse(window(q, 20, 12000))
        assertTrue(window(q, 20, 13000))
    }

    @Test fun slowFocusRendersDoNotReduceIdleResolution() {
        val q = FilmPreviewQuality()
        repeat(32) { assertFalse(q.observe(true, false, 95, it * 100L, true)) }
        assertEquals(2, q.step(true, false))
    }

    @Test fun spikesDoNotReduceResolution() {
        val q = FilmPreviewQuality()
        repeat(64) {
            assertFalse(q.observe(true, false, if (it % 16 in 0..2) 95L else 24L, it * 60L))
        }
        assertEquals(2, q.step(true, false))
    }

    @Test fun sustainedLoadAndHystereticRecovery() {
        val q = FilmPreviewQuality()
        assertFalse(window(q, 50, 0))
        assertTrue(window(q, 50, 1000))
        assertEquals(3, q.step(true, false))
        repeat(4) { assertFalse(window(q, 22, 2000L + it * 1000)) }
        assertEquals(3, q.step(true, false))
        assertTrue(window(q, 22, 8000))
        assertEquals(2, q.step(true, false))
        assertFalse(window(q, 50, 9000))
        assertTrue(window(q, 50, 10000))
    }

    @Test fun severeLoadReducesAfterOneWindow() {
        val q = FilmPreviewQuality()
        assertTrue(window(q, 80, 0))
        assertEquals(3, q.step(true, false))
    }

    @Test fun savesAndModeChangesDoNotTrainController() {
        val q = FilmPreviewQuality()
        assertFalse(window(q, 50, 0))
        repeat(32) {
            assertFalse(q.observe(true, true, 80, it * 60L))
            assertEquals(3, q.step(true, true))
            assertFalse(q.observe(false, false, 80, it * 60L))
        }
        assertFalse(window(q, 50, 4000))
        assertTrue(window(q, 50, 5000))
        assertEquals(2, q.step(false, false))
        assertFalse(window(q, 22, 6500))
        q.clearTraining()
        assertFalse(window(q, 22, 12000))
        assertTrue(window(q, 22, 13000))
        q.reset()
        assertEquals(2, q.step(true, false))
    }
}
