package com.simoneluconi.gccamera.camera

import org.junit.Assert.*
import org.junit.Test

class FilmPreviewQualityTest {
    @Test fun sustainedSlowLutAndHystereticRecovery() {
        val q=FilmPreviewQuality()
        assertEquals(2,q.step(true,false))
        assertFalse(q.observe(true,false,65,100))
        assertFalse(q.observe(true,false,65,200))
        assertTrue(q.observe(true,false,65,300))
        assertEquals(3,q.step(true,false))
        repeat(20) { assertFalse(q.observe(true,false,16,400L+it*100)) }
        assertEquals(3,q.step(true,false))
        assertTrue(q.observe(true,false,16,3300))
        assertEquals(2,q.step(true,false))
    }
    @Test fun savesAndOriginalsDoNotTrainTheController() {
        val q=FilmPreviewQuality()
        repeat(8) {
            assertFalse(q.observe(true,true,80,100L*it))
            assertEquals(3,q.step(true,true))
            assertFalse(q.observe(false,false,100,100L*it))
        }
        assertEquals(2,q.step(true,false))
        repeat(3) { q.observe(true,false,60,1000L+it) }
        assertEquals(3,q.step(true,false))
        assertEquals(2,q.step(false,false))
        q.reset()
        assertEquals(2,q.step(true,false))
    }
}
