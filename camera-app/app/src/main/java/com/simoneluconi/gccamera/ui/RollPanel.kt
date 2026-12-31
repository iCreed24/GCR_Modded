package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.storage.FilmRoll

/** Shared roll-handling console: fixed controls, scrolling register, no platform alert-list chrome. */
internal class RollPanel(private val activity:Activity, title:String, onBack:(()->Unit)?=null) {
    val dialog=Dialog(activity,R.style.Theme_GcCamera_FilmDialog)
    private val ink=activity.getColor(R.color.slr_ink)
    private val muted=activity.getColor(R.color.slr_muted)
    private val amber=activity.getColor(R.color.slr_amber)
    private val recess=activity.getColor(R.color.slr_recess)
    private val surface=activity.getColor(R.color.slr_control)
    private val border=activity.getColor(R.color.slr_border)
    private val dangerColor=0xFFFF9A79.toInt()
    private val root=LinearLayout(activity).apply {
        orientation=LinearLayout.VERTICAL
        setPadding(dp(8),dp(6),dp(8),dp(6))
        setBackgroundColor(activity.getColor(R.color.slr_body))
        isFocusableInTouchMode=true
    }
    private val body=LinearLayout(activity).apply {
        orientation=LinearLayout.VERTICAL
        setPadding(0,dp(6),0,dp(6))
    }
    private val footer=LinearLayout(activity).apply {
        orientation=LinearLayout.HORIZONTAL
        gravity=Gravity.CENTER_VERTICAL
        visibility=View.GONE
    }
    init {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val header=LinearLayout(activity).apply {gravity=Gravity.CENTER_VERTICAL}
        if(onBack!=null) header.addView(key("‹",false,false) {dialog.dismiss();onBack()}.apply {
            contentDescription="Back"
        },LinearLayout.LayoutParams(dp(40),dp(42)).apply {marginEnd=dp(6)})
        header.addView(label(title,15f,ink,true).apply {
            isAccessibilityHeading=true;letterSpacing=.025f
            maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END
        },
            LinearLayout.LayoutParams(0,-2,1f))
        header.addView(key("×",false,false) {dialog.dismiss()}.apply {
            contentDescription="Close"
        },LinearLayout.LayoutParams(dp(40),dp(42)))
        root.addView(header,LinearLayout.LayoutParams(-1,-2))
        val rule=LinearLayout(activity)
        rule.addView(View(activity).apply {setBackgroundColor(amber)},LinearLayout.LayoutParams(dp(36),-1))
        rule.addView(View(activity).apply {setBackgroundColor(border)},LinearLayout.LayoutParams(0,-1,1f))
        root.addView(rule,LinearLayout.LayoutParams(-1,dp(2)).apply {topMargin=dp(4)})
        val scroll=ScrollView(activity).apply {isFillViewport=false;addView(body)}
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        root.addView(footer,LinearLayout.LayoutParams(-1,-2))
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDecorFitsSystemWindows(false)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
        root.requestFocus()
    }
    fun dp(n:Int)=(n*activity.resources.displayMetrics.density).toInt().coerceAtLeast(if(n==0)0 else 1)
    private fun shape(fill:Int,edge:Int)=GradientDrawable().apply {
        setColor(fill);setStroke(dp(1),edge);cornerRadius=0f
    }
    private fun face(primary:Boolean,danger:Boolean)=StateListDrawable().apply {
        val edge=if(danger)dangerColor else if(primary)amber else border
        addState(intArrayOf(android.R.attr.state_pressed),shape(recess,amber))
        addState(intArrayOf(android.R.attr.state_focused),shape(surface,amber))
        addState(intArrayOf(),shape(if(primary)surface else recess,edge))
    }
    private fun label(value:String,size:Float,tint:Int,bold:Boolean=false)=TextView(activity).apply {
        text=value;textSize=size;setTextColor(tint);includeFontPadding=false
        typeface=Typeface.create("sans-serif",if(bold)Typeface.BOLD else Typeface.NORMAL)
        gravity=Gravity.CENTER_VERTICAL
    }
    private fun key(value:String,primary:Boolean,danger:Boolean,click:()->Unit)=Button(activity).apply {
        text=value;setAllCaps(false);textSize=12f;letterSpacing=.025f
        setTextColor(if(danger)dangerColor else if(primary)amber else ink)
        typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        background=face(primary,danger);stateListAnimator=null;elevation=0f
        minWidth=0;minimumWidth=0;minHeight=0;minimumHeight=0
        setPadding(dp(7),dp(4),dp(7),dp(4));gravity=Gravity.CENTER
        setOnClickListener {click()}
    }
    fun section(value:String) {
        body.addView(label(value.uppercase(java.util.Locale.ROOT),10f,amber,true).apply {
            typeface=Typeface.MONOSPACE;letterSpacing=.075f;isAccessibilityHeading=true
        },LinearLayout.LayoutParams(-1,-2).apply {topMargin=dp(8);bottomMargin=dp(4)})
    }
    fun note(value:String,warning:Boolean=false,mono:Boolean=false) {
        body.addView(label(value,12f,if(warning)dangerColor else muted).apply {
            setPadding(dp(2),dp(6),dp(2),dp(6))
            if(mono) {typeface=Typeface.MONOSPACE;setTextIsSelectable(true)}
        },LinearLayout.LayoutParams(-1,-2))
    }
    fun add(view:View) {body.addView(view,LinearLayout.LayoutParams(-1,-2).apply {bottomMargin=dp(5)})}
    fun action(value:String,detail:String?=null,primary:Boolean=false,danger:Boolean=false,
               enabled:Boolean=true,close:Boolean=true,click:()->Unit) {
        val row=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(10),dp(8),dp(10),dp(8))
            minimumHeight=dp(46)
            background=face(primary,danger)
            isFocusable=true;isEnabled=enabled;alpha=if(enabled)1f else .55f
            contentDescription=if(detail==null)value else "$value, $detail"
        }
        val line=LinearLayout(activity).apply {gravity=Gravity.CENTER_VERTICAL}
        line.addView(label(value,14f,if(danger)dangerColor else if(primary)amber else ink,true),
            LinearLayout.LayoutParams(0,-2,1f))
        line.addView(label("›",19f,if(primary)amber else muted).apply {
            gravity=Gravity.END or Gravity.CENTER_VERTICAL
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        },LinearLayout.LayoutParams(dp(15),-2))
        row.addView(line,LinearLayout.LayoutParams(-1,-2))
        if(detail!=null)row.addView(label(detail,11f,muted).apply {setPadding(0,dp(3),0,0)})
        if(enabled)row.setOnClickListener {if(close)dialog.dismiss();click()}
        add(row)
    }
    fun footer(value:String,primary:Boolean=false,danger:Boolean=false,close:Boolean=true,click:()->Unit) {
        footer.visibility=View.VISIBLE
        footer.addView(key(value,primary,danger) {if(close)dialog.dismiss();click()},
            LinearLayout.LayoutParams(0,dp(44),1f).apply {marginStart=dp(2);marginEnd=dp(2)})
    }
    fun nameField(value:String,caption:String="Roll label",maxLength:Int=40):EditText {
        section(caption)
        return EditText(activity).apply {
            setSingleLine(true);setText(value);textSize=15f;setTextColor(ink)
            setBackgroundResource(R.drawable.camera_input_frame)
            filters=arrayOf(android.text.InputFilter.LengthFilter(maxLength))
            minHeight=dp(44)
            imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        }.also {add(it)}
    }
    fun toggle(value:String,detail:String):Switch {
        val toggle=Switch(activity).apply {
            text=value;textSize=14f;setTextColor(ink);setShowText(false)
            setSwitchMinWidth(dp(44))
            setThumbDrawable(StateListDrawable().apply {
                fun thumb(fill:Int)=shape(fill,border).apply {setSize(dp(19),dp(22))}
                addState(intArrayOf(android.R.attr.state_checked),thumb(amber))
                addState(intArrayOf(),thumb(muted))
            })
            setTrackDrawable(shape(recess,border).apply {setSize(dp(44),dp(24))})
            setSplitTrack(false)
            background=face(false,false)
            setPadding(dp(10),dp(8),dp(10),dp(8));minHeight=dp(48)
        }
        add(toggle);note(detail);return toggle
    }
    fun choice(caption:String,options:List<String>,initial:Int=0):()->Int {
        section(caption)
        var selected=initial
        val row=LinearLayout(activity)
        fun refresh() {
            for(i in options.indices) {
                val button=row.getChildAt(i) as Button
                button.isSelected=i==selected
                button.setTextColor(if(i==selected)recess else ink)
                button.background=if(i==selected)shape(amber,amber) else face(false,false)
            }
        }
        options.forEachIndexed { i,title ->
            row.addView(key(title,false,false) {selected=i;refresh()}.apply {
                typeface=Typeface.MONOSPACE;setPadding(dp(1),0,dp(1),0)
            },
                LinearLayout.LayoutParams(0,dp(44),1f).apply {marginEnd=dp(2)})
        }
        add(row)
        refresh()
        return {selected}
    }
    /** Bit layout mirrors gccore/src/print_finish.h. All effects default off. */
    fun printFinish():()->Int {
        val levels=listOf("Off","Low","Med","High")
        val leak=choice("Light leak",levels)
        val drift=choice("Exposure variation",levels)
        val dust=choice("Dust",levels)
        val scratch=choice("Occasional scratch",levels)
        val border=toggle("Inset border","Covers the outer edge of the print.")
        val mark=toggle("Frame number","Print the exposure number on the lower left.")
        return {
            leak() or (drift() shl 2) or (dust() shl 4) or (scratch() shl 6) or
                (if(border.isChecked)256 else 0) or (if(mark.isChecked)512 else 0)
        }
    }
    fun archiveRow(roll:FilmRoll,click:()->Unit) {
        val status=when {
            roll.ready -> "DEVELOPED"
            roll.developed>0 -> "${roll.developed}/${roll.count} DEVELOPED"
            roll.count==0 -> "EMPTY"
            else -> "AWAITING LAB"
        }
        val row=LinearLayout(activity).apply {
            gravity=Gravity.CENTER_VERTICAL
            minimumHeight=dp(72)
            setPadding(dp(8),dp(7),dp(8),dp(7))
            background=face(!roll.ready,false)
            isFocusable=true
            contentDescription="${roll.name}, ${roll.loadedFilm}, ${roll.count} exposures, $status"
            setOnClickListener {dialog.dismiss();click()}
        }
        row.addView(label("%02d\n/%02d".format(roll.count,roll.capacity),16f,amber,true).apply {
            gravity=Gravity.CENTER;typeface=Typeface.MONOSPACE
            background=shape(recess,border)
        },LinearLayout.LayoutParams(dp(46),dp(54)))
        val details=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL;setPadding(dp(9),0,0,0)
        }
        details.addView(label(roll.name,14f,ink,true))
        details.addView(label(roll.loadedFilm,11f,muted))
        details.addView(label(status,10f,if(roll.ready)muted else amber,true).apply {setPadding(0,dp(3),0,0)})
        row.addView(details,LinearLayout.LayoutParams(0,-2,1f))
        add(row)
    }
    fun rollHeader(roll:FilmRoll) {
        val card=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL;setPadding(dp(10),dp(8),dp(10),dp(8))
            background=shape(recess,border)
        }
        card.addView(label(roll.name,16f,ink,true))
        card.addView(label(roll.loadedFilm,12f,muted))
        val line=LinearLayout(activity).apply {gravity=Gravity.CENTER_VERTICAL}
        val state=when {
            roll.pending -> "RECOVERY REQUIRED"
            roll.ready -> "DEVELOPED"
            roll.finishedAt!=null && roll.count==0 -> "EMPTY"
            roll.finishedAt!=null -> "AWAITING LAB"
            roll.needsAdvance -> "WIND FILM"
            else -> "LOADED"
        }
        line.addView(label(state,10f,amber,true),LinearLayout.LayoutParams(0,-2,1f))
        line.addView(label("%02d/%02d".format(roll.count,roll.capacity),20f,amber,true).apply {typeface=Typeface.MONOSPACE})
        card.addView(line,LinearLayout.LayoutParams(-1,-2).apply {topMargin=dp(8)})
        val marks=object:View(activity) {
            private val p=Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c:Canvas) {
                val step=width.toFloat()/roll.capacity
                for(i in 0 until roll.capacity) {
                    p.color=if(i<roll.developed)amber else if(i<roll.count)0xFF8F7853.toInt() else border
                    val gap=minOf(dp(1).toFloat(),step*.25f)
                    c.drawRect(i*step,0f,(i+1)*step-gap,height.toFloat(),p)
                }
            }
        }.apply {contentDescription="${roll.count} of ${roll.capacity} exposed; ${roll.developed} developed"}
        card.addView(marks,LinearLayout.LayoutParams(-1,dp(14)).apply {topMargin=dp(5)})
        card.addView(label((if(roll.manualAdvance)"Manual advance" else "Automatic advance")+
            (if(roll.dateImprint)" · Date imprint" else "")+(if(roll.printOptions!=0)" · Print effects" else ""),11f,muted).apply {setPadding(0,dp(6),0,0)})
        add(card)
    }
}
