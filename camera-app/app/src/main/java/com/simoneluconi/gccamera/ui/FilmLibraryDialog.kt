package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.view.Window
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.camera.FilmSimulation
import com.simoneluconi.gccamera.camera.NamedFilmRecipe

/** Native views built only while the library is open; no work on the live frame path. */
internal object FilmLibraryDialog {
    private val ink = Color.rgb(239,235,226)
    private val muted = Color.rgb(160,159,152)
    private val amber = Color.rgb(236,180,100)
    private val surface = Color.rgb(29,32,35)
    private val edge = Color.rgb(55,58,60)

    fun create(activity: Activity, saved: List<NamedFilmRecipe>, builtIns: List<FilmSimulation>,
               selectedFilm: FilmSimulation, selectedId: String?, label: (FilmSimulation) -> String,
               baseLabel: (Int) -> String, onSelect: (NamedFilmRecipe) -> Unit,
               onPreset: (FilmSimulation) -> Unit, onManage: (NamedFilmRecipe) -> Unit,
               onNew: () -> Unit, onImport: () -> Unit): Dialog {
        fun dp(n: Int) = (n*activity.resources.displayMetrics.density).toInt()
        fun shape(color: Int, border: Int = edge, radius: Int = 8) = GradientDrawable().apply {
            setColor(color); cornerRadius=dp(radius).toFloat(); setStroke(dp(1).coerceAtLeast(1),border)
        }
        fun txt(s: String, size: Float, color: Int = ink, bold: Boolean = false) = TextView(activity).apply {
            text=s; textSize=size; setTextColor(color)
            typeface=Typeface.create("sans-serif",if (bold) Typeface.BOLD else Typeface.NORMAL)
            gravity=Gravity.CENTER_VERTICAL
            includeFontPadding=false
        }
        val dialog=Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL; setPadding(dp(14),dp(12),dp(14),dp(12))
            background=shape(Color.rgb(19,21,23),edge,14)
        }
        fun action(s: String, primary: Boolean=false, click: () -> Unit) = txt(s,13f,if(primary) Color.rgb(32,26,18) else ink,true).apply {
            gravity=Gravity.CENTER; minHeight=dp(42); setPadding(dp(12),0,dp(12),0)
            background=RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(if(primary) amber else surface,if(primary) amber else edge),null)
            setOnClickListener { click() }
        }
        val header=LinearLayout(activity).apply { gravity=Gravity.CENTER_VERTICAL; orientation=LinearLayout.HORIZONTAL }
        val heading=txt(activity.getString(R.string.library_title),20f,ink,true)
        header.addView(heading,LinearLayout.LayoutParams(0,dp(44),1f))
        header.addView(action(activity.getString(R.string.library_import)) { dialog.dismiss(); onImport() })
        header.addView(action(activity.getString(R.string.library_new),true) { dialog.dismiss(); onNew() },
            LinearLayout.LayoutParams(-2,-2).apply { marginStart=dp(6) })
        val close=action("×") { dialog.dismiss() }.apply { contentDescription=activity.getString(android.R.string.cancel) }
        header.addView(close,LinearLayout.LayoutParams(dp(42),dp(42)).apply { marginStart=dp(6) })
        root.addView(header)
        val columns=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL }
        fun column(title: String): LinearLayout {
            val outer=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(4),dp(10),dp(4),0) }
            outer.addView(txt(title,12f,amber,true).apply { letterSpacing=.06f },LinearLayout.LayoutParams(-1,dp(28)))
            val list=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
            outer.addView(ScrollView(activity).apply { isFillViewport=false; addView(list) },LinearLayout.LayoutParams(-1,0,1f))
            columns.addView(outer,LinearLayout.LayoutParams(0,-1,1f))
            return list
        }
        val personal=column(activity.getString(R.string.library_saved))
        val presets=column(activity.getString(R.string.library_presets))
        fun row(container: LinearLayout, name: String, detail: String?, active: Boolean, favorite: Boolean,
                select: () -> Unit, manage: (() -> Unit)? = null) {
            val line=LinearLayout(activity).apply {
                orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL
                background=shape(if (active) Color.rgb(55,45,32) else surface,if(active) amber else edge)
                setPadding(dp(10),dp(5),dp(5),dp(5))
            }
            val content=LinearLayout(activity).apply {
                orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL; minimumHeight=dp(40)
                setOnClickListener { select() }
            }
            content.addView(txt((if(favorite) "★  " else "")+name,14f,if(active) amber else ink,true).apply {
                maxLines=1; ellipsize=TextUtils.TruncateAt.END
            })
            if(detail!=null) content.addView(txt(detail,11f,muted).apply { maxLines=1; ellipsize=TextUtils.TruncateAt.END })
            line.addView(content,LinearLayout.LayoutParams(0,-2,1f))
            if(active) line.addView(txt("✓",15f,amber,true).apply { gravity=Gravity.CENTER },LinearLayout.LayoutParams(dp(22),dp(40)))
            if(manage!=null) line.addView(txt("⋯",22f,ink,true).apply {
                gravity=Gravity.CENTER; contentDescription=activity.getString(R.string.library_manage,name)
                setOnClickListener { manage() }
            },LinearLayout.LayoutParams(dp(42),dp(42)))
            container.addView(line,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(5) })
        }
        if(saved.isEmpty()) personal.addView(txt(activity.getString(R.string.library_empty),13f,muted).apply { setPadding(dp(8),dp(12),dp(8),dp(12)) })
        saved.forEach { entry ->
            row(personal,entry.name,baseLabel(entry.recipe.base),selectedFilm==FilmSimulation.CUSTOM && selectedId==entry.id,entry.favorite,
                { dialog.dismiss(); onSelect(entry) },{ dialog.dismiss(); onManage(entry) })
        }
        builtIns.forEach { film ->
            row(presets,label(film),null,selectedFilm==film,false,{ dialog.dismiss(); onPreset(film) })
        }
        root.addView(columns,LinearLayout.LayoutParams(-1,0,1f))
        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnKeyListener { _, key, _ -> key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT) }
        return dialog
    }

    fun position(dialog: Dialog, activity: Activity) {
        val width=activity.window.decorView.width
        val height=activity.window.decorView.height
        dialog.window?.setLayout((width*.88).toInt(),(height*.92).toInt())
    }
}
