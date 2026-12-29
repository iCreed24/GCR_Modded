package com.simoneluconi.gccamera.camera

/** Small, immutable browsing metadata, independent of user recipe slots. */
data class StockBrowserState(
    val favorites: Set<String> = emptySet(),
    val recent: List<String> = emptyList(),
    val referenceId: String? = null,
) {
    fun normalized() = StockBrowserState(
        favorites.filter { FilmStockCatalog.find(it)!=null }.toSet(),
        recent.filter { FilmStockCatalog.find(it)!=null }.distinct().take(MAX_RECENT),
        referenceId?.takeIf { FilmStockCatalog.find(it)!=null }
    )
    fun selected(id: String) = copy(recent=(listOf(id)+recent.filterNot { it==id }).take(MAX_RECENT)).normalized()
    fun toggled(id: String) = copy(favorites=if(id in favorites) favorites-id else favorites+id).normalized()
    fun pinned(id: String?) = copy(referenceId=id).normalized()
    fun browse(kind: StockKind?, filter: StockFilter, query: String): List<FilmStock> {
        val words=query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val source=when(filter) {
            StockFilter.ALL -> FilmStockCatalog.all.filter { kind==null || it.kind==kind }
            StockFilter.FAVORITES -> FilmStockCatalog.all.filter { it.id in favorites }
            StockFilter.RECENT -> recent.mapNotNull(FilmStockCatalog::find)
        }
        return source.filter { stock ->
            words.all { word -> stock.name.contains(word,ignoreCase=true) || stock.key.contains(word,ignoreCase=true) }
        }
    }
    /** Favorite catalog entries, then unique recent entries (most recent first). */
    fun quickLoad():List<FilmStock> {
        val pinned=FilmStockCatalog.all.filter { it.id in favorites }
        val history=recent.mapNotNull(FilmStockCatalog::find).filterNot { it.id in favorites }
        return pinned+history
    }
    companion object { const val MAX_RECENT=12 }
}

enum class StockFilter { ALL, FAVORITES, RECENT }
