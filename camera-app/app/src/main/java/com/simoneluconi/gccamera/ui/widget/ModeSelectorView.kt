package com.simoneluconi.gccamera.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.simoneluconi.gccamera.R

/** Segmented AUTO / P / A / S / M selector. */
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

    private val bg = fillPaint(R.color.slr_recess)
    private val rule = strokePaint(R.color.slr_border, 1f)
    private val sel = fillPaint(R.color.slr_amber)
    private val text = textPaint(14f, R.color.slr_ink, true, Paint.Align.CENTER)
    private val textSel = textPaint(14f, R.color.slr_body, true, Paint.Align.CENTER)
    private val rect = RectF()
    private val inset = dp(3f)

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
        rect.set(0f, 0f, width.toFloat(), h)
        c.drawRoundRect(rect, dp(2f), dp(2f), bg)
        rect.inset(.5f,.5f)
        c.drawRoundRect(rect,dp(2f),dp(2f),rule)
        val baseline = centreBaseline(text, h / 2)
        for (i in labels.indices) {
            if (i == selected) {
                // Amber insert identifies the active exposure mode.
                c.drawRoundRect(edges[i]+dp(1f),dp(2f),edges[i+1]-dp(1f),h-dp(2f),dp(3f),dp(3f),sel)
            }
            if(i>0) c.drawLine(edges[i],dp(9f),edges[i],h-dp(9f),rule)
            val cx = (edges[i] + edges[i + 1]) / 2
            val p = if (i == selected) textSel else text
            c.save()
            c.rotate(contentRotation, cx, h / 2)
            // Turned sideways, "Auto" must fit the pill's height, not its segment's width
            if (quarterOf(contentRotation) % 2 == 1) {
                val s = ((h - 2 * inset - dp(6f)) / p.measureText(labels[i]).coerceAtLeast(1f)).coerceAtMost(1f)
                c.scale(s, s, cx, h / 2)
            }
            c.drawText(labels[i], cx, baseline, p)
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
