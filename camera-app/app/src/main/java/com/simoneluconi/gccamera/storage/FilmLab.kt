package com.simoneluconi.gccamera.storage

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.util.Log
import com.simoneluconi.gccamera.camera.FilmRecipe
import com.simoneluconi.gccamera.camera.NativeFilm
import java.io.File
import java.io.FileOutputStream

/** Called only on PhotoWriter's serial executor. No full-resolution bitmap allocations. */
class FilmLab(private val context:Context) {
    private val store=RollStore.get(context)
    private val resolver=context.contentResolver
    private val sm=context.getSystemService(StorageManager::class.java)
    internal fun root(volume:String):File {
        val dir=context.getExternalFilesDirs(null).filterNotNull().firstOrNull {
            Environment.getExternalStorageState(it)==Environment.MEDIA_MOUNTED &&
                sm.getStorageVolume(it)?.mediaStoreVolumeName==volume
        } ?: error("Original storage volume not mounted")
        return File(dir,"film-negatives").apply { check(isDirectory || mkdirs()) }
    }
    private fun negative(frame:RollFrame):File {
        val expected=File(root(frame.volume),"${frame.rollId}/${frame.id}.jpg")
        check(expected.canonicalPath==File(frame.path).canonicalPath)
        return expected
    }
    private fun hasEnd(file:File):Boolean = java.io.RandomAccessFile(file,"r").use {
        if(it.length()<4) false else {it.seek(it.length()-2); it.readUnsignedShort()==0xffd9}
    }
    private fun validNegative(frame:RollFrame,file:File):Boolean =
        file.isFile && file.length()==frame.bytes && frame.bytes in 4..MAX &&
            hasEnd(file) && file.inputStream().buffered().use { JpegMeta.matchesRoll(it,frame.id,false) }

    /** Reserve -> write/sync temp -> record expected length -> atomic rename -> commit.
     * A crash after rename is recovered; an incomplete temp never consumes a frame. */
    fun capture(target:StorageTarget.Target,folder:String,jpeg:ByteArray,meta:ShotMeta,c:RollCapture) {
        val dir=File(root(target.volumeName),c.rollId).apply {check(isDirectory || mkdirs())}
        val file=File(dir,"${c.captureId}.jpg")
        val part=File(dir,"${c.captureId}.part")
        check(!file.exists() && !part.exists() && jpeg.size in 4..MAX.toInt())
        check(dir.usableSpace>jpeg.size.toLong()+1024*1024)
        val selection=meta.capture.film
        store.reserve(c,file.path,target.volumeName,folder,meta.takenAt,selection?.profile?.software ?: 0,
            selection?.recipe?.encode(),meta.capture.jpegQuality)
        try {
            meta.capture.filmRenderStatus="deferred"
            FileOutputStream(part).use { out -> JpegMeta.write(out,jpeg,meta,null); out.fd.sync() }
            check(hasEnd(part))
            store.prepared(c.captureId,part.length())
            check(part.renameTo(file))
            val frame=store.frames(c.rollId).first {it.id==c.captureId}
            check(validNegative(frame,file))
            store.commit(frame)
            Log.i("GcRoll","negative frame=${frame.number} bytes=${frame.bytes}")
        } catch(e:Exception) {
            // Do not remove a final file if indexing failed. Recover it on next launch.
            if(!file.exists() && dir.isDirectory && (!part.exists() || part.delete()))
                store.abortPending(c.captureId)
            throw e
        }
    }
    fun recoverActive() {
        val roll=store.active() ?: return
        for(frame in store.frames(roll.id).filterNot {it.committed}) {
            val file=negative(frame)
            if(file.exists()) {
                check(validNegative(frame,file))
                store.commit(frame)
            } else {
                val part=File(file.parentFile,"${frame.id}.part")
                if(part.exists() && frame.bytes>0 && validNegative(frame,part)) {
                    check(part.renameTo(file)); store.commit(frame)
                } else {
                    check(!part.exists() || part.delete())
                    store.abortPending(frame.id)
                }
            }
        }
    }
    private fun verified(uri:Uri,frame:RollFrame):Long {
        val size=resolver.openFileDescriptor(uri,"r")?.use { p ->
            val n=p.statSize
            if(n !in 4..MAX) return 0
            android.os.ParcelFileDescriptor.AutoCloseInputStream(android.os.ParcelFileDescriptor.dup(p.fileDescriptor)).use { stream ->
                stream.channel.position(n-2)
                if(stream.read()!=0xff || stream.read()!=0xd9) return 0
            }
            n
        } ?: return 0
        if(resolver.openInputStream(uri)?.buffered()?.use { JpegMeta.matchesRoll(it,frame.id,true,frame.imprintDate) }!=true) return 0
        return size
    }
    private fun outputName(f:RollFrame)="GC_ROLL_${f.rollId.replace("-","")}_${"%02d".format(java.util.Locale.US,f.number)}.jpg"
    private fun existing(f:RollFrame):Uri? {
        val collection=MediaStore.Images.Media.getContentUri(f.volume)
        return resolver.query(collection,arrayOf(MediaStore.Images.Media._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.OWNER_PACKAGE_NAME}=?",
            arrayOf(outputName(f),"DCIM/${f.folder}/",context.packageName),null)?.use {
            if(it.moveToFirst()) ContentUris.withAppendedId(collection,it.getLong(0)) else null
        }
    }
    /** Stable output identity repairs a crash after publish and before DB commit. */
    fun develop(id:String,paused:()->Boolean,progress:(Int,Int)->Unit) {
        val roll=store.get(id) ?: error("Unknown roll")
        check(roll.finishedAt!=null && !roll.pending && roll.count>0)
        val frames=store.frames(id)
        for(f in frames) {
            check(!paused()) {"Development paused"}
            if(f.output!=null) {
                check(verified(Uri.parse(f.output),f)==f.outputBytes)
                progress(f.number,frames.size)
                continue
            }
            val previous=existing(f)
            if(previous!=null) {
                val size=verified(previous,f); check(size>0) {"Existing output does not match capture"}
                store.markDeveloped(f.id,previous.toString(),size)
                progress(f.number,frames.size)
                continue
            }
            val file=negative(f)
            check(validNegative(f,file))
            val original=file.readBytes()
            val orientation=if(f.imprintDate==null) 1 else androidx.exifinterface.media.ExifInterface(
                java.io.ByteArrayInputStream(original)).getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,1)
            val graded=if(f.style==0 && f.imprintDate==null) original else NativeFilm.jpeg(original,f.style,
                if(f.style==5) FilmRecipe.decode(f.recipe).also {check(it.encode()==f.recipe)}.nativeValues() else null,
                f.quality.coerceIn(1,100),LongArray(7),null,f.imprintDate,orientation) ?: error("Film rendering failed")
            val uri=resolver.insert(MediaStore.Images.Media.getContentUri(f.volume),ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME,outputName(f)); put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH,"DCIM/${f.folder}/"); put(MediaStore.Images.Media.DATE_TAKEN,f.takenAt)
                put(MediaStore.Images.Media.IS_PENDING,1)
            }) ?: error("MediaStore insert failed")
            var published=false
            try {
                val name=resolver.query(uri,arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),null,null,null)?.use {
                    if(it.moveToFirst())it.getString(0) else null
                }
                check(name==outputName(f)) {"Output name collision"}
                resolver.openOutputStream(uri,"w")!!.use {JpegMeta.writeDeveloped(it,original,graded,f.imprintDate)}
                check(resolver.update(uri,ContentValues().apply {put(MediaStore.Images.Media.IS_PENDING,0)},null,null)==1)
                published=true
                val size=verified(uri,f); check(size>0)
                store.markDeveloped(f.id,uri.toString(),size)
            } catch(e:Exception) {
                if(!published) runCatching {resolver.delete(uri,null,null)}
                throw e
            }
            progress(f.number,frames.size)
        }
    }
    /** All outputs are verified before changing ANY original. A failed deletion is retryable. */
    fun discardNegatives(id:String) {
        val roll=store.get(id) ?: error("Unknown roll")
        check(roll.ready)
        val frames=store.frames(id)
        for(f in frames) check(f.output!=null && verified(Uri.parse(f.output),f)==f.outputBytes)
        for(f in frames.filterNot {it.discarded}) {
            val file=negative(f)
            if(file.exists()) {check(validNegative(f,file));check(file.delete())}
            store.markDiscarded(f.id)
        }
    }
    internal fun backupDeveloped(frame:RollFrame):Uri {
        check(store.get(frame.rollId)?.finishedAt!=null)
        val uri=Uri.parse(checkNotNull(frame.output))
        check(verified(uri,frame)==frame.outputBytes && frame.outputBytes>0)
        return uri
    }
    internal fun backupNegative(frame:RollFrame):File {
        check(store.get(frame.rollId)?.finishedAt!=null && !frame.discarded)
        return negative(frame).also {check(validNegative(frame,it))}
    }
    fun viewDeveloped(frame:RollFrame):Uri {
        check(store.get(frame.rollId)?.ready==true)
        return backupDeveloped(frame)
    }
    fun viewNegative(frame:RollFrame):File {
        check(store.get(frame.rollId)?.ready==true)
        return backupNegative(frame)
    }
    companion object {private const val MAX=32L*1024*1024}
}
