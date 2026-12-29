package com.simoneluconi.gccamera.camera

import org.junit.Assert.*
import org.junit.Test

class RecipeLibraryTest {
    @Test fun namedRecipesAreIndependentOfEdits() {
        val original=FilmRecipe(base=3, grain=2)
        val (library,a)=RecipeLibrary().add("  Summer  ",original)
        val (two,b)=library.add("Night",original.copy(warmth=-2))
        assertEquals("Summer",a.name)
        assertNotEquals(a.id,b.id)
        val next=two.update(a.id,"Summer 2",original.copy(grain=4))
        assertEquals(original,two.find(a.id)?.recipe)
        assertEquals(4,next.find(a.id)?.recipe?.grain)
        assertEquals(b,next.find(b.id))
    }

    @Test fun namesAreUniqueAndBounded() {
        val (lib,a)=RecipeLibrary().add("Vintage",FilmRecipe())
        assertFalse(lib.canName(" vintage "))
        assertTrue(lib.canName("vintage",a.id))
        assertFalse(lib.canName(""))
        assertFalse(lib.canName("x".repeat(41)))
        assertFalse(lib.canName("bad\nname"))
        assertEquals("Vintage (2)",lib.suggestName("Vintage"))
        val (full,_) = lib.add("Vintage (2)",FilmRecipe())
        assertEquals("Vintage (3)",full.suggestName("Vintage"))
    }

    @Test fun favoritesAndDeletionDoNotAlterOtherRecipes() {
        val (one,a)=RecipeLibrary().add("A",FilmRecipe())
        val (two,b)=one.add("B",FilmRecipe(grain=4))
        val favorite=two.toggleFavorite(b.id)
        assertEquals(b.id,favorite.ordered().first().id)
        assertFalse(two.find(b.id)!!.favorite)
        assertEquals(listOf(a),favorite.remove(b.id).recipes)
    }

    @Test fun limitIsEnforced() {
        var library=RecipeLibrary()
        repeat(RecipeLibrary.MAX_RECIPES) { library=library.add("Recipe ${it+1}",FilmRecipe()).first }
        assertEquals(40,library.recipes.size)
        try { library.add("Overflow",FilmRecipe()); fail("expected limit") }
        catch (_: IllegalArgumentException) {}
    }

    @Test fun namedCaptureSnapshotSurvivesRename() {
        val (library,a)=RecipeLibrary().add("Original",FilmRecipe(base=1))
        val caps=FilmCapabilities(emptyMap(),setOf("auto"),null,null,null)
        val snapshot=caps.resolve(FilmSimulation.CUSTOM,"auto",a.recipe,a.id,a.name)
        val edited=library.update(a.id,"Renamed",a.recipe.copy(grain=4)).find(a.id)!!
        assertEquals("Original",snapshot.recipeName)
        assertEquals(0,snapshot.recipe!!.grain)
        assertNotEquals(snapshot.look,caps.resolve(FilmSimulation.CUSTOM,"auto",edited.recipe,edited.id,edited.name).look)
    }
}
