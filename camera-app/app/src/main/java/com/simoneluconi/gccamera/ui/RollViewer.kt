package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.exifinterface.media.ExifInterface
import com.simoneluconi.gccamera.storage.FilmLab
import com.simoneluconi.gccamera.storage.RollFrame
import java.io.InputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** A bounded strip: at most five thumbnails plus one sampled screen-size image. */
internal object RollViewer {
    private class Perforations(context:android.content.Context):android.view.View(context) {
        private val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {color=0xff996b3c.toInt()}
        override fun onDraw(c:android.graphics.Canvas) {
            val w=width.toFloat();val h=height.toFloat()
            for(i in 0..5) {
                val x=w*(i+.5f)/6f
                c.drawRoundRect(x-w*.045f,h*.18f,x+w*.045f,h*.82f,1f,1f,paint)
            }
        }
    }
    fun create(activity:Activity,frames:List<RollFrame>,lab:FilmLab,onPrint:(RollFrame)->Unit,onClose:()->Unit):Dialog {
        require(frames.isNotEmpty())
        val executor=Executors.newSingleThreadExecutor()
        val generation=AtomicInteger()
        val dialog=Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        var index=0
        var viewMode=0 // developed, original, simulated negative
        var full=false
        val ink=0xfff1dfbc.toInt(); val amber=0xffd7aa61.toInt()
        fun dp(n:Int)=(n*activity.resources.displayMetrics.density).toInt()
        fun panel(color:Int,stroke:Int=0xff715132.toInt())=GradientDrawable().apply {
            setColor(color);setStroke(dp(1).coerceAtLeast(1),stroke);cornerRadius=dp(2).toFloat()
        }
        fun text(label:String,click:(()->Unit)?=null)=TextView(activity).apply {
            text=label;setTextColor(ink);textSize=14f;gravity=Gravity.CENTER
            typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
            if(click!=null){background=panel(0xff2b251e.toInt());setOnClickListener{click()}}
        }
        val root=LinearLayout(activity).apply {orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff10110f.toInt());setPadding(dp(5),dp(4),dp(5),dp(4))}
        val bar=LinearLayout(activity).apply {gravity=Gravity.CENTER_VERTICAL}
        val main=ImageView(activity).apply {scaleType=ImageView.ScaleType.FIT_CENTER;setBackgroundColor(Color.BLACK)}
        val status=text("")
        val strip=LinearLayout(activity).apply {gravity=Gravity.CENTER;setBackgroundColor(0xff936236.toInt())}
        val scroll=HorizontalScrollView(activity).apply {isHorizontalScrollBarEnabled=false;addView(strip)}
        val mode=text("")
        val prev=text("‹"); val next=text("›"); val close=text("×") {dialog.dismiss()}
        bar.addView(prev,LinearLayout.LayoutParams(dp(44),dp(40)))
        bar.addView(status,LinearLayout.LayoutParams(0,dp(40),1f))
        bar.addView(next,LinearLayout.LayoutParams(dp(44),dp(40)))
        bar.addView(mode,LinearLayout.LayoutParams(dp(112),dp(40)))
        val printKey=text("Print") {
            val frame=frames[index]
            if(!frame.discarded) {dialog.dismiss();onPrint(frame)}
        }
        bar.addView(printKey,LinearLayout.LayoutParams(dp(64),dp(40)))
        bar.addView(close,LinearLayout.LayoutParams(dp(44),dp(40)))
        root.addView(bar)
        root.addView(main,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(scroll,LinearLayout.LayoutParams(-1,dp(92)))
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.black)
            setDecorFitsSystemWindows(false)
        }
        fun open(frame:RollFrame,neg:Boolean):InputStream = if(neg) lab.viewNegative(frame).inputStream()
            else activity.contentResolver.openInputStream(Uri.parse(frame.output ?: error("Missing JPEG"))) ?: error("Missing JPEG")
        fun bitmap(frame:RollFrame,neg:Boolean,max:Int):Bitmap? {
            val orientation=open(frame,neg).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1) }
            val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true}
            open(frame,neg).use {BitmapFactory.decodeStream(it,null,opts)}
            if(opts.outWidth<=0 || opts.outHeight<=0)return null
            var sample=1
            while(maxOf(opts.outWidth,opts.outHeight)/sample>max)sample*=2
            val bmp=open(frame,neg).use {BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply {
                inSampleSize=sample;inPreferredConfig=Bitmap.Config.RGB_565
            })} ?: return null
            val matrix=Matrix()
            when(orientation) {
                2->matrix.setScale(-1f,1f);3->matrix.setRotate(180f);4->matrix.setScale(1f,-1f)
                5->{matrix.setRotate(90f);matrix.postScale(-1f,1f)}
                6->matrix.setRotate(90f)
                7->{matrix.setRotate(-90f);matrix.postScale(-1f,1f)}
                8->matrix.setRotate(-90f)
            }
            if(matrix.isIdentity)return bmp
            return Bitmap.createBitmap(bmp,0,0,bmp.width,bmp.height,matrix,true).also {if(it!==bmp)bmp.recycle()}
        }
        fun render() {
            val token=generation.incrementAndGet()
            val selected=index;val neg=viewMode!=0
            status.text="FRAME %02d / %02d".format(frames[selected].number,frames.size)
            mode.text=listOf("Developed","Original","Negative")[viewMode]
            mode.isEnabled=frames.any {!it.discarded}
            printKey.isEnabled=!frames[selected].discarded
            printKey.alpha=if(printKey.isEnabled)1f else .35f
            val filter=if(viewMode==2)android.graphics.ColorMatrixColorFilter(floatArrayOf(
                -1f,0f,0f,0f,255f, 0f,-1f,0f,0f,255f, 0f,0f,-1f,0f,255f, 0f,0f,0f,1f,0f
            )) else null
            main.colorFilter=filter
            prev.isEnabled=selected>0;next.isEnabled=selected<frames.lastIndex
            main.setImageDrawable(null);strip.removeAllViews()
            val targets=mutableListOf<Pair<Int,ImageView>>()
            if(!full) {
                val start=(selected-2).coerceIn(0,(frames.size-5).coerceAtLeast(0))
                for(i in start until minOf(start+5,frames.size)) {
                    val cell=LinearLayout(activity).apply {
                        orientation=LinearLayout.VERTICAL;setPadding(dp(4),dp(2),dp(4),dp(2))
                        background=panel(0xff171815.toInt(),if(i==selected)amber else 0xff79573a.toInt())
                        setOnClickListener {index=i;render()}
                    }
                    val thumb=ImageView(activity).apply {colorFilter=filter;scaleType=ImageView.ScaleType.CENTER_INSIDE}
                    cell.addView(Perforations(activity),LinearLayout.LayoutParams(-1,dp(8)))
                    cell.addView(thumb,LinearLayout.LayoutParams(-1,0,1f))
                    cell.addView(text("%02d".format(frames[i].number)).apply {textSize=11f},LinearLayout.LayoutParams(-1,dp(16)))
                    strip.addView(cell,LinearLayout.LayoutParams(dp(100),-1).apply {marginEnd=dp(2)})
                    targets.add(i to thumb)
                }
            }
            if(executor.isShutdown)return
            executor.execute {
                if(generation.get()!=token)return@execute
                val photo=runCatching {bitmap(frames[selected],neg,1280)}.getOrNull()
                activity.runOnUiThread {
                    if(generation.get()==token && dialog.isShowing) {
                        main.setImageBitmap(photo)
                        if(photo==null)status.text="Frame unavailable"
                    } else photo?.recycle()
                }
                for((i,view) in targets) {
                    if(generation.get()!=token)break
                    val thumb=runCatching {bitmap(frames[i],neg,192)}.getOrNull()
                    activity.runOnUiThread {
                        if(generation.get()==token && dialog.isShowing)view.setImageBitmap(thumb) else thumb?.recycle()
                    }
                }
            }
        }
        prev.setOnClickListener {if(index>0){index--;render()}}
        next.setOnClickListener {if(index<frames.lastIndex){index++;render()}}
        mode.setOnClickListener {if(frames.any {!it.discarded}){viewMode=(viewMode+1)%3;render()}}
        var down=0f
        main.setOnTouchListener {_,event->
            when(event.action) {
                MotionEvent.ACTION_DOWN->{down=event.x;true}
                MotionEvent.ACTION_UP->{
                    val delta=event.x-down
                    if(kotlin.math.abs(delta)>dp(40)) index=(index+if(delta<0)1 else -1).coerceIn(0,frames.lastIndex)
                    else {full=!full;scroll.visibility=if(full)android.view.View.GONE else android.view.View.VISIBLE}
                    render();true
                }
                else->true
            }
        }
        dialog.setOnShowListener {
            dialog.window?.insetsController?.let {it.hide(WindowInsets.Type.systemBars());it.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE}
            render()
        }
        dialog.setOnDismissListener {generation.incrementAndGet();executor.shutdownNow();onClose()}
        dialog.setOnKeyListener {_,key,_->key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT)}
        return dialog
    }
}
