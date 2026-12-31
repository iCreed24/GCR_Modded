package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.AlertDialog
import android.view.ContextThemeWrapper
import android.widget.EditText
import android.text.InputFilter
import android.graphics.Typeface
import android.view.inputmethod.EditorInfo
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.camera.FilmRecipe
import com.simoneluconi.gccamera.camera.FilmLutCatalog

/** A compact landscape side panel: the other half of the viewfinder stays visible. */
internal object RecipeEditor {
    fun create(
        activity: Activity, initial: FilmRecipe, initialName: String, baseLabels: List<String>, kelvins: List<Int>,
        onChange: (FilmRecipe) -> Unit, onApply: (String, FilmRecipe) -> Boolean,
    ): AlertDialog {
        val themed = ContextThemeWrapper(activity, R.style.Theme_GcCamera_FilmDialog)
        val dp = activity.resources.displayMetrics.density
        fun px(n:Int)=(n*dp).toInt()
        val root=LinearLayout(themed).apply {orientation=LinearLayout.VERTICAL}
        val tabBar=LinearLayout(themed).apply {
            orientation=LinearLayout.HORIZONTAL
            setPadding(px(5),px(4),px(5),px(4))
        }
        val body=LinearLayout(themed).apply {orientation=LinearLayout.VERTICAL}
        val pages=List(4) {LinearLayout(themed).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(px(10),px(3),px(10),px(8))
            body.addView(this,LinearLayout.LayoutParams(-1,-2))
        }}
        val setup=pages[0]
        val scroll=ScrollView(themed).apply {addView(body);isVerticalScrollBarEnabled=true}
        val tabs=mutableListOf<TextView>()
        fun selectPage(index:Int) {
            pages.forEachIndexed {i,page->page.visibility=if(i==index)View.VISIBLE else View.GONE}
            tabs.forEachIndexed {i,tab->
                tab.isSelected=i==index
                tab.setTextColor(themed.getColor(if(i==index)R.color.slr_amber else R.color.slr_ink))
            }
            scroll.scrollTo(0,0)
            scroll.post {scroll.scrollTo(0,0)}
        }
        val titles=intArrayOf(R.string.recipe_page_setup,R.string.recipe_page_tone,R.string.recipe_page_color,R.string.recipe_page_texture)
        titles.forEachIndexed {index,id->
            val tab=TextView(themed).apply {
                setText(id);textSize=12f;gravity=Gravity.CENTER
                typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
                setBackgroundResource(R.drawable.camera_nav_button)
                isFocusable=true
                setOnClickListener {selectPage(index)}
            }
            tabs.add(tab)
            tabBar.addView(tab,LinearLayout.LayoutParams(0,px(38),1f))
        }
        root.addView(tabBar,LinearLayout.LayoutParams(-1,-2))
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        fun text(parent:LinearLayout,id:Int) = TextView(themed).apply {
            setText(id); textSize=12f; typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
            setTextColor(themed.getColor(R.color.slr_ink))
            setPadding(0,px(5),0,0); parent.addView(this,LinearLayout.LayoutParams(-1,-2))
        }
        text(setup,R.string.library_name)
        val name = EditText(themed).apply {
            setSingleLine(true); filters=arrayOf(InputFilter.LengthFilter(40))
            imeOptions=EditorInfo.IME_ACTION_DONE; setText(initialName); textSize=15f
            setBackgroundResource(R.drawable.camera_input_frame)
        }
        setup.addView(name)
        text(setup,R.string.recipe_base)
        // A single anchored register for both long lists. Keep the finder visible.
        fun selector()=TextView(themed).apply {
            typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
            gravity=Gravity.CENTER_VERTICAL
            setTextColor(themed.getColor(R.color.slr_amber))
            textSize=14f;minHeight=px(46);isFocusable=true
            setBackgroundResource(R.drawable.camera_input_frame)
        }
        val base=selector()
        setup.addView(base)
        val selectedKelvinIndex=kelvins.indexOf(initial.kelvin).coerceAtLeast(0)
        val wb=selector()
        val wbLabels=kelvins.map {if(it==0)activity.getString(R.string.recipe_wb_follow)
            else activity.getString(R.string.wb_fixed_kelvin,it)}
        if (kelvins.size > 1) {
            text(setup,R.string.recipe_wb)
            setup.addView(wb)
        }
        text(setup,R.string.recipe_hint).apply {setTextColor(themed.getColor(R.color.slr_muted))}
        val labels = intArrayOf(R.string.recipe_contrast, R.string.recipe_saturation,
            R.string.recipe_warmth, R.string.recipe_tint, R.string.recipe_shadows,
            R.string.recipe_highlights, R.string.recipe_grain, R.string.recipe_organic,
            R.string.recipe_halation, R.string.recipe_bloom, R.string.recipe_softness, R.string.recipe_vignette)
        val values = initial.nativeValues()
        val sliders = mutableListOf<SeekBar>()
        val captions = mutableListOf<TextView>()
        var current = initial
        var selectedBase = initial.base
        var selectedKelvin = kelvins[selectedKelvinIndex]
        fun publish() {
            base.text="›  ${baseLabels[selectedBase]}"
            wb.text="›  ${wbLabels[kelvins.indexOf(selectedKelvin)]}"
            val recipe = FilmRecipe(selectedBase,
                sliders[0].progress-4, sliders[1].progress-4, sliders[2].progress-4,
                sliders[3].progress-4, sliders[4].progress-4, sliders[5].progress-4,
                sliders[6].progress, selectedKelvin, sliders[7].progress, sliders[8].progress,
                sliders[9].progress, sliders[10].progress, sliders[11].progress)
            val mono = FilmLutCatalog.isMono(recipe.base)
            for (i in labels.indices) {
                val level = if (i >= 6) sliders[i].progress else sliders[i].progress-4
                captions[i].text = activity.getString(R.string.recipe_level,
                    activity.getString(labels[i]), if (i == 7) activity.getString(if (level == 1) R.string.recipe_grain_organic else R.string.recipe_grain_legacy) else if (i < 6 && level > 0) "+$level" else level.toString())
                sliders[i].isEnabled = !mono || i !in 1..3
                captions[i].alpha = if (sliders[i].isEnabled) 1f else 0.45f
            }
            if (recipe != current) {
                current = recipe
                onChange(recipe)
            }
        }
        for (i in labels.indices) {
            // Keep index order intact for the existing native recipe mapping.
            val page=when(i) {0,4,5->pages[1];1,2,3->pages[2];else->pages[3]}
            captions += text(page,labels[i]).apply {
                typeface=Typeface.MONOSPACE
                setTextColor(themed.getColor(R.color.slr_amber))
            }
            val slider = SeekBar(themed).apply {
                max = when { i < 6 -> 8; i == 7 -> 1; else -> 4 }
                thumb=themed.getDrawable(R.drawable.camera_scale_thumb)
                tickMark=themed.getDrawable(R.drawable.camera_scale_tick)
                thumbTintList=null
                tickMarkTintList=null
                progressTintList=android.content.res.ColorStateList.valueOf(themed.getColor(R.color.slr_amber))
                progressBackgroundTintList=android.content.res.ColorStateList.valueOf(themed.getColor(R.color.slr_border))
                progress = values[i+1] + if (i >= 6) 0 else 4
                contentDescription = activity.getString(labels[i])
            }
            sliders += slider
            page.addView(slider,LinearLayout.LayoutParams(-1,px(42)))
            slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) publish()
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        fun choices(anchor:TextView,items:List<String>,selected:()->Int,choose:(Int)->Unit) {
            anchor.setOnClickListener {
                val popup=android.widget.ListPopupWindow(themed)
                popup.anchorView=anchor
                popup.width=anchor.width
                popup.isModal=true
                popup.setBackgroundDrawable(themed.getDrawable(R.drawable.camera_input_frame))
                popup.setAdapter(ArrayAdapter(themed,R.layout.camera_menu_choice,android.R.id.text1,
                    items.mapIndexed { i,title->if(i==selected())"●  $title" else "     $title" }))
                popup.setOnItemClickListener {_,_,index,_->
                    popup.dismiss()
                    choose(index)
                    publish()
                }
                val close=object:View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v:View) {}
                    override fun onViewDetachedFromWindow(v:View) {popup.dismiss()}
                }
                anchor.addOnAttachStateChangeListener(close)
                popup.setOnDismissListener {anchor.removeOnAttachStateChangeListener(close)}
                popup.show()
                popup.setSelection(selected())
            }
        }
        choices(base,baseLabels,{selectedBase}) {selectedBase=it}
        choices(wb,wbLabels,{kelvins.indexOf(selectedKelvin)}) {selectedKelvin=kelvins[it]}
        publish()
        selectPage(1) // Adjustments first; name, stock and WB remain on Setup.
        val dialog = CameraMenu(themed)
            .setTitle(R.string.film_custom)
            .setView(root)
            .setPositiveButton(R.string.library_save, null)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.recipe_reset, null)
            .create()
        dialog.setOnShowListener {
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                publish()
                if (onApply(name.text.toString(),current)) dialog.dismiss()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                selectedBase = 0
                selectedKelvin = 0
                sliders.forEachIndexed { i, slider -> slider.progress = if (i>=6) 0 else 4 }
                publish()
            }
        }
        // Editing is a draft, not a shooting mode. Consume physical camera/zoom keys here.
        dialog.setOnKeyListener { _, key, _ ->
            key in listOf(KeyEvent.KEYCODE_CAMERA, KeyEvent.KEYCODE_FOCUS,
                KeyEvent.KEYCODE_ZOOM_IN, KeyEvent.KEYCODE_ZOOM_OUT)
        }
        return dialog
    }

    fun position(dialog: AlertDialog, activity: Activity) {
        dialog.window?.apply {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setGravity(Gravity.END or Gravity.CENTER_VERTICAL)
            val width = activity.window.decorView.width.takeIf { it > 0 }
                ?: activity.resources.displayMetrics.widthPixels
            setLayout((width * 0.53).toInt(), WindowManager.LayoutParams.MATCH_PARENT)
        }
    }
}
