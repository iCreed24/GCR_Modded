package com.simoneluconi.gccamera.storage

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.PowerManager
import android.provider.MediaStore
import android.util.Log
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.camera.CameraModel
import com.simoneluconi.gccamera.camera.FilmSelection
import com.simoneluconi.gccamera.camera.NativeFilm
import com.simoneluconi.gccamera.camera.Pasm
import com.simoneluconi.gccamera.camera.RawLayout
import com.simoneluconi.gccamera.camera.ShotInfo
import com.simoneluconi.gccamera.raw.NativeDng
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Everything the EXIF needs besides the JPEG itself. */
class ShotMeta(
    val info: ShotInfo,
    val pasm: Pasm,
    val takenAt: Long,
    val exifOrientation: Int,
    /** The DNG's: the RAW frame is exposed first, so the camera may have turned before the JPEG's. */
    val rawOrientation: Int,
    val location: Location?,
    val flashFired: Boolean,
    val flashMode: String,
    val whiteBalanceAuto: Boolean,
    val metering: String,
    val artist: String?,
    val copyright: String?,
    val software: String,
    val capture: CaptureTags,
)

/** Capture settings the EXIF has no tag for, in the XMP's gc: namespace ([JpegMeta.GC_NS]). */
class CaptureTags(
    val ois: Boolean,
    /** The HAL focus-mode: auto, macro, infinity. */
    val focusMode: String,
    /** center, multi, face, or touch for a tapped point. */
    val afArea: String,
    /** single, aeb or hdr. */
    val drive: String,
    val bracketEv: String?,
    val frameIndex: Int,
    val frameCount: Int,
    val timer: Int,
    /** The pop-up flash's state, null when the HAL does not report it. */
    val flashPopup: Boolean?,
    val zoomStep: Int,
    val zoomMax: Int,
    val film: FilmSelection? = null,
    val jpegQuality: Int = 95,
    val roll: RollCapture? = null,
) {
    // Writer thread only. Requested profile is retained separately from outcome.
    var filmRenderStatus: String? = null
}

/**
 * Saves shots through MediaStore on a low-priority thread, so the viewfinder never waits for
 * the card. The ISP JPEG has no metadata (docs/CAMERA-APP.md §3.2); [JpegMeta] adds it.
 * One per process ([get]): saves outlive the activity that took the shot.
 */
class PhotoWriter private constructor(private val context: Context) {

    private val saves = FilmSaveQueue()
    fun filmBusy(): Boolean = saves.count() > 0
    fun pendingFilmCount(): Int = saves.count()
    fun canFollow(freeStorage: Long): Boolean {
        val heap = Runtime.getRuntime()
        return saves.canFollow(heap.maxMemory() - (heap.totalMemory() - heap.freeMemory()), freeStorage)
    }

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }, "photo-writer")
    }

    init {
        // First in the queue, so it only ever sees rows no save of this process owns
        executor.execute(::dropStalePending)
    }

    /**
     * A shot's file number, shared by a bracket's frames (GC100_0042_1, _2, _3). It is taken on
     * the writer thread, just before the first frame's JPEG, from [next] (the counter), skipping
     * any number this app already has a file for in the folder: after a counter reset, cleared
     * data or the wrap after 9999, a reused number would pair a new DNG with an old JPEG.
     */
    class Sequence(val prefix: String, val next: () -> Int) {
        internal var base: String? = null
    }

    /**
     * Saves the frame [frameIndex] of [frameCount] of [sequence] as a JPEG and, with [raw], a DNG
     * of the same name. Call on the main thread. [jpegSaved] gets the JPEG's uri (null on
     * failure) as soon as it is written, so the last-shot button need not wait for the DNG;
     * [done] then says whether a requested DNG failed.
     */
    fun saveShot(
        target: StorageTarget.Target,
        folder: String,
        sequence: Sequence,
        frameIndex: Int,
        frameCount: Int,
        jpeg: ByteArray,
        raw: ByteArray?,
        layout: RawLayout?,
        meta: ShotMeta,
        jpegSaved: (jpeg: Uri?) -> Unit,
        done: (dngFailed: Boolean) -> Unit,
    ) {
        SaveService.begin(context)
        val software = (meta.capture.film?.profile?.software ?: 0) != 0
        val singleJpeg = raw == null && frameCount == 1 && meta.capture.drive == "single" &&
            meta.capture.roll == null && jpeg.size <= 16 * 1024 * 1024
        saves.begin(software, singleJpeg)
        if (software) Log.i("GcFilm", "writerPending=${saves.count()} singleJpeg=$singleJpeg")
        executor.execute {
            var jpegReported = false
            var dngFailed = raw != null
            // [done] always runs: it hands the RAW buffer back and tells the user
            try {
                val base = sequence.base ?: freeBase(target, folder, sequence).also { sequence.base = it }
                val baseName = if (frameCount > 1) "${base}_${frameIndex + 1}" else base
                val style = meta.capture.film?.profile?.software ?: 0
                var gradedThumb: GradedThumb? = null
                val rendered = if (style != 0) {
                    val start = android.os.SystemClock.elapsedRealtime()
                    // Background scheduling may contribute to GC2 render latency. Temporarily use
                    // a normal-but-slightly-lower priority for the user-requested render.
                    val oldPriority = Process.getThreadPriority(Process.myTid())
                    // Optional native thumbnail sampled from the graded scanlines.
                    val thumbPixels = try { IntArray(320*320) } catch (_: OutOfMemoryError) { null }
                    val timingsUs = LongArray(7)
                    val thermalBefore = thermalStatus()
                    val result = try {
                        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT + 2) }
                        NativeFilm.jpeg(jpeg, style, meta.capture.film?.recipe?.nativeValues(), meta.capture.jpegQuality.coerceIn(1, 100), timingsUs, thumbPixels)
                    } catch (e: LinkageError) {
                        Log.e(TAG, "film render unavailable", e); null
                    } catch (e: OutOfMemoryError) {
                        Log.e(TAG, "film render memory", e); null
                    } finally {
                        runCatching { Process.setThreadPriority(oldPriority) }
                    }
                    if (result != null && thumbPixels != null) {
                        val w = timingsUs[5].toInt()
                        val h = timingsUs[6].toInt()
                        if (w in 1..320 && h in 1..320 && w*h <= thumbPixels.size)
                            gradedThumb = GradedThumb(thumbPixels, w, h)
                    }
                    meta.capture.filmRenderStatus = if (result != null) "applied" else "failed_original_saved"
                    Log.i("GcFilm", "JPEG style=$style base=${meta.capture.film?.recipe?.base ?: 0} ms=${android.os.SystemClock.elapsedRealtime()-start} result=${meta.capture.filmRenderStatus} decodeMs=${timingsUs[0]/1000} gradeMs=${timingsUs[1]/1000} encodeMs=${timingsUs[2]/1000} nativeThumbMs=${timingsUs[3]/1000} workers=${timingsUs[4]} thermalBefore=$thermalBefore thermalAfter=${thermalStatus()}")
                    if (result == null) android.os.Handler(android.os.Looper.getMainLooper()).post {
                        android.widget.Toast.makeText(context, R.string.toast_film_render_failed, android.widget.Toast.LENGTH_LONG).show()
                    }
                    result ?: jpeg
                } else jpeg
                val writeStart = android.os.SystemClock.elapsedRealtime()
                val uri = writeJpeg(target, folder, "$baseName.jpg", rendered, meta, gradedThumb)
                if (software) Log.i("GcFilm", "save name=$baseName.jpg ms=${android.os.SystemClock.elapsedRealtime()-writeStart} bytes=${rendered.size} published=${uri != null}")
                jpegReported = true
                jpegSaved(uri)
                if (raw != null && layout != null) {
                    // MediaStore renames a JPEG whose name is taken ("GC100_0042 (1).jpg"): the
                    // DNG follows the name the JPEG really got, so the pair stays a pair
                    val dngBase = uri?.let(::displayName)?.removeSuffix(".jpg") ?: baseName
                    dngFailed = writeDng(target, folder, "$dngBase.dng", raw, layout, jpeg, meta) < 0
                }
            } catch (e: Exception) {
                Log.e(TAG, "save failed", e)
            } finally {
                if (!jpegReported) jpegSaved(null)
                saves.finish(software, singleJpeg)
                done(dngFailed)
                SaveService.end()
            }
        }
    }

    /** Process-wide development state survives Activity recreation; the worker remains serial. */
    class Development(val rollId:String, initialDone:Int, val total:Int) {
        @Volatile var completed=initialDone
            internal set
        private val pause=java.util.concurrent.atomic.AtomicBoolean(false)
        fun requestPause() {pause.set(true)}
        fun pauseRequested()=pause.get()
        val label get()="Developing $completed/$total"
    }
    @Volatile var development:Development?=null
        private set

    /** Call from the main thread. Keep the session visible until the completion callback. */
    fun runDevelopment(rollId:String, initialDone:Int,total:Int,
                       work:(Development)->Unit,done:(Boolean)->Unit) {
        check(development==null && !labBusy() && !filmBusy())
        val session=Development(rollId,initialDone,total)
        development=session
        runLab({work(session)}) {ok->
            development=null
            done(ok)
        }
    }

    private val labPending=java.util.concurrent.atomic.AtomicInteger(0)
    fun labBusy()=labPending.get()>0
    fun runLab(work:()->Unit, done: (Boolean)->Unit) {
        SaveService.begin(context)
        labPending.incrementAndGet()
        executor.execute {
            val ok=try { work(); true } catch(e:Exception) {
                Log.e("GcRoll","lab operation failed",e); false
            } catch(e:LinkageError) {
                Log.e("GcRoll","lab renderer unavailable",e); false
            } catch(e:OutOfMemoryError) {
                Log.e("GcRoll","lab memory limit",e); false
            } finally {
                SaveService.end()
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post { labPending.decrementAndGet(); done(ok) }
        }
    }

    /** The next free "<prefix>_NNNN" in [folder]; after a full lap of the counter, whatever it gives. */
    private fun freeBase(target: StorageTarget.Target, folder: String, s: Sequence): String {
        var name = ""
        for (i in 0 until MAX_FILE_NUMBER) {
            name = "${s.prefix}_%04d".format(s.next())
            if (!nameTaken(target, folder, name)) break
        }
        return name
    }

    /**
     * Whether this app has any file of [base] (its .jpg, .dng or bracket frames) in [folder],
     * pending and trashed ones included. Only our own files are visible without a storage
     * permission; a clash with another app's file is left to MediaStore's renaming.
     */
    private fun nameTaken(target: StorageTarget.Target, folder: String, base: String): Boolean {
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
            )
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("DCIM/$folder/", "$base%"))
            putInt(ContentResolver.QUERY_ARG_LIMIT, 1)
        }
        return try {
            context.contentResolver.query(
                MediaStore.Files.getContentUri(target.volumeName), arrayOf(MediaStore.MediaColumns._ID), args, null,
            )?.use { it.count > 0 } ?: false
        } catch (e: Exception) {
            Log.w(TAG, "file name check failed", e)
            false
        }
    }

    private fun displayName(uri: Uri): String? = try {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (e: Exception) {
        Log.w(TAG, "JPEG name lookup failed", e)
        null
    }

    /**
     * Deletes this app's MediaStore rows still pending from an earlier process: saves cut short
     * by a kill (0 B or truncated DNGs). The RAW frame died with the process, so there is
     * nothing to recover; MediaStore itself would only drop them after about a week.
     */
    private fun dropStalePending() {
        val resolver = context.contentResolver
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(context.packageName))
        }
        for (volume in MediaStore.getExternalVolumeNames(context)) {
            try {
                val files = MediaStore.Files.getContentUri(volume)
                val stale = ArrayList<Pair<Long, String?>>()
                resolver.query(files, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME), args, null)?.use { c ->
                    while (c.moveToNext()) stale += c.getLong(0) to c.getString(1)
                }
                for ((id, name) in stale) {
                    Log.w(TAG, "dropping unfinished save $name on $volume")
                    resolver.delete(ContentUris.withAppendedId(files, id), null, null)
                }
            } catch (e: Exception) {
                Log.w(TAG, "pending clean-up failed on $volume", e)
            }
        }
    }

    /** Returns the DNG's size, or -1 on failure. */
    private fun writeDng(
        target: StorageTarget.Target,
        folder: String,
        fileName: String,
        raw: ByteArray,
        layout: RawLayout,
        preview: ByteArray,
        m: ShotMeta,
    ): Long {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/$folder")
            put(MediaStore.Images.Media.DATE_TAKEN, m.takenAt)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = try {
            resolver.insert(MediaStore.Images.Media.getContentUri(target.volumeName), values)
        } catch (e: Exception) {
            Log.e(TAG, "DNG insert failed", e)
            null
        } ?: return -1
        val date = Date(m.takenAt)
        val i = m.info
        val error = try {
            resolver.openFileDescriptor(uri, "w")!!.use { pfd ->
                NativeDng.write(
                    raw = raw,
                    layout = intArrayOf(
                        layout.width, layout.height, layout.left, layout.top, layout.right, layout.bottom, layout.bits,
                    ),
                    levels = doubleArrayOf(layout.black, layout.white),
                    cfa = layout.cfa,
                    exposure = doubleArrayOf(
                        (i.iso ?: 0).toDouble(),
                        i.exposureSeconds ?: 0.0,
                        i.fNumber ?: 0.0,
                        i.focalMm ?: 0.0,
                        (i.focal35mm ?: 0).toDouble(),
                        i.biasEv ?: 0.0,
                        JpegMeta.exposureProgram(m.pasm).toDouble(),
                        m.rawOrientation.toDouble(),
                    ),
                    dateTime = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(date),
                    offsetTime = JpegMeta.offsetTime(m.takenAt),
                    software = m.software,
                    artist = m.artist,
                    copyright = m.copyright,
                    model = CameraModel.model,
                    xmp = JpegMeta.xmpProperties(m),
                    gps = m.location?.let { l ->
                        doubleArrayOf(
                            l.latitude,
                            l.longitude,
                            if (l.hasAltitude()) 1.0 else 0.0,
                            l.altitude,
                            l.time.toDouble(),
                            if (l.hasAccuracy()) l.accuracy.toDouble() else 0.0,
                        )
                    },
                    preview = preview,
                    fd = pfd.fd,
                )
            }
        } catch (e: Throwable) {
            // UnsatisfiedLinkError included: a missing native library must not kill the app
            e.toString()
        }
        if (error != null) {
            Log.e(TAG, "DNG write failed: $error")
            runCatching { resolver.delete(uri, null, null) }
            return -1
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        try {
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            Log.e(TAG, "DNG publish failed", e)
            runCatching { resolver.delete(uri, null, null) }
            return -1
        }
        return layout.width.toLong() * layout.height * 2 + preview.size
    }

    private data class GradedThumb(val pixels: IntArray, val width: Int, val height: Int)

    private fun thermalStatus(): Int = runCatching {
        context.getSystemService(PowerManager::class.java)?.currentThermalStatus ?: -1
    }.getOrDefault(-1)

    private fun writeJpeg(
        target: StorageTarget.Target,
        folder: String,
        fileName: String,
        jpeg: ByteArray,
        meta: ShotMeta,
        gradedThumb: GradedThumb?,
    ): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/$folder")
            put(MediaStore.Images.Media.DATE_TAKEN, meta.takenAt)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(target.volumeName)
        val timed = (meta.capture.film?.profile?.software ?: 0) != 0
        val start = android.os.SystemClock.elapsedRealtime()
        val uri = try {
            resolver.insert(collection, values)
        } catch (e: Exception) {
            Log.e(TAG, "insert failed", e)
            null
        } ?: return null
        try {
            val inserted = android.os.SystemClock.elapsedRealtime()
            val direct = gradedThumb?.let(::thumbnailFromPixels)
            val thumb = direct ?: runCatching { thumbnail(jpeg) }.getOrElse {
                Log.w(TAG, "thumbnail unavailable; saving JPEG without it", it)
                null
            }
            val thumbDone = android.os.SystemClock.elapsedRealtime()
            resolver.openOutputStream(uri, "w")!!.use { JpegMeta.write(it, jpeg, meta, thumb) }
            val written = android.os.SystemClock.elapsedRealtime()
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            if (timed) {
                Log.i("GcFilm", "publish insertMs=${inserted-start} thumbMs=${thumbDone-inserted} thumbSource=${when { direct != null -> "graded"; thumb != null -> "decoded"; else -> "none" }} writeMs=${written-thumbDone} publishMs=${android.os.SystemClock.elapsedRealtime()-written}")
            }
            return uri
        } catch (e: Exception) {
            Log.e(TAG, "write failed", e)
            runCatching { resolver.delete(uri, null, null) }
            return null
        }
    }

    private fun thumbnailFromPixels(thumb: GradedThumb): ByteArray? {
        // Failure falls back to the old scaled decoder; the image itself is never lost.
        return runCatching {
            val bitmap = Bitmap.createBitmap(thumb.pixels, thumb.width, thumb.height, Bitmap.Config.ARGB_8888)
            try {
                val out = ByteArrayOutputStream(16 * 1024)
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, THUMB_QUALITY, out)) out.toByteArray() else null
            } finally { bitmap.recycle() }
        }.getOrNull()
    }

    /**
     * The EXIF thumbnail, [JpegMeta.THUMB_WIDTH] wide, for the gallery's grid. The decoder's
     * DCT scaling does the 1/8 (576x432 from 16 MP) cheaply; null if the JPEG does not decode.
     */
    private fun thumbnail(jpeg: ByteArray): ByteArray? {
        val opts = BitmapFactory.Options().apply {
            inSampleSize = 8
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val eighth = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opts) ?: return null
        val h = (JpegMeta.THUMB_WIDTH.toLong() * eighth.height / eighth.width).toInt()
        val small = Bitmap.createScaledBitmap(eighth, JpegMeta.THUMB_WIDTH, h, true)
        if (small !== eighth) eighth.recycle()
        return ByteArrayOutputStream(16 * 1024).also { small.compress(Bitmap.CompressFormat.JPEG, THUMB_QUALITY, it) }
            .toByteArray().also { small.recycle() }
    }

    companion object {
        private const val TAG = "GcCamera"
        private const val THUMB_QUALITY = 80
        /** The counter's range: 1..9999, like a camera's DCF numbers. */
        private const val MAX_FILE_NUMBER = 9999

        @Volatile
        private var instance: PhotoWriter? = null

        fun get(context: Context): PhotoWriter =
            instance ?: synchronized(this) {
                instance ?: PhotoWriter(context.applicationContext).also { instance = it }
            }
    }
}
