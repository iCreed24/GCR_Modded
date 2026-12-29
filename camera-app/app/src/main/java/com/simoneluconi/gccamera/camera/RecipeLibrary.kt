package com.simoneluconi.gccamera.camera

import java.util.UUID

data class NamedFilmRecipe(val id: String, val name: String, val recipe: FilmRecipe, val favorite: Boolean = false) {
    init {
        require(UUID.fromString(id).toString() == id)
        require(name == RecipeLibrary.cleanName(name))
    }
}

/** Bounded, immutable library operations; persistence/UI never mutate a shutter snapshot. */
data class RecipeLibrary(val recipes: List<NamedFilmRecipe> = emptyList()) {
    init {
        require(recipes.size <= MAX_RECIPES)
        require(recipes.map { it.id }.distinct().size == recipes.size)
        require(recipes.indices.all { i -> recipes.take(i).none { it.name.equals(recipes[i].name, ignoreCase = true) } })
    }

    fun find(id: String?) = recipes.firstOrNull { it.id == id }
    fun ordered() = recipes.sortedWith(compareByDescending<NamedFilmRecipe> { it.favorite })
    fun canName(name: String, except: String? = null): Boolean = try {
        val clean = cleanName(name)
        recipes.none { it.id != except && it.name.equals(clean, ignoreCase = true) }
    } catch (_: IllegalArgumentException) { false }

    fun suggestName(base: String): String {
        val stem = cleanName(base)
        if (canName(stem)) return stem
        for (i in 2..MAX_RECIPES+2) {
            val suffix = " ($i)"
            val candidate = stem.take(MAX_NAME-suffix.length).trimEnd() + suffix
            if (canName(candidate)) return candidate
        }
        error("no available recipe name")
    }

    fun add(name: String, recipe: FilmRecipe): Pair<RecipeLibrary, NamedFilmRecipe> {
        require(recipes.size < MAX_RECIPES && canName(name))
        val entry = NamedFilmRecipe(UUID.randomUUID().toString(), cleanName(name), recipe)
        return RecipeLibrary(recipes + entry) to entry
    }

    fun update(id: String, name: String, recipe: FilmRecipe): RecipeLibrary {
        require(find(id)!=null && canName(name,id))
        return RecipeLibrary(recipes.map { if (it.id==id) it.copy(name=cleanName(name), recipe=recipe) else it })
    }

    fun remove(id: String) = RecipeLibrary(recipes.filterNot { it.id==id })
    fun toggleFavorite(id: String) = RecipeLibrary(recipes.map { if (it.id==id) it.copy(favorite=!it.favorite) else it })

    companion object {
        const val MAX_RECIPES = 40
        const val MAX_NAME = 40
        fun cleanName(name: String): String {
            val clean = name.trim()
            require(clean.isNotEmpty() && clean.length <= MAX_NAME &&
                clean.none { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() })
            return clean
        }
    }
}
