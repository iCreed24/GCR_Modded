package com.simoneluconi.gccamera.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.simoneluconi.gccamera.R

/**
 * The app's own status bar (the system bars are hidden, and later the app is the launcher):
 * battery, clock, storage and shots left, GPS, Wi-Fi, stabilizer and file format.
 */
class StatusBarView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    enum class Gps { OFF, SEARCHING, FIX }

    var batteryPct = -1
    var charging = false
    var time = ""
    var storageLabel = ""
    var storageMissing = false
    var shotsLeft = -1
    var gps = Gps.OFF
    var wifi = false
    var ois = false
    var format = ""
    var film = ""
    var minimal=false
    var optical=true

    private val bg = fillPaint(R.color.slr_recess)
    private val text = textPaint(10f, R.color.slr_ink, true).apply { typeface=android.graphics.Typeface.MONOSPACE }
    private val muted = textPaint(10f, R.color.slr_muted)
    private val warn = textPaint(10f, R.color.error, true)
    private val batteryLow = fillPaint(R.color.error)
    private val batteryFill = fillPaint(R.color.slr_ink)
    private val batteryCharge = fillPaint(R.color.slr_amber)
    private val batteryOutline = strokePaint(R.color.slr_ink, 1.2f)
    private val boltFill = fillPaint(R.color.slr_body)
    private val boltEdge = strokePaint(R.color.slr_ink, 1.5f).apply { strokeJoin = Paint.Join.ROUND }
    private val bolt = Path()
    private val rect = RectF()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawRect(0f, 0f, w, h, bg)
        val cy = h / 2
        val base = centreBaseline(text, cy)
        val gap = dp(9f)

        // Left: battery and clock
        var x = dp(10f)
        if (batteryPct >= 0) {
            val bw = dp(15f)
            val bh = dp(8f)
            rect.set(x, cy - bh / 2, x + bw, cy + bh / 2)
            c.drawRect(rect, batteryOutline)
            c.drawRect(x + bw, cy - bh / 4, x + bw + dp(2f), cy + bh / 4, batteryFill)
            val inner = dp(2f)
            val fillW = (bw - 2 * inner) * batteryPct / 100f
            val p = when {
                charging -> batteryCharge
                batteryPct <= 15 -> batteryLow
                else -> batteryFill
            }
            c.drawRect(x + inner, cy - bh / 2 + inner, x + inner + fillW, cy + bh / 2 - inner, p)
            if (charging) drawBolt(c, x + bw / 2, cy, bh)
            x += bw + dp(6f)
            val pct = "$batteryPct%"
            c.drawText(pct, x, base, if (batteryPct <= 15 && !charging) warn else text)
            x += text.measureText(pct) + gap
        }
        val showClock = !minimal && !optical
        if(showClock) c.drawText(time, x, base, text)
        val leftEnd = x + if(showClock) text.measureText(time) + gap else 0f

        // Right, from the edge inwards: storage, GPS, Wi-Fi, OIS, format. One rule for all:
        // shown in full colour when on, grey only while still pending (GPS without a fix),
        // red when wrong, absent when off
        var r = w - dp(8f)
        fun fits(s: String,p: Paint) = r-p.measureText(s)>=leftEnd
        val storage=storageText()
        val storagePaint=if(storageMissing)warn else text
        if(fits(storage,storagePaint)) r=drawRight(c,storage,r,base,storagePaint)-gap
        if(format.isNotEmpty() && fits(format,text)) r=drawRight(c,format,r,base,text)-gap
        if(!minimal && ois && fits("OIS",text)) r=drawRight(c,"OIS",r,base,text)-gap
        if(!minimal && gps!=Gps.OFF) {
            val p=if(gps==Gps.FIX)text else muted
            if(fits("GPS",p)) r=drawRight(c,"GPS",r,base,p)-gap
        }
        if(!minimal && !optical && wifi && fits("Wi-Fi",text)) r=drawRight(c,"Wi-Fi",r,base,text)-gap
        if(film.isNotEmpty() && fits(film,text)) drawRight(c,film,r,base,text)
    }

    /** A lightning bolt across the battery, outlined so it reads on the charging fill. */
    private fun drawBolt(c: Canvas, cx: Float, cy: Float, size: Float) {
        val s = size * 0.75f
        bolt.reset()
        bolt.moveTo(cx + s * 0.15f, cy - s)
        bolt.lineTo(cx - s * 0.45f, cy + s * 0.12f)
        bolt.lineTo(cx - s * 0.02f, cy + s * 0.12f)
        bolt.lineTo(cx - s * 0.15f, cy + s)
        bolt.lineTo(cx + s * 0.45f, cy - s * 0.12f)
        bolt.lineTo(cx + s * 0.02f, cy - s * 0.12f)
        bolt.close()
        c.drawPath(bolt, boltEdge)
        c.drawPath(bolt, boltFill)
    }

    private fun storageText() = if (shotsLeft >= 0 && !storageMissing) "$storageLabel  $shotsLeft" else storageLabel

    private fun drawRight(c: Canvas, s: String, right: Float, base: Float, p: Paint): Float {
        val w = p.measureText(s)
        c.drawText(s, right - w, base, p)
        return right - w
    }
}
