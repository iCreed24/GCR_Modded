package com.simoneluconi.gccamera.camera

/** Editing values in display-referred RGB, not sensor or calibrated film parameters. */
data class FilmRecipe(
    val base: Int = 0,
    val contrast: Int = 0,
    val saturation: Int = 0,
    val warmth: Int = 0,
    val tint: Int = 0,
    val shadows: Int = 0,
    val highlights: Int = 0,
    val grain: Int = 0,
    /** 0 follows the Q-menu WB. Otherwise use this Kelvin when Q-menu WB is Auto. */
    val kelvin: Int = 0,
) {
    init {
        require(base in 0..FilmLutCatalog.LAST && grain in 0..4 && (kelvin == 0 || kelvin in 3000..10000))
        require(listOf(contrast, saturation, warmth, tint, shadows, highlights).all { it in -4..4 })
    }
    fun nativeValues() = intArrayOf(base, contrast, saturation, warmth, tint, shadows, highlights, grain)
    fun encode() = "1," + nativeValues().joinToString(",") + "," + kelvin
    companion object {
        fun decode(value: String?): FilmRecipe {
            val fields = value?.takeIf { it.length <= 64 }?.split(",") ?: return FilmRecipe()
            if (fields.size != 10 || fields[0] != "1") return FilmRecipe()
            val v = fields.drop(1).map { it.toIntOrNull() ?: return FilmRecipe() }
            return try { FilmRecipe(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8]) }
                catch (_: IllegalArgumentException) { FilmRecipe() }
        }
    }
}

/** Full immutable rendering identity; old preview frames cannot masquerade as a new recipe. */
data class FilmLook(val profile: FilmSimulation, val recipe: FilmRecipe? = null, val recipeId: String? = null, val recipeName: String? = null) {
    val software get() = profile.software
}
