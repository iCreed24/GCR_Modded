package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.camera.CameraController
import com.simoneluconi.gccamera.camera.FilmStock

/** One technical proof from the same camera frame. No continuously rendered thumbnails. */
internal class FilmProofDialog(
    private val activity: Activity, private val stock: FilmStock,
    reference: FilmStock?, private val onReference: (FilmStock?)->Unit,
    private val onRefresh: ()->Unit, private val onCustomize: ()->Unit,
    private val onBack: ()->Unit
) {
    val dialog=Dialog(activity)
    private val ink=Color.rgb(244,239,226)
    private val amber=Color.rgb(243,180,92)
    private val muted=Color.rgb(182,176,160)
    private val dark=Color.rgb(22,22,20)
    private fun dp(n:Int)=(n*activity.resources.displayMetrics.density).toInt()
    private fun txt(s:String,sp:Float,color:Int=ink)=TextView(activity).apply {
        text=s; textSize=sp; setTextColor(color); gravity=Gravity.CENTER
        includeFontPadding=false
        typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
    }
    private fun border(color:Int)=GradientDrawable().apply {
        setColor(color); setStroke(dp(1).coerceAtLeast(1),0xff805635.toInt())
        cornerRadius=dp(2).toFloat()
    }
    private fun action(label:String, click:()->Unit)=txt(label,12f).apply {
        background=border(0xff302e28.toInt()); setPadding(dp(4),0,dp(4),0)
        setOnClickListener { click() }
    }
    private val labelA=txt("",12f,amber)
    private val labelB=txt("B: "+stock.name,12f,amber)
    private val a=ImageView(activity).apply { scaleType=ImageView.ScaleType.FIT_CENTER; setBackgroundColor(Color.BLACK) }
    private val b=ImageView(activity).apply { scaleType=ImageView.ScaleType.FIT_CENTER; setBackgroundColor(Color.BLACK) }
    private val status=txt(activity.getString(R.string.proof_wait),11f,muted)
    private val pin=action("") {}
    private var referenceStock=reference

    init {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL; background=border(dark); setPadding(dp(8),dp(5),dp(8),dp(5))
        }
        val title=txt(stock.name,18f,ink).apply { gravity=Gravity.CENTER_VERTICAL }
        root.addView(title,LinearLayout.LayoutParams(-1,dp(29)))
        val row=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL }
        fun printPane(label:TextView,image:ImageView) = LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL; background=border(0xff241d15.toInt()); setPadding(dp(5),dp(4),dp(5),dp(4))
            label.maxLines=2; addView(label,LinearLayout.LayoutParams(-1,dp(30)))
            addView(image,LinearLayout.LayoutParams(-1,0,1f))
        }
        row.addView(printPane(labelA,a),LinearLayout.LayoutParams(0,-1,1f).apply { marginEnd=dp(3) })
        row.addView(printPane(labelB,b),LinearLayout.LayoutParams(0,-1,1f).apply { marginStart=dp(3) })
        root.addView(row,LinearLayout.LayoutParams(-1,0,1f))
        val r=stock.recipe
        val spec=txt(activity.getString(R.string.proof_settings,stock.speed,r.contrast,r.saturation,r.warmth,r.tint,r.shadows,r.highlights,r.grain),11f,ink)
            .apply { maxLines=2 }
        root.addView(spec,LinearLayout.LayoutParams(-1,dp(31)))
        val spectral=com.simoneluconi.gccamera.camera.FilmLutCatalog.isSpectral(r.base)
        root.addView(txt(com.simoneluconi.gccamera.camera.FilmLutCatalog.attribution(r.base) +
            if(spectral) "\nM-Film / GC adaptation · not sensor-calibrated" else "",10f,muted),
            LinearLayout.LayoutParams(-1,dp(if(spectral) 30 else 17)))
        root.addView(status,LinearLayout.LayoutParams(-1,dp(24)))
        val actions=LinearLayout(activity).apply { orientation=LinearLayout.HORIZONTAL }
        fun add(v:TextView) {
            actions.addView(v,LinearLayout.LayoutParams(0,dp(40),1f).apply { marginStart=dp(2); marginEnd=dp(2) })
        }
        add(action(activity.getString(R.string.proof_back)) { onBack() })
        add(pin)
        add(action(activity.getString(R.string.proof_refresh)) { onRefresh() })
        add(action(activity.getString(R.string.proof_customize)) { onCustomize() })
        root.addView(actions)
        pin.setOnClickListener {
            val next=if(referenceStock!=null) null else stock
            setReference(next)
            onReference(next)
        }
        // Long-press the A label to return to neutral even when another stock is pinned.
        labelA.setOnLongClickListener { setReference(null); onReference(null); true }
        setReference(reference)
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDecorFitsSystemWindows(false)
        }
        dialog.setOnKeyListener { _,key,_ -> key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT) }
    }

    private fun setReference(value:FilmStock?) {
        referenceStock=value
        labelA.text=activity.getString(R.string.proof_a,value?.name ?: activity.getString(R.string.proof_neutral))
        labelA.contentDescription=activity.getString(R.string.proof_reset_hint,labelA.text)
        pin.text=activity.getString(if(value!=null) R.string.proof_reset else R.string.proof_pin)
    }
    fun show() {
        dialog.show()
        val decor=activity.window.decorView
        dialog.window?.apply {
            setLayout((decor.width*.88f).toInt(),(decor.height*.95f).toInt())
            insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
    fun loading() {
        a.setImageDrawable(null); b.setImageDrawable(null)
        status.text=activity.getString(R.string.proof_wait)
    }
    fun display(proof:CameraController.FilmProof?) {
        if(!dialog.isShowing) return
        if(proof==null) {
            status.text=activity.getString(R.string.proof_failed)
            return
        }
        a.setImageBitmap(Bitmap.createBitmap(proof.reference,proof.width,proof.height,Bitmap.Config.ARGB_8888))
        b.setImageBitmap(Bitmap.createBitmap(proof.candidate,proof.width,proof.height,Bitmap.Config.ARGB_8888))
        status.text=activity.getString(R.string.proof_note)
    }
}
