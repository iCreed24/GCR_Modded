package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Bitmap
import android.util.Log
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import com.simoneluconi.gccamera.storage.RollImage
import com.simoneluconi.gccamera.storage.FilmLab
import com.simoneluconi.gccamera.storage.RollFrame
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
    fun create(activity:Activity,frames:List<RollFrame>,lab:FilmLab,initialIndex:Int,onPrint:(RollFrame)->Unit,onClose:()->Unit):Dialog {
        require(frames.isNotEmpty())
        val executor=Executors.newSingleThreadExecutor()
        val generation=AtomicInteger()
        val dialog=Dialog(activity,com.simoneluconi.gccamera.R.style.Theme_GcCamera_FilmDialog)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        var index=initialIndex.coerceIn(frames.indices)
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
        val status=text("").apply {
            typeface=Typeface.MONOSPACE;setTextColor(amber);textSize=13f
            setBackgroundColor(0xff10110f.toInt())
        }
        val strip=LinearLayout(activity).apply {gravity=Gravity.CENTER;setBackgroundColor(0xff936236.toInt())}
        val scroll=HorizontalScrollView(activity).apply {isHorizontalScrollBarEnabled=false;addView(strip)}
        val mode=text("").apply {
            background=panel(0xff292b26.toInt(),amber)
            setTextColor(amber)
            contentDescription="Change print view"
        }
        val prev=text("‹"); val next=text("›"); val close=text("×") {dialog.dismiss()}
        prev.contentDescription="Previous frame"
        next.contentDescription="Next frame"
        close.contentDescription="Close filmstrip"
        for(key in listOf(prev,next,close)) {
            key.textSize=22f
            key.background=panel(0xff292b26.toInt())
        }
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
        fun bitmap(frame:RollFrame,neg:Boolean,max:Int):Bitmap? {
            fun read(edge:Int):Bitmap = if(neg)RollImage.original(lab.viewNegative(frame),edge)
                else RollImage.developed(activity.contentResolver,lab.previewUri(frame),edge)
            return try {
                try {read(max)} catch(oom:OutOfMemoryError) {
                    if(max<=640)throw oom
                    Log.w("GcRoll","preview frame=${frame.number} memory retry=640")
                    read(640)
                }
            } catch(e:Exception) {
                Log.w("GcRoll","preview frame=${frame.number} original=$neg limit=$max error=${e.javaClass.simpleName}")
                null
            } catch(_:OutOfMemoryError) {
                Log.w("GcRoll","preview frame=${frame.number} memory limit=$max")
                null
            }
        }
        val retry=text("Cannot load frame · Tap to retry").apply {
            setTextColor(amber)
            setBackgroundColor(0xff10110f.toInt())
            visibility=android.view.View.GONE
        }
        root.addView(retry,2,LinearLayout.LayoutParams(-1,dp(44)))
        // A maximum of ten 192px RGB565 thumbnails, never full-size frames.
        // Inversion is an ImageView filter, so original and negative share an entry.
        val thumbs=android.util.LruCache<Int,Bitmap>(10)
        fun render() {
            retry.visibility=android.view.View.GONE
            val token=generation.incrementAndGet()
            val selected=index
            if(frames[selected].discarded)viewMode=0
            val neg=viewMode!=0
            status.text="%02d  /  %02d".format(frames[selected].number,frames.size)
            mode.text=listOf("Developed","Original","Negative")[viewMode]
            mode.isEnabled=!frames[selected].discarded
            mode.alpha=if(mode.isEnabled)1f else .55f
            printKey.isEnabled=!frames[selected].discarded
            printKey.alpha=if(printKey.isEnabled)1f else .35f
            val filter=if(viewMode==2)android.graphics.ColorMatrixColorFilter(floatArrayOf(
                -1f,0f,0f,0f,255f, 0f,-1f,0f,0f,255f, 0f,0f,-1f,0f,255f, 0f,0f,0f,1f,0f
            )) else null
            main.colorFilter=filter
            prev.isEnabled=selected>0;next.isEnabled=selected<frames.lastIndex
            main.setImageDrawable(null);strip.removeAllViews()
            fun key(i:Int)=if(neg)i+frames.size else i
            val targets=mutableListOf<Pair<Int,ImageView>>()
            if(!full) {
                val start=(selected-2).coerceIn(0,(frames.size-5).coerceAtLeast(0))
                for(i in start until minOf(start+5,frames.size)) {
                    val cell=LinearLayout(activity).apply {
                        contentDescription="Frame ${frames[i].number}"
                        isFocusable=true;isSelected=i==selected
                        orientation=LinearLayout.VERTICAL;setPadding(dp(4),dp(2),dp(4),dp(2))
                        background=panel(0xff171815.toInt(),if(i==selected)amber else 0xff79573a.toInt())
                        setOnClickListener {index=i;render()}
                    }
                    val thumb=ImageView(activity).apply {colorFilter=filter;scaleType=ImageView.ScaleType.CENTER_INSIDE}
                    cell.addView(Perforations(activity),LinearLayout.LayoutParams(-1,dp(8)))
                    cell.addView(thumb,LinearLayout.LayoutParams(-1,0,1f))
                    cell.addView(text("%02d".format(frames[i].number)).apply {textSize=11f},LinearLayout.LayoutParams(-1,dp(16)))
                    strip.addView(cell,LinearLayout.LayoutParams(dp(100),-1).apply {marginEnd=dp(2)})
                    val cached=thumbs.get(key(i))
                    if(cached!=null)thumb.setImageBitmap(cached) else targets.add(i to thumb)
                }
            }
            if(executor.isShutdown)return
            executor.execute {
                if(generation.get()!=token)return@execute
                val photo=bitmap(frames[selected],neg,1280)
                if(generation.get()!=token) {photo?.recycle();return@execute}
                activity.runOnUiThread {
                    if(generation.get()==token && dialog.isShowing) {
                        main.setImageBitmap(photo)
                        if(photo==null)retry.visibility=android.view.View.VISIBLE
                        else Log.i("GcRoll","preview frame=${frames[selected].number} original=$neg decoded=${photo.width}x${photo.height}")
                    } else photo?.recycle()
                }
                for((i,view) in targets) {
                    if(generation.get()!=token)break
                    val thumb=bitmap(frames[i],neg,192)
                    activity.runOnUiThread {
                        if(generation.get()==token && dialog.isShowing) {
                            if(thumb!=null)thumbs.put(key(i),thumb)
                            view.setImageBitmap(thumb)
                        } else thumb?.recycle()
                    }
                }
            }
        }
        retry.setOnClickListener {render()}
        prev.setOnClickListener {if(index>0){index--;render()}}
        next.setOnClickListener {if(index<frames.lastIndex){index++;render()}}
        mode.setOnClickListener {if(frames.any {!it.discarded}){viewMode=(viewMode+1)%3;render()}}
        var down=0f
        main.setOnTouchListener {_,event->
            when(event.action) {
                MotionEvent.ACTION_DOWN->{down=event.x;true}
                MotionEvent.ACTION_UP->{
                    val delta=event.x-down
                    if(kotlin.math.abs(delta)>dp(40)) {
                        val target=(index+if(delta<0)1 else -1).coerceIn(frames.indices)
                        if(target!=index){index=target;render()}
                    } else {
                        full=!full
                        scroll.visibility=if(full)android.view.View.GONE else android.view.View.VISIBLE
                        if(!full && strip.childCount==0)render()
                    }
                    true
                }
                else->true
            }
        }
        dialog.setOnShowListener {
            dialog.window?.insetsController?.let {it.hide(WindowInsets.Type.systemBars());it.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE}
            root.post {
                if(dialog.isShowing)Log.i("GcRoll","preview open frames=${frames.size} main=${main.width}x${main.height} strip=${scroll.width}x${scroll.height}")
            }
            render()
        }
        dialog.setOnDismissListener {generation.incrementAndGet();executor.shutdownNow();thumbs.evictAll();main.setImageDrawable(null);strip.removeAllViews();onClose()}
        dialog.setOnKeyListener {_,key,_->key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT)}
        return dialog
    }
}
