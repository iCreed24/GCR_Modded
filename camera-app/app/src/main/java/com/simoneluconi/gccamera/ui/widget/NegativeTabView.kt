package com.simoneluconi.gccamera.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.View
import com.simoneluconi.gccamera.R

/** Loaded film cartridge and separate winding lever. Both retain their existing tap actions. */
class NegativeTabView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var text = ""
        set(v) { if(field!=v) { field=v; describe(); invalidate() } }
    var rollLabel=""
        set(v) { if(field!=v) { field=v; describe(); invalidate() } }
    private fun describe() {
        contentDescription=context.getString(R.string.film_roll_access,text)+(if(rollLabel.isEmpty()) "" else " "+rollLabel)
    }
    var contentRotation=0f
        set(v) { if(field!=v) { field=v; invalidate() } }
    private val metal=fillPaint(R.color.slr_metal_dark)
    private val metalLight=fillPaint(R.color.slr_metal_light)
    private val stock=fillPaint(R.color.slr_film)
    private val frame=fillPaint(R.color.slr_recess)
    private val control=fillPaint(R.color.slr_control)
    private val edge=strokePaint(R.color.slr_border,1f)
    private val amber=fillPaint(R.color.slr_amber)
    private val label=textPaint(10f,R.color.slr_amber,true,Paint.Align.CENTER)
    private val name=TextPaint(textPaint(13f,R.color.slr_ink,true,Paint.Align.CENTER))
    private val rect=RectF()

    private val lcdHeading=TextPaint(textPaint(10f,R.color.slr_muted,true))
    private val lcdName=TextPaint(textPaint(13f,R.color.slr_ink,true))
    private val lcdRule=strokePaint(R.color.slr_border,1f)
    private val lcdSegments=Paint(Paint.ANTI_ALIAS_FLAG)
    var lcdPalette=InstrumentPalette.OLIVE
        set(v) { field=v; applyPalette(); invalidate() }

    init { applyPalette() }
    private fun applyPalette() {
        lcdHeading.color=lcdPalette.muted
        lcdName.color=lcdPalette.ink
        lcdRule.color=lcdPalette.rule
        lcdSegments.color=lcdPalette.ink
    }

    private fun drawLcdFilm(c: Canvas,w: Float,h: Float) {
        val vertical=quarterOf(contentRotation)%2==1
        c.save()
        c.rotate(contentRotation,w/2,h/2)
        val pad=dp(7f)
        val room=(if(vertical) h else w)-2*pad
        val left=(w-room)/2
        val right=left+room
        val heading=rollLabel.ifEmpty { context.getString(R.string.film_roll_label) }
        val count=heading.substringAfterLast(' ')
        val prefix=heading.substringBeforeLast(' ')
        val counter=count.contains('/') && count.all { it.isDigit() || it=='/' } && prefix!=heading
        val cy=h/2-dp(10f)
        val headingRoom=if(counter && !vertical) room*.49f else room
        val shown=TextUtils.ellipsize(if(counter && !vertical) prefix else heading,lcdHeading,headingRoom.coerceAtLeast(1f),TextUtils.TruncateAt.END)
        c.drawText(shown.toString(),left,centreBaseline(lcdHeading,cy),lcdHeading)
        if(counter && !vertical && !LcdDigits.draw(c,count,right,cy,room*.49f,dp(15f),lcdSegments)) {
            lcdHeading.textAlign=Paint.Align.RIGHT
            c.drawText(count,right,centreBaseline(lcdHeading,cy),lcdHeading)
            lcdHeading.textAlign=Paint.Align.LEFT
        }
        val displayed=TextUtils.ellipsize(text,lcdName,(room-dp(9f)).coerceAtLeast(1f),TextUtils.TruncateAt.END)
        c.drawText(displayed.toString(),left,centreBaseline(lcdName,h/2+dp(10f)),lcdName)
        c.drawText("›",right-dp(6f),centreBaseline(lcdName,h/2+dp(10f)),lcdName)
        c.restore()
        c.drawLine(pad,h-dp(1f),w-pad,h-dp(1f),lcdRule)
    }

    override fun onDraw(c: Canvas) {
        val w=width.toFloat(); val h=height.toFloat()
        if(w<dp(12f) || h<dp(12f)) return
        if(id==R.id.btn_film) { drawLcdFilm(c,w,h); return }
        rect.set(dp(1f),dp(1f),w-dp(1f),h-dp(1f))
        c.drawRoundRect(rect,dp(4f),dp(4f),if(id==R.id.btn_advance) control else frame)
        c.drawRoundRect(rect,dp(4f),dp(4f),edge)
        val vertical=quarterOf(contentRotation)%2==1
        val lever=id==R.id.btn_advance
        val iconRoom=if(vertical) 0f else minOf(dp(31f),w*.25f)
        c.save()
        c.rotate(contentRotation,w/2,h/2)
        // Icon placed at the user's left, including when held upside down.
        if(!vertical) {
            val x=dp(5f); val cy=h/2
            if(lever) {
                val r=minOf(dp(10f),h*.28f)
                c.drawCircle(x+r,cy,r,metalLight)
                c.drawCircle(x+r,cy,r*.68f,metal)
                c.save()
                c.rotate(if(isEnabled) -28f else 0f,x+r,cy)
                c.drawRoundRect(x+r,cy-dp(3.5f),x+iconRoom-dp(2f),cy+dp(3.5f),dp(3f),dp(3f),if(isEnabled) amber else metalLight)
                c.restore()
            } else {
                val cw=iconRoom-dp(5f)
                c.drawRoundRect(x+cw*.36f,cy-h*.40f,x+cw*.64f,cy-h*.29f,dp(1f),dp(1f),metalLight)
                c.drawRoundRect(x,cy-h*.31f,x+cw,cy+h*.35f,dp(4f),dp(4f),metal)
                c.drawRect(x+dp(2f),cy-h*.22f,x+cw-dp(2f),cy+h*.23f,stock)
                c.drawRect(x+dp(2f),cy-h*.08f,x+cw-dp(2f),cy+h*.01f,amber)
                c.drawRoundRect(x,cy+h*.26f,x+cw,cy+h*.35f,dp(2f),dp(2f),metalLight)
            }
        }
        val cx=w/2+iconRoom/2
        val room=(if(vertical) h-dp(5f) else w-iconRoom-dp(12f)).coerceAtLeast(1f)
        val heading=rollLabel.ifEmpty { context.getString(R.string.film_roll_label) }
        val fit=(room/label.measureText(heading).coerceAtLeast(1f)).coerceAtMost(1f)
        val dy=if(lever) dp(7f) else dp(9f)
        c.save(); c.scale(fit,fit,cx,h/2-dy)
        c.drawText(heading,cx,centreBaseline(label,h/2-dy),label)
        c.restore()
        val shown=TextUtils.ellipsize(text,name,room,TextUtils.TruncateAt.END).toString()
        c.drawText(shown,cx,centreBaseline(name,h/2+dy),name)
        c.restore()
    }
}
