package com.simoneluconi.gccamera.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.view.MotionEvent
import android.view.HapticFeedbackConstants
import android.view.View
import com.simoneluconi.gccamera.R
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Shared detented wheel. Clockwise advances the selected exposure setting; a tap on an
 * arrow steps it once. Never changes camera mode or enables an unavailable setting. */
class ExposureWheelView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var onStep: ((Int) -> Unit)? = null
    var detentDegrees=18f
    var tactile=true
    private var target = ""
    private var value = ""
    private var adjustable = false
    private var angle = 0f
    private var lastAngle = 0f
    private var pending = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var previousOnRim = false
    var contentRotation = 0f
        set(v) { if(field!=v) { field=v; invalidate() } }

    private val rim = fillPaint(R.color.slr_control)
    private val face = fillPaint(R.color.slr_recess)
    private val line = strokePaint(R.color.slr_border,1f)
    private val mark = strokePaint(R.color.slr_muted,1.25f)
    private val markShadow = strokePaint(R.color.slr_body,1.25f)
    private val bevel = strokePaint(R.color.slr_muted,.7f)
    private val pointer = fillPaint(R.color.slr_amber)
    private val triangle = Path()
    private val accent = strokePaint(R.color.slr_amber,2f)
    private val label = textPaint(10f,R.color.slr_amber,true,Paint.Align.CENTER)
    private val digits = textPaint(17f,R.color.slr_amber,true,Paint.Align.CENTER).apply { typeface=Typeface.MONOSPACE }
    private val muted = textPaint(12f,R.color.slr_muted,true,Paint.Align.CENTER)
    private val arrow = textPaint(19f,R.color.slr_amber,true,Paint.Align.CENTER)

    fun setTarget(title: String, readout: String, active: Boolean) {
        if(target==title && value==readout && adjustable==active) return
        target=title; value=readout; adjustable=active
        isEnabled=active
        contentDescription=if(active) context.getString(R.string.wheel_description,title,readout) else context.getString(R.string.wheel_auto)
        invalidate()
    }

    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        if(h>0) rim.shader=LinearGradient(0f,0f,0f,h.toFloat(),
            intArrayOf(color(R.color.slr_metal_light),color(R.color.slr_metal_dark),color(R.color.slr_metal_light)),
            floatArrayOf(0f,.55f,1f),Shader.TileMode.CLAMP)
    }

    override fun onDraw(c: Canvas) {
        val cx=width/2f; val cy=height/2f
        val r=(minOf(cx,cy)-dp(2f)).coerceAtLeast(0f)
        if(r<dp(8f)) return
        if(!adjustable) {
            c.save()
            c.rotate(contentRotation,cx,cy)
            c.drawCircle(cx,cy,r*.58f,line)
            c.drawText(context.getString(R.string.wheel_auto_short),cx,centreBaseline(muted,cy),muted)
            c.restore()
            return
        }
        c.drawCircle(cx,cy,r,rim)
        c.drawCircle(cx,cy,r,line)
        c.drawCircle(cx,cy,r*.76f,face)
        c.drawCircle(cx,cy,r*.78f,bevel)
        c.drawCircle(cx,cy,r*.72f,line)
        c.drawCircle(cx,cy,r*.70f,line)
        for(i in 0 until 48) {
            val a=(i*7.5f+angle)*Math.PI/180
            val x=cos(a).toFloat(); val y=sin(a).toFloat()
            val inner=.82f
            c.drawLine(cx+x*r*inner,cy+y*r*inner,cx+x*r*.97f,cy+y*r*.97f,mark)
            c.drawLine(cx+x*r*inner-y*dp(1f),cy+y*r*inner+x*dp(1f),cx+x*r*.97f-y*dp(1f),cy+y*r*.97f+x*dp(1f),markShadow)
        }
        c.save()
        c.rotate(contentRotation,cx,cy)
        if(adjustable) {
            triangle.reset()
            triangle.moveTo(cx-dp(4f),cy-r)
            triangle.lineTo(cx+dp(4f),cy-r)
            triangle.lineTo(cx,cy-r*.79f)
            triangle.close()
            c.drawPath(triangle,pointer)
            c.drawText("‹",cx-r*.91f,centreBaseline(arrow,cy),arrow)
            c.drawText("›",cx+r*.91f,centreBaseline(arrow,cy),arrow)
            val fit=((r*1.36f)/maxOf(label.measureText(target),digits.measureText(value),1f)).coerceAtMost(1f)
            c.scale(fit,fit,cx,cy)
            c.drawText(target,cx,centreBaseline(label,cy-dp(8f)),label)
            c.drawText(value,cx,centreBaseline(digits,cy+dp(8f)),digits)
        } else {
            c.drawText(context.getString(R.string.wheel_auto_short),cx,centreBaseline(muted,cy),muted)
        }
        c.restore()
    }

    private fun onRim(e: MotionEvent) =
        kotlin.math.hypot((e.x-width/2f).toDouble(),(e.y-height/2f).toDouble()) >= minOf(width,height)*.16

    private fun touchAngle(e: MotionEvent) =
        Math.toDegrees(atan2((e.y-height/2f).toDouble(),(e.x-width/2f).toDouble())).toFloat()

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if(!adjustable) return false
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX=e.x; downY=e.y; lastAngle=touchAngle(e); pending=0f; moved=false; previousOnRim=onRim(e)
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if(abs(e.x-downX)+abs(e.y-downY)>dp(6f)) moved=true
                val next=touchAngle(e)
                var delta=next-lastAngle
                if(delta>180f) delta-=360f
                if(delta< -180f) delta+=360f
                lastAngle=next
                // Ignore angle jumps when a finger passes through the center.
                val onRimNow=onRim(e)
                val valid=previousOnRim && onRimNow
                previousOnRim=onRimNow
                if(!valid) { pending=0f; return true }
                if(moved) {
                    pending+=delta
                    val steps=(pending/detentDegrees).toInt()
                    if(steps!=0) {
                        pending-=steps*detentDegrees
                        step(steps)
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if(!moved) {
                    // Convert the touch to the user's horizontal axis after rotation.
                    val a=contentRotation*Math.PI/180
                    val x=(e.x-width/2f)*cos(a)+(e.y-height/2f)*sin(a)
                    if(abs(x)>dp(8f)) step(if(x>0) 1 else -1)
                    performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> pending=0f
        }
        return true
    }

    private fun step(n: Int) {
        angle=(angle+n*detentDegrees)%360f
        onStep?.invoke(n)
        if(tactile) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        invalidate()
    }
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        if(adjustable) {
            info.isScrollable=true
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
        }
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        if(adjustable) when(action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> { step(1); return true }
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> { step(-1); return true }
        }
        return super.performAccessibilityAction(action,arguments)
    }

    override fun performClick()=super.performClick()
}
