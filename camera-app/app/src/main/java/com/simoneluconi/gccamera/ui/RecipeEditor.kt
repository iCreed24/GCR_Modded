package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.AlertDialog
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

/** A compact landscape side panel: the other half of the viewfinder stays visible. */
internal object RecipeEditor {
    fun create(
        activity: Activity, initial: FilmRecipe, baseLabels: List<String>, kelvins: List<Int>,
        onChange: (FilmRecipe) -> Unit, onApply: (FilmRecipe) -> Unit,
    ): AlertDialog {
        val dp = activity.resources.displayMetrics.density
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12*dp).toInt(), 0, (12*dp).toInt(), (8*dp).toInt())
        }
        fun text(id: Int) = TextView(activity).apply { setText(id); body.addView(this) }
        text(R.string.recipe_base)
        val base = Spinner(activity).apply {
            adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, baseLabels)
            setSelection(initial.base)
        }
        body.addView(base)
        val selectedKelvinIndex = kelvins.indexOf(initial.kelvin).coerceAtLeast(0)
        val wb = Spinner(activity).apply {
            adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item,
                kelvins.map { if (it == 0) activity.getString(R.string.recipe_wb_follow) else activity.getString(R.string.wb_fixed_kelvin, it) })
            setSelection(selectedKelvinIndex)
        }
        if (kelvins.size > 1) {
            text(R.string.recipe_wb)
            body.addView(wb)
        }
        text(R.string.recipe_hint)
        val labels = intArrayOf(R.string.recipe_contrast, R.string.recipe_saturation,
            R.string.recipe_warmth, R.string.recipe_tint, R.string.recipe_shadows,
            R.string.recipe_highlights, R.string.recipe_grain)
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
                sliders[6].progress, selectedKelvin)
            val mono = recipe.base in 1..2
            for (i in labels.indices) {
                val level = if (i == 6) sliders[i].progress else sliders[i].progress-4
                captions[i].text = activity.getString(R.string.recipe_level,
                    activity.getString(labels[i]), if (level > 0) "+$level" else level.toString())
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
            val slider = SeekBar(activity).apply {
                max = if (i == 6) 4 else 8
                progress = values[i+1] + if (i == 6) 0 else 4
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
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) { selectedBase = position.coerceIn(0,4); publish() }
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
        val scroll = ScrollView(activity).apply { addView(body) }
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.film_custom)
            .setView(scroll)
            .setPositiveButton(R.string.recipe_apply) { _, _ -> publish(); onApply(current) }
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.recipe_reset, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                selectedBase = 0
                selectedKelvin = 0
                base.setSelection(0)
                wb.setSelection(0)
                sliders.forEachIndexed { i, slider -> slider.progress = if (i==6) 0 else 4 }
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
            setLayout((width * 0.50).toInt(), WindowManager.LayoutParams.MATCH_PARENT)
        }
    }
}
