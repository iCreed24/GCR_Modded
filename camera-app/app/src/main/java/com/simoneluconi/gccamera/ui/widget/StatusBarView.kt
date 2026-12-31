package com.simoneluconi.gccamera.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.os.SystemClock
import kotlin.math.roundToInt
import java.util.Locale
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
    var finderColor=0xFFB9D99A.toInt()
        set(v) { if(field!=v) { field=v; invalidate() } }
    var finderFocus=ViewfinderOverlayView.Af.NONE
        set(v) { if(field!=v) { field=v; invalidate() } }
    var rollCount=""
    var rollStatus=""
    var finderLeftInset=0f
    var finderRightInset=0f
    private var focal=""
    private var lastZoom=-1
    private var zoomFraction=0f
    private var zoomUntil=0L
    private var exposureUntil=0L
    private var exposure=""
    private var nonzeroComp=false
    private var manualMeter=false
    private var lastMeter:Float?=null
    private var lastEstimated=false
    private var shutterReadout=""
    private var apertureReadout=""

    fun setFinderZoom(step:Int,max:Int,mm:Double) {
        val moved=lastZoom>=0 && step!=lastZoom
        val label=mm.roundToInt().toString()
        if(moved) {
            zoomUntil=SystemClock.uptimeMillis()+1800
            postInvalidateDelayed(1850)
        }
        val changed=lastZoom!=step || focal!=label
        lastZoom=step; focal=label
        zoomFraction=if(max>0) (step.toFloat()/max).coerceIn(0f,1f) else 0f
        if(changed) invalidate()
    }

    fun markExposureChange() {
        exposureUntil=SystemClock.uptimeMillis()+1800
        invalidate()
        postInvalidateDelayed(1850)
    }

    fun setFinderExposure(ev:Float?,estimated:Boolean,manual:Boolean) {
        val snapped=ev?.takeIf { it.isFinite() }?.let { (it*3).roundToInt()/3f }
        if(snapped==lastMeter && estimated==lastEstimated && manual==manualMeter && exposure.isNotEmpty()) return
        lastMeter=snapped;lastEstimated=estimated
        val label=when {
            snapped==null -> "—"
            snapped < -3f -> "<−3"
            snapped > 3f -> ">+3"
            else -> (if(estimated) "≈" else "")+String.format(Locale.ROOT,"%+.1f",snapped)
        }
        val comp=!manual && snapped!=null && snapped!=0f
        if(label!=exposure || manual!=manualMeter || comp!=nonzeroComp) {
            exposure=label; manualMeter=manual; nonzeroComp=comp
            if(optical) invalidate()
        }
    }

    fun setFinderReadouts(shutter:String,aperture:String) {
        if(shutter!=shutterReadout || aperture!=apertureReadout) {
            shutterReadout=shutter; apertureReadout=aperture
            if(optical && (finderFocus!=ViewfinderOverlayView.Af.NONE || SystemClock.uptimeMillis()<exposureUntil)) invalidate()
        }
    }

    private val finderText=textPaint(10f,R.color.slr_ink,true).apply { typeface=android.graphics.Typeface.MONOSPACE }
    private val finderDigits=Paint(Paint.ANTI_ALIAS_FLAG)
    private val finderMark=Paint(Paint.ANTI_ALIAS_FLAG)
    private val finderWarning=textPaint(10f,R.color.slr_ink,true).apply { color=0xFFFF9A79.toInt() }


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
        if(optical) { drawOptical(c); return }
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
        if(minimal && !storageMissing && rollCount.isNotEmpty()) drawRight(c,"$rollStatus $rollCount",r,base,text)
        if((!minimal || storageMissing) && fits(storage,storagePaint)) r=drawRight(c,storage,r,base,storagePaint)-gap
        if(!minimal && format.isNotEmpty() && fits(format,text)) r=drawRight(c,format,r,base,text)-gap
        if(!minimal && ois && fits("OIS",text)) r=drawRight(c,"OIS",r,base,text)-gap
        if(!minimal && gps!=Gps.OFF) {
            val p=if(gps==Gps.FIX)text else muted
            if(fits("GPS",p)) r=drawRight(c,"GPS",r,base,p)-gap
        }
        if(!minimal && !optical && wifi && fits("Wi-Fi",text)) r=drawRight(c,"Wi-Fi",r,base,text)-gap
        if(film.isNotEmpty() && fits(film,text)) drawRight(c,film,r,base,text)
    }

    private fun drawOptical(c:Canvas) {
        val w=width.toFloat(); val h=height.toFloat(); val cy=h/2
        c.drawRect(0f,0f,w,h,bg)
        finderText.color=finderColor
        finderDigits.color=finderColor
        finderMark.color=finderColor
        finderMark.style=Paint.Style.FILL
        val gap=dp(7f)
        var x=maxOf(dp(6f),finderLeftInset)
        var right=w-maxOf(dp(6f),finderRightInset)
        val base=centreBaseline(finderText,cy)
        val now=SystemClock.uptimeMillis()
        fun rightText(s:String,p:Paint) {
            val size=p.measureText(s)
            if(s.isNotEmpty() && right-size>=x) {
                c.drawText(s,right-size,base,p)
                right-=size+gap
            }
        }
        // Warnings win over discretionary readouts when the rail is crowded.
        if(storageMissing) rightText(storageLabel.ifEmpty { "NO SD" },finderWarning)
        else if(shotsLeft==0) rightText("LOW SPACE",finderWarning)
        if(batteryPct in 0..15) rightText("BAT $batteryPct%",finderWarning)
        if(rollStatus.isNotEmpty()) rightText(rollStatus,finderWarning)
        val counter=rollCount.ifEmpty { if(shotsLeft>0 && !storageMissing) shotsLeft.toString() else "" }
        if(counter.isNotEmpty()) {
            val marker=if(rollCount.isEmpty()) "EXP~" else ""
            val room=maxOf(dp(24f),counter.length*dp(8f))
            if(right-room-finderText.measureText(marker)-gap>=x) {
                if(!LcdDigits.draw(c,counter,right,cy,room,dp(14f),finderDigits)) rightText(counter,finderText)
                else right-=room+gap
                if(marker.isNotEmpty()) rightText(marker,finderText)
            }
        }
        fun leftText(s:String,p:Paint=finderText):Boolean {
            val size=p.measureText(s)
            if(s.isEmpty() || x+size>right) return false
            c.drawText(s,x,base,p);x+=size+gap
            return true
        }
        when(finderFocus) {
            ViewfinderOverlayView.Af.OK -> if(x+dp(8f)<=right) { c.drawCircle(x+dp(4f),cy,dp(3f),finderMark);x+=dp(8f)+gap }
            ViewfinderOverlayView.Af.FOCUSING -> leftText("AF")
            ViewfinderOverlayView.Af.FAILED -> leftText("AF!",finderWarning)
            else -> Unit
        }
        if(focal.isNotEmpty()) {
            val room=maxOf(dp(20f),focal.length*dp(8f))
            if(x+room+dp(15f)<=right) {
                if(LcdDigits.draw(c,focal,x+room,cy,room,dp(14f),finderDigits)) {
                    x+=room
                    leftText("mm")
                } else leftText("${focal}mm")
            }
        }
        if(now<zoomUntil && right-x>=dp(36f)) {
            val span=minOf(dp(74f),right-x)
            finderMark.strokeWidth=dp(1f)
            for(i in 0..10) {
                val tx=x+dp(2f)+(span-dp(4f))*i/10
                c.drawLine(tx,cy+dp(5f),tx,cy+dp(if(i%5==0) -2f else 1f),finderMark)
            }
            val pos=x+dp(2f)+(span-dp(4f))*zoomFraction
            c.drawRect(pos-dp(1f),cy-dp(6f),pos+dp(1f),cy+dp(6f),finderMark)
            return
        }
        if(nonzeroComp || now<exposureUntil || (manualMeter && finderFocus!=ViewfinderOverlayView.Af.NONE)) {
            val room=maxOf(dp(24f),exposure.length*dp(8f))
            if(x+finderText.measureText("EV")+gap+room<=right && leftText("EV")) {
                if(LcdDigits.draw(c,exposure,x+room,cy,room,dp(14f),finderDigits)) x+=room+gap
                else leftText(exposure)
            }
        }
        // During focusing or adjustment, show real exposure readouts if there is room.
        if(finderFocus!=ViewfinderOverlayView.Af.NONE || now<exposureUntil) {
            leftText(shutterReadout)
            leftText(apertureReadout)
        }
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
