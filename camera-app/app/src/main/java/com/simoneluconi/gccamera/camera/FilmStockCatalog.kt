package com.simoneluconi.gccamera.camera

/** Box speed is descriptive and never sets the sensor ISO. Stock names identify inspiration,
 * not a measured emulsion match. Grades use GC2 recipes or credited display-RGB LUTs. */
enum class StockKind { NEGATIVE, SLIDE, MONO, CINEMA, CROSS }

data class FilmStock(val key: String, val name: String, val speed: Int, val kind: StockKind,
                     val recipe: FilmRecipe) {
    val id get() = "stock:$key"
}

/** The 79 stock choices in M-Film's films.py, filmluts.py and spektra.py (catalog only).
 * 59 stocks optionally use G’MIC/Pat David tables (see assets/film_luts/NOTICE.txt).
 * Six additional stocks use original GC display-RGB models; 14 use adapted spectral tables.
 * Independent GC recipes remain as fallback when data fails initialization.
 */
object FilmStockCatalog {
    private fun n(k:String, name:String, iso:Int, base:Int, c:Int, s:Int, w:Int, t:Int, sh:Int, hi:Int, g:Int) =
        FilmStock(k,name,iso,StockKind.NEGATIVE,FilmRecipe(base,c,s,w,t,sh,hi,g))
    private fun slide(k:String, name:String, iso:Int, c:Int, s:Int, w:Int, t:Int, sh:Int, hi:Int, g:Int) =
        FilmStock(k,name,iso,StockKind.SLIDE,FilmRecipe(0,c,s,w,t,sh,hi,g))
    private fun bw(k:String, name:String, iso:Int, base:Int, c:Int, sh:Int, hi:Int, g:Int) =
        FilmStock(k,name,iso,StockKind.MONO,FilmRecipe(base=base,contrast=c,shadows=sh,highlights=hi,grain=g))
    private fun cine(k:String, name:String, iso:Int, c:Int, s:Int, w:Int, t:Int, sh:Int, hi:Int, g:Int) =
        FilmStock(k,name,iso,StockKind.CINEMA,FilmRecipe(4,c,s,w,t,sh,hi,g))
    private fun cross(k:String, name:String, iso:Int, c:Int, s:Int, w:Int, t:Int, sh:Int, hi:Int, g:Int) =
        FilmStock(k,name,iso,StockKind.CROSS,FilmRecipe(0,c,s,w,t,sh,hi,g))

    private val originals = listOf(
        // base, contrast, saturation, warmth, tint, shadows, highlights, grain
        n("portra160","Kodak Portra 160",160,3,-1,0,1,1,1,-2,1),
        n("portra400","Kodak Portra 400",400,3,-1,0,2,0,1,-1,1),
        n("portra800","Kodak Portra 800",800,3,0,0,2,1,1,-1,2),
        n("portra800p1","Kodak Portra 800 Push 1",1600,3,2,0,2,1,-1,0,3),
        n("portra800p2","Kodak Portra 800 Push 2",3200,3,3,1,2,1,-2,0,4),
        n("portra160nc","Kodak Portra 160NC",160,3,-2,-1,1,0,2,-2,1),
        n("portra160vc","Kodak Portra 160VC",160,3,1,2,2,0,0,-1,1),
        n("portra400nc","Kodak Portra 400NC",400,3,-2,-1,2,0,2,-1,2),
        n("portra400vc","Kodak Portra 400VC",400,3,1,2,1,1,0,0,2),
        n("portra400uc","Kodak Portra 400UC",400,0,1,2,1,1,-1,-1,2),
        n("ektar100","Kodak Ektar 100",100,0,1,2,1,1,-1,-2,0),
        n("gold200","Kodak Gold 200",200,0,0,1,3,0,1,-2,1),
        n("ultramax400","Kodak UltraMax 400",400,0,1,1,2,0,0,-1,2),
        n("elite200","Kodak Elite Color 200",200,0,1,2,0,1,0,-1,1),
        n("elite400","Kodak Elite Color 400",400,0,2,2,0,1,-1,-1,2),
        n("pro160c","Fujifilm Pro 160C",160,3,1,1,0,-1,0,-1,1),
        n("pro400h","Fujifilm Pro 400H",400,3,-2,0,-1,-1,2,-1,1),
        n("pro800z","Fujifilm Pro 800Z",800,3,0,1,-1,1,1,-2,3),
        n("reala100","Fujifilm Reala 100",100,0,0,1,0,-1,1,-1,0),
        n("superia100","Fujifilm Superia 100",100,0,1,1,-1,-1,0,-1,1),
        n("superia200","Fujifilm Superia 200",200,0,0,1,0,-1,0,-2,1),
        n("superia400","Fujicolor Superia 400",400,0,1,1,-1,-2,0,-1,2),
        n("superia800","Fujifilm Superia 800",800,0,1,0,-1,-1,1,-1,3),
        n("superia1600","Fujifilm Superia 1600",1600,0,2,0,-1,-2,-1,-1,4),
        n("xtra400","Fujifilm X-TRA 400",400,0,0,1,0,-2,1,-1,2),
        n("xtra800","Fujifilm X-TRA 800",800,0,1,1,-2,-1,0,-2,3),
        n("c200","Fujifilm C200",200,0,-1,1,1,-1,1,-1,1),
        n("vista200","Agfa Vista 200",200,0,0,2,1,1,0,-2,1),
        n("ultra100","Agfa Ultra 100",100,0,2,3,1,0,-1,-1,1),
        n("redscale100","Lomography Redscale 100",100,0,1,0,4,2,-2,-2,2),

        // contrast, saturation, warmth, tint, shadows, highlights, grain
        slide("velvia50","Fujichrome Velvia 50",50,3,3,0,1,-2,0,0),
        slide("velvia100","Fujifilm Velvia 100",100,2,3,-1,1,-1,0,1),
        slide("provia100f","Fujifilm Provia 100F",100,2,1,-1,0,-1,0,0),
        slide("provia400f","Fujifilm Provia 400F",400,1,1,-1,1,0,0,2),
        slide("provia400x","Fujifilm Provia 400X",400,2,2,-1,0,-1,1,1),
        slide("astia100f","Fujifilm Astia 100F",100,0,0,0,1,1,-1,0),
        slide("sensia100","Fujifilm Sensia 100",100,1,1,0,1,0,0,1),
        slide("kodachrome25","Kodak Kodachrome 25",25,3,1,2,0,-2,0,0),
        slide("kodachrome64","Kodak Kodachrome 64",64,2,1,2,0,-2,-1,1),
        slide("kodachrome200","Kodak Kodachrome 200",200,2,0,2,1,-1,-1,2),
        slide("e100","Kodak Ektachrome E100",100,1,1,-1,0,0,-1,0),
        slide("e100gx","Kodak Ektachrome E100GX",100,2,1,2,0,0,0,1),
        slide("e100vs","Kodak Ektachrome E100VS",100,3,3,1,0,-1,0,1),
        slide("elitechrome200","Kodak Elite Chrome 200",200,1,1,1,0,-1,0,1),
        slide("elitechrome400","Kodak Elite Chrome 400",400,1,1,0,1,-1,0,2),
        slide("extracolor100","Kodak ExtraColor 100",100,2,3,1,1,-1,0,1),
        slide("precisa100","Agfa Precisa 100",100,2,2,-2,0,0,-1,1),

        cross("elite100xpro","Kodak Elite 100 X-Pro",100,3,2,3,-2,-2,1,2),
        cross("superia200xpro","Fujifilm Superia 200 X-Pro",200,3,2,-2,-3,-2,1,2),
        cross("xproslide200","Lomography X-Pro Slide 200",200,4,3,1,-2,-3,1,2),

        // base (mono or contrast mono), contrast, shadows, highlights, grain
        bw("hp5","Ilford HP5 Plus 400",400,1,1,1,-1,3),
        bw("trix400","Kodak Tri-X 400",400,2,1,0,-1,3),
        bw("tmax100","Kodak T-MAX 100",100,1,1,0,0,0),
        bw("tmax400","Kodak T-MAX 400",400,1,2,0,-1,1),
        bw("tmax3200","Kodak T-MAX P3200",3200,2,0,1,-1,4),
        bw("bw400cn","Kodak BW400CN",400,1,-1,2,-1,1),
        bw("hie","Kodak HIE Infrared",400,2,2,-1,3,3),
        bw("delta100","Ilford Delta 100",100,1,2,0,0,0),
        bw("delta400","Ilford Delta 400",400,1,1,0,0,2),
        bw("delta3200","Ilford Delta 3200",3200,1,0,1,-2,4),
        bw("fp4","Ilford FP4 Plus",125,1,0,1,0,1),
        bw("panf50","Ilford Pan F Plus",50,2,0,0,-1,0),
        bw("hps800","Ilford HPS 800",800,2,0,0,0,3),
        bw("xp2","Ilford XP2 Super",400,1,-1,1,0,1),
        bw("acros100","Fujifilm Acros 100",100,1,1,-1,-1,0),
        bw("neopan1600","Fujifilm Neopan 1600",1600,2,1,-1,-1,4),
        bw("apx25","Agfa APX 25",25,2,1,-1,0,0),
        bw("apx100","Agfa APX 100",100,1,1,0,-1,1),
        bw("retro80s","Rollei Retro 80S",80,2,2,-1,0,1),
        bw("retro100","Rollei Retro 100 Tonal",100,1,-1,2,1,1),
        bw("ortho25","Rollei Ortho 25",25,2,1,0,1,0),
        bw("ir400","Rollei Infrared 400",400,2,2,-2,2,2),

        cine("cinestill800t","CineStill 800T",800,0,0,-3,0,0,-1,3),
        cine("cinestill400t","CineStill 400T",400,-1,0,-2,0,1,-2,2),
        cine("vision50d","Kodak Vision3 50D",50,-2,0,1,0,2,-2,0),
        cine("vision200t","Kodak Vision3 200T",200,-1,0,-2,1,2,-2,1),
        cine("vision250d","Kodak Vision3 250D",250,-1,1,1,0,1,-2,1),
        cine("vision500t","Kodak Vision3 500T",500,0,0,-2,0,1,-2,2),
        cine("verita200d","Kodak Verita 200D",200,0,1,1,1,0,-2,1),
    ).map { stock ->
        // The LUT provides the base color itself; do not stack the old approximation.
        val base=FilmLutCatalog.baseFor(stock.key)
        if (base != null && FilmLutCatalog.ready)
            stock.copy(recipe=FilmRecipe(base=base, grain=stock.recipe.grain))
        else stock
    }

    // Texture controls travel with saved recipes and deferred rolls.
    private fun variant(source: FilmRecipe, base: Int): FilmRecipe = when (base) {
        101 -> FilmRecipe(base, grain=2, organic=1, halation=1, bloom=1)
        102 -> FilmRecipe(base, grain=1, organic=1, bloom=1, softness=1)
        103 -> FilmRecipe(base, grain=1, organic=1, halation=1)
        104 -> FilmRecipe(base, grain=2, organic=1, halation=2, bloom=1)
        else -> source.copy(base = base)
    }

    // Distinct IDs keep archived recipes and Quick Load references on their original grade.
    // Hide experimental entries on LUT initialization failure rather than mislabel a fallback.
    val all: List<FilmStock> = originals.flatMap { stock ->
        buildList<FilmStock> {
            add(stock)
            if (FilmLutCatalog.ready) {
                for (suffix in listOf("print", "daylight", "select")) {
                    val key = stock.key + suffix
                    val base = FilmLutCatalog.baseFor(key) ?: continue
                    val label = if (suffix == "print") stock.name + " GC Print"
                        else FilmLutCatalog.label(base) ?: continue
                    add(stock.copy(key = key, name = label, recipe = variant(stock.recipe, base)))
                }
            }
        }
    }

    private val byId = all.associateBy { it.id }
    fun proofReference(stock: FilmStock, pinnedId: String?): FilmStock? =
        find(pinnedId) ?: when {
            FilmLutCatalog.isSelect(stock.recipe.base) -> find(stock.id.removeSuffix("select") +
                if (stock.recipe.base == 104) "print" else "daylight")
            FilmLutCatalog.isDaylight(stock.recipe.base) -> find(stock.id.removeSuffix("daylight") + "print")
            FilmLutCatalog.isPrint(stock.recipe.base) -> find(stock.id.removeSuffix("print"))
            else -> null
        }

    fun find(id: String?) = id?.let(byId::get)
}
