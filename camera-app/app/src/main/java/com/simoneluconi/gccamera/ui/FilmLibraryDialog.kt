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
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.camera.FilmSimulation
import com.simoneluconi.gccamera.camera.NamedFilmRecipe

/** A shelf of original, color-coded film canisters. No per-frame work or image assets. */
internal object FilmLibraryDialog {
    private val ink = Color.rgb(244,239,226)
    private val muted = Color.rgb(182,176,160)
    private val amber = Color.rgb(243,180,92)
    private val surface = Color.rgb(35,34,31)
    private val edge = Color.rgb(72,68,60)
    private val dark = Color.rgb(22,22,20)

    private data class Stock(val film: FilmSimulation, val name: String, val recipe: NamedFilmRecipe? = null,
                             val detail: String = name) {
        val id get() = recipe?.id
        val isSaved get() = recipe != null
    }

    fun create(activity: Activity, saved: List<NamedFilmRecipe>, builtIns: List<FilmSimulation>,
               selectedFilm: FilmSimulation, selectedId: String?, label: (FilmSimulation) -> String,
               baseLabel: (Int) -> String, onSelect: (NamedFilmRecipe) -> Unit,
               onPreset: (FilmSimulation) -> Unit, onManage: (NamedFilmRecipe) -> Unit,
               onNew: () -> Unit, onImport: () -> Unit): Dialog {
        fun dp(n: Int) = (n*activity.resources.displayMetrics.density).toInt()
        fun string(id: Int) = activity.getString(id)
        fun shape(color: Int, border: Int = edge, radius: Int = 3) = GradientDrawable().apply {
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
            background=shape(dark,edge,2)
        }
        fun action(s: String, click: () -> Unit) = txt(s,12f,ink,true).apply {
            gravity=Gravity.CENTER; minHeight=dp(40); setPadding(dp(8),0,dp(8),0)
            background=RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(surface),null)
            setOnClickListener { click() }
        }
        val looks=builtIns.map { Stock(it,label(it),detail=label(it)) }
        val personal=saved.map { Stock(FilmSimulation.CUSTOM,it.name,it,baseLabel(it.recipe.base)) }
        var selected= (looks+personal).firstOrNull { it.film==selectedFilm && (!it.isSaved || it.id==selectedId) }
        var savedTab=selected?.isSaved==true

        val header=LinearLayout(activity).apply { gravity=Gravity.CENTER_VERTICAL }
        val scroll=HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled=true
            isFillViewport=false
        }
        val shelf=LinearLayout(activity).apply { gravity=Gravity.CENTER_VERTICAL }
        scroll.addView(shelf,android.widget.FrameLayout.LayoutParams(-2,-1))
        val foot=LinearLayout(activity).apply { gravity=Gravity.CENTER_VERTICAL }
        val activeName=txt("",12f,amber,true).apply { maxLines=1; ellipsize=TextUtils.TruncateAt.END }
        val manage=action("⋯") { selected?.recipe?.let { dialog.dismiss(); onManage(it) } }
        foot.addView(activeName,LinearLayout.LayoutParams(0,dp(40),1f))
        foot.addView(manage,LinearLayout.LayoutParams(dp(44),dp(40)))
        fun refreshFooter() {
            val item=selected
            activeName.text=if(item==null) string(R.string.library_shelf) else
                activity.getString(R.string.library_loaded,item.name)
            manage.visibility=if(item?.recipe!=null) View.VISIBLE else View.GONE
            manage.contentDescription=item?.let { activity.getString(R.string.library_manage,it.name) }
        }
        val buttons=mutableListOf<Pair<Stock,LinearLayout>>()
        fun refreshCards() {
            buttons.forEach { (stock,card) ->
                val active=stock==selected
                card.background=shape(if(active) 0xff413321.toInt() else surface,if(active) amber else edge)
                card.isSelected=active
                (card.getChildAt(0) as CanisterView).loaded=active
            }
            refreshFooter()
        }
        fun renderShelf() {
            buttons.clear()
            shelf.removeAllViews()
            val entries=if(savedTab) personal else looks
            if(entries.isEmpty()) shelf.addView(txt(string(R.string.library_empty),13f,muted).apply {
                setPadding(dp(12),0,dp(12),0)
            },LinearLayout.LayoutParams(-2,-1))
            entries.forEach { stock ->
                val card=LinearLayout(activity).apply {
                    orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER
                    setPadding(dp(2),dp(2),dp(2),dp(2))
                    isFocusable=true
                    contentDescription=if(stock.isSaved) "${stock.name}, ${stock.detail}" else stock.name
                }
                card.addView(CanisterView(activity,stock.film,stock.recipe?.recipe?.base,stock.recipe?.favorite==true),
                    LinearLayout.LayoutParams(-1,0,1f))
                card.addView(txt(stock.name,12f,ink,true).apply {
                    gravity=Gravity.CENTER; maxLines=2; ellipsize=TextUtils.TruncateAt.END
                },LinearLayout.LayoutParams(-1,dp(30)))
                card.setOnClickListener {
                    selected=stock
                    stock.recipe?.let(onSelect) ?: onPreset(stock.film)
                    refreshCards()
                }
                stock.recipe?.let { recipe ->
                    card.setOnLongClickListener { dialog.dismiss(); onManage(recipe); true }
                }
                buttons.add(stock to card)
                shelf.addView(card,LinearLayout.LayoutParams(dp(100),-1).apply { marginEnd=dp(5) })
            }
            refreshCards()
            scroll.post {
                val card=buttons.firstOrNull { it.first==selected }?.second
                scroll.scrollTo(if(card==null) 0 else card.left-(scroll.width-card.width)/2,0)
            }
        }
        val looksButton=action(string(R.string.library_looks_short)) {}
        val savedButton=action(string(R.string.library_recipes_short)) {}
        fun refreshTabs() {
            listOf(looksButton to !savedTab,savedButton to savedTab).forEach { (button,active) ->
                button.setTextColor(if(active) dark else ink)
                button.background=shape(if(active) amber else surface,if(active) amber else edge)
                button.isSelected=active
            }
        }
        looksButton.setOnClickListener { savedTab=false; refreshTabs(); renderShelf() }
        savedButton.setOnClickListener { savedTab=true; refreshTabs(); renderShelf() }
        header.addView(looksButton)
        header.addView(savedButton,LinearLayout.LayoutParams(-2,-2).apply { marginStart=dp(4) })
        header.addView(View(activity),LinearLayout.LayoutParams(0,1,1f))
        header.addView(action(string(R.string.library_new_short)) { dialog.dismiss(); onNew() })
        header.addView(action(string(R.string.library_import)) { dialog.dismiss(); onImport() },
            LinearLayout.LayoutParams(-2,-2).apply { marginStart=dp(4) })
        header.addView(action(string(R.string.library_done)) { dialog.dismiss() },
            LinearLayout.LayoutParams(-2,-2).apply { marginStart=dp(4) })
        root.addView(header,LinearLayout.LayoutParams(-1,dp(40)))
        root.addView(scroll,LinearLayout.LayoutParams(-1,dp(100)).apply { topMargin=dp(4) })
        root.addView(foot,LinearLayout.LayoutParams(-1,dp(40)))
        refreshTabs()
        renderShelf()

        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setGravity(Gravity.BOTTOM or Gravity.LEFT)
            setDecorFitsSystemWindows(false)
        }
        dialog.setOnKeyListener { _, key, _ -> key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT) }
        return dialog
    }

    fun position(dialog: Dialog, activity: Activity) {
        val finder=activity.findViewById<View>(R.id.viewfinder)
        val width=finder.width.takeIf { it>0 } ?: (activity.window.decorView.width*.75f).toInt()
        dialog.window?.apply {
            setLayout(width,WindowManager.LayoutParams.WRAP_CONTENT)
            insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    /** Decorative canister label colors identify looks; they are not simulated sample photos. */
    private class CanisterView(context: Context, film: FilmSimulation, base: Int?, private val favorite: Boolean) : View(context) {
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface=Typeface.create("sans-serif-condensed",Typeface.BOLD)
        }
        private val band=when(film) {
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
            FilmSimulation.CUSTOM -> when(base) { 1,2 -> 0xffb5b3ac; 3 -> 0xffb1bc91; 4 -> 0xffbc967e; else -> 0xffaa8dc3 }
        }.toInt()
        private val mark=when(film) {
            FilmSimulation.STANDARD -> "STD"
            FilmSimulation.SOFT_PORTRAIT -> "SOFT"
            FilmSimulation.GOLDEN_MEMORY -> "GOLD"
            FilmSimulation.DOCUMENTARY -> "DOC"
            FilmSimulation.VIVID_SLIDE -> "SLIDE"
            FilmSimulation.CINEMA_NIGHT -> "NIGHT"
            FilmSimulation.SILVER_FADE -> "FADE"
            FilmSimulation.MONO_CLASSIC -> "B&W"
            FilmSimulation.MONO_CONTRAST -> "B&W+"
            FilmSimulation.NEGATIVE_PASTEL -> "PASTEL"
            FilmSimulation.CINEMA_SOFT -> "CINE"
            FilmSimulation.CUSTOM -> "RECIPE"
        }
        var loaded=false
            set(value) { if(field!=value) { field=value; invalidate() } }

        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            val scale=minOf(width/100f,height/64f)
            c.save()
            c.translate((width-100f*scale)/2,(height-64f*scale)/2)
            c.scale(scale,scale)
            fun rect(l: Float,t: Float,r: Float,b: Float,color: Int,radius: Float=0f) {
                paint.color=color
                c.drawRoundRect(l,t,r,b,radius,radius,paint)
            }
            // A stock cassette, metal rim and printed paper wrap, in a unique flat illustration.
            if(loaded) {
                rect(57f,24f,91f,49f,0xffa67b42.toInt(),2f)
                for(x in 62..86 step 6) {
                    rect(x.toFloat(),26f,x+3f,29f,dark)
                    rect(x.toFloat(),44f,x+3f,47f,dark)
                }
            }
            rect(29f,7f,70f,59f,0xff0e1010.toInt(),6f)
            rect(31f,10f,68f,55f,band,3f)
            rect(29f,7f,70f,15f,0xff777870.toInt(),3f)
            rect(29f,51f,70f,59f,0xff777870.toInt(),3f)
            rect(44f,3f,55f,9f,0xffa6a59b.toInt(),2f)
            rect(31f,19f,68f,22f,0xff25241f.toInt())
            rect(31f,43f,68f,46f,0xff25241f.toInt())
            paint.color=0xff20201d.toInt()
            paint.textAlign=Paint.Align.CENTER; paint.textSize=10f
            c.drawText(mark,49.5f,36f,paint)
            if(favorite) {
                paint.color=amber; paint.textSize=14f
                c.drawText("★",18f,16f,paint)
            }
            c.restore()
        }
    }
}
