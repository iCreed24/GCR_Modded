package com.simoneluconi.gccamera.ui.widget

import android.graphics.Canvas
import android.graphics.Paint

/** Original seven-segment exposure glyphs; nonnumeric/localized values use ordinary text.
 * No bitmaps or allocations in the rendering loop. */
internal object LcdDigits {
    // A B C D E F G, clockwise from top, then centre.
    private val masks = intArrayOf(63, 6, 91, 79, 102, 109, 125, 7, 127, 111)
    private fun mask(ch: Char): Int = when(ch) {
        in '0'..'9' -> masks[ch-'0']
        'f', 'F' -> 113
        '-', '−', '—' -> 64
        else -> 0
    }
    private fun supported(ch: Char) = mask(ch)!=0 || ch=='.' || ch==',' || ch=='/' || ch=='"' || ch=='+'
    private fun advance(ch: Char) = when(ch) { '.', ',', '"' -> .29f; '/' -> .44f; else -> .68f }

    fun draw(c: Canvas, text: String, right: Float, centerY: Float, room: Float,
             maxHeight: Float, p: Paint): Boolean {
        if(text.isEmpty() || room<=0f || maxHeight<=0f) return false
        var units=0f
        for(ch in text) {
            if(!supported(ch)) return false
            units+=advance(ch)
        }
        val h=minOf(maxHeight,room/units)
        if(h<7f) return false
        val top=centerY-h/2
        var x=right-units*h
        p.style=Paint.Style.STROKE
        p.strokeCap=Paint.Cap.SQUARE
        p.strokeWidth=h*.085f
        for(ch in text) {
            val l=x+h*.07f; val r=x+h*.52f
            val t=top+h*.07f; val m=top+h*.50f; val b=top+h*.93f
            val mask=mask(ch)
            if(mask and 1 != 0) c.drawLine(l+h*.07f,t,r-h*.07f,t,p)
            if(mask and 2 != 0) c.drawLine(r,t+h*.08f,r,m-h*.08f,p)
            if(mask and 4 != 0) c.drawLine(r,m+h*.08f,r,b-h*.08f,p)
            if(mask and 8 != 0) c.drawLine(l+h*.07f,b,r-h*.07f,b,p)
            if(mask and 16 != 0) c.drawLine(l,m+h*.08f,l,b-h*.08f,p)
            if(mask and 32 != 0) c.drawLine(l,t+h*.08f,l,m-h*.08f,p)
            if(mask and 64 != 0) c.drawLine(l+h*.07f,m,r-h*.07f,m,p)
            when(ch) {
                '+' -> { c.drawLine(l,m,r,m,p); c.drawLine((l+r)/2,m-h*.2f,(l+r)/2,m+h*.2f,p) }
                '.' -> c.drawPoint(x+h*.10f,b,p)
                ',' -> c.drawLine(x+h*.15f,b-h*.09f,x+h*.07f,b,p)
                '/' -> c.drawLine(x+h*.08f,b,x+h*.34f,t,p)
                '"' -> {
                    c.drawLine(x+h*.06f,t,x+h*.06f,t+h*.19f,p)
                    c.drawLine(x+h*.20f,t,x+h*.20f,t+h*.19f,p)
                }
            }
            x+=advance(ch)*h
        }
        return true
    }
}
