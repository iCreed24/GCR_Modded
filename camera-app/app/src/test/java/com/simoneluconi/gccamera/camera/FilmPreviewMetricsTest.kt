package com.simoneluconi.gccamera.camera

import org.junit.Assert.*
import org.junit.Test

class FilmPreviewMetricsTest {
    @Test fun measurementsSeparateRearmWaitRenderAndUi() {
        val m=FilmPreviewMetrics()
        m.bufferQueued(10)
        m.callback(50)
        m.rendered(20,true)
        m.analysed(2)
        m.scheduled(70,4)
        m.uiDone(m.generation,70,72,75)
        m.bufferQueued(76)
        m.callback(100)
        m.skipped()
        m.invalid()
        val output=m.take(2050)!!
        assertTrue(output.contains("frames=1"))
        assertTrue(output.contains("callbacks=2"))
        assertTrue(output.contains("avgRenderMs=20"))
        assertTrue(output.contains("avgBufferWaitMs=32"))
        assertTrue(output.contains("avgRearmMs=6"))
        assertTrue(output.contains("avgHandlerLateMs=2"))
        assertTrue(output.contains("uiSkipped=1 invalid=1 stale=0"))
        assertTrue(output.contains("avgUiQueueMs=2 avgUiWorkMs=3"))
        assertNull(m.take(2100))
    }
    @Test fun queuedTimestampBelongsToReturnedIdentity() {
        val m=FilmPreviewMetrics()
        m.bufferQueued(10)
        m.bufferQueued(20)
        m.callback(50,10)
        m.callback(100,20)
        m.stale()
        val output=m.take(2050)!!
        assertTrue(output.contains("avgBufferWaitMs=60"))
        assertTrue(output.contains("stale=1"))
    }
    @Test fun staleSamplesDiscardedAcrossLookChange() {
        val m=FilmPreviewMetrics()
        val old=m.generation
        m.reset()
        m.uiDone(old,10,20,30)
        m.callback(100)
        assertTrue(m.take(2100)!!.contains("uiSamples=0"))
    }
    @Test fun pacingPreservesLegacyAndSaves() {
        assertEquals(5L,FilmPreviewPacing.delay(true,false,20,false,250))
        assertEquals(4L,FilmPreviewPacing.delay(true,false,80,false,250))
        assertEquals(20L,FilmPreviewPacing.delay(false,false,20,false,250))
        assertEquals(65L,FilmPreviewPacing.delay(true,true,20,false,250))
        assertEquals(230L,FilmPreviewPacing.delay(false,false,20,true,250))
    }
}
