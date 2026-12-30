package com.simoneluconi.gccamera.storage

/** Bookkeeping only. PhotoWriter owns all bytes and still runs one task at a time. */
internal class FilmSaveQueue {
    private var total = 0
    private var eligible = 0
    private var software = 0

    @Synchronized fun begin(film: Boolean, singleJpeg: Boolean) {
        total++
        if (film) software++
        if (film && singleJpeg) eligible++
    }

    @Synchronized fun finish(film: Boolean, singleJpeg: Boolean) {
        total--
        if (film) software--
        if (film && singleJpeg) eligible--
    }

    @Synchronized fun count() = software

    // The activity serializes shutter requests until the JPEG has entered the writer.
    @Synchronized fun canFollow(heapHeadroom: Long, freeStorage: Long): Boolean =
        total == 1 && eligible == 1 && heapHeadroom >= 48L * MIB && freeStorage >= 64L * MIB

    private companion object { const val MIB = 1024L * 1024L }
}
