package com.simoneluconi.gccamera.camera

/** Same original RGB transform for preview and JPEG; no full-resolution RGB allocation. */
object NativeFilm {
    init { System.loadLibrary("gcjni") }

    @JvmStatic external fun installLuts(bytes: ByteArray): Boolean
    @JvmStatic external fun lutKernel(): String

    @JvmStatic external fun preview(nv21: ByteArray, width: Int, height: Int, style: Int, recipe: IntArray?, step: Int, pixels: IntArray): Boolean
    /** timingsUs = decode, grade, encode, native thumbnail, workers, thumb width, thumb height. */
    @JvmStatic external fun jpeg(input: ByteArray, style: Int, recipe: IntArray?, quality: Int, timingsUs: LongArray, thumbnailPixels: IntArray?, dateImprint: String? = null, orientation: Int = 1, finish: Int = 0): ByteArray?
}
