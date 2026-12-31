package com.simoneluconi.gccamera.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.simoneluconi.gccamera.R

/** Tappable film cartridge and spring-return, rightward winding control. */
class NegativeTabView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var text = ""
        set(v) { if(field!=v) { field=v; describe(); invalidate() } }
    var rollLabel=""
        set(v) { if(field!=v) { field=v; describe(); invalidate() } }
    private fun describe() {
        contentDescription=context.getString(R.string.film_roll_access,text)+(if(rollLabel.isEmpty()) "" else " "+rollLabel)
    }
    var contentRotation=0f
        set(v) { if(field!=v) { if(windGesture.isTracking) cancelWind(); field=v; invalidate() } }
    private val metal=fillPaint(R.color.slr_metal_dark)
    private val metalLight=fillPaint(R.color.slr_metal_light)
    private val stock=fillPaint(R.color.slr_film)
    fun setBoxColor(color:Int?) {
        val tint=color ?: context.getColor(R.color.slr_film)
        if(stock.color!=tint) {stock.color=tint;invalidate()}
    }
    private val frame=fillPaint(R.color.slr_recess)
    private val control=fillPaint(R.color.slr_control)
    private val edge=strokePaint(R.color.slr_border,1f)
    private val amber=fillPaint(R.color.slr_amber)
    private val label=textPaint(10f,R.color.slr_amber,true,Paint.Align.CENTER)
    private val name=TextPaint(textPaint(13f,R.color.slr_ink,true,Paint.Align.CENTER))
    private val windGesture=FilmWindGesture()
    private var windProgress=0f
    private var windReturn:ValueAnimator?=null
    private val rect=RectF()

    fun cancelWind() {
        windGesture.cancel()
        windReturn?.cancel();windReturn=null
        windProgress=0f
        invalidate()
    }

    private fun returnWind() {
        windReturn?.cancel()
        if(windProgress<=0f)return
        windReturn=ValueAnimator.ofFloat(windProgress,0f).apply {
            duration=140L
            addUpdateListener {windProgress=it.animatedValue as Float;invalidate()}
            start()
        }
    }

    private var motion:ValueAnimator?=null
    private var position=1f
    private var rewinding=false
    private var frames=0
    private var loading=false
    fun animateFilm(count:Int,rewind:Boolean=false,load:Boolean=false) {
        motion?.cancel()
        frames=count
        rewinding=rewind
        loading=load
        motion=ValueAnimator.ofFloat(0f,1f).apply {
            duration=if(rewind)950L else if(load)650L else 350L
            addUpdateListener { position=it.animatedValue as Float;invalidate() }
            start()
        }
    }
    fun stopFilm() { motion?.cancel();position=1f;invalidate() }

    override fun onDetachedFromWindow() {
        stopFilm()
        cancelWind()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(e:MotionEvent):Boolean {
        if(id!=R.id.btn_advance)return super.onTouchEvent(e)
        if(!isEnabled) {cancelWind();return false}
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelWind()
                val q=quarterOf(contentRotation)
                windGesture.start(e.x,e.y,q,if(q%2==0)width.toFloat() else height.toFloat(),
                    resources.displayMetrics.density)
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                windProgress=windGesture.progress(e.x,e.y)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                windProgress=windGesture.progress(e.x,e.y)
                val complete=windGesture.finish(e.x,e.y)
                parent?.requestDisallowInterceptTouchEvent(false)
                if(complete) {
                    performClick() // Existing roll guard and successful-wind haptic.
                    if(visibility==View.VISIBLE)windProgress=1f
                }
                returnWind()
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                windGesture.cancel()
                returnWind()
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    // Keep the standard click action for accessibility and keyboard users.
    override fun performClick():Boolean = super.performClick()

    private fun drawWind(c:Canvas,w:Float,h:Float) {
        val vertical=quarterOf(contentRotation)%2==1
        val localW=if(vertical)h else w
        val localH=if(vertical)w else h
        c.save()
        c.translate(w/2,h/2)
        c.rotate(contentRotation)
        c.translate(-localW/2,-localH/2)
        val heading=if(isEnabled)"WIND  ›" else text
        val headerY=localH/2-dp(11f)
        val fit=((localW-dp(8f))/label.measureText(heading).coerceAtLeast(1f)).coerceIn(.1f,1f)
        c.save();c.scale(fit,fit,localW/2,headerY)
        c.drawText(heading,localW/2,centreBaseline(label,headerY),label)
        c.restore()
        val knob=minOf(dp(26f),localW*.38f)
        val left=dp(6f)
        val right=localW-dp(6f)
        val cy=localH/2+dp(7f)
        val r=dp(7f)
        c.drawRoundRect(left,cy-r,right,cy+r,dp(3f),dp(3f),frame)
        c.drawRoundRect(left,cy-r,right,cy+r,dp(3f),dp(3f),edge)
        val travel=(right-left-knob).coerceAtLeast(0f)
        val x=left+travel*windProgress
        val targetX=right-dp(2f)
        c.drawLine(targetX,cy-dp(3f),targetX,cy+dp(3f),edge)
        c.drawRoundRect(x,cy-r,x+knob,cy+r,dp(2f),dp(2f),if(isEnabled)amber else metalLight)
        for(i in 1..3) {
            val gx=x+knob*i/4
            c.drawLine(gx,cy-dp(4f),gx,cy+dp(4f),edge)
        }
        c.restore()
    }

    override fun onDraw(c: Canvas) {
        val w=width.toFloat(); val h=height.toFloat()
        if(w<dp(12f) || h<dp(12f)) return
        rect.set(dp(1f),dp(1f),w-dp(1f),h-dp(1f))
        c.drawRoundRect(rect,dp(4f),dp(4f),if(id==R.id.btn_advance) control else frame)
        c.drawRoundRect(rect,dp(4f),dp(4f),edge)
        if(id==R.id.btn_advance) {drawWind(c,w,h);return}
        val moving=position<1f
        val vertical=quarterOf(contentRotation)%2==1
        val iconRoom=if(vertical) 0f else minOf(dp(31f),w*.25f)
        c.save()
        c.rotate(contentRotation,w/2,h/2)
        // Icon placed at the user's left, including when held upside down.
        if(!vertical) {
            c.save()
            if(loading && moving)c.translate(0f,-h*(1f-position))
            val x=dp(5f); val cy=h/2
            val cw=iconRoom-dp(5f)
            c.drawRoundRect(x+cw*.36f,cy-h*.40f,x+cw*.64f,cy-h*.29f,dp(1f),dp(1f),metalLight)
            c.drawRoundRect(x,cy-h*.31f,x+cw,cy+h*.35f,dp(4f),dp(4f),metal)
            c.drawRect(x+dp(2f),cy-h*.22f,x+cw-dp(2f),cy+h*.23f,stock)
            c.drawRect(x+dp(2f),cy-h*.10f,x+cw-dp(2f),cy-h*.055f,frame)
            c.drawRect(x+dp(2f),cy-h*.02f,x+cw-dp(2f),cy+h*.04f,frame)
            for(i in 0..3) {
                val bar=x+dp(3f)+i*cw*.16f
                c.drawRect(bar,cy+h*.11f,bar+dp(1f),cy+h*.21f,frame)
            }
            c.drawRoundRect(x,cy+h*.26f,x+cw,cy+h*.35f,dp(2f),dp(2f),metalLight)
            c.restore()
            if(moving) {
                val length=if(rewinding)1f-position else position
                val end=iconRoom+(w-iconRoom-dp(4f))*length
                c.drawRect(iconRoom,h*.85f,end,h*.94f,stock)
                val step=dp(8f)
                var xHole=end-step
                while(xHole>iconRoom) {
                    c.drawRect(xHole,h*.87f,xHole+step*.5f,h*.92f,frame)
                    xHole-=step
                }
            }
        }
        val cx=w/2+iconRoom/2
        val room=(if(vertical) h-dp(5f) else w-iconRoom-dp(12f)).coerceAtLeast(1f)
        val heading=when {
            moving && rewinding -> "REWIND  %02d".format((frames*(1f-position)).toInt())
            moving && loading -> "LOAD  %02d".format(frames)
            moving -> "EXPOSED  %02d".format(frames)
            else -> rollLabel.ifEmpty { context.getString(R.string.film_roll_label) }
        }
        val fit=(room/label.measureText(heading).coerceAtLeast(1f)).coerceAtMost(1f)
        val dy=dp(9f)
        c.save(); c.scale(fit,fit,cx,h/2-dy)
        if(moving && !loading && !rewinding) {
            val mid=h/2-dy
            c.clipRect(0f,mid-dp(7f),w,mid+dp(7f))
            val shift=dp(16f)*(1f-position)
            c.drawText("EXPOSED  %02d".format(frames-1),cx,centreBaseline(label,mid+shift-dp(16f)),label)
            c.drawText(heading,cx,centreBaseline(label,mid+shift),label)
        } else c.drawText(heading,cx,centreBaseline(label,h/2-dy),label)
        c.restore()
        if(rollLabel.isNotEmpty() && !vertical) {
            // Paper memo holder behind the loaded stock name.
            c.drawRect(iconRoom+dp(2f),h/2,w-dp(3f),h*.84f,control)
            c.drawRect(iconRoom+dp(2f),h/2,iconRoom+dp(4f),h*.84f,stock)
        }
        val shown=TextUtils.ellipsize(text,name,room,TextUtils.TruncateAt.END).toString()
        c.drawText(shown,cx,centreBaseline(name,h/2+dy),name)
        c.restore()
    }
}
