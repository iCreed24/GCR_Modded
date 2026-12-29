package com.simoneluconi.gccamera.camera

/**
 * Camera-thread-only ownership of at most two Camera1 callback arrays.
 * "Outstanding" means in JNI or handed off to Camera1's Java event queue;
 * only an identity-matched callback proves that JNI no longer owns its array.
 * No array is added twice. After detach, retire the old identities rather
 * than reusing them: a previously posted Java event may arrive later.
 */
internal class FilmPreviewBufferPool(
    private val bytes: Int,
    private val allocate: (Int)->ByteArray = { ByteArray(it) }
) {
    private data class Slot(val data: ByteArray, var queuedAt: Long = -1L, var discard: Boolean = false)
    data class Returned(val queuedAt: Long, val discard: Boolean)
    private val slots = ArrayList<Slot>(2)

    val outstanding: Int get() = slots.count { it.queuedAt >= 0 }
    val allocated: Int get() = slots.size

    fun nextFree(target: Int): ByteArray? {
        require(target in 1..2)
        if (outstanding >= target) return null
        slots.firstOrNull { it.queuedAt < 0 }?.let { return it.data }
        if (slots.size >= 2) return null
        val data = allocate(bytes)
        check(data.size == bytes)
        slots.add(Slot(data))
        return data
    }

    fun queued(data: ByteArray, now: Long) {
        val slot = slots.firstOrNull { it.data === data } ?: error("foreign preview buffer")
        check(slot.queuedAt < 0) { "preview buffer queued twice" }
        check(now >= 0)
        slot.queuedAt = now
        slot.discard = false
    }

    /** Caller must finish reading before allowing another nextFree/queued on this thread. */
    fun returned(data: ByteArray): Returned? {
        val slot = slots.firstOrNull { it.data === data && it.queuedAt >= 0 } ?: return null
        val result = Returned(slot.queuedAt,slot.discard)
        slot.queuedAt = -1L
        slot.discard = false
        return result
    }

    /** A snapshot may already be posted when takePicture starts; never grade it as post-capture. */
    fun discardOutstanding() { slots.forEach { if (it.queuedAt >= 0) it.discard = true } }

    /** Only after explicit callback detach or camera release. No old arrays are reused. */
    fun retire() { slots.clear() }
}

internal object FilmPreviewBufferPolicy {
    fun target(enabled: Boolean, failed: Boolean, lut: Boolean, saving: Boolean, raw: Boolean): Int =
        if (enabled && !failed && lut && !saving && !raw) 2 else 1
}
