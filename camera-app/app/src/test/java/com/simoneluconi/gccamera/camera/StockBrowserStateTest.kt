package com.simoneluconi.gccamera.camera

import org.junit.Assert.*
import org.junit.Test

class StockBrowserStateTest {
    @Test fun quickLoadHasFavoritesBeforeRecentAndNoDuplicates() {
        val state=StockBrowserState().selected("stock:gold200").selected("stock:velvia50")
            .selected("stock:portra400").toggled("stock:gold200")
        val quick=state.quickLoad().map { it.id }
        assertEquals(listOf("stock:gold200","stock:portra400","stock:velvia50"),quick)
        assertEquals(quick.size,quick.distinct().size)
    }

    @Test fun searchIsCaseInsensitiveAndMatchesMultipleWords() {
        val state=StockBrowserState()
        val matches=state.browse(null,StockFilter.ALL,"  KODAK  portra 400 ")
        assertTrue(matches.any { it.id=="stock:portra400" })
        assertTrue(matches.all { it.kind==StockKind.NEGATIVE && it.name.contains("400") })
        assertTrue(state.browse(StockKind.MONO,StockFilter.ALL,"portra").isEmpty())
        assertEquals(100,state.browse(null,StockFilter.ALL,"").size)
    }
    @Test fun favoritesAndRecentAreDifferentAndBounded() {
        var state=StockBrowserState().toggled("stock:portra400")
        FilmStockCatalog.all.take(20).forEach { state=state.selected(it.id) }
        state=state.selected("stock:portra400")
        assertEquals(12,state.recent.size)
        assertEquals("stock:portra400",state.recent.first())
        assertEquals(state.recent.size,state.recent.distinct().size)
        assertEquals(listOf("stock:portra400"),state.browse(null,StockFilter.FAVORITES,"").map { it.id })
        assertEquals(state.recent,state.browse(null,StockFilter.RECENT,"").map { it.id })
        assertTrue(state.toggled("stock:portra400").favorites.isEmpty())
    }
    @Test fun invalidPreferencesAreRemovedAndReferenceIsIndependent() {
        val state=StockBrowserState(setOf("missing","stock:gold200"),listOf("missing","stock:gold200","stock:gold200"),"missing").normalized()
        assertEquals(setOf("stock:gold200"),state.favorites)
        assertEquals(listOf("stock:gold200"),state.recent)
        assertNull(state.referenceId)
        assertEquals("stock:velvia50",state.pinned("stock:velvia50").referenceId)
        assertNull(state.pinned("stock:velvia50").pinned(null).referenceId)
    }
}
