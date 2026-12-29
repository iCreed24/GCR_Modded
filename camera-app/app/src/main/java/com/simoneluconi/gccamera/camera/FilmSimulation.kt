package com.simoneluconi.gccamera.camera

/**
 * Original, lightweight film-inspired recipes for the M9MO's five-step JPEG controls.
 * A Kelvin value is a fixed illuminant choice, not an AWB tint shift. Presets affect the ISP
 * output before JPEG encoding for the hardware profiles. Software profiles reset the ISP controls
 * and use a shared native RGB transform after decoding.
 * Values are starting points for GC200 calibration, not measurements or film-stock emulations.
 */
enum class FilmSimulation(
    val id: String,
    val sharpness: Int,
    val contrast: Int,
    val saturation: Int,
    val kelvin: Int? = null,
    val software: Int = 0,
) {
    STANDARD("standard", 0, 0, 0),
    SOFT_PORTRAIT("soft_portrait", -2, -1, -1),
    GOLDEN_MEMORY("golden_memory", -1, 0, 1, 6500),
    DOCUMENTARY("documentary", -1, 1, -2),
    VIVID_SLIDE("vivid_slide", 0, 2, 2),
    CINEMA_NIGHT("cinema_night", -1, 1, -1, 4300),
    SILVER_FADE("silver_fade", -2, -2, -2),
    MONO_CLASSIC("mono_classic", 0, 0, 0, software = 1),
    MONO_CONTRAST("mono_contrast", 0, 0, 0, software = 2),
    NEGATIVE_PASTEL("negative_pastel", 0, 0, 0, software = 3),
    CINEMA_SOFT("cinema_soft", 0, 0, 0, software = 4),
    CUSTOM("custom", 0, 0, 0, software = 5);

    val levels: Map<String, String>
        get() = mapOf(
            "sharpness" to sharpness.toString(),
            "contrast" to contrast.toString(),
            "saturation" to saturation.toString(),
        )

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

/** Capabilities are advertised by the installed HAL, never assumed from the device model. */
data class FilmCapabilities(
    val levels: Map<String, Set<String>>,
    val whiteBalances: Set<String>,
    val kelvinMin: Int?,
    val kelvinMax: Int?,
    val kelvinStep: Int?,
) {
    fun supportsKelvin(k: Int): Boolean {
        val min = kelvinMin ?: return false
        val max = kelvinMax ?: return false
        val step = kelvinStep ?: return false
        return "kelvin" in whiteBalances && step > 0 && min > 0 &&
            k in min..max && (k - min) % step == 0
    }

    fun supports(film: FilmSimulation): Boolean =
        film == FilmSimulation.STANDARD || film.software != 0 ||
            (film.levels.all { (key, value) -> value in levels[key].orEmpty() && "0" in levels[key].orEmpty() } &&
                (film.kelvin == null || supportsKelvin(film.kelvin)))

    val available: List<FilmSimulation> get() = FilmSimulation.entries.filter(::supports)

    /**
     * Return only advertised keys and exact supported values. Standard resets every supported
     * film control to neutral. Explicit user WB wins over recipe Kelvin; Auto uses the recipe.
     */
    fun resolve(film: FilmSimulation, userWhiteBalance: String, recipe: FilmRecipe = FilmRecipe(), recipeId: String? = null, recipeName: String? = null): FilmSelection {
        val chosen = film.takeIf(::supports) ?: FilmSimulation.STANDARD
        val controls = chosen.levels.filter { (key, value) -> value in levels[key].orEmpty() }
        val recipeKelvin = if (chosen == FilmSimulation.CUSTOM) recipe.kelvin.takeIf(::supportsKelvin) else chosen.kelvin
        val kelvin = if (userWhiteBalance == "auto") recipeKelvin else
            if (userWhiteBalance == "kelvin" && supportsKelvin(5500)) 5500 else null
        val wb = if (kelvin != null) "kelvin" else if (userWhiteBalance == "kelvin") "auto" else userWhiteBalance
        val effectiveWb = wb.takeIf { it in whiteBalances } ?: "auto".takeIf { it in whiteBalances }
        val custom = chosen == FilmSimulation.CUSTOM
        return FilmSelection(chosen, controls, effectiveWb, kelvin, recipe.takeIf { custom },
            recipeId.takeIf { custom }, recipeName.takeIf { custom })
    }
}

/** The parameter request accepted by Camera1; not an ISP readback or calibration result. */
data class FilmSelection(
    val profile: FilmSimulation,
    val controls: Map<String, String>,
    val whiteBalance: String?,
    val kelvin: Int?,
    val recipe: FilmRecipe? = null,
    val recipeId: String? = null,
    val recipeName: String? = null,
) {
    val look get() = FilmLook(profile, recipe, recipeId, recipeName)
}
