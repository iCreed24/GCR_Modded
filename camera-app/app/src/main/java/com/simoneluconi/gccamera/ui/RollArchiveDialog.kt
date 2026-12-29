package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.storage.FilmRoll

/** Roll labels, not image previews: unopened rolls reveal only stock and processing status. */
internal object RollArchiveDialog {
    fun create(activity:Activity, rolls:List<FilmRoll>, previous:Boolean, more:Boolean,
               onRoll:(String)->Unit, onPrevious:()->Unit, onMore:()->Unit, onBack:()->Unit):AlertDialog {
        fun dp(n:Int)=(n*activity.resources.displayMetrics.density).toInt()
        fun color(id:Int)=activity.getColor(id)
        val ink=color(R.color.slr_ink);val muted=color(R.color.slr_muted)
        val amber=color(R.color.slr_amber);val body=color(R.color.slr_body)
        val border=color(R.color.slr_border);val control=color(R.color.slr_control)
        fun shape(fill:Int,stroke:Int)=GradientDrawable().apply {
            setColor(fill);cornerRadius=dp(3).toFloat();setStroke(dp(1).coerceAtLeast(1),stroke)
        }
        fun label(value:String,size:Float,tint:Int,bold:Boolean=false)=TextView(activity).apply {
            text=value;textSize=size;setTextColor(tint);includeFontPadding=false
            gravity=Gravity.CENTER_VERTICAL
            typeface=Typeface.create("sans-serif",if(bold)Typeface.BOLD else Typeface.NORMAL)
            maxLines=2;ellipsize=TextUtils.TruncateAt.END
        }
        val list=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL;setPadding(dp(6),dp(4),dp(6),dp(4))
        }
        val scroll=ScrollView(activity).apply {addView(list);isFillViewport=false}
        val dialog=AlertDialog.Builder(activity,R.style.Theme_GcCamera_FilmDialog)
            .setTitle("Film lab / archive").setView(scroll)
            .setNegativeButton("Back"){_,_->onBack()}
            .apply {
                if(previous)setNeutralButton("Previous"){_,_->onPrevious()}
                if(more)setPositiveButton("More rolls"){_,_->onMore()}
            }.create()
        if(rolls.isEmpty())list.addView(label("No finished rolls",14f,muted).apply {
            setPadding(dp(8),dp(16),dp(8),dp(16))
        })
        rolls.forEach {roll->
            val status=when {
                roll.ready -> "DEVELOPED"
                roll.developed>0 -> "${roll.developed}/${roll.count} DEVELOPED"
                roll.count==0 -> "EMPTY"
                else -> "AWAITING LAB"
            }
            val row=LinearLayout(activity).apply {
                orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(5),dp(4),dp(6),dp(4))
                background=shape(body,if(roll.ready)border else amber)
                contentDescription="${roll.name}, ${roll.loadedFilm}, ${roll.count} exposures, $status"
                isFocusable=true
                setOnClickListener {dialog.dismiss();onRoll(roll.id)}
            }
            val counter=label("%02d\n/36".format(roll.count),14f,amber,true).apply {
                gravity=Gravity.CENTER;typeface=Typeface.MONOSPACE
                background=shape(control,border)
            }
            row.addView(counter,LinearLayout.LayoutParams(dp(42),-1))
            val details=LinearLayout(activity).apply {
                orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_VERTICAL
                setPadding(dp(8),0,0,0)
            }
            details.addView(label(roll.name,15f,ink,true))
            details.addView(label(roll.loadedFilm,11f,muted))
            details.addView(label(status,10f,if(roll.ready)muted else amber,true))
            row.addView(details,LinearLayout.LayoutParams(0,-1,1f))
            list.addView(row,LinearLayout.LayoutParams(-1,dp(74)).apply {bottomMargin=dp(5)})
        }
        return dialog
    }
}
