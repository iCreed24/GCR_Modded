package com.simoneluconi.gccamera.storage

import android.content.ContentValues
import android.content.Intent
import android.content.IntentFilter
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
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
    private val media=RollMedia(context)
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
    private fun candidateBytes(frame:RollFrame,file:File):Long {
        if(!file.isFile)return 0
        val size=file.length()
        if(size !in 4..MAX || (frame.bytes>0 && frame.bytes!=size) || !hasEnd(file))return 0
        val matches=try {
            file.inputStream().buffered().use { JpegMeta.matchesRoll(it,frame.id,false,rollId=frame.rollId) }
        } catch(_:IllegalArgumentException) {false} catch(_:java.io.EOFException) {false}
        return if(matches)size else 0
    }
    private fun validNegative(frame:RollFrame,file:File)=frame.bytes>0 && candidateBytes(frame,file)==frame.bytes
    private fun accessibleDirectory(frame:RollFrame,file:File):Set<String> {
        // Revalidate the mounted volume and the exact parent directory before
        // interpreting a missing file as absent (not an ejected SD card).
        check(negative(frame).canonicalPath==file.canonicalPath)
        return checkNotNull(file.parentFile?.list()) {"Original negative directory unavailable"}.toSet()
    }
    private fun requireSpace(volume:String,bytes:Long) {
        check(root(volume).usableSpace>=bytes+SPACE_RESERVE) {"Insufficient space on original storage"}
    }

    /** Reserve -> write/sync temp -> record expected length -> atomic rename -> commit.
     * A crash after rename is recovered; an incomplete temp never consumes a frame. */
    fun capture(target:StorageTarget.Target,folder:String,jpeg:ByteArray,meta:ShotMeta,c:RollCapture) {
        val dir=File(root(target.volumeName),c.rollId).apply {check(isDirectory || mkdirs())}
        val file=File(dir,"${c.captureId}.jpg")
        val part=File(dir,"${c.captureId}.part")
        check(!file.exists() && !part.exists() && jpeg.size in 4..MAX.toInt())
        requireSpace(target.volumeName,jpeg.size.toLong()+1024*1024)
        val selection=meta.capture.film
        store.reserve(c,file.path,target.volumeName,folder,meta.takenAt,selection?.profile?.software ?: 0,
            selection?.recipe?.encode(),meta.capture.jpegQuality)
        try {
            meta.capture.filmRenderStatus="deferred"
            FileOutputStream(part).use { out -> JpegMeta.write(out,jpeg,meta,null); out.fd.sync() }
            check(hasEnd(part))
            store.prepared(c.captureId,part.length())
            check(!file.exists() && part.renameTo(file))
            syncDirectory(dir)
            val frame=store.frame(c.rollId,c.captureId)
            check(validNegative(frame,file))
            store.commit(frame)
            Log.i("GcRoll","negative frame=${frame.number} bytes=${frame.bytes}")
        } catch(e:Exception) {
            // Keep both the reservation and any bytes. Even a fully synced
            // temp can exist before prepared() commits. Recovery decides.
            Log.w("GcRoll","negative save interrupted; reservation retained",e)
            throw e
        }
    }
    data class RecoveryResult(val recovered:Int,val released:Int,val quarantined:Int)
    private fun checkedPending(roll:FilmRoll):List<RollFrame> {
        val frames=store.frames(roll.id)
        check(frames.size<=roll.capacity && frames.size==roll.count+(if(roll.pending)1 else 0) &&
            frames.withIndex().all {(i,f)->f.number==i+1 && f.committed==(i<roll.count)}) {
            "Unexpected frame order. Pending files preserved."
        }
        return frames.drop(roll.count)
    }
    fun recoverActive():RecoveryResult {
        val roll=store.active() ?: return RecoveryResult(0,0,0)
        var recovered=0;var released=0;var quarantined=0
        for(frame in checkedPending(roll)) {
            val file=negative(frame)
            val part=File(file.parentFile,"${frame.id}.part")
            val names=accessibleDirectory(frame,file)
            val finalSize=if(file.name in names)candidateBytes(frame,file) else 0L
            // Do not read a second candidate when the final name already exists.
            val partSize=if(file.name !in names && part.name in names)candidateBytes(frame,part) else 0L
            fun status(present:Boolean,size:Long)=when {
                !present->RollSafetyPolicy.Candidate.ABSENT
                size>0->RollSafetyPolicy.Candidate.COMPLETE
                else->RollSafetyPolicy.Candidate.INVALID
            }
            when(RollSafetyPolicy.recovery(true,status(file.name in names,finalSize),status(part.name in names,partSize))) {
                RollSafetyPolicy.Recovery.COMMIT_FINAL -> {
                    syncDirectory(checkNotNull(file.parentFile))
                    check(validNegative(frame.copy(bytes=finalSize),file))
                    if(frame.bytes==0L)store.prepared(frame.id,finalSize)
                    store.commit(frame.copy(bytes=finalSize));recovered++
                }
                RollSafetyPolicy.Recovery.PROMOTE_PART -> {
                    if(frame.bytes==0L)store.prepared(frame.id,partSize)
                    check(file.name !in accessibleDirectory(frame,file) && part.renameTo(file))
                    syncDirectory(file.parentFile!!)
                    check(validNegative(frame.copy(bytes=partSize),file))
                    store.commit(frame.copy(bytes=partSize));recovered++
                }
                RollSafetyPolicy.Recovery.QUARANTINE_PART -> {
                    val again=accessibleDirectory(frame,file)
                    check(part.name in again && file.name !in again)
                    quarantine(frame,part)
                    store.abortPending(frame.id);released++;quarantined++
                }
                RollSafetyPolicy.Recovery.RELEASE_EMPTY -> {
                    val again=accessibleDirectory(frame,file)
                    check(file.name !in again && part.name !in again)
                    store.abortPending(frame.id);released++
                }
                RollSafetyPolicy.Recovery.BLOCK -> error("Pending final negative needs inspection; preserved")
            }
        }
        Log.i("GcRoll","recovery recovered=$recovered released=$released quarantined=$quarantined")
        return RecoveryResult(recovered,released,quarantined)
    }
    private fun quarantine(frame:RollFrame,file:File) {
        val dest=File(file.parentFile,"${frame.id}.${java.util.UUID.randomUUID()}.failed")
        check(!dest.exists() && file.renameTo(dest))
        syncDirectory(dest.parentFile!!)
        Log.w("GcRoll","quarantined incomplete capture ${frame.id}; bytes retained")
    }
    /** Explicit user-authorized resolution of an invalid final file.
     * A valid final is never moved; a valid temp will still be recovered. */
    fun resolveBlockedCapture():RecoveryResult {
        val roll=store.active() ?: return RecoveryResult(0,0,0)
        var moved=0
        for(f in checkedPending(roll)) {
            val file=negative(f)
            if(file.name in accessibleDirectory(f,file) && candidateBytes(f,file)==0L) {
                check(file.name in accessibleDirectory(f,file))
                quarantine(f,file);moved++
            }
        }
        val result=recoverActive()
        return result.copy(quarantined=result.quarantined+moved)
    }
    private fun verified(uri:Uri,frame:RollFrame):Long {
        // Inspect the end marker and roll metadata through the same open file.
        val fd=resolver.openFileDescriptor(uri,"r") ?: return 0L
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use { stream ->
            val size=stream.channel.size()
            if(size !in 4..MAX)return 0L
            stream.channel.position(size-2)
            if(stream.read()!=0xff || stream.read()!=0xd9)return 0L
            stream.channel.position(0)
            val match=try {
                JpegMeta.matchesRoll(stream.buffered(),frame.id,true,frame.imprintDate,frame.rollId)
            } catch(_:IllegalArgumentException) {false} catch(_:java.io.EOFException) {false}
            if(match)size else 0L
        }
    }
    private fun developmentPowerStop(paused:Boolean):RollDevelopmentPolicy.Stop {
        // Sticky status works even with the Activity paused and legacy fuel gauges.
        val battery=runCatching {
            val status=context.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                Context.RECEIVER_NOT_EXPORTED)
            val level=status?.getIntExtra(BatteryManager.EXTRA_LEVEL,-1) ?: -1
            val scale=status?.getIntExtra(BatteryManager.EXTRA_SCALE,-1) ?: -1
            if(level>=0 && scale>0 && level<=scale) level*100/scale else -1
        }.getOrDefault(-1)
        val thermal=runCatching {
            context.getSystemService(PowerManager::class.java)?.currentThermalStatus ?: -1
        }.getOrDefault(-1)
        val stop=RollDevelopmentPolicy.stop(paused,battery,thermal)
        Log.i("GcRoll","develop boundary batteryPct=$battery thermal=$thermal stop=$stop")
        return stop
    }
    /** Stable output identity repairs a crash after publish and before DB commit. */
    fun develop(id:String,paused:()->Boolean,progress:(Int,Int)->Unit):RollDevelopmentPolicy.Stop {
        val roll=store.get(id) ?: error("Unknown roll")
        check(roll.finishedAt!=null && !roll.pending && roll.count>0)
        val frames=store.frames(id)
        check(frames.size==roll.count && frames.size<=roll.capacity &&
            frames.withIndex().all {(index,f)->f.committed && f.number==index+1})
        for(f in frames) {
            val stop=developmentPowerStop(paused())
            if(stop!=RollDevelopmentPolicy.Stop.NONE) {
                Log.i("GcRoll","develop result=paused reason=$stop")
                return stop
            }
            val start=SystemClock.elapsedRealtime()
            if(f.output!=null) {
                check(verified(Uri.parse(f.output),f)==f.outputBytes)
                progress(f.number,frames.size)
                Log.i("GcRoll","develop frame=${f.number}/${frames.size} result=verified ms=${SystemClock.elapsedRealtime()-start}")
                continue
            }
            val candidates=media.find(media.name(f))
            check(candidates.size<=1) {"Ambiguous existing developed JPEG"}
            val previous=candidates.firstOrNull()
            if(previous!=null) {
                val size=try {verified(previous.uri,f)} catch(_:java.io.FileNotFoundException) {0L}
                val ownedPath=previous.owner==context.packageName && previous.path=="DCIM/${f.folder}/"
                val sourceVerified=if(previous.pending && ownedPath && size<=0)validNegative(f,negative(f)) else false
                when(RollSafetyPolicy.publication(previous.pending,ownedPath,size>0,sourceVerified)) {
                    RollSafetyPolicy.Publication.ADOPT,RollSafetyPolicy.Publication.PUBLISH_PENDING -> {
                        if(previous.pending)media.publish(previous.uri)
                        store.markDeveloped(f.id,previous.uri.toString(),size)
                        progress(f.number,frames.size)
                        Log.i("GcRoll","develop frame=${f.number}/${frames.size} result=recovered ms=${SystemClock.elapsedRealtime()-start}")
                        continue
                    }
                    RollSafetyPolicy.Publication.RETRY_PENDING -> check(media.deleteOwnPending(previous.uri)) {"Cannot clear interrupted unpublished output"}
                    RollSafetyPolicy.Publication.BLOCK -> error("Existing output differs or source unavailable; preserved")
                }
            }
            val file=negative(f)
            check(validNegative(f,file))
            requireSpace(f.volume,maxOf(f.bytes,8L*1024*1024))
            val original=file.readBytes()
            val finish=finishCode(f,roll.printOptions)
            val orientation=if(f.imprintDate==null && finish==0) 1 else androidx.exifinterface.media.ExifInterface(
                java.io.ByteArrayInputStream(original)).getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,1)
            val graded=if(f.style==0 && f.imprintDate==null && finish==0) original else NativeFilm.jpeg(original,f.style,
                if(f.style==5) FilmRecipe.decode(f.recipe).also {check(it.encode()==f.recipe)}.nativeValues() else null,
                f.quality.coerceIn(1,100),LongArray(7),null,f.imprintDate,orientation,finish) ?: error("Film rendering failed")
            requireSpace(f.volume,graded.size.toLong()+1024*1024)
            val uri=resolver.insert(MediaStore.Images.Media.getContentUri(f.volume),ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME,media.name(f)); put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH,"DCIM/${f.folder}/"); put(MediaStore.Images.Media.DATE_TAKEN,f.takenAt)
                put(MediaStore.Images.Media.IS_PENDING,1)
            }) ?: error("MediaStore insert failed")
            try {
                if(media.actualName(uri)!=media.name(f)) {
                    check(media.deleteOwnPending(uri))
                    error("Output name collision")
                }
                media.writeSynced(uri) {JpegMeta.writeDeveloped(it,original,graded,f.imprintDate)}
                val size=verified(uri,f);check(size>0) {"Developed JPEG failed verification"}
                media.publish(uri)
                store.markDeveloped(f.id,uri.toString(),size)
            } catch(e:Exception) {
                // Keep a complete unpublished JPEG for retry; clear only a
                // verified invalid, still-owned pending row during next development.
                Log.w("GcRoll","development interrupted; original retained",e)
                throw e
            }
            progress(f.number,frames.size)
            Log.i("GcRoll","develop frame=${f.number}/${frames.size} result=committed ms=${SystemClock.elapsedRealtime()-start}")
        }
        Log.i("GcRoll","develop result=complete frames=${frames.size}")
        return RollDevelopmentPolicy.Stop.NONE
    }
    private fun finishCode(f:RollFrame,options:Int):Int =
        if(options==0)0 else options or (f.number shl 10) or ((f.id.hashCode() and 32767) shl 16)

    /** Extra print only. Re-read the frame on the serial worker and never relink its output. */
    fun reprint(id:String,frameId:String,recipe:FilmRecipe,options:Int,paused:()->Boolean) {
        require(options in 0..1023)
        check(developmentPowerStop(paused())==RollDevelopmentPolicy.Stop.NONE)
        val f=store.frame(id,frameId)
        val file=viewNegative(f)
        requireSpace(f.volume,maxOf(f.bytes,8L*1024*1024))
        val original=file.readBytes()
        val orientation=androidx.exifinterface.media.ExifInterface(java.io.ByteArrayInputStream(original))
            .getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,1).coerceIn(1,8)
        val finish=finishCode(f,options)
        val graded=NativeFilm.jpeg(original,5,recipe.nativeValues(),f.quality.coerceIn(1,100),
            LongArray(7),null,f.imprintDate,orientation,finish) ?: error("Print rendering failed")
        requireSpace(f.volume,graded.size.toLong()+1024*1024)
        val name="GC_PRINT_${id.take(8)}_${f.number}_${System.currentTimeMillis()}.jpg"
        val uri=checkNotNull(resolver.insert(MediaStore.Images.Media.getContentUri(f.volume),ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,name)
            put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH,"DCIM/${f.folder}/")
            put(MediaStore.Images.Media.DATE_TAKEN,f.takenAt)
            put(MediaStore.Images.Media.IS_PENDING,1)
        }))
        try {
            var expected=0L
            media.writeSynced(uri) {
                JpegMeta.writePrint(it,graded,orientation,recipe.encode(),finish)
                expected=it.channel.position()
            }
            val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true}
            checkNotNull(resolver.openInputStream(uri)).use {android.graphics.BitmapFactory.decodeStream(it,null,bounds)}
            check(bounds.outWidth>0 && bounds.outHeight>0 && expected>0)
            checkNotNull(resolver.openFileDescriptor(uri,"r")).use {check(it.statSize==expected)}
            media.publish(uri)
        } catch(e:Throwable) {
            runCatching {media.deleteOwnPending(uri)}
            throw e
        }
    }

    /** All outputs are verified before changing ANY original. A failed deletion is retryable. */
    fun discardNegatives(id:String) {
        val roll=store.get(id) ?: error("Unknown roll")
        check(roll.ready)
        val frames=store.frames(id)
        check(frames.size==roll.count && frames.all {it.committed && it.outputBytes>0})
        for(f in frames) check(f.output!=null && verified(Uri.parse(f.output),f)==f.outputBytes)
        for(f in frames.filterNot {it.discarded}) {
            val file=negative(f)
            val names=accessibleDirectory(f,file)
            if(file.name in names) {
                check(validNegative(f,file))
                check(file.delete())
                syncDirectory(checkNotNull(file.parentFile))
            }
            check(file.name !in accessibleDirectory(f,file))
            store.markDiscarded(f.id)
        }
    }
    /** No photographs or database rows are modified by these checks. */
    fun inspectRoll(id:String):String {
        val roll=checkNotNull(store.get(id));val frames=store.frames(id)
        var validNeg=0;var discarded=0;var validJpeg=0;var issues=0;var queued=0
        val details=ArrayList<String>()
        for(f in frames) {
            if(!f.committed){details.add("Frame ${f.number}: interrupted save");issues++;continue}
            if(f.discarded)discarded++ else {
                val ok=runCatching {validNegative(f,negative(f))}.getOrDefault(false)
                if(ok)validNeg++ else {issues++;details.add("Frame ${f.number}: negative unavailable or invalid")}
            }
            if(f.output==null)queued++ else if(runCatching {verified(Uri.parse(f.output),f)==f.outputBytes}.getOrDefault(false))validJpeg++
            else {issues++;details.add("Frame ${f.number}: developed JPEG unavailable or invalid")}
        }
        return buildString {
            append("${roll.count}/${roll.capacity} exposures\n")
            append("$validNeg verified negatives • $discarded discarded\n")
            append("$validJpeg verified JPEGs • $queued awaiting development\n")
            append("$issues issue(s)")
            if(details.isNotEmpty())append("\n\n"+details.take(12).joinToString("\n"))
            if(details.size>12)append("\n… ${details.size-12} more")
            append("\n\nHeader, identity, length and end-marker checks; not a full pixel decode.")
        }
    }
    fun inspectStorage(volume:String):String {
        val dir=root(volume)
        val folders=checkNotNull(dir.listFiles()) { "Storage unavailable" }
        var count=0;var unindexed=0;var temporary=0;var failed=0;var truncated=false
        val examples=ArrayList<String>()
        for(item in folders.take(256)) {
            if(item.name==".restore-input.zip"){temporary++;continue}
            if(!item.isDirectory)continue
            val files=checkNotNull(item.listFiles()) {"Roll directory unavailable"}
            if(files.size>128)truncated=true
            val known=store.frames(item.name).associateBy {it.id}
            for(f in files.take(128)) {
                count++
                when {
                    f.name.endsWith(".failed")->failed++
                    f.name.endsWith(".part") || f.name.endsWith(".restore-part")->temporary++
                    f.name.endsWith(".jpg") && (known[f.name.removeSuffix(".jpg")]?.discarded!=false)->{
                        unindexed++;if(examples.size<4)examples.add("${item.name}/${f.name}")
                    }
                }
            }
        }
        if(folders.size>256)truncated=true
        return buildString {
            append("Free space: ${dir.usableSpace/1048576} MiB\n")
            append("$count files examined\n$unindexed unindexed JPEG(s)\n$temporary temporary file(s)\n$failed quarantined incomplete file(s)")
            if(truncated)append("\nScan bounded; additional files may exist.")
            if(examples.isNotEmpty())append("\n\nExamples:\n"+examples.joinToString("\n"))
            append("\n\nPrivate storage: ${dir.path}")
            append("\n\nNothing was deleted. Retry interrupted capture or restore using its original volume and backup. Unindexed files may be recoverable; copy them before clearing app data.")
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
    /** Read-only recovery for a MediaStore ID changed by a rescan. Never adopt a
     * file by name alone or change the database link used for backup/deletion. */
    internal fun previewUri(frame:RollFrame):Uri {
        check(store.get(frame.rollId)?.ready==true && frame.committed)
        val saved=Uri.parse(checkNotNull(frame.output))
        fun matches(uri:Uri):Boolean {
            if(uri.scheme!="content" || uri.authority!="media")return false
            return try {
                resolver.openInputStream(uri)?.buffered()?.use {
                    JpegMeta.matchesRoll(it,frame.id,true,frame.imprintDate,frame.rollId)
                }==true
            } catch(_:java.io.IOException) {false} catch(_:IllegalArgumentException) {false}
        }
        if(matches(saved))return saved
        val recovered=media.find(media.name(frame)).filter {
            !it.pending && it.uri!=saved && matches(it.uri)
        }.singleOrNull() ?: throw java.io.FileNotFoundException("No unique matching developed JPEG")
        Log.i("GcRoll","preview frame=${frame.number} source=verified-rescan")
        return recovered.uri
    }

    fun viewDeveloped(frame:RollFrame):Uri {
        check(store.get(frame.rollId)?.ready==true)
        return backupDeveloped(frame)
    }
    fun viewNegative(frame:RollFrame):File {
        check(store.get(frame.rollId)?.ready==true)
        return backupNegative(frame)
    }
    companion object {
        private const val MAX=32L*1024*1024
        const val SPACE_RESERVE=8L*1024*1024
        /** Directory fsync can be unsupported on Android FUSE/removable filesystems. */
        internal fun syncDirectory(dir:File) {
            try {
                // O_DIRECTORY is not exposed in the public Android SDK. Verify the opened
                // descriptor itself before syncing, instead of relying on a hidden flag.
                check(dir.isDirectory) { "Not a directory: ${dir.path}" }
                val fd=android.system.Os.open(dir.path,android.system.OsConstants.O_RDONLY,0)
                try {
                    check(android.system.OsConstants.S_ISDIR(android.system.Os.fstat(fd).st_mode)) { "Not a directory: ${dir.path}" }
                    android.system.Os.fsync(fd)
                } finally {android.system.Os.close(fd)}
            } catch(e:Exception) {Log.w("GcRoll","Directory sync not supported: ${e.message}")}
        }
    }
}
