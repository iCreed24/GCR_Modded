package com.simoneluconi.gccamera.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.simoneluconi.gccamera.R
import java.util.Locale
import kotlin.math.abs

/** One line of the exposure register. Tap to select the shared wheel, or drag to step directly. */
class ValueRowView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private var engravedLabel=""
    var label=""
        set(v) { if(field!=v) { field=v; engravedLabel=v.uppercase(Locale.ROOT); describe(); invalidate() } }
    var value=""
        set(v) { if(field!=v) { field=v; describe(); invalidate() } }
    var active=true
        set(v) { if(field!=v) { field=v; isEnabled=v; describe(); invalidate() } }
    var wheelSelected=false
        set(v) { if(field!=v) { field=v; isSelected=v; invalidate() } }
    var onStep: ((Int)->Unit)?=null
    var onSelect: (()->Unit)?=null
    var contentRotation=0f
        set(v) { if(field!=v) { field=v; invalidate() } }

    private val highlight=fillPaint(R.color.slr_control)
    private val line=strokePaint(R.color.slr_border,1f)
    private val index=fillPaint(R.color.slr_amber)
    private val title=textPaint(10f,R.color.slr_muted,true)
    private val titleActive=textPaint(10f,R.color.slr_amber,true)
    private val digits=textPaint(17f,R.color.slr_ink,true,Paint.Align.RIGHT).apply { typeface=Typeface.MONOSPACE }
    private val selectedDigits=textPaint(18f,R.color.slr_amber,true,Paint.Align.RIGHT).apply { typeface=Typeface.MONOSPACE }
    private val digitsAuto=textPaint(17f,R.color.slr_ink,false,Paint.Align.RIGHT).apply { typeface=Typeface.MONOSPACE }
    private val segments=Paint(Paint.ANTI_ALIAS_FLAG)
    var lcdPalette=InstrumentPalette.OLIVE
        set(v) { field=v; applyPalette(); invalidate() }

    init { applyPalette() }
    private fun applyPalette() {
        highlight.color=lcdPalette.selection
        line.color=lcdPalette.rule
        index.color=lcdPalette.ink
        title.color=lcdPalette.muted
        titleActive.color=lcdPalette.ink
        digits.color=lcdPalette.ink
        selectedDigits.color=lcdPalette.ink
        digitsAuto.color=lcdPalette.ink
        segments.color=lcdPalette.ink
    }
    private var downX=0f
    private var lastX=0f
    private var stepped=false
    private var dragging=false

    private fun describe() {
        contentDescription=context.getString(R.string.wheel_description,label,value)
    }

    override fun onDraw(c: Canvas) {
        val w=width.toFloat(); val h=height.toFloat()
        if(wheelSelected || dragging) c.drawRect(0f,0f,w,h,highlight)
        c.drawLine(dp(5f),h-dp(1f),w-dp(5f),h-dp(1f),line)
        if(wheelSelected) c.drawRect(0f,dp(3f),dp(2f),h-dp(3f),index)
        c.save()
        c.rotate(contentRotation,w/2,h/2)
        val p=if(wheelSelected) selectedDigits else if(active) digits else digitsAuto
        val l=if(wheelSelected) titleActive else title
        if(quarterOf(contentRotation)%2==0) {
            val pad=dp(7f)
            val labelWidth=l.measureText(engravedLabel)
            c.drawText(engravedLabel,pad,centreBaseline(l,h/2),l)
            val x=w-pad
            val room=(w-2*pad-labelWidth-dp(5f)).coerceAtLeast(1f)
            if(!LcdDigits.draw(c,value,x,h/2,room,minOf(h*.68f,dp(23f)),segments)) {
                val fit=(room/p.measureText(value).coerceAtLeast(1f)).coerceAtMost(1f)
                c.save(); c.scale(fit,fit,x,h/2)
                c.drawText(value,x,centreBaseline(p,h/2),p)
                c.restore()
            }
        } else {
            // Narrow rotated register: readout and title turn together, inside the original view.
            val fit=((h-dp(4f))/maxOf(l.measureText(engravedLabel),p.measureText(value),1f)).coerceAtMost(1f)
            c.save(); c.scale(fit,fit,w/2,h/2)
            val x=w/2
            p.textAlign=Paint.Align.CENTER; l.textAlign=Paint.Align.CENTER
            c.drawText(engravedLabel,x,centreBaseline(l,h/2-dp(10f)),l)
            c.drawText(value,x,centreBaseline(p,h/2+dp(10f)),p)
            p.textAlign=Paint.Align.RIGHT; l.textAlign=Paint.Align.LEFT
            c.restore()
        }
        c.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if(!active) return false
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX=e.x; lastX=e.x; stepped=false; dragging=true
                onSelect?.invoke()
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val steps=((e.x-lastX)/dp(22f)).toInt()
                if(steps!=0) {
                    lastX+=steps*dp(22f); stepped=true
                    onStep?.invoke(steps*screenRightSign(contentRotation))
                }
            }
            MotionEvent.ACTION_UP -> {
                if(!stepped && abs(e.x-downX)<dp(11f)) performClick()
                dragging=false; invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { dragging=false; invalidate() }
        }
        return true
    }

    override fun performClick(): Boolean {
        if(active) onSelect?.invoke()
        return super.performClick()
    }
}
