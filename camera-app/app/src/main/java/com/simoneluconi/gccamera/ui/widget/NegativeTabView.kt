package com.simoneluconi.gccamera.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.View
import com.simoneluconi.gccamera.R

/** Thumb-accessible loaded-film negative, on the shooting panel rather than over the image. */
class NegativeTabView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var text = ""
        set(v) {
            if(field!=v) { field=v; describe(); invalidate() }
        }
    var rollLabel=""
        set(v) {
            if(field!=v) { field=v; describe(); invalidate() }
        }
    private fun describe() {
        contentDescription=context.getString(R.string.film_roll_access,text)+(if(rollLabel.isEmpty()) "" else " "+rollLabel)
    }
    var contentRotation=0f
        set(v) { if(field!=v) { field=v; invalidate() } }
    private val stock=fillPaint(R.color.film_rail)
    private val frame=fillPaint(R.color.background)
    private val hole=fillPaint(R.color.background)
    private val edge=strokePaint(R.color.accent,1f)
    private val label=textPaint(9f,R.color.accent,true,Paint.Align.CENTER)
    private val name=TextPaint(textPaint(12f,R.color.on_surface,true,Paint.Align.CENTER))
    override fun onDraw(c: Canvas) {
        val w=width.toFloat(); val h=height.toFloat()
        c.drawRoundRect(1f,1f,w-1,h-1,dp(3f),dp(3f),stock)
        for(i in 0..2) {
            val y=h*(i+.5f)/3
            val left=dp(5f); val right=w-dp(9f)
            c.drawRoundRect(left,y-dp(3f),left+dp(4f),y+dp(3f),dp(1f),dp(1f),hole)
            c.drawRoundRect(right,y-dp(3f),right+dp(4f),y+dp(3f),dp(1f),dp(1f),hole)
        }
        c.drawRoundRect(dp(14f),dp(3f),w-dp(14f),h-dp(3f),dp(2f),dp(2f),frame)
        c.drawRoundRect(dp(14f),dp(3f),w-dp(14f),h-dp(3f),dp(2f),dp(2f),edge)
        c.save()
        c.rotate(contentRotation,w/2,h/2)
        val vertical=quarterOf(contentRotation)%2==1
        val room=(if(vertical) h-dp(8f) else w-dp(34f)).coerceAtLeast(1f)
        val heading=rollLabel.ifEmpty { context.getString(R.string.film_roll_label) }
        val fit=(room/label.measureText(heading).coerceAtLeast(1f)).coerceAtMost(1f)
        c.save(); c.scale(fit,fit,w/2,h/2-dp(8f))
        c.drawText(heading,w/2,centreBaseline(label,h/2-dp(8f)),label)
        c.restore()
        val shown=TextUtils.ellipsize(text,name,room,TextUtils.TruncateAt.END).toString()
        c.drawText(shown,w/2,centreBaseline(name,h/2+dp(7f)),name)
        c.restore()
    }
}
