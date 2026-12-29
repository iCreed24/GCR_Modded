package com.simoneluconi.gccamera.settings

import android.content.SharedPreferences
import android.util.Log
import com.simoneluconi.gccamera.camera.FilmRecipe
import com.simoneluconi.gccamera.camera.NamedFilmRecipe
import com.simoneluconi.gccamera.camera.RecipeLibrary
import org.json.JSONArray
import org.json.JSONObject

/** Versioned JSON, strict types and ranges. Imported IDs/favorite flags are intentionally ignored. */
object RecipeJson {
    const val MAX_IMPORT_BYTES = 16 * 1024
    private const val MAX_LIBRARY_BYTES = 64 * 1024
    private const val SCHEMA = 1

    private fun strictInt(o: JSONObject, key: String): Int = when (val v = o.get(key)) {
        is Int -> v
        is Long -> v.toInt().also { require(it.toLong() == v) }
        else -> throw IllegalArgumentException("not an integer: $key")
    }
    private fun strictString(o: JSONObject, key: String) = o.get(key) as? String
        ?: throw IllegalArgumentException("not a string: $key")
    private fun recipeObject(r: FilmRecipe) = JSONObject()
        .put("base",r.base).put("contrast",r.contrast).put("saturation",r.saturation)
        .put("warmth",r.warmth).put("tint",r.tint).put("shadows",r.shadows)
        .put("highlights",r.highlights).put("grain",r.grain).put("kelvin",r.kelvin)

    private fun readRecipe(o: JSONObject) = FilmRecipe(
        strictInt(o,"base"),strictInt(o,"contrast"),strictInt(o,"saturation"),
        strictInt(o,"warmth"),strictInt(o,"tint"),strictInt(o,"shadows"),
        strictInt(o,"highlights"),strictInt(o,"grain"),strictInt(o,"kelvin"),
    )

    fun export(entry: NamedFilmRecipe): String = JSONObject().put("schema",SCHEMA)
        .put("name",entry.name).put("recipe",recipeObject(entry.recipe)).toString(2)

    fun decodeExport(text: String): Pair<String, FilmRecipe> {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_IMPORT_BYTES)
        val o = JSONObject(text)
        require(strictInt(o,"schema")==SCHEMA)
        return RecipeLibrary.cleanName(strictString(o,"name")) to readRecipe(o.getJSONObject("recipe"))
    }

    fun encode(library: RecipeLibrary): String {
        val rows = JSONArray()
        library.recipes.forEach { entry ->
            rows.put(JSONObject().put("id",entry.id).put("name",entry.name)
                .put("favorite",entry.favorite).put("recipe",recipeObject(entry.recipe)))
        }
        return JSONObject().put("schema",SCHEMA).put("recipes",rows).toString()
    }

    fun decode(text: String): RecipeLibrary {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_LIBRARY_BYTES)
        val o=JSONObject(text)
        require(strictInt(o,"schema")==SCHEMA)
        val rows=o.getJSONArray("recipes")
        require(rows.length() <= RecipeLibrary.MAX_RECIPES)
        return RecipeLibrary(List(rows.length()) { i ->
            val row=rows.getJSONObject(i)
            NamedFilmRecipe(strictString(row,"id"),strictString(row,"name"),
                readRecipe(row.getJSONObject("recipe")),row.get("favorite") as? Boolean
                    ?: throw IllegalArgumentException("invalid favorite flag"))
        })
    }
}

class RecipeStore(private val sp: SharedPreferences) {
    data class Loaded(val library: RecipeLibrary, val recovered: Boolean = false, val saveFailed: Boolean = false)
    fun load(legacy: FilmRecipe, defaultName: String): Loaded {
        val text=sp.getString(KEY,null)
        if (text!=null) {
            try { return Loaded(RecipeJson.decode(text)) }
            catch (e: Exception) {
                Log.e("GcFilm","saved recipe library unreadable; retaining backup",e)
                // Preserve the damaged original instead of silently deleting it.
                val recovered=RecipeLibrary().add(defaultName,legacy).first
                val saved=runCatching { sp.edit().putString(BACKUP,text)
                    .putString(KEY,RecipeJson.encode(recovered)).commit() }.getOrDefault(false)
                return Loaded(recovered, recovered=saved, saveFailed=!saved)
            }
        }
        val migrated=RecipeLibrary().add(defaultName,legacy).first
        val saved=runCatching { save(migrated) }.getOrDefault(false)
        return Loaded(migrated,saveFailed=!saved)
    }

    fun save(library: RecipeLibrary): Boolean = sp.edit().putString(KEY,RecipeJson.encode(library)).commit()
    companion object {
        private const val KEY="film_recipe_library_v1"
        private const val BACKUP="film_recipe_library_backup"
    }
}
