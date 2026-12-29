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
    val organic: Int = 0,
    val halation: Int = 0,
    val bloom: Int = 0,
    val softness: Int = 0,
    val vignette: Int = 0,
) {
    init {
        require(base in 0..FilmLutCatalog.LAST && grain in 0..4 && (kelvin == 0 || kelvin in 3000..10000))
        require(organic in 0..1 && listOf(halation, bloom, softness, vignette).all { it in 0..4 })
        require(listOf(contrast, saturation, warmth, tint, shadows, highlights).all { it in -4..4 })
    }
    fun nativeValues() = intArrayOf(base, contrast, saturation, warmth, tint, shadows, highlights, grain, organic, halation, bloom, softness, vignette)
    val hasAnalogSettings get() = organic != 0 || halation != 0 || bloom != 0 || softness != 0 || vignette != 0
    fun encode() = if (hasAnalogSettings) "2," + nativeValues().joinToString(",") + "," + kelvin
        else "1," + nativeValues().take(8).joinToString(",") + "," + kelvin
    companion object {
        fun decode(value: String?): FilmRecipe {
            val fields = value?.takeIf { it.length <= 96 }?.split(",") ?: return FilmRecipe()
            val legacy = fields.size == 10 && fields[0] == "1"
            if (!legacy && (fields.size != 15 || fields[0] != "2")) return FilmRecipe()
            val v = fields.drop(1).map { it.toIntOrNull() ?: return FilmRecipe() }
            return try {
                if (legacy) FilmRecipe(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8])
                else FilmRecipe(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[13], v[8], v[9], v[10], v[11], v[12])
            }
                catch (_: IllegalArgumentException) { FilmRecipe() }
        }
    }
}

/** Full immutable rendering identity; old preview frames cannot masquerade as a new recipe. */
data class FilmLook(val profile: FilmSimulation, val recipe: FilmRecipe? = null, val recipeId: String? = null, val recipeName: String? = null) {
    val software get() = profile.software
}
