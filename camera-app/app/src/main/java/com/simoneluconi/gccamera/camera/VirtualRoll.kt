package com.simoneluconi.gccamera.camera

/** An advisory counter only. It never limits capture, changes filenames or deletes photos. */
object VirtualRoll {
    fun next(capacity:Int,count:Int,generation:Int,saveGeneration:Int):Int {
        if(capacity!=24 && capacity!=36) return 0
        val current=count.coerceIn(0,capacity)
        return if(generation==saveGeneration) (current+1).coerceAtMost(capacity) else current
    }
}
