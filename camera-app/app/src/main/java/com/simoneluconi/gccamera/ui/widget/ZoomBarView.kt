package com.simoneluconi.gccamera.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.simoneluconi.gccamera.R
import kotlin.math.roundToInt

/**
 * Focal length in 35mm terms. At rest an engraved focal-length readout; while zoom moves it
 * expands into a graduated lens-scale readout.
 */
class ZoomBarView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    private var label = ""
    private var fraction = 0f
    private var zoom = -1

    /** 0 = focal-length readout, 1 = graduated scale. */
    private var expansion = 0f
    private var anim: ValueAnimator? = null
    private val collapse = Runnable { animateTo(0f, COLLAPSE_MS) }

    fun set(zoom: Int, maxZoom: Int, focal35mm: Double, ratio: Int) {
        val l = "${focal35mm.roundToInt()}mm   %.1f×".format(ratio / 100f)
        val f = if (maxZoom > 0) zoom.toFloat() / maxZoom else 0f
        // The first value (camera open) just shows; later changes are the lever moving
        val moved = this.zoom >= 0 && zoom != this.zoom
        this.zoom = zoom
        if (l == label && f == fraction && !moved) return
        label = l
        fraction = f
        if (moved) {
            animateTo(1f, EXPAND_MS)
            removeCallbacks(collapse)
            postDelayed(collapse, HOLD_MS)
        }
        invalidate()
    }

    private fun animateTo(target: Float, ms: Long) {
        if (expansion == target && anim?.isRunning != true) return
        anim?.cancel()
        anim = ValueAnimator.ofFloat(expansion, target).apply {
            duration = ms
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                expansion = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(collapse)
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    private val bg = fillPaint(R.color.slr_recess).apply { alpha=220 }
    private val text = textPaint(10f, R.color.slr_ink, true, Paint.Align.CENTER).apply { typeface=Typeface.MONOSPACE }
    private val track = strokePaint(R.color.slr_muted,1f)
    private val knob = fillPaint(R.color.slr_amber)
    private val rect = RectF()
    private val pointer = Path()

    override fun onDraw(c: Canvas) {
        if (label.isEmpty()) return
        val w = width.toFloat()
        val h = height.toFloat()
        val t = expansion
        // The finder readout grows into a lens scale, anchored at the bottom
        val compactW = (text.measureText(label) + dp(16f)).coerceAtMost(w)
        val compactH = dp(18f)
        val pw = compactW + (w - compactW) * t
        val ph = compactH + (h - compactH) * t
        val left = (w - pw) / 2
        val top = h - ph
        rect.set(left, top, left + pw, h)
        c.drawRect(rect, bg)
        // Text centred in the compact pill, moving up to make room for the track
        val textY = top + ph * (0.5f - 0.14f * t)
        c.drawText(label, w / 2, centreBaseline(text, textY), text)
        if (t <= 0.01f) return
        val alpha = (t * 255).toInt()
        track.alpha = alpha
        knob.alpha = alpha
        val pad=dp(12f)
        val ty=top+ph*.83f
        val l=left+pad
        val span=(pw-2*pad).coerceAtLeast(0f)
        for(i in 0..12) {
            val x=l+span*i/12
            c.drawLine(x,ty-dp(if(i%3==0)5f else 2.5f),x,ty,track)
        }
        val k=l+span*fraction.coerceIn(0f,1f)
        pointer.reset()
        pointer.moveTo(k,ty-dp(1f))
        pointer.lineTo(k-dp(3f),ty+dp(3f))
        pointer.lineTo(k+dp(3f),ty+dp(3f))
        pointer.close()
        c.drawPath(pointer,knob)
    }

    companion object {
        private const val EXPAND_MS = 180L
        private const val COLLAPSE_MS = 350L
        private const val HOLD_MS = 2000L
    }
}
