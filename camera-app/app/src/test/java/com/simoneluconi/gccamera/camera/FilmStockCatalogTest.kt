package com.simoneluconi.gccamera.camera

import org.junit.Assert.*
import org.junit.Test

class FilmStockCatalogTest {
    @Test fun fullCatalogHasIndependentStableIdsAndGrades() {
        val stocks=FilmStockCatalog.all
        assertEquals(100,stocks.size)
        assertEquals(100,stocks.map { it.id }.toSet().size)
        assertEquals(100,stocks.map { it.recipe }.toSet().size)
        assertEquals(mapOf(StockKind.NEGATIVE to 44,StockKind.SLIDE to 18,StockKind.MONO to 22,
            StockKind.CINEMA to 13,StockKind.CROSS to 3),stocks.groupingBy { it.kind }.eachCount())
        for(stock in stocks) {
            assertEquals(stock,FilmStockCatalog.find(stock.id))
            assertEquals(stock.recipe,FilmRecipe.decode(stock.recipe.encode()))
            assertEquals(0,stock.recipe.kelvin) // do not override user WB
            assertTrue(stock.name.length<=RecipeLibrary.MAX_NAME)
            assertEquals(stock.kind==StockKind.MONO,FilmLutCatalog.isMono(stock.recipe.base))
        }
        assertNull(FilmStockCatalog.find(null))
        assertNull(FilmStockCatalog.find("missing"))
    }
    @Test fun lutBasesAreStableAndSurviveSerialization() {
        assertEquals(listOf("portra160","portra800","velvia100","kodachrome64","tmax400","acros100"),
            FilmLutCatalog.keys.take(6))
        assertEquals(100,FilmLutCatalog.COUNT)
        assertEquals(100,FilmLutCatalog.labels.size)
        assertEquals(22,FilmLutCatalog.keys.indices.count { FilmLutCatalog.isMono(it+FilmLutCatalog.FIRST) })
        for ((i,key) in FilmLutCatalog.keys.withIndex()) {
            val recipe=FilmStockCatalog.find("stock:$key")!!.recipe
            assertEquals(i+5,recipe.base)
            assertEquals(recipe,FilmRecipe.decode(recipe.encode()))
            assertEquals(0,recipe.contrast)
            assertEquals(0,recipe.saturation)
        }
        assertEquals(100,FilmStockCatalog.all.count { FilmLutCatalog.isLut(it.recipe.base) })
    }
    @Test fun modelSourcesAndStableIds() {
        val modelKeys=listOf("superia400","velvia50","hp5","trix400","cinestill800t","cinestill400t")
        assertEquals(modelKeys,FilmLutCatalog.keys.drop(59).take(6))
        for ((i,key) in modelKeys.withIndex()) {
            val recipe=FilmStockCatalog.find("stock:$key")!!.recipe
            assertEquals(64+i,recipe.base)
            assertTrue(FilmLutCatalog.isModel(recipe.base))
            assertEquals("MODEL",FilmLutCatalog.badge(recipe.base))
        }
        assertEquals("LUT",FilmLutCatalog.badge(63))
        assertEquals("SPECTRAL",FilmLutCatalog.badge(FilmStockCatalog.find("stock:portra400")!!.recipe.base))
        assertEquals(14,FilmStockCatalog.all.count { FilmLutCatalog.isSpectral(it.recipe.base) })
        assertEquals(6,FilmStockCatalog.all.count { FilmLutCatalog.isModel(it.recipe.base) })
        assertTrue(FilmLutCatalog.isSpectral(83))
        assertEquals("RECIPE",FilmLutCatalog.badge(3))
    }
    @Test fun selectUsesIndependentRecipesAndParentProofs() {
        val stocks = StockBrowserState().browse(null, StockFilter.ALL, "GC Select")
        assertEquals(4, stocks.size)
        val pin = FilmStockCatalog.find("stock:velvia50")!!
        for (s in stocks) {
            val base = s.recipe.base
            assertTrue(FilmLutCatalog.isSelect(base))
            val parent = FilmStockCatalog.proofReference(s, null)!!
            assertEquals(listOf(98,99,100,96)[base-101], parent.recipe.base)
            assertEquals(pin, FilmStockCatalog.proofReference(s, pin.id))
            assertEquals(1, s.recipe.organic)
            assertTrue(s.recipe.hasAnalogSettings)
            assertEquals(s.recipe, FilmRecipe.decode(s.recipe.encode()))
        }
    }

    @Test fun daylightComparesAgainstPrintUnlessPinned() {
        val pinned = FilmStockCatalog.find("stock:velvia50")!!
        val keys = listOf("gold200", "portra400", "c200")
        val results = StockBrowserState().browse(null, StockFilter.ALL, "GC Daylight")
        assertEquals(3, results.size)
        for ((offset, key) in keys.withIndex()) {
            val trial = results.single { it.key == key + "daylight" }
            val parent = FilmStockCatalog.find("stock:" + key + "print")!!
            assertEquals(98 + offset, trial.recipe.base)
            assertEquals(parent.recipe.copy(base = trial.recipe.base), trial.recipe)
            assertEquals(parent, FilmStockCatalog.proofReference(trial, null))
            assertEquals(pinned, FilmStockCatalog.proofReference(trial, pinned.id))
            assertEquals("GC DAY", FilmLutCatalog.badge(trial.recipe.base))
        }
    }

    @Test fun printVariantsKeepLockedOriginalsIndependent() {
        val prints = FilmStockCatalog.all.filter { FilmLutCatalog.isPrint(it.recipe.base) }
        assertEquals(14, prints.size)
        for (print in prints) {
            val source = FilmStockCatalog.find(print.id.removeSuffix("print"))!!
            assertEquals(source, FilmStockCatalog.proofReference(print, null))
            assertNull(FilmStockCatalog.proofReference(source, null))
            assertEquals(print, FilmStockCatalog.proofReference(print, print.id))
            assertEquals(source.recipe.base + 14, print.recipe.base)
            assertEquals(source.recipe.copy(base = print.recipe.base), print.recipe)
            assertEquals("GC PRINT", FilmLutCatalog.badge(print.recipe.base))
        }
        assertEquals("1,74,0,0,0,0,0,0,1,0", FilmStockCatalog.find("stock:gold200")!!.recipe.encode())
        assertEquals("1,88,0,0,0,0,0,0,1,0", FilmStockCatalog.find("stock:gold200print")!!.recipe.encode())
    }

    @Test fun catalogDoesNotConsumePersonalSlotsAndCopiesAreIndependent() {
        val stock=FilmStockCatalog.find("stock:portra400")!!
        val lib=RecipeLibrary()
        val (next,saved)=lib.add(stock.name,stock.recipe)
        assertEquals(0,lib.recipes.size)
        assertEquals(1,next.recipes.size)
        assertNotEquals(stock.id,saved.id)
        assertNull(FilmStockCatalog.find(saved.id))
        assertEquals(stock.recipe,saved.recipe)
    }
    @Test fun catalogUsesExistingSoftwarePipelineWithIdentity() {
        val caps=FilmCapabilities(emptyMap(),setOf("auto"),null,null,null)
        for(stock in FilmStockCatalog.all) {
            val selection=caps.resolve(FilmSimulation.CUSTOM,"auto",stock.recipe,stock.id,stock.name)
            assertEquals(5,selection.look.software)
            assertEquals(stock.recipe,selection.recipe)
            assertEquals(stock.id,selection.recipeId)
            assertEquals(stock.name,selection.recipeName)
        }
    }
}
