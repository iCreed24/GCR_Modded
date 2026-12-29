package com.simoneluconi.gccamera.camera

import org.junit.Assert.*
import org.junit.Test

class FilmPreviewBufferPoolTest {
    @Test fun twoDistinctBuffersNeverQueueTwice() {
        val p=FilmPreviewBufferPool(12)
        val a=p.nextFree(2)!!
        p.queued(a,10)
        val b=p.nextFree(2)!!
        assertNotSame(a,b)
        p.queued(b,12)
        assertNull(p.nextFree(2))
        assertEquals(2,p.outstanding)
        assertEquals(2,p.allocated)
        assertEquals(10L,p.returned(a)!!.queuedAt)
        assertNull(p.returned(a))
        assertSame(a,p.nextFree(2))
        p.queued(a,20)
        assertEquals(12L,p.returned(b)!!.queuedAt)
        assertEquals(1,p.outstanding)
        assertSame(b,p.nextFree(2))
    }

    @Test fun reducingCapacityDrainsWithoutRequeueingExtra() {
        val p=FilmPreviewBufferPool(8)
        val a=p.nextFree(2)!!; p.queued(a,0)
        val b=p.nextFree(2)!!; p.queued(b,1)
        assertNull(p.nextFree(1))
        p.returned(a)
        assertNull(p.nextFree(1))
        p.returned(b)
        val c=p.nextFree(1)!!
        p.queued(c,2)
        assertNull(p.nextFree(1))
        assertEquals(2,p.allocated)
        assertEquals(1,p.outstanding)
        assertNotSame(c,p.nextFree(2))
    }

    @Test fun detachRejectsOldPostedEventsAndNeverReusesTheirIdentity() {
        val p=FilmPreviewBufferPool(8)
        val a=p.nextFree(2)!!; p.queued(a,10)
        val b=p.nextFree(2)!!; p.queued(b,11)
        p.retire()
        assertEquals(0,p.outstanding)
        val c=p.nextFree(1)!!; p.queued(c,12)
        assertNotSame(a,c); assertNotSame(b,c)
        assertNull(p.returned(a)); assertNull(p.returned(b))
        assertEquals(1,p.outstanding)
        assertNotNull(p.returned(c))
    }

    @Test fun captureDiscardDoesNotLoseOutstandingOwnership() {
        val p=FilmPreviewBufferPool(8)
        val a=p.nextFree(2)!!; p.queued(a,10)
        val b=p.nextFree(2)!!; p.queued(b,11)
        p.discardOutstanding()
        assertNull(p.nextFree(2))
        assertTrue(p.returned(a)!!.discard)
        p.queued(a,20)
        assertTrue(p.returned(b)!!.discard)
        assertFalse(p.returned(a)!!.discard)
        assertEquals(0,p.outstanding)
    }

    @Test fun conservativePolicyWhenSavingRawOrFallback() {
        assertEquals(2,FilmPreviewBufferPolicy.target(true,false,true,false,false))
        assertEquals(1,FilmPreviewBufferPolicy.target(false,false,true,false,false))
        assertEquals(1,FilmPreviewBufferPolicy.target(true,true,true,false,false))
        assertEquals(1,FilmPreviewBufferPolicy.target(true,false,false,false,false))
        assertEquals(1,FilmPreviewBufferPolicy.target(true,false,true,true,false))
        assertEquals(1,FilmPreviewBufferPolicy.target(true,false,true,false,true))
    }

    @Test fun failedSecondAllocationLeavesFirstOwnershipIntact() {
        var attempts=0
        val p=FilmPreviewBufferPool(8) { n ->
            if(++attempts==2) throw OutOfMemoryError("test")
            ByteArray(n)
        }
        val a=p.nextFree(2)!!; p.queued(a,1)
        try { p.nextFree(2); fail("allocation should fail") } catch (_: OutOfMemoryError) {}
        assertEquals(1,p.outstanding)
        assertEquals(1,p.allocated)
        assertEquals(1L,p.returned(a)!!.queuedAt)
    }
}
