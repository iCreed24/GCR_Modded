package com.simoneluconi.gccamera.camera

/** Stable recipe base IDs: never reorder; match native film_lut.h and asset manifest. */
object FilmLutCatalog {
    val keys = listOf("portra160", "portra800", "velvia100", "kodachrome64", "tmax400", "acros100")
    val labels = listOf("Portra 160 LUT", "Portra 800 LUT", "Velvia 100 LUT", "Kodachrome 64 LUT",
        "T-MAX 400 LUT", "Acros 100 LUT")
    const val FIRST = 5
    const val LAST = 10
    @Volatile var ready = true
        internal set
    fun isLut(base: Int) = base in FIRST..LAST
    fun isMono(base: Int) = base in 1..2 || base in 9..10
    fun baseFor(key: String): Int? = keys.indexOf(key).takeIf { it >= 0 }?.plus(FIRST)
    fun label(base: Int): String? = labels.getOrNull(base-FIRST)
}
