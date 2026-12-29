package com.simoneluconi.gccamera.ui.widget

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.simoneluconi.gccamera.R

/** A compact register of current shooting values. Tap one row to reveal its choices.
 * No horizontal scrolling; all options remain available in the vertical menu. */
class QuickMenuView(context: Context, attrs: AttributeSet?) : ScrollView(context, attrs) {
    class Row(
        val key: String,
        val label: String,
        val options: List<Pair<String, String>>,
        val selected: String,
        val section: String = "",
    )

    var onChange: ((key: String, value: String) -> Unit)? = null
    private val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private data class Entry(val header:LinearLayout,val choices:LinearLayout,val indicator:TextView)
    private var expanded:Entry?=null

    init {
        val p=dp(8f).toInt()
        content.setPadding(p,p,p,p)
        addView(content)
        isVerticalScrollBarEnabled=true
        isFillViewport=false
        background=GradientDrawable().apply {
            setColor(color(R.color.slr_body))
            setStroke(dp(1f).toInt().coerceAtLeast(1),color(R.color.slr_border))
        }
    }

    fun clear() {
        content.removeAllViews()
        expanded=null
    }

    fun setRows(rows: List<Row>) {
        clear()
        var section: String? = null
        for(row in rows) {
            if(row.section!=section) {
                section=row.section
                if(section.isNotEmpty()) content.addView(sectionTitle(section))
            }
            content.addView(rowView(row))
        }
        scrollTo(0,0)
    }

    private fun sectionTitle(value:String)=TextView(context).apply {
        text=value.uppercase()
        textSize=10f
        letterSpacing=.08f
        typeface=MEDIUM
        setTextColor(color(R.color.slr_amber))
        setPadding(dp(6f).toInt(),dp(7f).toInt(),0,dp(3f).toInt())
    }

    private fun rowView(row:Row):LinearLayout {
        val group=LinearLayout(context).apply {orientation=LinearLayout.VERTICAL}
        val header=LinearLayout(context).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            minimumHeight=dp(41f).toInt()
            setPadding(dp(8f).toInt(),dp(3f).toInt(),dp(6f).toInt(),dp(3f).toInt())
            setBackgroundResource(R.drawable.camera_nav_button)
            isFocusable=true
        }
        val title=TextView(context).apply {
            text=row.label
            textSize=13f
            setTextColor(color(R.color.slr_ink))
        }
        val value=TextView(context).apply {
            textSize=14f
            gravity=Gravity.END or Gravity.CENTER_VERTICAL
            setTextColor(color(R.color.slr_amber))
            typeface=MEDIUM
            maxLines=2
        }
        val arrow=TextView(context).apply {
            text="›";textSize=18f
            gravity=Gravity.CENTER
            setTextColor(color(R.color.slr_muted))
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        title.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        value.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        header.addView(title,LinearLayout.LayoutParams(0,-2,1f))
        header.addView(value,LinearLayout.LayoutParams(0,-2,1.4f).apply {marginStart=dp(6f).toInt()})
        header.addView(arrow,LinearLayout.LayoutParams(dp(20f).toInt(),-2))
        group.addView(header,LinearLayout.LayoutParams(-1,-2))
        val options=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL
            visibility=View.GONE
            setBackgroundColor(color(R.color.slr_recess))
        }
        group.addView(options,LinearLayout.LayoutParams(-1,-2))
        group.addView(View(context).apply {setBackgroundColor(color(R.color.slr_border))},
            LinearLayout.LayoutParams(-1,dp(1f).toInt().coerceAtLeast(1)))
        val entry=Entry(header,options,arrow)
        var selected=row.selected
        val optionViews=mutableListOf<Pair<String,TextView>>()
        fun refresh() {
            value.text=row.options.firstOrNull {it.first==selected}?.second ?: selected
            header.contentDescription="${row.label}: ${value.text}"
            optionViews.forEach { (key,view)->
                view.isSelected=key==selected
                view.setTextColor(color(if(key==selected)R.color.slr_amber else R.color.slr_ink))
            }
        }
        for((key,label) in row.options) {
            val option=TextView(context).apply {
                text=label
                textSize=14f
                gravity=Gravity.CENTER_VERTICAL
                minimumHeight=dp(40f).toInt()
                setPadding(dp(18f).toInt(),dp(5f).toInt(),dp(8f).toInt(),dp(5f).toInt())
                setBackgroundResource(R.drawable.camera_nav_button)
                isFocusable=true
                setOnClickListener {
                    val changed=selected!=key
                    selected=key
                    refresh()
                    collapse(entry)
                    if(changed) onChange?.invoke(row.key,key)
                }
            }
            options.addView(option,LinearLayout.LayoutParams(-1,-2))
            optionViews.add(key to option)
        }
        refresh()
        header.setOnClickListener {
            if(expanded===entry) collapse(entry)
            else {
                expanded?.let(::collapse)
                expanded=entry
                entry.header.isSelected=true
                entry.indicator.text="⌄"
                options.visibility=View.VISIBLE
                post { if(expanded===entry) smoothScrollTo(0,group.top) }
            }
        }
        return group
    }

    private fun collapse(entry:Entry) {
        entry.choices.visibility=View.GONE
        entry.header.isSelected=false
        entry.indicator.text="›"
        if(expanded===entry)expanded=null
    }
}
