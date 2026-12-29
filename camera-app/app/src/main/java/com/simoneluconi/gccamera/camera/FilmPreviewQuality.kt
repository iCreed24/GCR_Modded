package com.simoneluconi.gccamera.camera

/** Only the live software viewfinder adapts. Captures and proof keep their existing sizes.
 * All methods run on the camera thread. Hysteresis avoids resolution flicker. */
internal class FilmPreviewQuality {
    private var reduced = false
    private var streak = 0
    private var changedAt = 0L

    fun reset() {
        reduced = false
        streak = 0
        changedAt = 0L
    }

    fun step(lut: Boolean, saving: Boolean): Int =
        if (saving || (lut && reduced)) 3 else 2

    /** True only when the next non-saving LUT frame changes resolution. */
    fun observe(lut: Boolean, saving: Boolean, renderMs: Long, now: Long): Boolean {
        if (!lut || saving) return false
        if (!reduced) {
            streak = if (renderMs >= 45L) streak+1 else 0
            if (streak >= 3) {
                reduced = true
                changedAt = now
                streak = 0
                return true
            }
        } else {
            // At 320x240, 17ms maps to about 38ms at 480x360.
            // A sustained fast run and 3-second dwell are required to probe full detail.
            streak = if (renderMs <= 17L) (streak+1).coerceAtMost(20) else 0
            if (streak >= 20 && now-changedAt >= 3000L) {
                reduced = false
                streak = 0
                changedAt = now
                return true
            }
        }
        return false
    }
}
