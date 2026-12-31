package com.simoneluconi.gccamera.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Only finished, fully developed rolls are eligible. Serial lab worker; original files are read-only. */
class RollExport(private val context: Context) {
    private val store=RollStore.get(context)
    private val lab=FilmLab(context)
    private val resolver=context.contentResolver

    private fun finished(id:String):Pair<FilmRoll,List<RollFrame>> {
        val roll=checkNotNull(store.get(id))
        check(roll.ready)
        val frames=store.frames(id)
        check(frames.size==roll.count && frames.all {it.committed && it.output!=null})
        return roll to frames
    }
    private fun open(uri:Uri):InputStream=checkNotNull(resolver.openInputStream(uri))
    /** A maximum 1200x1108 sheet plus one sampled thumbnail. */
    fun contactSheet(id:String):Bitmap {
        val (roll,frames)=finished(id)
        val grid=SheetGrid(frames.size)
        val cols=grid.columns;val cellW=grid.cellWidth;val cellH=grid.cellHeight
        val margin=grid.margin;val head=grid.header
        val sheet=Bitmap.createBitmap(grid.width,grid.height,Bitmap.Config.ARGB_8888)
        try {
            val c=Canvas(sheet);c.drawColor(0xff191610.toInt())
            val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {color=0xffefdfbf.toInt();textSize=28f}
            val date=SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date(roll.startedAt))
            val room=sheet.width-2f*margin
            fun heading(value:String,y:Float) {
                c.drawText(value.take(p.breakText(value,true,room,null)),margin.toFloat(),y,p)
            }
            p.typeface=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL)
            val serial=roll.id.take(8).uppercase(Locale.US)
            p.textSize=18f
            p.color=0xffe8b361.toInt()
            c.drawText(serial,sheet.width-margin-p.measureText(serial),34f,p)
            p.textSize=28f
            p.color=0xfff2e9d6.toInt()
            c.drawText(roll.name.take(p.breakText(roll.name,true,room-132f,null)),margin.toFloat(),36f,p)
            p.textSize=20f
            p.typeface=android.graphics.Typeface.MONOSPACE
            p.color=0xffe8b361.toInt()
            heading("${frames.size}/${roll.capacity}   $date   ${roll.loadedFilm}",64f)
            c.drawRect(margin.toFloat(),73f,(sheet.width-margin).toFloat(),75f,p)
            p.textSize=17f
            for((i,frame) in frames.withIndex()) {
                val x=margin+(i%cols)*cellW;val y=head+(i/cols)*cellH
                p.color=0xff090907.toInt()
                c.drawRect(x+1f,y-5f,x+cellW-1f,y+158f,p)
                p.color=0xffce9d55.toInt()
                for(hole in 0..7)c.drawRect(x+46f+hole*18,y+142f,x+56f+hole*18,y+150f,p)
                val b=RollImage.decode(checkNotNull(resolver.openFileDescriptor(lab.viewDeveloped(frame),"r")),480)
                try {
                    val scale=minOf((cellW-12f)/b.width,132f/b.height)
                    val w=b.width*scale;val h=b.height*scale
                    val left=x+(cellW-w)/2;val top=y+(132-h)/2
                    c.drawBitmap(b,null,RectF(left,top,left+w,top+h),p)
                } finally {b.recycle()}
                c.drawText("%02d".format(Locale.US,frame.number),x+6f,y+153f,p)
            }
            return sheet
        } catch(t:Throwable) {sheet.recycle();throw t}
    }
    fun writeSheet(id:String,uri:Uri) {
        val sheet=contactSheet(id)
        try {checkNotNull(resolver.openOutputStream(uri,"w")).use {check(sheet.compress(Bitmap.CompressFormat.JPEG,95,it))}}
        finally {sheet.recycle()}
        android.util.Log.i("GcRoll","contact sheet exported roll=$id")
    }
    /** Flat JPEG set for delivery. Never include private negatives or the backup manifest. */
    fun positives(id:String,uri:Uri) {
        val frames=finished(id).second
        val sources=frames.map {it to lab.viewDeveloped(it)}
        check(sources.none {it.second==uri})
        ZipOutputStream(checkNotNull(resolver.openOutputStream(uri,"w")).buffered()).use { zip ->
            zip.setLevel(0)
            for((frame,source) in sources) {
                zip.putNextEntry(ZipEntry("GC_${id.take(8)}_%02d.jpg".format(Locale.US,frame.number)))
                open(source).use {RollBackup.copyDigest(it,zip,frame.outputBytes)}
                zip.closeEntry()
            }
        }
    }
    /** Version 2 backup: finished rolls including queued/partially developed ones. */
    fun archive(id:String,uri:Uri) {
        val roll=checkNotNull(store.get(id))
        check(roll.finishedAt!=null && !roll.pending && roll.count in 1..roll.capacity)
        val frames=store.frames(id)
        check(frames.size==roll.count && frames.all {it.committed})
        val sources=frames.map { f -> Triple(f,if(f.output!=null)lab.backupDeveloped(f) else null,
            if(f.discarded)null else lab.backupNegative(f)) }
        val manifest=JSONObject().apply {
            put("format","gc2-roll-backup-2");put("id",roll.id);put("name",roll.name)
            put("stock",roll.loadedFilm);put("profile",roll.profile);put("recipe",roll.recipe ?: JSONObject.NULL)
            put("recipeId",roll.recipeId ?: JSONObject.NULL);put("startedAt",roll.startedAt);put("finishedAt",checkNotNull(roll.finishedAt))
            put("printOptions",roll.printOptions);put("capacity",roll.capacity);put("manualAdvance",roll.manualAdvance);put("dateImprint",roll.dateImprint)
        }
        val entries=JSONArray()
        ZipOutputStream(checkNotNull(resolver.openOutputStream(uri,"w")).buffered()).use { zip ->
            zip.setLevel(0)
            fun add(name:String,stream:InputStream,expected:Long):String {
                return stream.use {
                    zip.putNextEntry(ZipEntry(name))
                    val sha=RollBackup.copyDigest(it,zip,expected)
                    zip.closeEntry()
                    sha
                }
            }
            for((f,developed,negative) in sources) {
                check(developed!=null || negative!=null)
                val basename="%02d.jpg".format(Locale.US,f.number)
                val photoPath=if(developed!=null)"developed/$basename" else null
                val negativePath=if(negative!=null)"negatives/$basename" else null
                val photoSha=if(developed!=null)add(checkNotNull(photoPath),open(developed),f.outputBytes) else null
                val negativeSha=if(negative!=null)add(checkNotNull(negativePath),negative.inputStream(),f.bytes) else null
                entries.put(JSONObject().apply {
                    put("frame",f.number);put("captureId",f.id);put("takenAt",f.takenAt);put("imprintDate",f.imprintDate ?: JSONObject.NULL)
                    put("style",f.style);put("recipe",f.recipe ?: JSONObject.NULL);put("quality",f.quality)
                    put("originalBytes",f.bytes)
                    put("developed",photoPath ?: JSONObject.NULL);put("developedBytes",if(developed!=null)f.outputBytes else 0)
                    put("developedSha256",photoSha ?: JSONObject.NULL)
                    put("negative",negativePath ?: JSONObject.NULL);put("negativeBytes",if(negative!=null)f.bytes else 0)
                    put("negativeSha256",negativeSha ?: JSONObject.NULL)
                })
            }
            manifest.put("frames",entries)
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        android.util.Log.i("GcRoll","roll backup exported roll=$id frames=${frames.size}")
    }
}
