package com.simoneluconi.gccamera.camera

import org.junit.Assert.*
import org.junit.Test

class FinderWorkTest {
    @Test fun fineDetailIsBoundedByLockReleaseAndSavings() {
        val d = FocusDetail()
        assertFalse(d.eligible(500, false, true))
        d.locked(1000)
        assertFalse(d.eligible(1299, false, true))
        assertTrue(d.eligible(1300, false, true))
        assertFalse(d.eligible(1500, true, true))
        assertFalse(d.eligible(1500, false, false))
        assertFalse(d.eligible(3301, false, true))
        d.clear()
        assertFalse(d.eligible(1600, false, true))
    }

    @Test fun slowOrFailedGradesEndFineDetail() {
        val d = FocusDetail()
        d.locked(0)
        d.rendered(2, 39, true)
        d.rendered(1, 89, true)
        assertTrue(d.eligible(500, false, true))
        d.rendered(1, 90, true)
        assertFalse(d.eligible(600, false, true))
        d.locked(700)
        d.rendered(2, 40, true)
        assertFalse(d.eligible(1000, false, true))
        d.locked(1100)
        d.rendered(1, 1, false)
        assertFalse(d.eligible(1500, false, true))
    }

    @Test fun economyBypassesFocusAndPreservesAnalysisConsumers() {
        assertTrue(FinderWork.skip(true, false, false, 124))
        assertFalse(FinderWork.skip(true, false, false, 125))
        assertFalse(FinderWork.skip(true, true, false, 20))
        assertFalse(FinderWork.skip(true, false, true, 20))
        assertFalse(FinderWork.skip(false, false, false, 20))
        assertFalse(FinderWork.analyse(false, false))
        assertTrue(FinderWork.analyse(false, true))
        assertTrue(FinderWork.analyse(true, false))
    }
}
