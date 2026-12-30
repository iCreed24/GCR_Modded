package com.simoneluconi.gccamera.camera

/** Camera-thread adaptive viewfinder policy. JPEG/proof sizes are unaffected.
 * Use complete windows of successful renders rather than consecutive spikes.
 * Save-time renders are excluded and never carry partial windows into idle. */
internal class FilmPreviewQuality {
    private var reduced = false
    private var samples = 0
    private var total = 0L
    private var slow = 0
    private var streak = 0
    private var changedAt = 0L

    fun reset() {
        reduced = false
        clearTraining()
        changedAt = 0L
    }

    private fun clearWindow() {
        samples = 0
        total = 0L
        slow = 0
    }

    fun clearTraining() {
        clearWindow()
        streak = 0
    }

    // A physical half-press spans both AF search and the subsequent focus lock.
    fun step(lut: Boolean, saving: Boolean, halfHeld: Boolean = false): Int =
        if (!halfHeld && (saving || (lut && reduced))) 3 else 2

    /** True only when the next idle LUT frame changes resolution. */
    fun observe(lut: Boolean, saving: Boolean, renderMs: Long, now: Long, halfHeld: Boolean = false): Boolean {
        // Forced high-resolution samples cannot predict reduced-mode recovery.
        if (!lut || saving || halfHeld) {
            clearTraining()
            return false
        }
        val ms = renderMs.coerceIn(0L, 100L)
        total += ms
        if (ms >= (if (reduced) 30L else 45L)) slow++
        samples++
        if (samples < WINDOW) return false

        val average = total / WINDOW
        val qualifies = if (reduced) average <= 24L && slow <= 4
            else average >= 45L && slow >= WINDOW / 2
        val severe = !reduced && average >= 65L && slow >= WINDOW / 2
        streak = if (qualifies) (streak + 1).coerceAtMost(2) else 0
        clearWindow()
        // At low resolution, use a modestly permissive recovery probe instead of
        // assuming exact pixel-count scaling. A failed probe cannot immediately
        // bounce back up: two good windows and a six-second dwell are required.
        if (severe || (streak >= 2 && (!reduced || now - changedAt >= 6000L))) {
            reduced = !reduced
            changedAt = now
            clearTraining()
            return true
        }
        return false
    }

    companion object { private const val WINDOW = 16 }
}

/** One bounded detail interval per successful physical lock. Camera thread only. */
internal class FocusDetail {
    private var lockAt: Long? = null
    fun clear() { lockAt = null }
    fun locked(now: Long) { lockAt = now }

    fun eligible(now: Long, saving: Boolean, held: Boolean): Boolean {
        val start = lockAt ?: return false
        return held && !saving && now - start in 300L..2300L
    }

    fun rendered(step: Int, ms: Long, success: Boolean) {
        if (!success || (step == 1 && ms >= 90L) || (step == 2 && ms >= 40L)) clear()
    }
}

internal object FinderWork {
    fun skip(eco: Boolean, held: Boolean, focusing: Boolean, elapsed: Long) =
        eco && !held && !focusing && elapsed in 0L..124L

    fun analyse(histogram: Boolean, manual: Boolean) = histogram || manual
}
