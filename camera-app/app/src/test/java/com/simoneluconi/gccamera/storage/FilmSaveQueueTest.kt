package com.simoneluconi.gccamera.storage

import org.junit.Assert.*
import org.junit.Test

class FilmSaveQueueTest {
    private val mib = 1024L * 1024L

    @Test fun roomForOnlyOneWaitingJpeg() {
        val q = FilmSaveQueue()
        assertFalse(q.canFollow(48*mib, 64*mib))
        q.begin(true, true)
        assertFalse(q.canFollow(48*mib - 1, 64*mib))
        assertFalse(q.canFollow(48*mib, 64*mib - 1))
        assertTrue(q.canFollow(48*mib, 64*mib))
        q.begin(true, true)
        assertEquals(2, q.count())
        assertFalse(q.canFollow(128*mib, 128*mib))
        q.finish(true, true)
        assertTrue(q.canFollow(48*mib, 64*mib))
        q.finish(true, true)
        assertEquals(0, q.count())
    }

    @Test fun noOverlapForRawBracketsOrMixedWork() {
        val q = FilmSaveQueue()
        q.begin(true, false)
        assertFalse(q.canFollow(128*mib, 128*mib))
        q.finish(true, false)
        q.begin(false, true)
        assertFalse(q.canFollow(128*mib, 128*mib))
        q.begin(true, true)
        assertFalse(q.canFollow(128*mib, 128*mib))
        q.finish(false, true)
        assertTrue(q.canFollow(128*mib, 128*mib))
    }
}
