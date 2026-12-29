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
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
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
        val body = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12*dp).toInt(), 0, (12*dp).toInt(), (8*dp).toInt())
        }
        fun text(id: Int) = TextView(themed).apply {
            setText(id); textSize=12f; typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL); setTextColor(themed.getColor(R.color.slr_ink))
            setPadding(0,(6*dp).toInt(),0,0); body.addView(this)
        }
        text(R.string.library_name)
        val name = EditText(themed).apply {
            setSingleLine(true); filters=arrayOf(InputFilter.LengthFilter(40))
            imeOptions=EditorInfo.IME_ACTION_DONE; setText(initialName); textSize=15f
            setBackgroundResource(R.drawable.camera_input_frame)
        }
        body.addView(name)
        text(R.string.recipe_base)
        val base = Spinner(themed).apply {
            adapter = ArrayAdapter(themed,R.layout.camera_menu_choice,android.R.id.text1,baseLabels).apply {setDropDownViewResource(R.layout.camera_menu_choice)}
            setSelection(initial.base)
        }
        body.addView(base)
        val selectedKelvinIndex = kelvins.indexOf(initial.kelvin).coerceAtLeast(0)
        val wb = Spinner(themed).apply {
            adapter = ArrayAdapter(themed,R.layout.camera_menu_choice,android.R.id.text1,
                kelvins.map { if (it == 0) activity.getString(R.string.recipe_wb_follow) else activity.getString(R.string.wb_fixed_kelvin, it) }).apply {setDropDownViewResource(R.layout.camera_menu_choice)}
            setSelection(selectedKelvinIndex)
        }
        if (kelvins.size > 1) {
            text(R.string.recipe_wb)
            body.addView(wb)
        }
        text(R.string.recipe_hint)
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
            captions += text(labels[i])
            val slider = SeekBar(themed).apply {
                max = when { i < 6 -> 8; i == 7 -> 1; else -> 4 }
                thumb=themed.getDrawable(R.drawable.camera_scale_thumb)
                tickMark=themed.getDrawable(R.drawable.camera_scale_tick)
                thumbTintList=null
                tickMarkTintList=null
                progress = values[i+1] + if (i >= 6) 0 else 4
                contentDescription = activity.getString(labels[i])
            }
            sliders += slider
            body.addView(slider)
            slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) publish()
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }
        base.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) { selectedBase = position.coerceIn(0,baseLabels.lastIndex); publish() }
            override fun onNothingSelected(parent: AdapterView<*>) = Unit
        }
        wb.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                selectedKelvin = kelvins.getOrElse(position) { 0 }
                publish()
            }
            override fun onNothingSelected(parent: AdapterView<*>) = Unit
        }
        // Initialize captions without relying on spinner layout.
        publish()
        val scroll = ScrollView(themed).apply { addView(body) }
        val dialog = CameraMenu(themed)
            .setTitle(R.string.film_custom)
            .setView(scroll)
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
                base.setSelection(0)
                wb.setSelection(0)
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
