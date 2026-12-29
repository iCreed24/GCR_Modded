package com.simoneluconi.gccamera.ui

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import com.simoneluconi.gccamera.R

/** Camera-style chrome around the platform dialog controller: retain its input, accessibility,
 * scrolling, dismissal and button semantics, without the floating Android card appearance. */
internal class CameraMenu(context: Context) {
    private val themed = ContextThemeWrapper(context,R.style.Theme_GcCamera_FilmDialog)
    private val builder = AlertDialog.Builder(themed)
    private fun text(id:Int)=themed.getText(id)
    fun setTitle(id:Int):CameraMenu=setTitle(text(id))
    fun setTitle(title:CharSequence)=apply {
        builder.setTitle(title)
        val header=LinearLayout(themed).apply {
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(themed.getColor(R.color.slr_recess))
        }
        header.addView(TextView(themed).apply {
            this.text=title
            textSize=15f
            typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
            letterSpacing=.045f
            gravity=Gravity.CENTER_VERTICAL
            setTextColor(themed.getColor(R.color.slr_ink))
            setPadding(dp(themed,14),dp(themed,10),dp(themed,14),dp(themed,10))
            minHeight=dp(themed,42)
            isAccessibilityHeading=true
        },LinearLayout.LayoutParams(-1,-2))
        header.addView(View(themed).apply {setBackgroundColor(themed.getColor(R.color.slr_amber))},
            LinearLayout.LayoutParams(-1,dp(themed,2)))
        builder.setCustomTitle(header)
    }
    fun setMessage(id:Int):CameraMenu=setMessage(text(id))
    fun setMessage(message:CharSequence?)=apply {builder.setMessage(message)}
    fun setView(view:View)=apply {builder.setView(view)}
    fun setItems(items:Array<out CharSequence>,listener:DialogInterface.OnClickListener)=apply {
        val adapter=ArrayAdapter<CharSequence>(themed,R.layout.camera_menu_choice,android.R.id.text1,items.toList())
        builder.setAdapter(adapter,listener)
    }
    fun setPositiveButton(id:Int,listener:DialogInterface.OnClickListener?):CameraMenu=setPositiveButton(text(id),listener)
    fun setPositiveButton(label:CharSequence,listener:DialogInterface.OnClickListener?)=apply {builder.setPositiveButton(label,listener)}
    fun setNegativeButton(id:Int,listener:DialogInterface.OnClickListener?):CameraMenu=setNegativeButton(text(id),listener)
    fun setNegativeButton(label:CharSequence,listener:DialogInterface.OnClickListener?)=apply {builder.setNegativeButton(label,listener)}
    fun setNeutralButton(id:Int,listener:DialogInterface.OnClickListener?):CameraMenu=setNeutralButton(text(id),listener)
    fun setNeutralButton(label:CharSequence,listener:DialogInterface.OnClickListener?)=apply {builder.setNeutralButton(label,listener)}
    fun create():AlertDialog=builder.create().apply {
        setOnKeyListener {_,key,_-> key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT)}
    }
    fun show():AlertDialog=create().also {it.show(); style(it)}

    companion object {
        private fun dp(context:Context,n:Int)=(n*context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
        fun bezel(context:Context,active:Boolean=false):RippleDrawable {
            val shape=GradientDrawable().apply {
                setColor(context.getColor(if(active) R.color.slr_recess else R.color.slr_control))
                setStroke(dp(context,1),context.getColor(if(active) R.color.slr_amber else R.color.slr_border))
                cornerRadius=dp(context,1).toFloat()
            }
            return RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape,null)
        }
        /** Call after show; no listeners, IDs, content views or button callbacks are replaced. */
        fun style(dialog:AlertDialog) {
            val context=dialog.context
            dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
                setColor(context.getColor(R.color.slr_body))
                setStroke(dp(context,1),context.getColor(R.color.slr_border))
            })
            dialog.listView?.apply {
                divider=android.graphics.drawable.ColorDrawable(context.getColor(R.color.slr_border))
                dividerHeight=dp(context,1)
                setBackgroundColor(context.getColor(R.color.slr_body))
            }
            for(which in intArrayOf(AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL)) {
                val button=dialog.getButton(which) ?: continue
                val primary=which==AlertDialog.BUTTON_POSITIVE
                button.background=bezel(context,primary)
                button.setTextColor(context.getColor(if(primary) R.color.slr_amber else R.color.slr_ink))
                button.setAllCaps(false)
                button.textSize=12f
                button.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
                button.minHeight=dp(context,40)
                button.minimumHeight=dp(context,40)
                button.setPadding(dp(context,10),dp(context,4),dp(context,10),dp(context,4))
            }
            dialog.findViewById<TextView>(android.R.id.message)?.apply {
                setTextColor(context.getColor(R.color.slr_ink));textSize=13f
            }
        }
    }
}
