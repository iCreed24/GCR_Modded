package com.simoneluconi.gccamera.storage

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import com.simoneluconi.gccamera.camera.FilmRecipe
import com.simoneluconi.gccamera.camera.FilmSimulation
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** Serial lab worker. Never extract archive paths or trust a manifest's filenames. */
class RollBackup(private val context:Context) {
    private val store=RollStore.get(context)
    private val lab=FilmLab(context)
    private val resolver=context.contentResolver

    private data class Photo(val entry:ZipEntry,val sha:String)
    private data class Staged(val frame:RollFrame,val negative:Photo?,val developed:Photo?)
    private fun JSONObject.nullString(key:String):String? = if(isNull(key))null else getString(key)
    private fun uuid(s:String):String {check(UUID.fromString(s).toString()==s);return s}
    private fun label(s:String,max:Int):String {check(s.isNotBlank() && s.length<=max && s.none{it.isISOControl()});return s}
    private fun recipe(style:Int,s:String?):String? {
        check(if(style==5) s!=null && FilmRecipe.decode(s).encode()==s else s==null)
        return s
    }
    private fun verifyZip(zip:ZipFile,e:ZipEntry,out:OutputStream?=null):String {
        val crc=CRC32()
        val sha=CheckedInputStream(zip.getInputStream(e),crc).use {copyDigest(it,out,e.size)}
        check(crc.value==e.crc) {"ZIP CRC mismatch"}
        return sha
    }
    private fun validatePhoto(zip:ZipFile,e:ZipEntry,expected:Long,sha:String?,frameId:String,rollId:String,developed:Boolean,date:String?):Photo {
        check(e.size==expected && expected in 4..MAX_PHOTO && e.crc>=0)
        val calculated=verifyZip(zip,e)
        if(sha!=null)check(calculated==sha) {"Photo checksum mismatch"}
        zip.getInputStream(e).buffered().use {
            check(JpegMeta.matchesRoll(it,frameId,developed,if(developed)date else null,rollId)) {"JPEG identity mismatch"}
            // Header validation alone is insufficient; EOI must be the last two bytes.
            var previous=-1;var last=-1;val b=ByteArray(65536)
            while(true) {
                val n=it.read(b);if(n<0)break
                if(n>=2){previous=b[n-2].toInt() and 255;last=b[n-1].toInt() and 255}
                else if(n==1){previous=last;last=b[0].toInt() and 255}
            }
            check(previous==255 && last==217) {"Truncated JPEG"}
        }
        return Photo(e,calculated)
    }

    /** Destination volume explicitly chosen by camera storage setting. */
    fun restore(uri:Uri,volume:String,progress:(Int,Int)->Unit):String {
        val root=lab.root(volume)
        // Single serial worker; interrupted input spool is disposable, not a negative.
        val spool=File(root,".restore-input.zip")
        check(!spool.exists() || spool.delete())
        try {
            checkNotNull(resolver.openInputStream(uri)).use {input->
                FileOutputStream(spool).use {out->
                    val buffer=ByteArray(65536);var total=0L
                    while(true) {
                        val n=input.read(buffer);if(n<0)break
                        total+=n;check(total<=MAX_ARCHIVE && root.usableSpace>n+RESERVE) {"Backup too large or insufficient storage"}
                        out.write(buffer,0,n)
                    }
                    out.fd.sync()
                }
            }
            return ZipFile(spool).use {zip->restoreZip(zip,root,volume,progress)}
        } finally {
            if(spool.exists() && !spool.delete())Log.w("GcRoll","restore spool cleanup failed")
        }
    }
    private fun restoreZip(zip:ZipFile,root:File,volume:String,progress:(Int,Int)->Unit):String {
        val entries=linkedMapOf<String,ZipEntry>()
        val iterator=zip.entries()
        var total=0L
        while(iterator.hasMoreElements()) {
            val e=iterator.nextElement()
            check(!e.isDirectory && entries.size<73 && entries.put(e.name,e)==null) {"Unexpected ZIP entry"}
            check(e.name=="manifest.json" || e.name.matches(Regex("(negatives|developed)/[0-9]{2}\\.jpg")))
            check(e.size in 1..(if(e.name=="manifest.json")MAX_MANIFEST else MAX_PHOTO))
            total+=e.size;check(total<=MAX_ARCHIVE)
        }
        val me=checkNotNull(entries.remove("manifest.json"))
        val bytes=ByteArrayOutputStream(me.size.toInt());verifyZip(zip,me,bytes)
        val m=JSONObject(bytes.toString("UTF-8"))
        val format=m.getString("format")
        check(format=="gc2-roll-backup-2" || format=="gc2-roll-export-1") {"Unsupported backup format"}
        val v2=format=="gc2-roll-backup-2"
        val id=uuid(m.getString("id"))
        check(store.get(id)==null) {"Roll already exists; existing roll was not changed"}
        val name=label(m.getString("name"),40)
        val stock=label(m.getString("stock"),80)
        val profile=FilmSimulation.entries.firstOrNull {it.id==m.getString("profile")} ?: error("Unknown film profile")
        val lockedRecipe=recipe(profile.software,m.nullString("recipe"))
        val recipeId=m.nullString("recipeId")?.also {label(it,128)}
        val started=m.getLong("startedAt");val finished=m.getLong("finishedAt")
        check(started>0 && finished>0)
        val manual=m.getBoolean("manualAdvance")
        val imprint=m.optBoolean("dateImprint",false)
        val frames=m.getJSONArray("frames")
        check(frames.length() in 1..36)
        val ids=hashSetOf<String>()
        val staged=ArrayList<Staged>()
        val folder=RESTORE_FOLDER
        val rollDir=File(root,id)
        for(i in 0 until frames.length()) {
            val f=frames.getJSONObject(i)
            val number=f.getInt("frame");check(number==i+1)
            val frameId=uuid(f.getString("captureId"))
            check(ids.add(frameId) && !store.containsFrame(frameId)) {"Duplicate capture identity"}
            val taken=f.getLong("takenAt");check(taken>0)
            val style=f.getInt("style");check(style==profile.software)
            val fr=recipe(style,f.nullString("recipe"));check(fr==lockedRecipe)
            val quality=f.getInt("quality");check(quality in 1..100)
            val date=f.nullString("imprintDate")
            check(if(imprint)date!=null && date.matches(Regex("[0-9]{2}\\.[0-9]{2}\\.[0-9]{2}")) else date==null)
            val basename="%02d.jpg".format(Locale.US,number)
            fun photo(key:String,developed:Boolean):Photo? {
                val path=f.nullString(key);val size=f.getLong(key+"Bytes");val hash=f.nullString(key+"Sha256")
                if(path==null){check(size==0L && hash==null);return null}
                check(path=="$key"+(if(developed)"" else "s")+"/$basename")
                if(v2)check(hash!=null && hash.matches(Regex("[0-9a-f]{64}")))
                val entry=checkNotNull(entries.remove(path))
                return validatePhoto(zip,entry,size,hash,frameId,id,developed,date)
            }
            val neg=photo("negative",false);val dev=photo("developed",true)
            check(neg!=null || dev!=null)
            if(!v2)check(dev!=null)
            val originalBytes=if(v2)f.getLong("originalBytes") else neg?.entry?.size ?: dev!!.entry.size
            check(originalBytes in 4..MAX_PHOTO && (neg==null || neg.entry.size==originalBytes))
            val frame=RollFrame(frameId,id,number,File(rollDir,"$frameId.jpg").path,volume,folder,taken,style,fr,quality,
                originalBytes,true,null,0,neg==null,date)
            staged.add(Staged(frame,neg,dev))
        }
        check(entries.isEmpty()) {"Unreferenced files in backup"}
        // Preflight accessible existing files as well as archive media. Reject a
        // backup from before development if matching-name JPEGs already exist.
        for((frame,neg,dev) in staged) {
            val file=File(frame.path)
            if(file.exists() && neg!=null) {
                check(file.isFile && file.length()==neg.entry.size &&
                    file.inputStream().use {copyDigest(it,null,neg.entry.size)}==neg.sha) {"Existing negative differs"}
            }
            val previous=findExisting(outputName(frame))
            check(previous.size<=1) {"Ambiguous existing JPEG"}
            previous.firstOrNull()?.let {e->
                check(dev!=null) {"A newer developed JPEG exists; use a later backup"}
                if(matches(e.uri,dev)) check(!e.pending || e.owner==context.packageName)
                else check(e.pending && e.owner==context.packageName && e.path=="DCIM/$RESTORE_FOLDER/") {"Existing JPEG differs"}
            }
        }
        // Everything in the ZIP is verified before the first write. Reserve conservative
        // space for both the spool and restored media; the spool already occupies disk.
        check(root.usableSpace>total+RESERVE) {"Not enough space for restored roll"}
        check(rollDir.isDirectory || rollDir.mkdirs())
        val restored=ArrayList<RollFrame>()
        for((frame,neg,dev) in staged) {
            if(neg!=null) {
                val file=File(frame.path)
                if(file.exists()) {
                    check(file.isFile && file.length()==neg.entry.size && file.inputStream().use {copyDigest(it,null,neg.entry.size)}==neg.sha) {"Existing negative differs"}
                } else {
                    val part=File(rollDir,"${frame.id}.restore-part")
                    check(!part.exists() || part.delete())
                    try {
                        FileOutputStream(part).use {out->check(verifyZip(zip,neg.entry,out)==neg.sha);out.fd.sync()}
                        check(!file.exists() && part.renameTo(file))
                    } finally {if(part.exists())part.delete()}
                }
            }
            val output=dev?.let {restoreJPEG(zip,frame,it)}
            restored.add(frame.copy(output=output?.toString(),outputBytes=dev?.entry?.size ?: 0))
            progress(restored.size,staged.size)
        }
        val roll=FilmRoll(id,name,stock,profile.id,lockedRecipe,recipeId,manual,false,started,finished,
            restored.size,false,restored.count{it.output!=null},imprint)
        store.restore(roll,restored)
        Log.i("GcRoll","restored roll=$id frames=${restored.size}")
        return id
    }

    private data class Existing(val uri:Uri,val pending:Boolean,val owner:String?,val path:String?)
    @Suppress("DEPRECATION")
    private fun findExisting(name:String):List<Existing> {
        val result=ArrayList<Existing>()
        for(volume in MediaStore.getExternalVolumeNames(context)) {
            val collection=MediaStore.Images.Media.getContentUri(volume)
            resolver.query(MediaStore.setIncludePending(collection),
                arrayOf(MediaStore.Images.Media._ID,MediaStore.MediaColumns.IS_PENDING,
                    MediaStore.MediaColumns.OWNER_PACKAGE_NAME,MediaStore.MediaColumns.RELATIVE_PATH),
                "${MediaStore.MediaColumns.DISPLAY_NAME}=?",arrayOf(name),null)?.use {c->
                while(c.moveToNext())result.add(Existing(ContentUris.withAppendedId(collection,c.getLong(0)),c.getInt(1)==1,c.getString(2),c.getString(3)))
            } ?: error("Cannot check existing media")
        }
        return result
    }
    private fun matches(uri:Uri,p:Photo):Boolean = runCatching {
        checkNotNull(resolver.openInputStream(uri)).use {copyDigest(it,null,p.entry.size)}==p.sha
    }.getOrDefault(false)
    private fun outputName(f:RollFrame)="GC_ROLL_${f.rollId.replace("-","")}_${"%02d".format(Locale.US,f.number)}.jpg"
    private fun restoreJPEG(zip:ZipFile,f:RollFrame,p:Photo):Uri {
        val name=outputName(f)
        val previous=findExisting(name)
        check(previous.size<=1) {"Ambiguous existing JPEG"}
        previous.firstOrNull()?.let {e->
            if(matches(e.uri,p)) {
                if(e.pending) {
                    check(e.owner==context.packageName)
                    check(resolver.update(e.uri,ContentValues().apply {put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)==1)
                }
                return e.uri
            }
            // Only our unpublished restore-specific temp is disposable. Never touch a
            // published matching-name file or an unrelated app's pending file.
            check(e.pending && e.owner==context.packageName && e.path=="DCIM/$RESTORE_FOLDER/") {"Existing JPEG differs"}
            check(resolver.delete(e.uri,null,null)==1)
        }
        val uri=checkNotNull(resolver.insert(MediaStore.Images.Media.getContentUri(f.volume),ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,name);put(MediaStore.MediaColumns.MIME_TYPE,"image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH,"DCIM/$RESTORE_FOLDER/")
            put(MediaStore.Images.Media.DATE_TAKEN,f.takenAt);put(MediaStore.MediaColumns.IS_PENDING,1)
        }))
        var published=false
        try {
            val actual=resolver.query(uri,arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),null,null,null)?.use {
                if(it.moveToFirst())it.getString(0) else null
            }
            check(actual==name) {"Output name collision"}
            checkNotNull(resolver.openOutputStream(uri,"w")).use {check(verifyZip(zip,p.entry,it)==p.sha)}
            check(matches(uri,p))
            check(resolver.update(uri,ContentValues().apply {put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)==1)
            published=true
            return uri
        } finally {
            if(!published)runCatching {resolver.delete(uri,null,null)}
        }
    }

    companion object {
        private const val MAX_PHOTO=32L*1024*1024
        private const val MAX_MANIFEST=128L*1024
        private const val MAX_ARCHIVE=73L*MAX_PHOTO
        private const val RESERVE=32L*1024*1024
        private const val RESTORE_FOLDER="GC2_Restored"
        /** Checks length while copying, never trusts an advertised ZIP size. */
        internal fun copyDigest(input:InputStream,out:OutputStream?,expected:Long):String {
            check(expected in 1..MAX_PHOTO)
            val digest=MessageDigest.getInstance("SHA-256")
            val b=ByteArray(65536);var count=0L
            while(true) {
                val n=input.read(b);if(n<0)break
                count+=n;check(count<=expected) {"File longer than manifest"}
                digest.update(b,0,n);out?.write(b,0,n)
            }
            check(count==expected) {"File shorter than manifest"}
            return digest.digest().joinToString("") {"%02x".format(Locale.US,it.toInt() and 255)}
        }
    }
}
