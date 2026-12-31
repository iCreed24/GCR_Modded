package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.text.Editable
import android.text.TextWatcher
import android.text.InputFilter
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.EditText
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.camera.FilmSimulation
import com.simoneluconi.gccamera.camera.FilmStock
import com.simoneluconi.gccamera.camera.FilmStockCatalog
import com.simoneluconi.gccamera.camera.StockKind
import com.simoneluconi.gccamera.camera.StockBrowserState
import com.simoneluconi.gccamera.camera.StockFilter
import com.simoneluconi.gccamera.camera.NamedFilmRecipe

/** Thumb-side continuous negative strip. Frames identify looks, not simulated sample photos. */
internal object FilmLibraryDialog {
    private val ink = Color.rgb(244,239,226)
    private val muted = Color.rgb(182,176,160)
    private val amber = Color.rgb(243,180,92)
    private val surface = Color.rgb(39,41,35)
    private val edge = Color.rgb(85,86,75)
    private val dark = Color.rgb(16,17,15)

    private data class Stock(val film: FilmSimulation, val name: String, val recipe: NamedFilmRecipe? = null,
                             val detail: String = name, val catalog: FilmStock? = null) {
        val id get() = recipe?.id ?: catalog?.id
        val isSaved get() = recipe != null
    }

    fun create(activity: Activity, saved: List<NamedFilmRecipe>, builtIns: List<FilmSimulation>,
               selectedFilm: FilmSimulation, selectedId: String?, label: (FilmSimulation) -> String,
               baseLabel: (Int) -> String, onSelect: (NamedFilmRecipe) -> Unit,
               onPreset: (FilmSimulation) -> Unit, onManage: (NamedFilmRecipe) -> Unit,
               onNew: () -> Unit, onImport: () -> Unit, onStock: (FilmStock)->Unit, onCopyStock: (FilmStock)->Unit,
               browser: StockBrowserState, onBrowser:(StockBrowserState)->Unit, onInfo:(FilmStock)->Unit, onRolls:()->Unit): Dialog {
        fun dp(n: Int) = (n*activity.resources.displayMetrics.density).toInt()
        fun string(id: Int) = activity.getString(id)
        fun shape(color: Int, border: Int = edge, radius: Int = 1) = GradientDrawable().apply {
            setColor(color); cornerRadius=dp(radius).toFloat(); setStroke(dp(1).coerceAtLeast(1),border)
        }
        fun txt(s: String, size: Float, color: Int = ink, bold: Boolean = false) = TextView(activity).apply {
            text=s; textSize=size; setTextColor(color)
            typeface=Typeface.create("sans-serif-medium",if (bold) Typeface.BOLD else Typeface.NORMAL)
            gravity=Gravity.CENTER_VERTICAL
            includeFontPadding=false
        }
        val dialog=Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL; setPadding(dp(8),dp(4),dp(8),dp(4))
            background=shape(dark,edge,1)
        }
        fun action(s: String, click: () -> Unit) = txt(s,12f,ink,true).apply {
            gravity=Gravity.CENTER; minHeight=dp(40); setPadding(dp(8),0,dp(8),0)
            background=RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(surface),null)
            setOnClickListener { click() }
        }
        val looks=builtIns.map { Stock(it,label(it),detail=if(it==FilmSimulation.STANDARD) string(R.string.quick_neutral) else string(R.string.stock_originals)) }
        val originals=looks.filter { it.film!=FilmSimulation.STANDARD }
        val standard=looks.filter { it.film==FilmSimulation.STANDARD }
        val personal=saved.map { Stock(FilmSimulation.CUSTOM,it.name,it,baseLabel(it.recipe.base)) }
        fun kindLabel(kind: StockKind?) = string(when(kind) {
            null -> R.string.stock_all
            StockKind.NEGATIVE -> R.string.stock_negative
            StockKind.SLIDE -> R.string.stock_slide
            StockKind.MONO -> R.string.stock_mono
            StockKind.CINEMA -> R.string.stock_cinema
            StockKind.CROSS -> R.string.stock_cross
        })
        val catalog=FilmStockCatalog.all.map { Stock(FilmSimulation.CUSTOM,it.name,
            detail=activity.getString(R.string.stock_detail,it.speed,kindLabel(it.kind),it.recipe.grain),catalog=it) }
        var selected=(looks+personal+catalog).firstOrNull { it.film==selectedFilm && (it.id==null || it.id==selectedId) }
        var tab=0
        var kind: StockKind? = selected?.catalog?.kind ?: StockKind.NEGATIVE
        var state=browser
        var filter=StockFilter.ALL
        var originalsOnly=false
        var query=""
        var searching=false
        val category=action("") {}
        val find=action(string(R.string.stock_find)) {}
        val filterBar=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL }
        filterBar.addView(category,LinearLayout.LayoutParams(0,dp(40),1f))
        filterBar.addView(find,LinearLayout.LayoutParams(dp(54),dp(40)).apply { marginStart=dp(3) })
        val search=EditText(activity).apply {
            setSingleLine(true); hint=string(R.string.stock_search_hint); textSize=12f
            setTextColor(ink); setHintTextColor(muted); background=shape(surface)
            setPadding(dp(8),0,dp(8),0); filters=arrayOf(InputFilter.LengthFilter(48))
            imeOptions=EditorInfo.IME_ACTION_DONE; visibility=View.GONE
        }

        val header=LinearLayout(activity).apply { gravity=Gravity.CENTER_VERTICAL }
        val scroll=ScrollView(activity).apply {
            isVerticalScrollBarEnabled=true
            isFillViewport=false
        }
        val shelf=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL
            background=ColorDrawable(0xff9a693d.toInt())
        }
        scroll.addView(shelf,android.widget.FrameLayout.LayoutParams(-1,-2))
        val foot=LinearLayout(activity).apply { gravity=Gravity.CENTER_VERTICAL }
        val activeName=txt("",12f,amber,true).apply { maxLines=1; ellipsize=TextUtils.TruncateAt.END }
        val manage=action("⋯") {
            val item=selected
            item?.recipe?.let { dialog.dismiss(); onManage(it) }
            item?.catalog?.let { dialog.dismiss(); onInfo(it) }
        }
        val favorite=action("☆") {}
        foot.addView(activeName,LinearLayout.LayoutParams(0,dp(40),1f))
        foot.addView(favorite,LinearLayout.LayoutParams(dp(40),dp(40)))
        foot.addView(manage,LinearLayout.LayoutParams(dp(48),dp(40)))
        fun refreshFooter() {
            val item=selected
            activeName.text=if(item==null) string(R.string.library_shelf) else
                activity.getString(R.string.library_loaded,item.name)
            manage.visibility=if(item?.id!=null) View.VISIBLE else View.GONE
            manage.text=if(item?.catalog!=null) string(R.string.stock_info) else "⋯"
            manage.contentDescription=item?.let { activity.getString(if(it.catalog!=null) R.string.stock_info_desc else R.string.library_manage,it.name) }
            favorite.visibility=if(item?.catalog!=null) View.VISIBLE else View.GONE
            val starred=item?.id?.let { it in state.favorites }==true
            favorite.text=if(starred) "★" else "☆"
            favorite.contentDescription=string(if(starred) R.string.library_unfavorite else R.string.library_favorite)
        }
        val buttons=mutableListOf<Pair<Stock,LinearLayout>>()
        fun refreshCards() {
            buttons.forEach { (stock,card) ->
                val active=stock==selected
                val starred=stock.catalog?.id?.let { it in state.favorites }==true
                val token=active to starred
                if(card.tag==token) return@forEach
                card.tag=token
                card.background=ColorDrawable(0xff9a693d.toInt())
                card.isSelected=active
                val frame=card.getChildAt(1)
                frame.background=shape(if(active) 0xff332719.toInt() else 0xff171815.toInt(),if(active) amber else 0xff63482f.toInt(),1)
                val mark=(frame as LinearLayout).getChildAt(0) as TextView
                val original=mark.tag as String
                mark.text=original+(if(starred) "  ★" else "")+(if(active) "  ●" else "")
            }
            refreshFooter()
        }
        fun renderShelf() {
            buttons.clear()
            shelf.removeAllViews()
            val entries=when(tab) {
                1 -> {
                    val matches=state.browse(kind,filter,query).mapNotNull { stock -> catalog.firstOrNull { it.id==stock.id } }
                    val originalMatches=originals.filter { stock ->
                        query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.all { stock.name.contains(it,ignoreCase=true) }
                    }
                    when {
                        originalsOnly -> originalMatches
                        filter==StockFilter.ALL && kind==null && query.isNotBlank() -> matches+originalMatches
                        else -> matches
                    }
                }
                2 -> personal
                else -> {
                    val quick=state.quickLoad().mapNotNull { stock -> catalog.firstOrNull { it.id==stock.id } }
                    val favorites=quick.filter { it.catalog?.id?.let(state.favorites::contains)==true }+
                        personal.filter { it.recipe?.favorite==true }
                    val recent=quick.filterNot { it in favorites }
                    val loaded=selected?.takeUnless { it in standard || it in favorites || it in recent }
                    standard+listOfNotNull(loaded)+favorites+recent
                }
            }
            filterBar.visibility=if(tab==1) View.VISIBLE else View.GONE
            search.visibility=if(tab==1 && searching) View.VISIBLE else View.GONE
            val filterLabel=when(filter) { StockFilter.ALL -> kindLabel(kind); StockFilter.FAVORITES -> string(R.string.stock_favorites); StockFilter.RECENT -> string(R.string.stock_recent) }
            category.text=activity.getString(R.string.stock_category,if(originalsOnly) string(R.string.stock_originals) else filterLabel,entries.size)
            if(entries.isEmpty()) shelf.addView(txt(string(if(tab==1) R.string.stock_empty else R.string.library_empty),13f,ink).apply {
                gravity=Gravity.CENTER
                setPadding(dp(12),dp(15),dp(12),dp(15))
            },LinearLayout.LayoutParams(-1,-2))
            entries.forEach { stock ->
                val card=LinearLayout(activity).apply {
                    orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
                    isFocusable=true
                    contentDescription=if(stock.id!=null) "${stock.name}, ${stock.detail}" else stock.name
                }
                card.addView(SprocketRail(activity),LinearLayout.LayoutParams(dp(15),-1))
                val frame=LinearLayout(activity).apply {
                    orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL
                    setPadding(dp(8),dp(4),dp(8),dp(4))
                }
                val stripe=stock.catalog?.let {boxColor(it)} ?: stockColor(stock.film,stock.recipe?.recipe?.base)
                val filmMark=txt(
                    if(stock.recipe?.favorite==true) "★" else if(stock.catalog!=null) com.simoneluconi.gccamera.camera.FilmLutCatalog.badge(stock.catalog.recipe.base) else if(stock.isSaved) string(R.string.library_recipes_short) else if(stock.film==FilmSimulation.STANDARD) string(R.string.quick_neutral_short) else string(R.string.stock_originals),10f,stripe,true).apply {
                        typeface=Typeface.MONOSPACE;letterSpacing=.065f
                    }
                filmMark.tag=filmMark.text.toString()
                frame.addView(filmMark,LinearLayout.LayoutParams(-1,-2))
                frame.addView(txt(stock.name,15f,ink,true).apply {
                    maxLines=2; ellipsize=TextUtils.TruncateAt.END
                },LinearLayout.LayoutParams(-1,-2))
                if(stock.id!=null || tab==0) frame.addView(txt(
                    if(tab==0 && stock.catalog!=null && !state.favorites.contains(stock.catalog.id)) string(R.string.stock_recent) else stock.detail,10f,muted).apply {
                    maxLines=2; ellipsize=TextUtils.TruncateAt.END
                },LinearLayout.LayoutParams(-1,-2))
                card.addView(frame,LinearLayout.LayoutParams(0,-1,1f).apply {
                    topMargin=dp(3); bottomMargin=dp(3)
                })
                card.addView(View(activity).apply {setBackgroundColor(stripe)},
                    LinearLayout.LayoutParams(dp(3),-1).apply {topMargin=dp(4);bottomMargin=dp(4)})
                card.addView(SprocketRail(activity),LinearLayout.LayoutParams(dp(12),-1))
                card.setOnClickListener {
                    selected=stock
                    when {
                        stock.recipe!=null -> onSelect(stock.recipe)
                        stock.catalog!=null -> {
                            state=state.selected(stock.catalog.id)
                            onStock(stock.catalog)
                            onBrowser(state)
                        }
                        else -> onPreset(stock.film)
                    }
                    if(tab==1 && filter==StockFilter.RECENT) renderShelf() else refreshCards()
                }
                stock.recipe?.let { recipe ->
                    card.setOnLongClickListener { dialog.dismiss(); onManage(recipe); true }
                }
                stock.catalog?.let { item ->
                    card.setOnLongClickListener { dialog.dismiss(); onCopyStock(item); true }
                }
                buttons.add(stock to card)
                shelf.addView(card,LinearLayout.LayoutParams(-1,dp(if(stock.id!=null || tab==0) 84 else 64)))
            }
            refreshCards()
            scroll.post {
                val card=buttons.firstOrNull { it.first==selected }?.second
                scroll.scrollTo(0,if(card==null || tab==0) 0 else card.top-(scroll.height-card.height)/2)
            }
        }
        favorite.setOnClickListener {
            selected?.catalog?.let {
                state=state.toggled(it.id); onBrowser(state)
                if(tab==0 || (tab==1 && filter==StockFilter.FAVORITES)) renderShelf() else refreshCards()
            }
        }
        val tabs=listOf(action(string(R.string.quick_load_tab)) {},
            action(string(R.string.stock_tab)) {}, action(string(R.string.library_recipes_short)) {})
        fun refreshTabs() {
            tabs.forEachIndexed { i,button ->
                val active=tab==i
                button.setTextColor(if(active) dark else ink)
                button.background=shape(if(active) amber else surface,if(active) amber else edge)
                button.isSelected=active
            }
        }
        tabs.forEachIndexed { i,button ->
            button.setOnClickListener { tab=i; refreshTabs(); renderShelf() }
            header.addView(button,LinearLayout.LayoutParams(0,dp(40),1f).apply { marginStart=dp(if(i==0) 0 else 3) })
        }
        header.addView(action("Rolls") { dialog.dismiss(); onRolls() },LinearLayout.LayoutParams(0,dp(40),1f).apply {marginStart=dp(3)})
        category.setOnClickListener {
            val kinds=listOf<StockKind?>(null)+StockKind.entries
            val labels=kinds.map(::kindLabel)+listOf(string(R.string.stock_favorites),
                string(R.string.stock_recent),string(R.string.stock_originals))
            val picker=RollPanel(activity,"Stock category")
            picker.section("Film types")
            labels.forEachIndexed { index, label ->
                if(index==kinds.size) picker.section("Library")
                val active=when(index) {
                    kinds.size -> filter==StockFilter.FAVORITES
                    kinds.size+1 -> filter==StockFilter.RECENT
                    kinds.size+2 -> originalsOnly
                    else -> !originalsOnly && filter==StockFilter.ALL && kind==kinds[index]
                }
                picker.action(label,primary=active) {
                    originalsOnly=index==kinds.size+2
                    when(index) {
                        kinds.size -> filter=StockFilter.FAVORITES
                        kinds.size+1 -> filter=StockFilter.RECENT
                        kinds.size+2 -> {filter=StockFilter.ALL;kind=null}
                        else -> {filter=StockFilter.ALL;kind=kinds[index]}
                    }
                    renderShelf()
                }
            }
            // Close the child when its owning shelf is dismissed (including Activity pause).
            val listener=object:View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v:View) {}
                override fun onViewDetachedFromWindow(v:View) {picker.dialog.dismiss()}
            }
            root.addOnAttachStateChangeListener(listener)
            picker.dialog.setOnDismissListener {root.removeOnAttachStateChangeListener(listener)}
            picker.dialog.setOnKeyListener {_,key,_-> key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT)}
            picker.dialog.show()
            position(picker.dialog,activity)
        }

        val searchRender=Runnable { if(dialog.isShowing) renderShelf() }
        search.addTextChangedListener(object:TextWatcher {
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {
                query=s?.toString().orEmpty()
                root.removeCallbacks(searchRender)
                root.postDelayed(searchRender,150L)
            }
            override fun afterTextChanged(s:Editable?) {}
        })
        val keyboard=activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        find.setOnClickListener {
            searching=!searching
            if(searching) {
                filter=StockFilter.ALL; kind=null; originalsOnly=false
                renderShelf(); search.requestFocus()
                keyboard.showSoftInput(search,InputMethodManager.SHOW_IMPLICIT)
            } else {
                keyboard.hideSoftInputFromWindow(search.windowToken,0)
                search.setText(""); root.removeCallbacks(searchRender); renderShelf()
            }
        }
        search.setOnEditorActionListener { _,actionId,_ ->
            if(actionId==EditorInfo.IME_ACTION_DONE) {
                keyboard.hideSoftInputFromWindow(search.windowToken,0)
                search.clearFocus(); true
            } else false
        }
        val actions=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL }
        fun addAction(view: View) {
            actions.addView(view,LinearLayout.LayoutParams(0,dp(42),1f).apply { marginStart=dp(2); marginEnd=dp(2) })
        }
        addAction(action(string(R.string.library_new_short)) { dialog.dismiss(); onNew() })
        addAction(action(string(R.string.library_import)) { dialog.dismiss(); onImport() })
        addAction(action(string(R.string.library_done)) { dialog.dismiss() })
        root.addView(header,LinearLayout.LayoutParams(-1,dp(40)))
        root.addView(filterBar,LinearLayout.LayoutParams(-1,dp(40)))
        root.addView(search,LinearLayout.LayoutParams(-1,dp(40)))
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f).apply { topMargin=dp(5) })
        root.addView(foot,LinearLayout.LayoutParams(-1,dp(40)))
        root.addView(actions,LinearLayout.LayoutParams(-1,dp(42)))
        refreshTabs()
        renderShelf()

        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setGravity(Gravity.RIGHT or Gravity.CENTER_VERTICAL)
            setDecorFitsSystemWindows(false)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.setOnKeyListener { _, key, _ -> key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT) }
        return dialog
    }

    fun position(dialog: Dialog, activity: Activity) {
        val panel=activity.findViewById<View>(R.id.panel)
        val decor=activity.window.decorView
        val dp=activity.resources.displayMetrics.density
        val width=maxOf(panel.width,(222*dp).toInt(),(decor.width*.36f).toInt()).coerceAtMost((decor.width*.48f).toInt())
        val panelPos=IntArray(2); val decorPos=IntArray(2)
        panel.getLocationOnScreen(panelPos); decor.getLocationOnScreen(decorPos)
        val onLeft=panelPos[0]-decorPos[0]<decor.width/2
        dialog.window?.apply {
            setGravity((if(onLeft) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL)
            setLayout(width,decor.height)
            insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    fun boxColor(stock:FilmStock):Int = when {
        com.simoneluconi.gccamera.camera.FilmLutCatalog.isMono(stock.recipe.base) -> 0xffdeddd6
        stock.kind==StockKind.CINEMA -> 0xff90b6d1
        stock.kind==StockKind.SLIDE -> 0xffef9173
        stock.kind==StockKind.CROSS -> 0xffc5a2dd
        stock.name.contains("Fuji",ignoreCase=true) -> 0xff8cc89e
        stock.name.contains("Portra",ignoreCase=true) -> 0xffefbca2
        else -> 0xffeabc65
    }.toInt()

    private fun stockColor(film: FilmSimulation, base: Int?): Int = when(film) {
            FilmSimulation.STANDARD -> 0xff739492
            FilmSimulation.SOFT_PORTRAIT -> 0xffc49683
            FilmSimulation.GOLDEN_MEMORY -> 0xffdba345
            FilmSimulation.DOCUMENTARY -> 0xff8c9d6d
            FilmSimulation.VIVID_SLIDE -> 0xffdb715a
            FilmSimulation.CINEMA_NIGHT -> 0xff7192ba
            FilmSimulation.SILVER_FADE -> 0xffa5aaa3
            FilmSimulation.MONO_CLASSIC -> 0xffd0c9b6
            FilmSimulation.MONO_CONTRAST -> 0xffa3a4a2
            FilmSimulation.NEGATIVE_PASTEL -> 0xffb1bc91
            FilmSimulation.CINEMA_SOFT -> 0xffbc967e
            FilmSimulation.CUSTOM -> when {
                com.simoneluconi.gccamera.camera.FilmLutCatalog.isMono(base ?: -1) -> 0xffb5b3ac
                base==3 -> 0xffb1bc91
                base==4 -> 0xffbc967e
                else -> 0xffaa8dc3
            }
        }.toInt()

    /** Each frame connects to the next through a continuous perforated film rail. */
    private class SprocketRail(context: Context) : View(context) {
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=dark }
        override fun onDraw(c: Canvas) {
            val w=width.toFloat(); val h=height.toFloat()
            for(i in 0..3) {
                val y=(i+.5f)*h/4
                c.drawRoundRect(w*.24f,y-h*.055f,w*.76f,y+h*.055f,2f,2f,paint)
            }
        }
    }
}
