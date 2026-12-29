package com.simoneluconi.gccamera.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class VirtualRollTest {
    @Test fun countCapsAndIgnoreOldGeneration() {
        assertEquals(1,VirtualRoll.next(24,0,7,7))
        assertEquals(24,VirtualRoll.next(24,23,7,7))
        assertEquals(24,VirtualRoll.next(24,24,7,7))
        assertEquals(0,VirtualRoll.next(24,0,8,7))
        assertEquals(36,VirtualRoll.next(36,35,9,9))
        assertEquals(0,VirtualRoll.next(0,0,9,9))
    }
}
