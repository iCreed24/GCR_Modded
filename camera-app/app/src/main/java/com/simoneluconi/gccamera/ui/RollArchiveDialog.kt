package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.app.Dialog
import com.simoneluconi.gccamera.storage.FilmRoll

/** The same camera-style register as the loaded-roll and development panels. */
internal object RollArchiveDialog {
    fun create(activity:Activity, rolls:List<FilmRoll>, previous:Boolean, more:Boolean,
               onRoll:(String)->Unit, onPrevious:()->Unit, onMore:()->Unit, onBack:()->Unit):Dialog {
        val panel=RollPanel(activity,"Film lab / archive",onBack=onBack)
        if(rolls.isEmpty())panel.note("No finished rolls")
        rolls.forEach {roll->panel.archiveRow(roll) {onRoll(roll.id)}}
        if(previous)panel.footer("Previous") {onPrevious()}
        if(more)panel.footer("More rolls",primary=true) {onMore()}
        return panel.dialog
    }
}
