package com.simoneluconi.gccamera.camera

/** Same original RGB transform for preview and JPEG; no full-resolution RGB allocation. */
object NativeFilm {
    init { System.loadLibrary("gcjni") }

    @JvmStatic external fun preview(nv21: ByteArray, width: Int, height: Int, style: Int, recipe: IntArray?, pixels: IntArray): Boolean
    @JvmStatic external fun jpeg(input: ByteArray, style: Int, recipe: IntArray?, quality: Int, timingsUs: LongArray): ByteArray?
}
