package com.simoneluconi.gccamera.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.simoneluconi.gccamera.R

/** Engraved exposure-mode keys; each existing mode retains its full touch segment. */
class ModeSelectorView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    var labels: List<String> = emptyList()
        set(v) {
            field = v
            requestLayout()
            invalidate()
        }

    // Segment edges, sized to the labels so "Auto" gets more room than "P"
    private var edges = FloatArray(0)

    var selected = 0
        set(v) {
            if (field != v) {
                field = v
                invalidate()
            }
        }

    var onSelect: ((Int) -> Unit)? = null

    /** Each label turns in place by this many degrees when the camera is held vertically. */
    var contentRotation = 0f
        set(v) {
            if (field != v) {
                field = v
                invalidate()
            }
        }

    private val recess = fillPaint(R.color.slr_recess)
    private val key = fillPaint(R.color.slr_control)
    private val rim = strokePaint(R.color.slr_metal_dark, 1f)
    private val sel = strokePaint(R.color.slr_amber, 1.5f)
    private val index = fillPaint(R.color.slr_amber)
    private val text = textPaint(12f, R.color.slr_ink, true, Paint.Align.CENTER)
    private val textSel = textPaint(12f, R.color.slr_amber, true, Paint.Align.CENTER)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        if(h>0) key.shader=LinearGradient(0f,0f,0f,h.toFloat(),
            0xFF46483E.toInt(),0xFF21231E.toInt(),Shader.TileMode.CLAMP)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val widths = labels.map { textSel.measureText(it) + dp(16f) }
        val scale = width / widths.sum().coerceAtLeast(1f)
        edges = FloatArray(labels.size + 1)
        for (i in widths.indices) edges[i + 1] = edges[i] + widths[i] * scale
    }

    override fun onDraw(c: Canvas) {
        if (labels.isEmpty() || edges.size != labels.size + 1) return
        val h = height.toFloat()
        for (i in labels.indices) {
            val cx = (edges[i]+edges[i+1])/2
            val cy = h/2+dp(1f)
            val r = minOf((edges[i+1]-edges[i])/2-dp(2f), h/2-dp(4f)).coerceAtLeast(1f)
            c.drawCircle(cx,cy,r+dp(1f),recess)
            c.drawCircle(cx,cy,r,key)
            c.drawCircle(cx,cy,r,if(i==selected)sel else rim)
            c.save()
            c.rotate(contentRotation,cx,cy)
            if(i==selected) c.drawRect(cx-dp(2f),cy-r+dp(2f),cx+dp(2f),cy-r+dp(3.5f),index)
            val p = if(i==selected)textSel else text
            val fit = ((r*1.55f)/p.measureText(labels[i]).coerceAtLeast(1f)).coerceAtMost(1f)
            c.scale(fit,fit,cx,cy)
            c.drawText(labels[i],cx,centreBaseline(p,cy),p)
            c.restore()
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP && labels.isNotEmpty() && edges.size == labels.size + 1) {
            var i = labels.lastIndex
            while (i > 0 && e.x < edges[i]) i--
            if (i != selected) {
                selected = i
                onSelect?.invoke(i)
            }
            performClick()
        }
        return true
    }

    override fun performClick() = super.performClick()
}
