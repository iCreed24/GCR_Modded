package com.simoneluconi.gccamera.ui.widget

import android.graphics.drawable.GradientDrawable

/** A single high-contrast, reflective-display-inspired palette for the shooting register. */
enum class InstrumentPalette(
    val surface: Int, val ink: Int, val muted: Int, val rule: Int, val selection: Int
) {
    OLIVE(0xFFA5AE8D.toInt(), 0xFF20291E.toInt(), 0xFF35442C.toInt(), 0xFF758267.toInt(), 0xFF919D78.toInt()),
    AMBER(0xFFE8BE80.toInt(), 0xFF352714.toInt(), 0xFF58401F.toInt(), 0xFFB08B52.toInt(), 0xFFD5A765.toInt());

    fun bezel(strokePx: Int) = GradientDrawable().apply {
        setColor(surface)
        setStroke(strokePx.coerceAtLeast(1), 0xFF151914.toInt())
    }
}
