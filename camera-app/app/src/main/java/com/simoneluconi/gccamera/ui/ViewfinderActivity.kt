@file:Suppress("DEPRECATION")

package com.simoneluconi.gccamera.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Camera
import android.media.MediaActionSound
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import android.graphics.Rect
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.camera.Apex
import com.simoneluconi.gccamera.camera.CameraCaps
import com.simoneluconi.gccamera.camera.CameraController
import com.simoneluconi.gccamera.camera.CameraModel
import com.simoneluconi.gccamera.camera.FrameInfo
import com.simoneluconi.gccamera.camera.FilmStock
import com.simoneluconi.gccamera.camera.FilmStockCatalog
import com.simoneluconi.gccamera.camera.StockBrowserState
import com.simoneluconi.gccamera.camera.FilmSimulation
import com.simoneluconi.gccamera.camera.FilmLook
import com.simoneluconi.gccamera.camera.FilmRecipe
import com.simoneluconi.gccamera.camera.NamedFilmRecipe
import com.simoneluconi.gccamera.camera.RecipeLibrary
import com.simoneluconi.gccamera.settings.RecipeStore
import com.simoneluconi.gccamera.settings.RecipeJson
import java.io.ByteArrayOutputStream
import com.simoneluconi.gccamera.camera.LiveStatus
import com.simoneluconi.gccamera.camera.Pasm
import com.simoneluconi.gccamera.camera.ShotInfo
import com.simoneluconi.gccamera.camera.ShotSettings
import com.simoneluconi.gccamera.location.GeoTagger
import com.simoneluconi.gccamera.sensors.OrientationSensor
import com.simoneluconi.gccamera.settings.Prefs
import com.simoneluconi.gccamera.settings.SettingsActivity
import com.simoneluconi.gccamera.storage.CaptureTags
import com.simoneluconi.gccamera.storage.FilmRoll
import com.simoneluconi.gccamera.storage.SheetGrid
import com.simoneluconi.gccamera.storage.RollStore
import com.simoneluconi.gccamera.storage.RollSafetyPolicy
import com.simoneluconi.gccamera.storage.RollDevelopmentPolicy
import com.simoneluconi.gccamera.storage.RollExport
import com.simoneluconi.gccamera.storage.RollBackup
import com.simoneluconi.gccamera.storage.RollCapture
import com.simoneluconi.gccamera.storage.FilmLab
import com.simoneluconi.gccamera.storage.RollFrame
import com.simoneluconi.gccamera.storage.PhotoWriter
import com.simoneluconi.gccamera.storage.SaveService
import com.simoneluconi.gccamera.storage.ShotMeta
import com.simoneluconi.gccamera.storage.StorageTarget
import com.simoneluconi.gccamera.ui.widget.FinderGeometry
import com.simoneluconi.gccamera.ui.widget.InstrumentPalette
import com.simoneluconi.gccamera.ui.widget.ExposureWheelView
import com.simoneluconi.gccamera.ui.widget.NegativeTabView
import com.simoneluconi.gccamera.ui.widget.ExposureMeterView
import com.simoneluconi.gccamera.ui.widget.HistogramView
import com.simoneluconi.gccamera.ui.widget.ModeSelectorView
import com.simoneluconi.gccamera.ui.widget.QuickMenuView
import com.simoneluconi.gccamera.ui.widget.StatusBarView
import com.simoneluconi.gccamera.ui.widget.ValueRowView
import com.simoneluconi.gccamera.ui.widget.ViewfinderOverlayView
import com.simoneluconi.gccamera.ui.widget.ViewfinderOverlayView.Af
import com.simoneluconi.gccamera.ui.widget.ZoomBarView
import java.util.Date
import java.util.concurrent.Executors
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The camera screen. A plain framework Activity (no AndroidX) to keep the start-up and the
 * heap small on the 2012 hardware; every HAL call goes through [CameraController].
 */
class ViewfinderActivity : Activity(), CameraController.Listener, SurfaceHolder.Callback {

    private lateinit var prefs: Prefs
    private lateinit var controller: CameraController
    private lateinit var storage: StorageTarget
    private lateinit var writer: PhotoWriter
    private val rollStore by lazy { RollStore.get(applicationContext) }
    private val lab by lazy { FilmLab(applicationContext) }
    private var activeRoll: FilmRoll?=null
    private var captureRoll: FilmRoll?=null
    private var captureRollTarget: StorageTarget.Target?=null
    private var captureRollFolder:String?=null
    private var rollRequested=false
    private var rollError=false
    private var labCameraSuspended=false
    private var filmstripOpen=false
    private var labProgressDialog:android.app.Dialog?=null
    private lateinit var orientation: OrientationSensor
    private lateinit var geo: GeoTagger

    private lateinit var preview: SurfaceView
    private lateinit var review: ImageView
    private lateinit var filmPreview: ImageView
    private lateinit var filmButton: NegativeTabView
    private lateinit var advanceButton: NegativeTabView
    private lateinit var filmSavingLabel: TextView
    private var savingNegative = false
    private var filmSaveShown = false
    private var filmBitmap: Bitmap? = null
    private var filmFullBitmap: Bitmap? = null
    private var detailBitmap: Bitmap? = null
    private var filmSaveBitmap: Bitmap? = null
    private var filmBitmapLook: FilmLook? = null
    private var recipeDialog: android.app.AlertDialog? = null
    private var libraryDialog: android.app.Dialog? = null
    private var libraryActionDialog: android.app.Dialog? = null
    private lateinit var recipeStore: RecipeStore
    private var recipes = RecipeLibrary()
    private var stockBrowser = StockBrowserState()
    private var pendingRecipeExport: String? = null
    private var pendingRollExport: String? = null
    // Never expose unfiltered SurfaceView frames while a software shutter is in flight.
    private val expireFilmPreview = Runnable {
        if (resumed && !captureHold && filmPreview.visibility == View.VISIBLE) {
            clearFilmPreview()
            Toast.makeText(this, R.string.toast_film_preview_lost, Toast.LENGTH_SHORT).show()
        }
    }
    private lateinit var overlay: ViewfinderOverlayView
    private lateinit var hud: View
    private lateinit var status: StatusBarView
    private lateinit var zoomBar: ZoomBarView
    private lateinit var quickScrim: View
    private lateinit var quickMenu: QuickMenuView
    private lateinit var mode: ModeSelectorView
    private lateinit var rowShutter: ValueRowView
    private lateinit var rowAperture: ValueRowView
    private lateinit var rowIso: ValueRowView
    private lateinit var exposureWheel: ExposureWheelView
    private var wheelTarget: ValueRowView? = null
    private var wheelMode: Pasm? = null
    private lateinit var meter: ExposureMeterView
    private lateinit var histogram: HistogramView
    private lateinit var btnFlash: TextView

    private val main = Handler(Looper.getMainLooper())
    private val decoder = Executors.newSingleThreadExecutor()
    private var caps: CameraCaps? = null
    private var shot = ShotSettings()
    private var zoom = 0
    private var lastInfo: ShotInfo? = null
    private var live: LiveStatus? = null
    private var previewEv = Float.NaN
    private var flashUp: Boolean? = null
    private var target: StorageTarget.Target? = null
    private var surfaceReady = false
    private var resumed = false
    private var cameraError: String? = null
    private var reopenTried = false
    private var halfPressed = false
        set(value) {
            if (field == value) return
            field = value
            controller.setPreviewHalfPress(value)
        }
    /** Below LOW_BATTERY_PCT the camera is released and stays closed until BATTERY_OK_PCT. */
    private var batteryLow = false
    /** The zoom lever's closed contacts: scan code to direction (docs/CAMERA-APP.md §4). */
    private val zoomHeld = HashMap<Int, Int>(4)
    private var zoomLastDir = 0
    private var zoomDriveDir = 0
    private var zoomDriveFast = false
    private var keepCameraWarm = false
    /** The file number of the shot being saved, shared by a bracket's frames. */
    private var sequence: PhotoWriter.Sequence? = null
    /** A capture holds the save service from its start until its pictures are queued. */
    private var captureHold = false
    private lateinit var btnLast: ImageView
    /** The newest JPEG we saved (or found in our folder), for the last-shot button. */
    private var lastShot: Uri? = null
    /** Bumped by every setLastShot, so a slower findLastShot cannot undo a newer save. */
    private var lastShotGen = 0
    private var countdownLeft = 0
    private var shutterAt = 0L
    /** How the camera was held when the shutter fired (the JPEG arrives 1–3 s later). */
    private var shutterOrientation = -1
    /** How it was held when the shot started: the DNG's, since the RAW frame comes first. */
    private var captureOrientation = -1
    private var reviewToken = 0
    private var afSound: MediaActionSound? = null
    private var wifiCallback: ConnectivityManager.NetworkCallback? = null
    private val wifiNetworks = HashSet<Network>()
    private lateinit var meterTitle: String
    private lateinit var compTitle: String
    private lateinit var software: String
    private val timeFormat by lazy { android.text.format.DateFormat.getTimeFormat(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_viewfinder)
        hideSystemBars()

        prefs = Prefs(this)
        stockBrowser=prefs.loadStockBrowser()
        shot = prefs.loadShot()
        recipeStore = RecipeStore(prefs.sp)
        val loaded = recipeStore.load(shot.recipe, getString(R.string.library_my_recipe))
        recipes = loaded.library
        val stock = FilmStockCatalog.find(shot.recipeId)
        val personal = recipes.find(shot.recipeId) ?: recipes.recipes.firstOrNull()
        shot = when {
            stock != null -> shot.copy(recipe=stock.recipe,recipeId=stock.id,recipeName=stock.name)
            personal != null -> shot.copy(recipe=personal.recipe,recipeId=personal.id,recipeName=personal.name)
            else -> shot.copy(film=if(shot.film==FilmSimulation.CUSTOM) FilmSimulation.STANDARD else shot.film,recipeId=null,recipeName=null)
        }
        prefs.saveShot(shot)
        if (loaded.recovered) Toast.makeText(this,R.string.library_recovered,Toast.LENGTH_LONG).show()
        if (loaded.saveFailed) Toast.makeText(this,R.string.library_save_failed,Toast.LENGTH_LONG).show()
        pendingRecipeExport=savedInstanceState?.getString("pendingRecipeExport")
        pendingRollExport=savedInstanceState?.getString("pendingRollExport")
        controller = CameraController(this)
        storage = StorageTarget(this)
        writer = PhotoWriter.get(applicationContext)
        meterTitle = getString(R.string.meter_exposure)
        compTitle = getString(R.string.meter_compensation)
        software = "GC Camera " + packageManager.getPackageInfo(packageName, 0).versionName

        preview = findViewById(R.id.preview)
        review = findViewById(R.id.review)
        filmPreview = findViewById(R.id.film_preview)
        filmButton = findViewById(R.id.btn_film)
        advanceButton = findViewById(R.id.btn_advance)
        advanceButton.setOnClickListener { advanceFilm() }
        filmSavingLabel = findViewById(R.id.film_saving)
        filmButton.setOnClickListener { showFilmLibrary() }
        filmButton.setOnLongClickListener {showQuickFilm();true}
        overlay = findViewById(R.id.overlay)
        hud = findViewById(R.id.hud)
        status = findViewById(R.id.status)
        zoomBar = findViewById(R.id.zoom)
        quickScrim = findViewById(R.id.quick_menu_scrim)
        quickMenu = findViewById(R.id.quick_menu)
        mode = findViewById(R.id.mode)
        rowShutter = findViewById(R.id.row_shutter)
        rowAperture = findViewById(R.id.row_aperture)
        rowIso = findViewById(R.id.row_iso)
        exposureWheel = findViewById(R.id.exposure_wheel)
        meter = findViewById(R.id.meter)
        histogram = findViewById(R.id.histogram)
        btnFlash = findViewById(R.id.btn_flash)
        btnLast = findViewById(R.id.btn_last)
        overlay.onAfChanged = { status.finderFocus=it }
        findViewById<View>(R.id.viewfinder).addOnLayoutChangeListener { _,l,t,r,b,ol,ot,orr,ob ->
            if(r-l!=orr-ol || b-t!=ob-ot) layoutHud()
        }

        orientation = OrientationSensor(this, overlay::setRoll)
        geo = GeoTagger(this) { updateGps(it) }

        preview.holder.addCallback(this)
        preview.holder.setFixedSize(CameraController.PREVIEW_W, CameraController.PREVIEW_H)

        rowShutter.label = getString(R.string.row_shutter)
        rowAperture.label = getString(R.string.row_aperture)
        rowIso.label = getString(R.string.row_iso)
        rowShutter.onStep = ::stepShutter
        rowAperture.onStep = ::stepAperture
        rowIso.onStep = ::stepIso
        rowShutter.onSelect = { selectWheel(rowShutter) }
        rowAperture.onSelect = { selectWheel(rowAperture) }
        rowIso.onSelect = { selectWheel(rowIso) }
        exposureWheel.onStep = { n -> wheelTarget?.takeIf { it.active }?.onStep?.invoke(n) }
        meter.onSet = ::setEv
        mode.onSelect = { i -> caps?.let { c -> setShot(normalise(shot.copy(pasm = c.pasmModes[i]), c)) } }
        btnFlash.setOnClickListener { cycleFlash() }
        btnLast.setOnClickListener { openLastShot() }
        findViewById<View>(R.id.btn_fn).setOnClickListener { toggleQuickMenu() }
        findViewById<View>(R.id.btn_fn).setOnLongClickListener { showFilmLibrary(); true }
        findViewById<View>(R.id.btn_settings).setOnClickListener {
            keepCameraWarm = true
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        quickScrim.setOnClickListener { hideQuickMenu() }
        quickMenu.onChange = ::onQuickChange
        val gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                tapFocus(e.x / overlay.width, e.y / overlay.height)
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                resetFocusPoint()
                return true
            }
        })
        overlay.setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_UP) v.performClick()
            gestures.onTouchEvent(e)
        }
        review.setOnClickListener { hideReview() }

        overlay.aspect = shot.aspect
        // Every mode until the camera says which it has (the GC100 has all of them)
        mode.labels = Pasm.entries.map(::modeLabel)
        status.ois = shot.ois
        refreshExposureUi()
        refreshFlash()
        refreshFormat()
        zoomFromIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        zoomFromIntent(intent)
    }

    /** Test hook: `am start -n …/.ui.ViewfinderActivity --ei zoom N` goes to zoom step N. */
    private fun zoomFromIntent(i: Intent?) {
        val z = i?.getIntExtra(EXTRA_ZOOM, -1) ?: -1
        if (z < 0) return
        i?.removeExtra(EXTRA_ZOOM)
        zoom = z
        if (caps != null) controller.setZoomLevel(z)
    }

    private val testHooks get() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /**
     * Test hook, debuggable builds only: `am broadcast -a com.simoneluconi.gccamera.TEST_SHOT
     * --es pasm aperture --ei aperture 40 …` changes the shot settings with the viewfinder open,
     * the way the dials do. Extras: pasm, shutter, aperture, iso, ev, flash, drive, bracket_ev, timer,
     * ois, raw, and `params` "key=value;key=value" for raw HAL parameters. (An `am start`
     * would pause the activity, and the pause releases the camera.)
     */
    private val testShotReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, i: Intent) {
            // Turns the UI as if the camera were held so (0, -90, 90, 180), until the sensor
            // sees the next real change
            val c = caps ?: return
            i.getStringExtra("params")?.let { list ->
                controller.setTestParams(list.split(';').mapNotNull { kv ->
                    kv.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() }
                }.toMap())
            }
            var s = shot
            i.getStringExtra("pasm")?.let { s = s.copy(pasm = Pasm.of(it)) }
            i.getStringExtra("shutter")?.let { s = s.copy(shutter = it) }
            if (i.hasExtra("aperture")) s = s.copy(aperture = i.getIntExtra("aperture", s.aperture))
            i.getStringExtra("iso")?.let { s = s.copy(iso = it) }
            if (i.hasExtra("ev")) s = s.copy(ev = i.getIntExtra("ev", s.ev))
            i.getStringExtra("flash")?.let { s = s.copy(flash = it) }
            i.getStringExtra("drive")?.let { s = s.copy(drive = it) }
            i.getStringExtra("bracket_ev")?.let { s = s.copy(bracketEv = it) }
            if (i.hasExtra("timer")) s = s.copy(timer = i.getIntExtra("timer", s.timer))
            if (i.hasExtra("ois")) s = s.copy(ois = i.getBooleanExtra("ois", s.ois))
            if (i.hasExtra("raw")) s = s.copy(raw = i.getBooleanExtra("raw", s.raw))
            setShot(normalise(s, c))
            Log.i(TAG, "test hook: $shot")
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        refreshActiveRoll()
        if(activeRoll?.pending==true && !writer.labBusy()) recoverRoll()
        reopenTried = false
        pokeAutoOff()
        applyDisplayPrefs()
        refreshFilmSaving()
        // The settings screen may have changed these
        shot = lockedShot(shot.copy(jpegQuality = prefs.jpegQuality, raw = prefs.raw, afLamp = prefs.afLamp))
        refreshFormat()
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), RECEIVER_NOT_EXPORTED)
            ?.let(::onBattery)
        if (testHooks) registerReceiver(testShotReceiver, IntentFilter(ACTION_TEST_SHOT), RECEIVER_EXPORTED)
        storage.watch(this) {
            val old = target?.volumeName
            refreshStorage()
            // Another card, or none: the button must not show the old card's photo
            if (target?.volumeName != old) findLastShot()
            if(activeRoll?.pending==true && !writer.labBusy() && !captureHold && !rollRequested)recoverRoll()
        }
        refreshStorage()
        // Every time: the gallery may have trashed or deleted the last shot meanwhile
        findLastShot()
        registerWifi()
        clockTick.run()
        orientation.start()
        if (prefs.geotag) geo.start(prefs.geotagMaxAgeMs) else geo.stop()
        updateGps(geo.state)
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
        } else {
            maybeOpen()
        }
        refreshBanner()
    }

    override fun onPause() {
        filmButton.stopFilm()
        filmstripOpen=false
        resumed = false
        if(!captureHold) rollRequested=false
        recipeDialog?.dismiss()
        libraryDialog?.dismiss()
        libraryActionDialog?.dismiss()
        releaseFinderImages()
        cancelCountdown()
        hideQuickMenu()
        hideReview()
        halfPressed = false
        overlay.af = Af.NONE
        releaseZoom()
        // Our own settings screen keeps the lens out for a quick return; anything else retracts it
        controller.pause(if (keepCameraWarm) KEEP_WARM_MS else 0)
        keepCameraWarm = false
        unregisterReceiver(batteryReceiver)
        if (testHooks) unregisterReceiver(testShotReceiver)
        storage.unwatch()
        unregisterWifi()
        main.removeCallbacks(clockTick)
        main.removeCallbacks(clearTapFocus)
        main.removeCallbacks(autoOff)
        main.removeCallbacks(reopen)
        main.removeCallbacks(developmentWatch)
        orientation.stop()
        geo.stop()
        super.onPause()
    }

    /*
     * Auto power off: FLAG_KEEP_SCREEN_ON alone would keep a camera left on the table running
     * (screen, lens out, ISP, GPS) until the battery is flat. After the idle time the flag goes
     * and the system's screen timeout turns the screen off; onPause then retracts the lens.
     */
    private val autoOff = Runnable { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    private fun pokeAutoOff() {
        main.removeCallbacks(autoOff)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val ms = prefs.autoOffMs
        if (ms > 0 && resumed) main.postDelayed(autoOff, ms)
    }

    /** Touch and every key, the shutter and the zoom lever included. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        pokeAutoOff()
    }

    override fun onDestroy() {
        // A shot in flight still reaches this activity and is saved; only its review is skipped ([decode])
        controller.shutdown()
        decoder.shutdown()
        afSound?.release()
        super.onDestroy()
    }

    /** Runs [task] on the decoder, unless the activity is gone (the decoder is shut then). */
    private fun decode(task: Runnable) {
        if (!isDestroyed) decoder.execute(task)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars() else releaseZoom()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (requestCode == REQ_CAMERA && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) maybeOpen()
        refreshBanner()
    }

    // --- Surface ---

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        maybeOpen()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        // The HAL must stop drawing into the surface before it goes away. onPause already
        // asked for the preview to stop; this waits for that, not for the lens release.
        controller.awaitPaused(3000)
    }

    private fun maybeOpen() {
        if(!resumed)return
        if(writer.development!=null) {
            suspendForDevelopment()
            return
        }
        labCameraSuspended=false
        if (!surfaceReady || !hasCameraPermission() || batteryLow) return
        cameraError = null
        controller.setFramesEnabled(framesWanted())
        controller.open(preview.holder, shot, zoom, prefs.shutterSound)
    }

    /** No live ISP/preview while development has the writer. Reopen only on the resumed owner. */
    private fun suspendForDevelopment(alreadyPaused:Boolean=false) {
        if(!resumed)return
        if(!labCameraSuspended) {
            labCameraSuspended=true
            cancelCountdown();hideReview();hideQuickMenu();releaseZoom()
            halfPressed=false;overlay.af=Af.NONE
            releaseFinderImages()
            if(!alreadyPaused)controller.pause(0)
            refreshRollCounter()
            Log.i("GcRoll","development camera=pause-requested")
        }
        main.removeCallbacks(developmentWatch)
        developmentWatch.run()
    }

    private val developmentWatch=object:Runnable {
        override fun run() {
            if(!resumed)return
            val session=writer.development
            if(session!=null) {
                filmButton.rollLabel=session.label
                refreshBanner()
                main.postDelayed(this,500L)
            } else if(labCameraSuspended) {
                labCameraSuspended=false
                labProgressDialog?.let {dialog->
                    if(libraryDialog===dialog) {libraryDialog=null;dialog.dismiss()}
                }
                labProgressDialog=null
                refreshActiveRoll();refreshRollCounter();refreshStorage();refreshFormat();findLastShot()
                refreshBanner()
                Log.i("GcRoll","development camera=resume-requested")
                maybeOpen()
            }
        }
    }

    // --- Camera callbacks (main thread) ---

    override fun onCameraOpened(caps: CameraCaps) {
        this.caps = caps
        mode.labels = caps.pasmModes.map(::modeLabel)
        val fixed = normalise(shot, caps)
        if (fixed != shot) setShot(fixed)
        controller.setFramesEnabled(framesWanted())
        status.ois = caps.hasOis && shot.ois
        status.invalidate()
        refreshExposureUi()
        refreshFlash()
        refreshFormat()
        refreshZoom()
        refreshBanner()
    }

    private fun modeLabel(p: Pasm) = if (p == Pasm.AUTO) getString(R.string.mode_auto) else p.label

    override fun onCameraError(message: String) {
        rollRequested=false
        clearFilmPreview()
        cameraError = message
        refreshBanner()
        // One automatic retry per visit (a camera service restart, a preview that did not come back)
        if (resumed && !reopenTried) {
            reopenTried = true
            main.postDelayed(reopen, REOPEN_DELAY_MS)
        }
    }

    private val reopen = Runnable { maybeOpen() }

    override fun onFocusDone(success: Boolean) {
        if (!halfPressed && overlay.af == Af.NONE) return
        overlay.af = if (success) Af.OK else Af.FAILED
        if (success && prefs.afBeep) {
            val s = afSound ?: MediaActionSound().also {
                it.load(MediaActionSound.FOCUS_COMPLETE)
                afSound = it
            }
            s.play(MediaActionSound.FOCUS_COMPLETE)
        }
    }

    override fun onCaptureStart(film: FilmLook) {
        captureRoll=activeRoll
        rollRequested=false
        if (film.software != 0 && resumed) holdFilmPreview(film)
        else clearFilmPreview()
        captureOrientation = orientation.exifOrientation
        // Now, while surely in front: after a long exposure and Home the service could not start
        if (!captureHold) {
            captureHold = true
            SaveService.begin(applicationContext)
        }
        refreshFilmSaving()
    }

    override fun onCaptureEnd() {
        if (!captureHold) return
        captureHold = false
        captureRoll=null
        captureRollTarget=null;captureRollFolder=null
        rollRequested=false
        SaveService.end()
        refreshFilmSaving()
        // Keep the graded frame through the HAL's preview restart. The first new
        // filtered frame replaces it; the wider watchdog only reveals the native
        // feed if recovery really stalls (and warns the user).
        if (resumed && shot.film.software != 0 && filmPreview.visibility == View.VISIBLE) {
            main.removeCallbacks(expireFilmPreview)
            main.postDelayed(expireFilmPreview, 3500L)
        } else clearFilmPreview()
    }

    override fun onRawSkipped() {
        Toast.makeText(applicationContext, R.string.toast_raw_skipped, Toast.LENGTH_SHORT).show()
    }

    override fun onShutter() {
        shutterAt = System.currentTimeMillis()
        shutterOrientation = orientation.exifOrientation
        if(prefs.finderBlink)overlay.shutterBlink()
    }

    override fun onPictureTaken(jpeg: ByteArray, raw: ByteArray?, info: ShotInfo, frame: FrameInfo) {
        // The save first: nothing the UI does after it can lose the photo
        save(jpeg, raw, info, frame)
        if (frame.index == 0 || frame.count == 1) {
            lastInfo = info
            if (!halfPressed) overlay.af = Af.NONE
            refreshExposureUi()
            if (captureRoll==null && activeRoll==null && (frame.film?.profile?.software ?: 0) == 0) showReview(jpeg)
        }
    }

    override fun onFilmApplyFailed(requested: FilmLook, previous: FilmLook) {
        if(activeRoll!=null) {rollToast("Locked film could not be applied; retry or finish roll");return}
        if (shot.filmLook == requested) {
            recipeDialog?.dismiss()
            setShot(shot.copy(film = previous.profile, recipe = previous.recipe ?: shot.recipe,
                recipeId = if(previous.profile==FilmSimulation.CUSTOM) previous.recipeId else shot.recipeId,
                recipeName = if(previous.profile==FilmSimulation.CUSTOM) previous.recipeName else shot.recipeName))
        }
        Toast.makeText(this, R.string.toast_film_rejected, Toast.LENGTH_SHORT).show()
    }

    override fun onCaptureFailed() {
        rollRequested=false
        if (!halfPressed) overlay.af = Af.NONE
        Toast.makeText(this, R.string.toast_capture_failed, Toast.LENGTH_SHORT).show()
    }

    override fun onZoomChanged(zoom: Int) {
        this.zoom = zoom
        refreshZoom()
    }

    override fun onStatus(status: LiveStatus) {
        val hadLive = hasLiveExposure()
        live = status
        if (status.flashUp != flashUp) {
            flashUp = status.flashUp
            followFlashPopup()
            refreshFlash()
        }
        // The first live reading: the preview estimate is no longer needed for the meter
        if (!hadLive && hasLiveExposure()) controller.setFramesEnabled(framesWanted())
        if (hasLiveExposure()) refreshExposureUi()
        overlay.faceLabel = status.faceCount?.takeIf { shot.afArea == "face" }?.let { getString(R.string.face_count, it) }
    }

    override fun onFilmPreview(look: FilmLook, step: Int, pixels: IntArray?) {
        if (!resumed || filmstripOpen || writer.development!=null || shot.filmLook != look || captureHold) return
        if (pixels == null) return // a transient failure must not reveal the ungraded feed
        if (step !in 1..3 || (step == 1 && !halfPressed) || (step == 3 && halfPressed)) return
        val w = CameraController.PREVIEW_W / step
        val h = CameraController.PREVIEW_H / step
        if (pixels.size != w * h) return
        val bitmap = try {
            val target = when (step) {
                1 -> detailBitmap ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                    detailBitmap = it
                    Log.i("GcFilm", "focusDetail=960x720")
                }
                3 -> filmSaveBitmap ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { filmSaveBitmap = it }
                else -> filmFullBitmap ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { filmFullBitmap = it }
            }
            target.setPixels(pixels, 0, w, 0, 0, w, h)
            target
        } catch (error: OutOfMemoryError) {
            detailBitmap = null
            controller.disableDetail()
            Log.w("GcFilm", "Preview allocation failed, disabling fine focus", error)
            return
        }
        filmBitmapLook = look
        if (filmPreview.drawable == null || filmBitmap !== bitmap) filmPreview.setImageBitmap(bitmap)
        else filmPreview.invalidate()
        filmBitmap = bitmap
        filmPreview.visibility = View.VISIBLE
        main.removeCallbacks(expireFilmPreview)
        main.postDelayed(expireFilmPreview, 700)
    }

    private fun requestCapture() {
        if (recipeDialog != null || libraryDialog != null || libraryActionDialog != null) return
        if(rollError || writer.labBusy() || rollRequested || captureHold) {rollToast("Film lab busy or unavailable");return}
        val wasLoaded=activeRoll!=null
        if(wasLoaded)refreshActiveRoll()
        if(rollError || (wasLoaded && activeRoll==null)) {rollToast("Roll finished; open film lab");return}
        val roll=activeRoll
        if(roll!=null && !roll.canExpose) {rollToast(if(roll.needsAdvance) "Advance film first" else "Roll unavailable");return}
        val follow = writer.filmBusy() && roll == null && prefs.filmFollowUp && shot.film.software != 0 &&
            !shot.raw && shot.drive == "single" && writer.canFollow(target?.freeBytes() ?: 0L)
        if (!follow && writer.filmBusy()) {
            Toast.makeText(this, R.string.toast_film_busy, Toast.LENGTH_SHORT).show()
        } else {
            if(roll!=null) {
                val dest=storage.current(prefs.saveToInternal)
                val needed=RollSafetyPolicy.requiredCaptureBytes(prefs.averageShotBytes,FilmLab.SPACE_RESERVE)
                if(dest==null || (dest.freeBytes() ?: 0L)<needed) {
                    rollToast("Not enough space for a negative on selected storage");return
                }
                captureRollTarget=dest;captureRollFolder=prefs.folderName
            } else {captureRollTarget=null;captureRollFolder=null}
            rollRequested=true
            if (follow) Log.i("GcFilm", "followUp=requested")
            controller.capture(shot.filmLook, roll != null || follow)
        }
    }

    override fun onFilmCaptureNotReady() {
        rollRequested=false
        if(!captureHold){captureRollTarget=null;captureRollFolder=null}
        if (!halfPressed) overlay.af = Af.NONE
        Toast.makeText(this, R.string.toast_film_not_ready, Toast.LENGTH_SHORT).show()
    }

    private fun refreshFilmSaving() {
        val pending = writer.pendingFilmCount()
        val negative = savingNegative || (captureHold && captureRoll != null)
        val busy = negative || pending > 0 || (captureHold && shot.film.software != 0)
        filmSavingLabel.setText(when {
            negative -> R.string.saving_negative
            pending >= 2 && shot.drive == "single" -> R.string.film_queue_busy
            else -> R.string.film_developing
        })
        filmSavingLabel.visibility = if (busy) View.VISIBLE else View.GONE
        if (busy != filmSaveShown) {
            filmSaveShown = busy
            controller.setFilmSaving(busy)
        }
    }

    private fun holdFilmPreview(look: FilmLook) {
        main.removeCallbacks(expireFilmPreview)
        // If we have no current graded frame, mask with black instead of showing
        // another recipe's pixels or the ungraded surface during shutter recovery.
        if (filmPreview.visibility != View.VISIBLE || filmBitmapLook != look) {
            filmPreview.setImageDrawable(null)
        }
        filmPreview.visibility = View.VISIBLE
    }

    private fun releaseFinderImages() {
        clearFilmPreview()
        filmPreview.setImageDrawable(null)
        filmBitmap=null
        filmBitmapLook=null
        filmSaveBitmap=null
        filmFullBitmap=null
        detailBitmap=null
    }

    private fun clearFilmPreview() {
        main.removeCallbacks(expireFilmPreview)
        filmPreview.visibility = View.GONE
    }

    private fun notifyRecipe(id: Int) = Toast.makeText(this,id,Toast.LENGTH_SHORT).show()

    private fun saveLibrary(next: RecipeLibrary): Boolean {
        val saved=runCatching { recipeStore.save(next) }.getOrDefault(false)
        if (saved) recipes=next else notifyRecipe(R.string.library_save_failed)
        return saved
    }

    private fun selectRecipe(entry: NamedFilmRecipe, persist: Boolean = true) {
        setShot(shot.copy(film=FilmSimulation.CUSTOM,recipe=entry.recipe,recipeId=entry.id,recipeName=entry.name),persist)
    }

    private fun selectStock(stock: FilmStock) {
        updateStockBrowser(stockBrowser.selected(stock.id))
        setShot(shot.copy(film=FilmSimulation.CUSTOM,recipe=stock.recipe,recipeId=stock.id,recipeName=stock.name))
    }

    private fun updateStockBrowser(next:StockBrowserState) {
        if(stockBrowser==next) return
        stockBrowser=next
        prefs.saveStockBrowser(next)
    }

    private fun showStockProof(stock:FilmStock) {
        if(!resumed || captureHold || writer.filmBusy() || shot.recipeId!=stock.id || shot.film!=FilmSimulation.CUSTOM) return
        // Implicit print comparisons are local to this proof. Honor explicit pins.
        var proofA = FilmStockCatalog.proofReference(stock, stockBrowser.referenceId)
        lateinit var proof:FilmProofDialog
        var serial=0
        fun refresh() {
            val token=++serial
            proof.loading()
            val reference=proofA?.recipe ?: FilmRecipe()
            controller.requestFilmProof(shot.filmLook,reference,stock.recipe) { result ->
                if(resumed && libraryDialog===proof.dialog && token==serial && shot.recipeId==stock.id)
                    proof.display(result)
            }
        }
        fun close() {
            if(libraryDialog===proof.dialog) libraryDialog=null
            controller.cancelFilmProof()
            proof.dialog.dismiss()
        }
        proof=FilmProofDialog(this,stock,proofA,
            onReference={ next -> proofA=next; updateStockBrowser(stockBrowser.pinned(next?.id)); refresh() },
            onRefresh={ refresh() },
            onCustomize={ close(); showRecipeEditor(null,stock) },
            onBack={ close(); showFilmLibrary() })
        libraryDialog=proof.dialog
        proof.dialog.setOnDismissListener {
            if(libraryDialog===proof.dialog) {
                libraryDialog=null
                controller.cancelFilmProof()
            }
        }
        proof.show()
        refresh()
    }

    private fun baseFilm(base: Int) = listOf(FilmSimulation.STANDARD,FilmSimulation.MONO_CLASSIC,
        FilmSimulation.MONO_CONTRAST,FilmSimulation.NEGATIVE_PASTEL,FilmSimulation.CINEMA_SOFT)[base]

    private fun recipeBaseLabel(base: Int) = com.simoneluconi.gccamera.camera.FilmLutCatalog.label(base) ?: filmLabel(baseFilm(base))

    private fun lockedLook(roll:FilmRoll):FilmLook {
        val profile=FilmSimulation.of(roll.profile)
        return if(profile==FilmSimulation.CUSTOM) FilmLook(profile,FilmRecipe.decode(roll.recipe),roll.recipeId,roll.loadedFilm)
            else FilmLook(profile)
    }
    private fun lockedShot(s:ShotSettings):ShotSettings {
        val roll=activeRoll ?: return s
        val look=lockedLook(roll)
        return s.copy(film=look.profile,recipe=look.recipe ?: s.recipe,recipeId=look.recipeId,
            recipeName=look.recipeName,drive="single",raw=false)
    }
    private fun rollToast(message:String) {Toast.makeText(applicationContext,message,Toast.LENGTH_SHORT).show()}
    private fun refreshActiveRoll() {
        val hadRoll=activeRoll!=null
        try {activeRoll=rollStore.active();rollError=false}
        catch(e:Exception) {Log.e("GcRoll","roll database unavailable",e);rollError=true}
        if(activeRoll!=null) {hideReview();clearLastShot()}
        else if(hadRoll && !rollError) setShot(shot.copy(raw=prefs.raw,drive=prefs.loadShot().drive))
    }
    private fun recoverRoll(resolveBlocked:Boolean=false) {
        if(writer.labBusy())return
        var result:FilmLab.RecoveryResult?=null
        var failure:String?=null
        writer.runLab({
            try {result=if(resolveBlocked)lab.resolveBlockedCapture() else lab.recoverActive()} catch(e:Exception){failure=e.message?.take(90);throw e}
        }) {ok ->
            if(!ok) rollToast("Recovery stopped: ${failure ?: "check original storage"}")
            else result?.let {
                if(it.recovered>0 || it.released>0)rollToast("Recovered ${it.recovered}; released ${it.released} incomplete slots")
            }
            if(resumed) {refreshActiveRoll();refreshRollCounter();refreshFormat();refreshStorage()}
        }
    }
    private fun confirmResolveBlocked() {
        if(!rollAvailable())return
        val panel=RollPanel(this,"Resolve exposure?")
        panel.note("Try normal recovery first. Invalid final bytes are quarantined on the original storage; release the exposure only if no complete copy survives. No existing committed photograph is deleted.",warning=true)
        panel.footer("Cancel") {}
        panel.footer("Resolve",primary=true) {rollAction {recoverRoll(true)}}
        rollDialog(panel.dialog)
    }
    private fun advanceFilm() {
        if(!rollAvailable()) {rollToast("Wait for the negative to save");return}
        refreshActiveRoll()
        val roll=activeRoll
        if(rollError || roll==null || !roll.manualAdvance || roll.pending) {
            refreshRollCounter();rollToast("Film advance unavailable");return
        }
        if(!roll.needsAdvance) {refreshRollCounter();return}
        runCatching {check(rollStore.advance(roll.id))}.onSuccess {
            FilmTransport.wind(advanceButton,prefs.filmHaptics,prefs.filmSound)
        }.onFailure {rollToast("Advance failed")}
        refreshActiveRoll();refreshRollCounter()
    }
    private fun rollAvailable()=resumed && !captureHold && !rollRequested && !writer.filmBusy() && !writer.labBusy() && libraryDialog==null && recipeDialog==null && libraryActionDialog==null
    private fun rollDialog(dialog:android.app.Dialog) {
        libraryDialog=dialog
        dialog.setOnDismissListener {if(libraryDialog===dialog)libraryDialog=null}
        dialog.setOnKeyListener {_,key,_-> key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT)}
        dialog.show()
        if(dialog is android.app.AlertDialog) CameraMenu.style(dialog)
        FilmLibraryDialog.position(dialog,this)
    }
    private fun rollAction(action:()->Unit) { main.post {if(rollAvailable()) action()} }

    private fun showRollLab() {
        if(writer.labBusy()) {
            val session=writer.development
            if(session!=null && libraryDialog==null && resumed) {
                val panel=RollPanel(this,"Film lab")
                panel.note(session.label)
                panel.note("Development runs one frame at a time.")
                panel.footer("Continue") {}
                panel.footer("Pause after frame",primary=true) {session.requestPause()}
                rollDialog(panel.dialog)
                labProgressDialog=panel.dialog
            } else rollToast("Film lab busy")
            return
        }
        if(!rollAvailable())return
        cancelCountdown();hideReview();hideQuickMenu();releaseZoom()
        if(halfPressed)halfRelease()
        refreshActiveRoll()
        if(rollError) {rollToast("Roll database unavailable");return}
        val roll=activeRoll
        val panel=RollPanel(this,if(roll==null)"Film handling" else "Loaded roll",
            onBack=if(roll==null) ({rollAction {showFilmLibrary()}}) else null)
        if(roll==null) {
            panel.section("Selected film")
            panel.note(filmButton.text)
            panel.action("Load film","Lock stock for 12, 24 or 36 frames",primary=true) {rollAction {loadRoll()}}
        } else {
            panel.rollHeader(roll)
            if(roll.pending) {
                panel.section("Interrupted save")
                panel.action("Recover interrupted save",primary=true) {rollAction {recoverRoll()}}
                panel.action("Resolve blocked exposure") {rollAction {confirmResolveBlocked()}}
            } else {
                if(roll.needsAdvance) panel.action("Wind film",primary=true) {rollAction {advanceFilm()}}
                panel.action("Finish roll","Store for development",primary=!roll.needsAdvance) {rollAction {confirmFinishRoll(roll.id)}}
            }
        }
        panel.section("Film lab")
        panel.action("Film lab / archive","Finished rolls and development") {rollAction {showRollArchive()}}
        panel.section("Maintenance")
        panel.action("Storage & backups") {rollAction {showRollMaintenance(roll?.id)}}
        rollDialog(panel.dialog)
    }

    private fun showRollMaintenance(id:String?) {
        if(!rollAvailable())return
        val panel=RollPanel(this,"Storage & backups",onBack={rollAction {showRollLab()}})
        panel.action("Restore roll backup") {rollAction {pickRollBackup()}}
        panel.action("Check storage") {rollAction {showRollDiagnostics(null)}}
        if(id!=null)panel.action("Check loaded roll") {rollAction {showRollDiagnostics(id)}}
        rollDialog(panel.dialog)
    }

    private fun confirmFinishRoll(id:String) {
        if(!rollAvailable())return
        val current=activeRoll?.takeIf {it.id==id && !it.pending} ?: return
        val panel=RollPanel(this,"Finish ${current.count}/${current.capacity}?",onBack={rollAction {showRollLab()}})
        panel.rollHeader(current)
        panel.note("The unused exposures will be closed. The roll will wait in the film lab until you choose to develop it.")
        panel.footer("Keep shooting") {}
        panel.footer("Finish",primary=true) {rollAction {
            runCatching {check(rollStore.finish(id))}.onSuccess {
                refreshActiveRoll();refreshRollCounter();refreshFormat();findLastShot()
                rewindFilm(current.count)
                rollToast("Roll stored in film lab")
            }.onFailure {rollToast("Cannot finish while a negative is pending")}
        }}
        rollDialog(panel.dialog)
    }

    private fun loadRoll() {
        if(!rollAvailable() || activeRoll!=null) return
        val selected=shot.filmLook
        val label=if(shot.film==FilmSimulation.CUSTOM)shot.recipeName ?: filmLabel(shot.film) else filmLabel(shot.film)
        val panel=RollPanel(this,"Load film",onBack={rollAction {showRollLab()}})
        panel.section("Film stock")
        panel.note(label)
        val capacity=panel.choice("Exposures",listOf("12","24","36"),2)
        val name=panel.nameField(label.take(40))
        panel.section("Shooting")
        val manual=panel.toggle("Manual advance","Wind the lever after each exposure.")
        val date=panel.toggle("Date imprint","YY.MM.DD on developed photographs.")
        panel.note("The film is locked until rewind. Negatives stay on selected storage. No review until development. App removal may delete retained negatives.",warning=true)
        panel.footer("Cancel") {}
        panel.section("Optional print effects")
        panel.note("Applied in the lab only. These choices stay with this roll.")
        val readEffects=panel.printFinish()
        panel.footer("Load",primary=true,close=false) {
            try {
                if(activeRoll!=null || captureHold || rollRequested || writer.filmBusy() || writer.labBusy() || !resumed) {
                    rollToast("Roll unavailable")
                } else {
                    activeRoll=rollStore.start(name.text.toString(),label,selected.profile.id,selected.recipe?.encode(),selected.recipeId,manual.isChecked,date.isChecked,12*(capacity()+1),readEffects())
                    setShot(shot);hideReview();clearLastShot();refreshRollCounter();refreshFormat();panel.dialog.dismiss()
                    if(prefs.filmMotion)filmButton.animateFilm(checkNotNull(activeRoll).capacity,load=true)
                }
            } catch(e:Exception) {rollToast("Cannot load roll; enter a valid name")}
        }
        rollDialog(panel.dialog)
    }
    private fun showRollArchive(offset:Int=0) {
        if(!rollAvailable())return
        val rolls=runCatching {rollStore.archive(offset)}.getOrElse {rollToast("Archive unavailable");return}
        val dialog=RollArchiveDialog.create(this,rolls,offset>0,rolls.size==40,
            onRoll={id->main.post {showRoll(id)}},
            onPrevious={main.post {showRollArchive((offset-40).coerceAtLeast(0))}},
            onMore={main.post {showRollArchive(offset+40)}},
            onBack={main.post {showRollLab()}})
        rollDialog(dialog)
    }
    private fun showRoll(id:String) {
        if(!rollAvailable())return
        val r=runCatching {rollStore.get(id)}.getOrNull() ?: return
        val panel=RollPanel(this,"Roll detail",onBack={rollAction {showRollArchive()}})
        panel.rollHeader(r)
        panel.section("Film lab")
        if(r.ready) {
            panel.action("Browse filmstrip","View originals or print a new interpretation",primary=true) {rollAction {browseRoll(id)}}
            panel.action("Send to phone","Wi-Fi · One ZIP · JPEGs may include location") {rollAction {sendRoll(id)}}
            panel.action("Export developed JPEGs","ZIP of original prints only") {rollAction {exportRoll(id,false,true)}}
            panel.action("Share developed roll","Choose a transfer app · JPEGs may include location") {rollAction {shareRoll(id)}}
            panel.action("Contact sheet") {rollAction {showContactSheet(id)}}
        } else if(r.count>0)panel.action("Develop ${r.developed}/${r.count}",primary=true) {rollAction {
            var stopped=RollDevelopmentPolicy.Stop.NONE
            controller.pause(0)
            writer.runDevelopment(id,r.developed,r.count,{session->
                check(controller.awaitPaused(3000)) {"Camera preview did not stop; retry development"}
                stopped=lab.develop(id,{session.pauseRequested()}) {done,_->session.completed=maxOf(session.completed,done)}
            }) {ok->
                rollToast(when {
                    !ok -> "Development stopped; retry to resume"
                    stopped==RollDevelopmentPolicy.Stop.USER -> "Development paused; resume in film lab"
                    stopped==RollDevelopmentPolicy.Stop.LOW_BATTERY -> "Development paused: low battery"
                    stopped==RollDevelopmentPolicy.Stop.THERMAL -> "Development paused: camera too warm"
                    else -> "Roll developed"
                })
                if(resumed) {
                    main.removeCallbacks(developmentWatch)
                    developmentWatch.run()
                    showRoll(id)
                }
            }
            suspendForDevelopment(alreadyPaused=true)
        }} else panel.note("No exposures on this roll.")
        panel.section("Files")
        if(r.count>0)panel.action("Back up roll ZIP") {rollAction {exportRoll(id,false)}}
        panel.action("Check roll files") {rollAction {showRollDiagnostics(id)}}
        if(r.ready && rollStore.frames(id).any {!it.discarded}) {
            panel.section("Negative storage")
            panel.action("Delete retained negatives","Developed JPEGs are kept",danger=true) {rollAction {confirmDiscard(id)}}
        }
        rollDialog(panel.dialog)
    }
    private fun showContactSheet(id:String) {
        if(!rollAvailable())return
        val frameCount=rollStore.get(id)?.takeIf {it.ready}?.count ?: return
        var sheet:Bitmap?=null
        rollToast("Creating contact sheet")
        writer.runLab({sheet=RollExport(applicationContext).contactSheet(id)}) {ok->
            val bitmap=sheet
            if(!ok || bitmap==null || !rollAvailable()) {
                bitmap?.recycle()
                if(!ok)rollToast("Contact sheet unavailable")
                return@runLab
            }
            val image=ImageView(this).apply {
                scaleType=ImageView.ScaleType.FIT_CENTER
                setImageBitmap(bitmap);adjustViewBounds=true
                maxHeight=(resources.displayMetrics.heightPixels*.62f).toInt()
            }
            val panel=RollPanel(this,"Contact sheet",onBack={rollAction {showRoll(id)}})
            val grid=SheetGrid(frameCount)
            panel.note("Tap a frame to open the filmstrip.")
            image.contentDescription="Open a frame from the contact sheet"
            image.setOnTouchListener {_,event->
                if(event.actionMasked==android.view.MotionEvent.ACTION_UP) {
                    val matrix=android.graphics.Matrix()
                    val point=floatArrayOf(event.x,event.y)
                    if(image.imageMatrix.invert(matrix)) {
                        matrix.mapPoints(point)
                        val d=image.drawable
                        if(d!=null && d.intrinsicWidth>0 && d.intrinsicHeight>0) {
                            val index=grid.frameAt((point[0]*grid.width/d.intrinsicWidth).toInt(),
                                (point[1]*grid.height/d.intrinsicHeight).toInt())
                            if(index!=null) {
                                panel.dialog.dismiss()
                                rollAction {browseRoll(id,index)}
                            }
                        }
                    }
                }
                true
            }
            panel.add(image)
            panel.footer("Export JPEG",primary=true) {rollAction {exportRoll(id,true)}}
            val dialog=panel.dialog
            rollDialog(dialog)
            dialog.window?.setLayout((window.decorView.width*.80f).toInt(),window.decorView.height)
            dialog.setOnDismissListener {
                image.setImageDrawable(null);bitmap.recycle()
                if(libraryDialog===dialog)libraryDialog=null
            }
        }
    }
    private fun exportRoll(id:String,sheet:Boolean,positives:Boolean=false) {
        if(!rollAvailable())return
        val r=rollStore.get(id)?.takeIf {if(sheet || positives)it.ready else it.finishedAt!=null && !it.pending && it.count>0} ?: return
        val name=r.name.replace(Regex("[^a-zA-Z0-9 _-]"),"_").take(40)
        pendingRollExport=id
        try {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type=if(sheet)"image/jpeg" else "application/zip"
                putExtra(Intent.EXTRA_TITLE,"${name}_${id.take(8)}"+if(sheet)"_contact.jpg" else if(positives)"_prints.zip" else ".zip")
            },if(sheet)ROLL_SHEET_EXPORT else if(positives)ROLL_PRINTS_EXPORT else ROLL_ARCHIVE_EXPORT)
        } catch(_:ActivityNotFoundException) {
            pendingRollExport=null;rollToast("No file picker available")
        }
    }
    private fun showRollDiagnostics(id:String?) {
        if(!rollAvailable())return
        val volume=if(id==null)storage.current(prefs.saveToInternal)?.volumeName else null
        if(id==null && volume==null){rollToast("Select available storage first");return}
        var report:String?=null
        writer.runLab({report=if(id!=null)lab.inspectRoll(id) else lab.inspectStorage(checkNotNull(volume))}) {ok->
            if(!ok)rollToast("Storage check stopped; check the original card")
            else if(rollAvailable()) {
                val panel=RollPanel(this,if(id==null)"Storage check" else "Roll file check")
                panel.note(report.orEmpty(),mono=true)
                panel.footer("Close") {}
                rollDialog(panel.dialog)
            }
        }
    }
    private fun pickRollBackup() {
        if(!rollAvailable())return
        val t=storage.current(prefs.saveToInternal)
        if(t==null) {rollToast("Select available storage first");return}
        val panel=RollPanel(this,"Restore finished roll",onBack={rollAction {showRollMaintenance(activeRoll?.id)}})
        panel.note("Choose a roll ZIP. New developed JPEGs go to DCIM/GC2_Restored on the selected storage. Existing rolls are never replaced. Allow extra free space for the temporary ZIP.")
        panel.footer("Cancel") {}
        panel.footer("Choose ZIP",primary=true) {rollAction {
            try {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE);type="application/zip"
                    putExtra(Intent.EXTRA_MIME_TYPES,arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))
                },ROLL_ARCHIVE_IMPORT)
            } catch(_:ActivityNotFoundException) {rollToast("No file picker available")}
        }}
        rollDialog(panel.dialog)
    }
    private fun confirmDiscard(id:String) {
        if(!rollAvailable())return
        val frames=runCatching {rollStore.frames(id)}.getOrElse{return}
        val count=frames.count{!it.discarded}
        val bytes=frames.filterNot{it.discarded}.sumOf{it.bytes}
        val panel=RollPanel(this,"Delete $count negatives?",onBack={rollAction {showRoll(id)}})
        panel.note("Reclaim approximately ${bytes/1048576} MiB. Developed JPEGs and roll history are preserved. Originals cannot be recovered.",warning=true)
        panel.footer("Cancel") {}
        panel.footer("Delete negatives",danger=true) {rollAction {
            writer.runLab({lab.discardNegatives(id)}) {ok->
                rollToast(if(ok)"Negatives deleted" else "Cleanup stopped; originals protected where possible")
                if(resumed)showRoll(id)
            }
        }}
        rollDialog(panel.dialog)
    }
    private fun sendRoll(id:String) {
        if (!rollAvailable()) return
        var frames = emptyList<RollFrame>()
        writer.runLab({
            val roll = checkNotNull(rollStore.get(id))
            check(roll.ready)
            frames = rollStore.frames(id).sortedBy { it.number }
            check(frames.size == roll.count && frames.size in 1..36)
            frames.forEachIndexed { index, frame ->
                check(frame.committed && frame.number == index + 1)
                lab.viewDeveloped(frame)
            }
        }) { ok ->
            if (!ok) rollToast("Check developed roll files and storage card")
            else if (rollAvailable()) {
                val sender = RollSender(this, id, frames)
                val dialog = sender.panel.dialog
                rollDialog(dialog)
                dialog.setOnDismissListener {
                    sender.close()
                    if (libraryDialog === dialog) libraryDialog = null
                }
                sender.start()
            }
        }
    }

    private fun shareRoll(id:String) {
        if(!rollAvailable() || rollStore.get(id)?.ready!=true)return
        val photos=ArrayList<Uri>()
        writer.runLab({
            val roll=checkNotNull(rollStore.get(id))
            val frames=rollStore.frames(id)
            check(roll.ready && frames.size==roll.count)
            for(frame in frames) {
                val uri=lab.viewDeveloped(frame)
                check(uri.scheme=="content" && uri.authority=="media")
                photos.add(uri)
            }
        }) {ok->
            if(!ok || photos.isEmpty())rollToast("Check roll files before sharing")
            else if(rollAvailable()) {
                val send=Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type="image/jpeg"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM,photos)
                    clipData=android.content.ClipData.newRawUri("Developed roll",photos.first()).apply {
                        for(i in 1 until photos.size)addItem(android.content.ClipData.Item(photos[i]))
                    }
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching {startActivity(Intent.createChooser(send,"Share developed JPEGs"))}
                    .onFailure {rollToast("No transfer app available")}
            }
        }
    }

    private fun choosePrint(frame:RollFrame) {
        if(!rollAvailable() || frame.discarded || rollStore.get(frame.rollId)?.ready!=true)return
        val panel=RollPanel(this,"Print frame %02d".format(frame.number),onBack={rollAction {browseRoll(frame.rollId,frame.number-1)}})
        fun option(name:String,recipe:FilmRecipe) {
            panel.action(name) {rollAction {tunePrint(frame,name,recipe)}}
        }
        panel.note("Start from the retained JPEG. Camera white balance is already baked in.")
        when(frame.style) {
            5 -> option("Loaded recipe",FilmRecipe.decode(frame.recipe))
            in 1..4 -> option("Loaded look",FilmRecipe(base=frame.style))
        }
        option("Neutral",FilmRecipe())
        val quick=stockBrowser.quickLoad()
        if(quick.isNotEmpty()) {
            panel.section("Favorites & recent")
            quick.forEach {option(it.name,it.recipe)}
        }
        if(recipes.recipes.isNotEmpty()) {
            panel.section("My recipes")
            recipes.ordered().forEach {option(it.name,it.recipe)}
        }
        panel.section("Stock families")
        FilmStockCatalog.all.groupBy {it.kind}.forEach { (kind,stocks) ->
            panel.action(kind.name,"${stocks.size} stocks") {rollAction {
                val list=RollPanel(this,kind.name,onBack={rollAction {choosePrint(frame)}})
                stocks.forEach {stock ->
                    list.action(stock.name) {rollAction {tunePrint(frame,stock.name,stock.recipe)}}
                }
                rollDialog(list.dialog)
            }}
        }
        rollDialog(panel.dialog)
    }

    private fun tunePrint(frame:RollFrame,name:String,base:FilmRecipe) {
        if(!rollAvailable())return
        val panel=RollPanel(this,"Darkroom · %02d".format(frame.number),onBack={rollAction {choosePrint(frame)}})
        panel.note("$name · Full-size copy in the roll’s DCIM folder. Original and first print stay intact.")
        val steps=listOf("−2","−1","0","+1","+2")
        val contrast=panel.choice("Contrast adjustment",steps,2)
        val warmth=panel.choice("Warmth adjustment",steps,2)
        val grain=panel.choice("Grain",listOf("0","1","2","3","4"),base.grain)
        val readEffects=panel.printFinish()
        panel.footer("Cancel") {}
        panel.footer("Save copy",primary=true) {
            val recipe=base.copy(contrast=(base.contrast+contrast()-2).coerceIn(-4,4),
                warmth=(base.warmth+warmth()-2).coerceIn(-4,4),grain=grain(),kelvin=0)
            val options=readEffects()
            rollAction {savePrint(frame,recipe,options)}
        }
        rollDialog(panel.dialog)
    }

    private fun savePrint(frame:RollFrame,recipe:FilmRecipe,options:Int) {
        if(!rollAvailable())return
        controller.pause(0)
        writer.runDevelopment(frame.rollId,0,1,{session->
            check(controller.awaitPaused(3000))
            lab.reprint(frame.rollId,frame.id,recipe,options) {session.pauseRequested()}
            session.completed=1
        }) {ok->
            rollToast(if(ok)"Print saved in DCIM" else "Print stopped · check power, temperature and storage")
            if(resumed) {
                main.removeCallbacks(developmentWatch)
                developmentWatch.run()
                showRoll(frame.rollId)
            }
        }
        suspendForDevelopment(alreadyPaused=true)
    }

    private fun browseRoll(id:String,initialIndex:Int=0) {
        if(!rollAvailable() || rollStore.get(id)?.ready!=true)return
        val frames=rollStore.frames(id)
        val dialog=RollViewer.create(this,frames,lab,initialIndex,{frame ->
            rollAction {choosePrint(frame)}
        }) {
            libraryDialog=null
            filmstripOpen=false
            if(resumed) {
                controller.setFramesEnabled(framesWanted())
                if(shot.film.software!=0 && filmPreview.visibility==View.VISIBLE)
                    main.postDelayed(expireFilmPreview,3500L)
            }
        }
        libraryDialog=dialog
        dialog.show()
        dialog.window?.setLayout(-1,-1)
        // A full-screen strip hides the finder. Keep the last graded frame
        // underneath it, but stop Camera1 analysis and software rendering.
        filmstripOpen=true
        main.removeCallbacks(expireFilmPreview)
        controller.setFramesEnabled(false)
    }

    private fun rewindFilm(frames:Int) {
        if(prefs.filmMotion)filmButton.animateFilm(frames,rewind=true)
        FilmTransport.wind(filmButton,prefs.filmHaptics,prefs.filmSound,true)
    }

    private fun showQuickFilm() {
        if(!rollAvailable())return
        val stocks=stockBrowser.quickLoad()
        if(activeRoll!=null || rollError || stocks.isEmpty() || caps?.films?.available?.contains(FilmSimulation.CUSTOM)!=true) {
            if(rollError)showRollLab() else showFilmLibrary()
            return
        }
        cancelCountdown();hideReview();hideQuickMenu();releaseZoom()
        if(halfPressed)halfRelease()
        val panel=RollPanel(this,"Favorites & recent")
        for(stock in stocks)panel.action(stock.name,primary=stock.id in stockBrowser.favorites) {
            rollAction {if(activeRoll==null && !rollError)selectStock(stock)}
        }
        panel.footer("All film") {rollAction {showFilmLibrary()}}
        rollDialog(panel.dialog)
    }

    private fun showFilmLibrary() {
        if(activeRoll!=null || writer.labBusy()) {showRollLab(); return}
        val films = caps?.films?.available ?: return
        if (recipeDialog!=null || libraryDialog!=null || captureHold || rollRequested || writer.filmBusy() || !resumed) return
        cancelCountdown(); hideReview(); hideQuickMenu(); releaseZoom()
        if (halfPressed) halfRelease()
        val dialog=FilmLibraryDialog.create(this,recipes.ordered(),films.filter { it!=FilmSimulation.CUSTOM },
            shot.film,shot.recipeId,::filmLabel,::recipeBaseLabel,
            onSelect={ selectRecipe(it) },onPreset={ setShot(shot.copy(film=it)) },
            onManage={ showRecipeActions(it) },onNew={ showRecipeEditor(null) },onImport={ importRecipe() },
            onStock={ selectStock(it) },onCopyStock={ showRecipeEditor(null,it) },
            browser=stockBrowser,onBrowser={ updateStockBrowser(it) },onInfo={ showStockProof(it) },onRolls={ main.post {showRollLab()} })
        libraryDialog=dialog
        dialog.setOnDismissListener { if(libraryDialog===dialog) libraryDialog=null }
        dialog.show()
        FilmLibraryDialog.position(dialog,this)
    }

    private fun showRecipeEditor(entry: NamedFilmRecipe?, stock: FilmStock? = null) {
        if(activeRoll!=null) {rollToast("Film is locked for this roll");return}
        if (recipeDialog != null || captureHold || writer.filmBusy() || caps == null || !resumed) return
        if (entry==null && recipes.recipes.size>=RecipeLibrary.MAX_RECIPES) { notifyRecipe(R.string.library_full); return }
        cancelCountdown(); hideReview(); releaseZoom()
        if (halfPressed) halfRelease()
        val original = shot
        val initial=entry?.recipe ?: stock?.recipe ?: FilmRecipe()
        val name=entry?.name ?: recipes.suggestName(stock?.name ?: getString(R.string.library_my_recipe))
        var committed = false
        val kelvins = listOf(0) + (3000..10000 step 100).filter { caps?.films?.supportsKelvin(it) == true }
        // Unsupported imported Kelvin must remain stored unless the user edits it.
        val availableKelvins = (kelvins + initial.kelvin).distinct().sorted()
        val dialog = RecipeEditor.create(this, initial, name, (0..com.simoneluconi.gccamera.camera.FilmLutCatalog.LAST).map(::recipeBaseLabel), availableKelvins,
            onChange = { recipe -> setShot(shot.copy(film=FilmSimulation.CUSTOM,recipe=recipe,
                recipeId=entry?.id,recipeName=name),persist=false) },
            onApply = { newName, recipe ->
                if (!recipes.canName(newName,entry?.id)) {
                    notifyRecipe(R.string.library_name_invalid)
                    false
                } else {
                    val (next, saved) = if(entry==null) recipes.add(newName,recipe)
                        else recipes.update(entry.id,newName,recipe).let { it to it.find(entry.id)!! }
                    if(saveLibrary(next)) {
                        committed=true
                        selectRecipe(saved,false)
                        prefs.saveShot(shot)
                        true
                    } else false
                }
            },
        )
        recipeDialog = dialog
        dialog.setOnDismissListener {
            if (recipeDialog===dialog) recipeDialog = null
            if (!committed) setShot(shot.copy(film=original.film,recipe=original.recipe,recipeId=original.recipeId,
                recipeName=original.recipeName), persist=false)
        }
        setShot(shot.copy(film=FilmSimulation.CUSTOM,recipe=initial,recipeId=entry?.id,recipeName=name),persist=false)
        dialog.show()
        CameraMenu.style(dialog)
        RecipeEditor.position(dialog, this)
    }

    private fun trackLibraryAction(dialog: android.app.Dialog) {
        libraryActionDialog=dialog
        dialog.setOnDismissListener { if(libraryActionDialog===dialog) libraryActionDialog=null }
        dialog.setOnKeyListener {_,key,_-> key in listOf(KeyEvent.KEYCODE_CAMERA,KeyEvent.KEYCODE_FOCUS,KeyEvent.KEYCODE_ZOOM_IN,KeyEvent.KEYCODE_ZOOM_OUT)}
        dialog.show()
        FilmLibraryDialog.position(dialog,this)
    }

    private fun showRecipeActions(entry: NamedFilmRecipe) {
        val panel=RollPanel(this,entry.name)
        panel.section("Recipe")
        panel.action(getString(R.string.library_edit),primary=true) {showRecipeEditor(entry)}
        panel.action(getString(R.string.library_rename)) {renameRecipe(entry)}
        panel.action(getString(R.string.library_duplicate)) {
            if(recipes.recipes.size>=RecipeLibrary.MAX_RECIPES) notifyRecipe(R.string.library_full)
            else {
                val (next,copy)=recipes.add(recipes.suggestName(entry.name),entry.recipe)
                if(saveLibrary(next)) selectRecipe(copy)
            }
        }
        panel.action(getString(if(entry.favorite) R.string.library_unfavorite else R.string.library_favorite)) {
            if(saveLibrary(recipes.toggleFavorite(entry.id))) notifyRecipe(R.string.library_updated)
        }
        panel.section("Files")
        panel.action(getString(R.string.library_export)) {exportRecipe(entry)}
        panel.action(getString(R.string.library_share)) {shareRecipe(entry)}
        panel.section("Remove")
        panel.action(getString(R.string.library_delete),danger=true) {confirmDeleteRecipe(entry)}
        trackLibraryAction(panel.dialog)
    }

    private fun renameRecipe(entry: NamedFilmRecipe) {
        val panel=RollPanel(this,getString(R.string.library_rename),onBack={showRecipeActions(entry)})
        val input=panel.nameField(entry.name,"Recipe name",RecipeLibrary.MAX_NAME)
        input.selectAll()
        panel.footer(getString(android.R.string.cancel)) {}
        panel.footer(getString(android.R.string.ok),primary=true,close=false) {
            val name=input.text.toString()
            if(!recipes.canName(name,entry.id)) notifyRecipe(R.string.library_name_invalid)
            else {
                val next=recipes.update(entry.id,name,entry.recipe)
                if(saveLibrary(next)) {
                    if(shot.recipeId==entry.id) setShot(shot.copy(recipeName=next.find(entry.id)!!.name))
                    panel.dialog.dismiss()
                }
            }
        }
        trackLibraryAction(panel.dialog)
    }

    private fun confirmDeleteRecipe(entry: NamedFilmRecipe) {
        val panel=RollPanel(this,getString(R.string.library_delete),onBack={showRecipeActions(entry)})
        panel.note(getString(R.string.library_delete_confirm,entry.name),warning=true)
        panel.footer(getString(android.R.string.cancel)) {}
        panel.footer(getString(R.string.library_delete),danger=true) {
            if(saveLibrary(recipes.remove(entry.id)) && shot.recipeId==entry.id) {
                val replacement=recipes.recipes.firstOrNull()
                setShot(shot.copy(film=if(shot.film==FilmSimulation.CUSTOM) FilmSimulation.STANDARD else shot.film,
                    recipe=replacement?.recipe ?: FilmRecipe(),recipeId=replacement?.id,recipeName=replacement?.name))
            }
        }
        trackLibraryAction(panel.dialog)
    }

    private fun importRecipe() {
        if(recipes.recipes.size>=RecipeLibrary.MAX_RECIPES) { notifyRecipe(R.string.library_full); return }
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type="*/*"
                putExtra(Intent.EXTRA_MIME_TYPES,arrayOf("application/json","text/plain","application/octet-stream"))
            }, RECIPE_IMPORT)
        } catch (_:ActivityNotFoundException) { notifyRecipe(R.string.library_no_picker) }
    }

    private fun exportRecipe(entry: NamedFilmRecipe) {
        pendingRecipeExport=RecipeJson.export(entry)
        try {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type="application/json"
                putExtra(Intent.EXTRA_TITLE,entry.name.replace(Regex("[^a-zA-Z0-9 _-]"),"_")+".json")
            }, RECIPE_EXPORT)
        } catch (_:ActivityNotFoundException) {
            pendingRecipeExport=null; notifyRecipe(R.string.library_no_picker)
        }
    }

    private fun shareRecipe(entry: NamedFilmRecipe) {
        try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type="text/plain"; putExtra(Intent.EXTRA_TEXT,RecipeJson.export(entry))
            },getString(R.string.library_share)))
        } catch (_:ActivityNotFoundException) { notifyRecipe(R.string.library_no_picker) }
    }

    override fun onSaveInstanceState(state: Bundle) {
        state.putString("pendingRecipeExport",pendingRecipeExport)
        state.putString("pendingRollExport",pendingRollExport)
        super.onSaveInstanceState(state)
    }

    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==ROLL_ARCHIVE_IMPORT) {
            val uri=data?.data
            if(resultCode!=RESULT_OK || uri==null)return
            val dest=storage.current(prefs.saveToInternal)
            if(dest==null || writer.labBusy()) {rollToast("Storage or lab unavailable; retry restore");return}
            var restored:String?=null
            var failure:String?=null
            rollToast("Checking roll backup")
            writer.runLab({
                try {
                    restored=RollBackup(applicationContext).restore(uri,dest.volumeName) {done,total->
                        main.post{filmButton.rollLabel="RESTORE $done/$total"}
                    }
                } catch(e:Exception) {failure=e.message?.take(100);throw e}
            }) {ok->
                rollToast(if(ok)"Roll restored" else "Restore stopped: ${failure ?: "check log"}")
                if(resumed) {
                    refreshRollCounter();refreshStorage()
                    if(ok)restored?.let {showRoll(it)}
                }
            }
            return
        }
        if(requestCode==ROLL_PRINTS_EXPORT || requestCode==ROLL_SHEET_EXPORT || requestCode==ROLL_ARCHIVE_EXPORT) {
            val id=pendingRollExport;pendingRollExport=null
            val uri=data?.data
            if(resultCode!=RESULT_OK || uri==null || id==null)return
            val sheet=requestCode==ROLL_SHEET_EXPORT
            if(writer.labBusy()) {rollToast("Lab busy; retry export");return}
            rollToast(if(sheet)"Saving contact sheet" else "Exporting roll ZIP")
            writer.runLab({
                val exporter=RollExport(applicationContext)
                when(requestCode) {
                    ROLL_SHEET_EXPORT -> exporter.writeSheet(id,uri)
                    ROLL_PRINTS_EXPORT -> exporter.positives(id,uri)
                    else -> exporter.archive(id,uri)
                }
            }) {ok->
                rollToast(if(ok)"Export complete" else "Export failed; destination may be incomplete")
                if(resumed)refreshRollCounter()
            }
            return
        }
        if(requestCode!=RECIPE_IMPORT && requestCode!=RECIPE_EXPORT) return
        val exported=pendingRecipeExport
        if(requestCode==RECIPE_EXPORT) pendingRecipeExport=null
        val uri=data?.data
        if(resultCode!=RESULT_OK || uri==null) return
        decoder.execute {
            if(requestCode==RECIPE_IMPORT) {
                val result=runCatching {
                    val bytes=contentResolver.openInputStream(uri)?.use { stream ->
                        val out=ByteArrayOutputStream()
                        val buffer=ByteArray(2048)
                        while(true) {
                            val n=stream.read(buffer)
                            if(n<0) break
                            require(out.size()+n<=RecipeJson.MAX_IMPORT_BYTES)
                            out.write(buffer,0,n)
                        }
                        out.toByteArray()
                    } ?: error("empty document")
                    RecipeJson.decodeExport(bytes.toString(Charsets.UTF_8))
                }
                main.post {
                    if(isFinishing || isDestroyed) return@post
                    val pair=result.getOrNull()
                    if(pair==null) notifyRecipe(R.string.library_import_failed)
                    else if(recipes.recipes.size>=RecipeLibrary.MAX_RECIPES) notifyRecipe(R.string.library_full)
                    else {
                        val (next,entry)=recipes.add(recipes.suggestName(pair.first),pair.second)
                        if(saveLibrary(next)) {
                            if(recipeDialog==null && !captureHold && !writer.filmBusy()) {
                                selectRecipe(entry); notifyRecipe(R.string.library_imported)
                            } else notifyRecipe(R.string.library_import_saved)
                        }
                    }
                }
            } else {
                val ok=runCatching {
                    require(exported!=null)
                    contentResolver.openOutputStream(uri,"w")?.use { it.write(exported.toByteArray(Charsets.UTF_8)) }
                        ?: error("no output stream")
                }.isSuccess
                main.post { if(!isFinishing && !isDestroyed) notifyRecipe(if(ok) R.string.library_exported else R.string.library_export_failed) }
            }
        }
    }

    override fun onHistogram() {
        previewEv = controller.copyHistogram(histogram.bins)
        if (histogram.visibility == View.VISIBLE) histogram.invalidate()
        refreshMeter()
    }

    // --- Physical keys (docs/CAMERA-APP.md §4) ---

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isRemoteShutter(keyCode, event)) {
            if (event.repeatCount == 0) remotePress()
            return true
        }
        when (keyCode) {
            KeyEvent.KEYCODE_FOCUS -> {
                if (event.repeatCount == 0) halfPress()
                return true
            }
            KeyEvent.KEYCODE_CAMERA -> {
                if (event.repeatCount == 0) fullPress()
                return true
            }
            KeyEvent.KEYCODE_ZOOM_IN, KeyEvent.KEYCODE_ZOOM_OUT -> {
                // The fast contact arrives as a repeat of the slow one, so repeats count too
                if (zoomHeld.put(event.scanCode, zoomDirection(keyCode)) == null) {
                    hideReview()
                    zoomLastDir = zoomDirection(keyCode)
                    driveZoom()
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isRemoteShutter(keyCode, event)) return true
        when (keyCode) {
            KeyEvent.KEYCODE_FOCUS -> {
                halfRelease()
                return true
            }
            KeyEvent.KEYCODE_CAMERA -> return true
            KeyEvent.KEYCODE_ZOOM_IN, KeyEvent.KEYCODE_ZOOM_OUT -> {
                zoomHeld.remove(event.scanCode)
                driveZoom()
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    /**
     * Any Bluetooth photo remote, not one model: they send volume keys (most of them), media
     * keys (play/pause, next/previous on two-button ones), Enter or Space (keyboard-style),
     * gamepad A / R1 (clickers), or, from an external device, CAMERA. The GC100 has no
     * volume or media keys of its own, so these only ever come from outside. An external
     * FOCUS works as the half press already. Off in the settings, they do what they normally do.
     */
    private fun isRemoteShutter(keyCode: Int, event: KeyEvent): Boolean {
        if (!prefs.remoteShutter) return false
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_R1 -> true
            // The camera's own shutter is not external: it keeps its half and full press
            KeyEvent.KEYCODE_CAMERA -> event.device?.isExternal == true
            else -> false
        }
    }

    /**
     * One press with no half stage: focus, then shoot as soon as the focus ends (a press
     * during the self-timer cancels it, as the shutter does).
     */
    private fun remotePress() {
        if (countdownLeft > 0 || shot.timer > 0 || !canShoot()) {
            fullPress()
            return
        }
        hideReview()
        hideQuickMenu()
        main.removeCallbacks(clearTapFocus)
        overlay.af = Af.FOCUSING
        controller.focus()
        requestCapture()
    }

    private fun zoomDirection(keyCode: Int) = if (keyCode == KeyEvent.KEYCODE_ZOOM_IN) 1 else -1

    private fun isFastZoom(scanCode: Int) = scanCode == SCAN_TELE_FAST || scanCode == SCAN_WIDE_FAST

    /**
     * Drives the zoom from the lever contacts held now, not from single events: on a quick
     * flick the slow contact can open before the fast one, and on a reversal the new side can
     * close before the old one opens. Both directions held: the last one pressed wins. With the
     * half press held the lens stays put (zooming loses the focus it locked) and moves on release.
     */
    private fun driveZoom() {
        val dirs = zoomHeld.values
        val dir = when {
            halfPressed || writer.development!=null -> 0
            1 in dirs && -1 in dirs -> zoomLastDir
            dirs.isEmpty() -> 0
            else -> dirs.first()
        }
        val fast = zoomHeld.any { (scan, d) -> d == dir && isFastZoom(scan) }
        if (dir == zoomDriveDir && fast == zoomDriveFast) return
        zoomDriveDir = dir
        zoomDriveFast = fast
        if (dir == 0) controller.stopZoom() else controller.startZoom(dir, fast)
    }

    /** Key ups that go to another window would leave the lever "held". */
    private fun releaseZoom() {
        zoomHeld.clear()
        driveZoom()
    }

    private fun halfPress() {
        halfPressed = true
        driveZoom()
        hideReview()
        hideQuickMenu()
        if (countdownLeft > 0 || caps == null || batteryLow || writer.development!=null) return
        main.removeCallbacks(clearTapFocus)
        overlay.af = Af.FOCUSING
        controller.focus()
    }

    private fun halfRelease() {
        halfPressed = false
        if (countdownLeft == 0) {
            overlay.af = Af.NONE
            controller.cancelFocus()
        }
        // A lever still held moves the lens now (after the cancel: no zoom while focusing)
        driveZoom()
    }

    private fun fullPress() {
        if (countdownLeft > 0) {
            cancelCountdown()
            return
        }
        hideReview()
        if (!canShoot()) {
            refreshBanner()
            return
        }
        // The self-timer runs first, then the drive mode (single or a bracket) takes the shot
        if (shot.timer > 0) startCountdown(shot.timer) else requestCapture()
    }

    /**
     * A tap focuses there (touch AF), and the point stays for the half press until another tap
     * moves it or a double tap resets it. Without touch AF in the HAL, a tap focuses the centre.
     */
    private fun tapFocus(fx: Float, fy: Float) {
        val c = caps ?: return
        if (halfPressed || countdownLeft > 0 || batteryLow || writer.development!=null) return
        hideReview()
        hideQuickMenu()
        if (c.touchAf) {
            overlay.setAfPoint(fx, fy, true)
            controller.setFocusArea(focusArea(fx, fy))
        }
        overlay.af = Af.FOCUSING
        controller.cancelFocus()
        controller.focus()
        main.removeCallbacks(clearTapFocus)
        main.postDelayed(clearTapFocus, 3000)
    }

    private fun resetFocusPoint() {
        overlay.setAfPoint(0.5f, 0.5f, false)
        overlay.af = Af.NONE
        controller.setFocusArea(null)
        controller.cancelFocus()
    }

    /** A square of 10% of the frame width around the tap, in Camera1's −1000..1000 space. */
    private fun focusArea(fx: Float, fy: Float): Rect {
        val half = 100
        val x = (fx * 2000 - 1000).roundToInt().coerceIn(-1000 + half, 1000 - half)
        val y = (fy * 2000 - 1000).roundToInt().coerceIn(-1000 + half, 1000 - half)
        return Rect(x - half, y - half, x + half, y + half)
    }

    private val clearTapFocus = Runnable {
        if (!halfPressed) {
            overlay.af = Af.NONE
            controller.cancelFocus()
        }
    }

    private fun canShoot() = target != null && caps != null && cameraError == null && !batteryLow && writer.development==null

    /** Fixed landscape back panel. Only actual display size and finder style affect geometry. */
    private fun layoutHud() {
        val vf=hud.parent as View
        if(vf.width<=0 || vf.height<=0)return
        val optical=status.optical
        fun dp(v:Int)=(v*resources.displayMetrics.density).roundToInt()
        val band=if(optical) dp(28) else 0
        val bounds=FinderGeometry.imageRect(vf.width,vf.height,band,0)
        val image=findViewById<View>(R.id.finder_image)
        val ip=image.layoutParams as android.widget.FrameLayout.LayoutParams
        val gravity=android.view.Gravity.TOP or android.view.Gravity.LEFT
        if(ip.width!=bounds[2] || ip.height!=bounds[3] || ip.leftMargin!=bounds[0] ||
            ip.topMargin!=bounds[1] || ip.gravity!=gravity) {
            ip.width=bounds[2];ip.height=bounds[3];ip.leftMargin=bounds[0];ip.topMargin=bounds[1]
            ip.gravity=gravity;image.layoutParams=ip
        }

        val st=status.layoutParams as android.widget.FrameLayout.LayoutParams
        val stGravity=if(optical) android.view.Gravity.BOTTOM else android.view.Gravity.TOP
        val stHeight=dp(if(optical)28 else 21)
        if(st.gravity!=stGravity || st.height!=stHeight) {
            st.gravity=stGravity;st.height=stHeight;status.layoutParams=st
        }
        // Keep actual gallery/flash touch targets; in Classic SLR they sit in the black band.
        val last=btnLast.layoutParams as android.widget.FrameLayout.LayoutParams
        val lastW=dp(if(optical)34 else 42);val lastH=dp(if(optical)24 else 32)
        val lastMargin=dp(if(optical)2 else 10)
        if(last.width!=lastW || last.height!=lastH || last.bottomMargin!=lastMargin || last.marginStart!=lastMargin) {
            last.width=lastW;last.height=lastH;last.bottomMargin=lastMargin;last.marginStart=lastMargin
            btnLast.layoutParams=last
        }
        val flash=btnFlash.layoutParams as android.widget.FrameLayout.LayoutParams
        val flashW=if(optical)dp(72) else ViewGroup.LayoutParams.WRAP_CONTENT
        val flashH=dp(if(optical)26 else 36);val flashMargin=dp(if(optical)1 else 10)
        if(flash.width!=flashW || flash.height!=flashH || flash.bottomMargin!=flashMargin || flash.marginEnd!=flashMargin) {
            flash.width=flashW;flash.height=flashH;flash.bottomMargin=flashMargin;flash.marginEnd=flashMargin
            btnFlash.layoutParams=flash
        }
        zoomBar.visibility=if(optical) View.GONE else View.VISIBLE
        refreshFinderInsets()
    }

    private fun refreshFinderInsets() {
        val density=resources.displayMetrics.density
        status.finderLeftInset=if(btnLast.visibility==View.VISIBLE) 40f*density else 0f
        status.finderRightInset=if(btnFlash.visibility==View.VISIBLE) 78f*density else 0f
        status.invalidate()
    }

    private fun fitQuickMenu() {
        // The scrim can be GONE and unmeasured when it is first opened; use its laid-out parent.
        val finder = quickScrim.parent as View
        val lp = quickMenu.layoutParams as android.widget.FrameLayout.LayoutParams
        val w = (finder.width * .74f).toInt().takeIf { it > 0 } ?: lp.width
        val gravity = android.view.Gravity.RIGHT or android.view.Gravity.CENTER_VERTICAL
        if (lp.width != w || lp.gravity != gravity) {
            lp.width = w
            lp.gravity = gravity
            quickMenu.layoutParams = lp
        }
    }

    // --- Self-timer ---

    private fun startCountdown(seconds: Int) {
        countdownLeft = seconds
        overlay.countdown = seconds
        // The front lamp blinks for the subject; the ISP times its own slow-then-fast pattern
        controller.setTimerLed(seconds)
        main.postDelayed(countdownTick, 1000)
    }

    private val countdownTick: Runnable = Runnable {
        countdownLeft--
        overlay.countdown = countdownLeft
        if (countdownLeft > 0) {
            main.postDelayed(countdownTick, 1000)
        } else {
            controller.setTimerLed(0)
            overlay.af = Af.FOCUSING
            controller.focus()
            requestCapture()
        }
    }

    private fun cancelCountdown() {
        if (countdownLeft > 0) controller.setTimerLed(0)
        main.removeCallbacks(countdownTick)
        countdownLeft = 0
        overlay.countdown = 0
    }

    // --- Settings changes ---

    private fun setShot(request: ShotSettings, persist: Boolean = true) {
        val s=lockedShot(request)
        if (s == shot) return
        val filmChanged = s.film != shot.film
        if (filmChanged) {
            clearFilmPreview()
            if (captureHold && resumed && s.film.software != 0) holdFilmPreview(s.filmLook)
        }
        if(s.shutter!=shot.shutter || s.aperture!=shot.aperture || s.iso!=shot.iso || s.ev!=shot.ev || s.pasm!=shot.pasm)
            status.markExposureChange()
        val meteringChanged=s.pasm!=shot.pasm
        shot = s
        overlay.centerMeteringGuide=prefs.finderMeterCircle && s.metering=="center"
        if (persist && recipeDialog == null) {
            val saved=if(activeRoll!=null) s.copy(raw=prefs.raw,drive=prefs.loadShot().drive) else s
            prefs.saveShot(saved)
        }
        controller.setSettings(s)
        if (filmChanged || meteringChanged) controller.setFramesEnabled(framesWanted())
        overlay.aspect = s.aspect
        status.ois = (caps?.hasOis ?: true) && s.ois
        status.invalidate()
        refreshExposureUi()
        refreshFlash()
        refreshFormat()
        refreshBanner()
    }

    private fun normalise(s: ShotSettings, c: CameraCaps): ShotSettings {
        var r = s
        if (r.pasm !in c.pasmModes) r = r.copy(pasm = Pasm.AUTO)
        if (c.shutterSpeeds.isNotEmpty() && r.shutter !in c.shutterSpeeds) {
            r = r.copy(shutter = c.nearestShutter(1 / 125.0) ?: c.shutterSpeeds.first())
        }
        if (c.apertures.isNotEmpty() && r.aperture !in c.apertures) r = r.copy(aperture = c.apertures.first())
        if (c.flashModes.isNotEmpty() && r.flash !in c.flashModes) r = r.copy(flash = c.flashModes.first())
        if (r.ev !in c.evMin..c.evMax) r = r.copy(ev = 0)
        if (!c.films.supports(r.film)) r = r.copy(film = FilmSimulation.STANDARD)
        if (r.whiteBalance == "kelvin" && !c.films.supportsKelvin(5500)) r = r.copy(whiteBalance = "auto")
        // In M the HAL turns "auto" into ISO100; show and keep a real value instead
        val isoList = c.isoFor(r.pasm)
        if (r.pasm.userIso && r.iso !in isoList && isoList.isNotEmpty()) r = r.copy(iso = isoList.first())
        return r
    }

    private fun stepShutter(d: Int) {
        val list = caps?.shutterSpeeds?.takeIf { it.isNotEmpty() } ?: return
        val i = list.indexOf(shot.shutter).coerceAtLeast(0)
        setShot(shot.copy(shutter = list[(i + d).coerceIn(0, list.lastIndex)]))
    }

    private fun stepAperture(d: Int) {
        val list = caps?.apertures?.takeIf { it.isNotEmpty() } ?: return
        val i = list.indexOf(shot.aperture).coerceAtLeast(0)
        setShot(shot.copy(aperture = list[(i + d).coerceIn(0, list.lastIndex)]))
    }

    private fun stepIso(d: Int) {
        val list = caps?.isoFor(shot.pasm)?.takeIf { it.isNotEmpty() } ?: return
        val i = list.indexOf(shot.iso).coerceAtLeast(0)
        setShot(shot.copy(iso = list[(i + d).coerceIn(0, list.lastIndex)]))
    }

    /** From the compensation scale, in 1/3 EV; the HAL's range is narrower than the scale. */
    private fun setEv(thirds: Int) {
        val c = caps ?: return
        if (!shot.pasm.userEv) return
        val steps = (thirds / (3 * c.evStep)).roundToInt()
        setShot(shot.copy(ev = steps.coerceIn(c.evMin, c.evMax)))
    }

    /**
     * The pop-up flash is the switch: raised means the remembered auto/on mode, closed means
     * off. The chip on the viewfinder is there only while the flash is up, and toggles auto and on.
     */
    private fun cycleFlash() {
        if (flashUp != true) return
        val next = if (shot.flash == Camera.Parameters.FLASH_MODE_AUTO) Camera.Parameters.FLASH_MODE_ON else Camera.Parameters.FLASH_MODE_AUTO
        if (caps?.flashModes?.contains(next) != true) return
        prefs.flashUpMode = next
        setShot(shot.copy(flash = next))
    }

    private fun followFlashPopup() {
        val up = flashUp ?: return
        val mode = if (up) prefs.flashUpMode else Camera.Parameters.FLASH_MODE_OFF
        if (caps?.flashModes?.contains(mode) == true) setShot(shot.copy(flash = mode))
    }

    // --- Quick menu (Fn) ---

    private fun toggleQuickMenu() {
        if (quickScrim.visibility == View.VISIBLE) hideQuickMenu() else showQuickMenu()
    }

    private fun showQuickMenu() {
        val c = caps ?: return
        val rows = ArrayList<QuickMenuView.Row>()
        fun add(key: String, label: Int, options: List<Pair<String, String>>, selected: String, section: Int) {
            rows += QuickMenuView.Row(key, getString(label), options, selected, getString(section))
        }

        // Exposure
        if (c.meteringModes.isNotEmpty()) {
            add("metering", R.string.qm_metering, c.meteringModes.map { it to label(METERING_LABELS, it) }, shot.metering, R.string.qm_section_exposure)
        }
        if (c.whiteBalances.isNotEmpty()) {
            val recipeKelvin = if (shot.film == FilmSimulation.CUSTOM) shot.recipe.kelvin.takeIf(c.films::supportsKelvin) else shot.film.kelvin
            val options = c.whiteBalances.filter { it != "kelvin" || c.films.supportsKelvin(5500) }.map { wb ->
                val name = if (wb == "auto" && recipeKelvin != null) getString(R.string.wb_film, recipeKelvin)
                    else if (wb == "kelvin") getString(R.string.wb_fixed_kelvin, 5500)
                    else label(WB_LABELS, wb)
                wb to name
            }
            add("wb", R.string.qm_wb, options, shot.whiteBalance, R.string.qm_section_exposure)
        }
        // Focus
        val areas = c.afAreas.filter { it in AF_AREA_LABELS }
        if (areas.size > 1) {
            add("af_area", R.string.qm_af_area, areas.map { it to label(AF_AREA_LABELS, it) }, shot.afArea, R.string.qm_section_focus)
        }
        val focus = c.focusModes.filter { it in FOCUS_LABELS }
        if (focus.isNotEmpty()) {
            add("focus", R.string.qm_focus, focus.map { it to label(FOCUS_LABELS, it) }, shot.focus, R.string.qm_section_focus)
        }
        // Drive
        val drives = mutableListOf("single" to getString(R.string.drive_single))
        if ("ae-bracket" in c.captureModes) drives += "aeb" to getString(R.string.drive_aeb)
        if ("hdr" in c.captureModes) drives += "hdr" to getString(R.string.drive_hdr)
        if (drives.size > 1) add("drive", R.string.qm_drive, drives, shot.drive, R.string.qm_section_drive)
        if ((shot.drive == "aeb" || shot.drive == "hdr") && c.bracketEvs.isNotEmpty()) {
            val ev = shot.bracketEv.toDoubleOrNull()
            add(
                "bracket_ev", R.string.qm_bracket_ev, c.bracketEvs.map { it to "±$it" },
                c.bracketEvs.firstOrNull { it.toDoubleOrNull() == ev } ?: shot.bracketEv, R.string.qm_section_drive,
            )
        }
        add(
            "timer", R.string.qm_timer,
            listOf(
                "0" to getString(R.string.off),
                "2" to getString(R.string.drive_timer2),
                "5" to getString(R.string.drive_timer5),
                "10" to getString(R.string.drive_timer10),
            ),
            shot.timer.toString(), R.string.qm_section_drive,
        )
        // Image: use the ISP in both preview and capture; unsupported recipes are hidden.
        val films = c.films.available
        if (films.size > 1) {
            add("film", R.string.qm_film, films.map { it.id to filmLabel(it) },
                shot.film.id, R.string.qm_section_image)
        }
        if (c.hasOis) {
            add(
                "ois", R.string.qm_ois, listOf("on" to getString(R.string.on), "off" to getString(R.string.off)),
                if (shot.ois) "on" else "off", R.string.qm_section_image,
            )
        }
        val aspects = ASPECTS.filter { c.pictureSizeFor(it) != null }
        if (aspects.size > 1) add("aspect", R.string.qm_aspect, aspects.map { it to it }, shot.aspect, R.string.qm_section_image)
        val configured=prefs.fnRows
        val enabled=rows.filter { it.key in configured }
        if(enabled.isEmpty()) {
            Toast.makeText(this,R.string.fn_empty,Toast.LENGTH_SHORT).show()
            return
        }
        quickMenu.setRows(enabled)
        quickScrim.visibility = View.VISIBLE
        fitQuickMenu()
    }

    private fun hideQuickMenu() {
        if (quickScrim.visibility != View.VISIBLE) return
        quickScrim.visibility = View.GONE
        quickMenu.clear()
    }

    private fun onQuickChange(key: String, value: String) {
        if (key == "film" && value == FilmSimulation.CUSTOM.id) {
            hideQuickMenu()
            showFilmLibrary()
            return
        }
        val wasBracket = shot.drive == "aeb" || shot.drive == "hdr"
        setShot(
            when (key) {
                "wb" -> shot.copy(whiteBalance = value)
                "film" -> shot.copy(film = FilmSimulation.of(value))
                "metering" -> shot.copy(metering = value)
                "focus" -> shot.copy(focus = value)
                "af_area" -> shot.copy(afArea = value)
                "drive" -> shot.copy(drive = value)
                "timer" -> shot.copy(timer = value.toIntOrNull() ?: 0)
                "bracket_ev" -> shot.copy(bracketEv = value)
                "ois" -> shot.copy(ois = value == "on")
                "aspect" -> shot.copy(aspect = value)
                else -> shot
            },
        )
        // The bracket step row comes and goes with the bracket modes
        if (key == "drive" && wasBracket != (value == "aeb" || value == "hdr")) showQuickMenu()
        // Recipe Kelvin labels depend on the film selection.
        if (key == "film") {
            hideQuickMenu()
            Toast.makeText(this, filmLabel(shot.film), Toast.LENGTH_SHORT).show()
        }
    }

    private fun label(map: Map<String, Int>, value: String) = map[value]?.let(::getString) ?: value

    private fun filmLabel(film: FilmSimulation): String = getString(when (film) {
        FilmSimulation.STANDARD -> R.string.film_standard
        FilmSimulation.SOFT_PORTRAIT -> R.string.film_soft_portrait
        FilmSimulation.GOLDEN_MEMORY -> R.string.film_golden_memory
        FilmSimulation.DOCUMENTARY -> R.string.film_documentary
        FilmSimulation.VIVID_SLIDE -> R.string.film_vivid_slide
        FilmSimulation.CINEMA_NIGHT -> R.string.film_cinema_night
        FilmSimulation.SILVER_FADE -> R.string.film_silver_fade
        FilmSimulation.MONO_CLASSIC -> R.string.film_mono_classic
        FilmSimulation.MONO_CONTRAST -> R.string.film_mono_contrast
        FilmSimulation.NEGATIVE_PASTEL -> R.string.film_negative_pastel
        FilmSimulation.CINEMA_SOFT -> R.string.film_cinema_soft
        FilmSimulation.CUSTOM -> R.string.film_custom
    })

    // --- Readouts ---

    private fun refreshExposureUi() {
        val c = caps
        val p = shot.pasm
        // Until the camera answers (caps null), the saved settings as they were: no "—" for
        // values the user set, no mode list that is empty or changes a moment later
        mode.selected = (c?.pasmModes ?: Pasm.entries).indexOf(p).coerceAtLeast(0)
        val l = live?.takeIf { hasLiveExposure() }
        val info = lastInfo

        rowShutter.active = p.userShutter && (c == null || c.shutterSpeeds.isNotEmpty())
        rowShutter.value = if (rowShutter.active) {
            Apex.formatShutter(shot.shutter)
        } else {
            // The shot's planned time first: the preview's is capped at 1/30 and reads 0 when dark
            val tv = l?.shotTv ?: l?.liveTv?.takeIf { it > 0 }
            val seconds = if (l != null) tv?.let { 2.0.pow(-it) } else info?.exposureSeconds
            seconds?.let { c?.nearestShutter(it) }?.let(Apex::formatShutter) ?: dash()
        }

        rowAperture.active = p.userAperture && (c == null || c.apertures.isNotEmpty())
        rowAperture.value = if (rowAperture.active) {
            Apex.formatAperture(shot.aperture)
        } else {
            val f = l?.liveAv?.takeIf { it > 0 }?.let { 2.0.pow(it / 2) } ?: l?.shotFNumber ?: info?.fNumber
            f?.let { "f/%.1f".format(it) } ?: dash()
        }

        rowIso.active = p.userIso
        rowIso.value = if (rowIso.active) {
            isoLabel(shot.iso)
        } else {
            // The preview's gain is finer than the shot's 1-stop code, but only while its AE is in range
            val iso = if (l != null) (l.liveIso?.takeIf { (l.liveTv ?: 0.0) > 0 } ?: l.shotIso) else info?.iso
            iso?.toString() ?: getString(R.string.iso_auto)
        }

        if(wheelMode!=p || wheelTarget?.active!=true) {
            wheelMode=p
            wheelTarget=when {
                rowShutter.active -> rowShutter
                rowAperture.active -> rowAperture
                rowIso.active -> rowIso
                else -> null
            }
        }
        status.setFinderReadouts(rowShutter.value,rowAperture.value)
        refreshWheel()
        meter.interactive = p.userEv
        refreshMeter()
    }

    private fun selectWheel(row: ValueRowView) {
        if(!row.active) return
        wheelTarget=row
        refreshWheel()
    }

    private fun refreshWheel() {
        val selected=wheelTarget?.takeIf { it.active }
        rowShutter.wheelSelected=selected===rowShutter
        rowAperture.wheelSelected=selected===rowAperture
        rowIso.wheelSelected=selected===rowIso
        exposureWheel.visibility=if(selected!=null) View.VISIBLE else View.GONE
        exposureWheel.setTarget(selected?.label.orEmpty(),selected?.value.orEmpty(),selected!=null)
    }

    private fun refreshMeter() {
        val c = caps
        fun publish(title:String,value:Float?,estimated:Boolean) {
            meter.set(title,value,estimated)
            status.setFinderExposure(value,estimated,shot.pasm==Pasm.MANUAL)
        }
        if (shot.pasm != Pasm.MANUAL) {
            val ev = if (shot.pasm.userEv) shot.ev * (c?.evStep ?: DEFAULT_EV_STEP) else 0f
            publish(compTitle, ev, false)
            return
        }
        val bv = live?.liveBv
        if (live?.tooDark == true) {
            // Below what the ISP can meter: pin the needle at the dark end
            publish(meterTitle, UNDER_RANGE_EV, false)
        } else if (bv != null && c != null) {
            // APEX: correct when Av + Tv = Bv + Sv; positive means more light than needed
            val iso = shot.iso.removePrefix("ISO").toDoubleOrNull() ?: 100.0
            val set = Apex.av(shot.aperture / 10.0) + Apex.tv(Apex.parseShutter(shot.shutter))
            publish(meterTitle, (bv + Apex.sv(iso) - set).toFloat(), false)
        } else {
            // TODO(HAL §6.3): until the ISP's live metering is exposed, estimate from the preview
            publish(meterTitle, previewEv.takeIf { !it.isNaN() }, true)
        }
    }

    private fun isoLabel(v: String) = if (v == "auto") getString(R.string.iso_auto) else v.removePrefix("ISO")

    private fun dash() = getString(R.string.unknown_value)

    private fun refreshFlash() {
        val label = when (shot.flash) {
            Camera.Parameters.FLASH_MODE_AUTO -> getString(R.string.flash_auto)
            Camera.Parameters.FLASH_MODE_ON -> getString(R.string.flash_on)
            else -> null
        }
        btnFlash.visibility = if (flashUp == true && label != null) View.VISIBLE else View.GONE
        refreshFinderInsets()
        if (label == null) return
        btnFlash.text = label
        btnFlash.contentDescription = getString(R.string.flash_button, label)
        // Accent when it fires on every shot
        btnFlash.isActivated = shot.flash == Camera.Parameters.FLASH_MODE_ON
    }

    private fun refreshZoom() {
        val c = caps ?: return
        val z = zoom.coerceIn(0, c.zoomRatios.lastIndex)
        status.setFinderZoom(z,c.maxZoom,c.focal35mm(z))
        if(!status.optical) zoomBar.set(z, c.maxZoom, c.focal35mm(z), c.zoomRatios[z])
    }

    private fun refreshBanner() {
        val text = when {
            batteryLow -> getString(R.string.banner_battery_low, LOW_BATTERY_PCT, BATTERY_OK_PCT)
            writer.development!=null -> writer.development?.label
            !hasCameraPermission() -> getString(R.string.banner_permission)
            cameraError != null -> getString(R.string.banner_camera_error, cameraError)
            target == null -> getString(R.string.banner_no_sd)
            else -> null
        }
        overlay.setBanner(text, text != null)
    }

    private fun applyDisplayPrefs() {
        val palette=if(prefs.lcdAmber) InstrumentPalette.AMBER else InstrumentPalette.OLIVE
        findViewById<View>(R.id.instrument).background=palette.bezel((2*resources.displayMetrics.density).toInt())
        rowShutter.lcdPalette=palette
        rowAperture.lcdPalette=palette
        rowIso.lcdPalette=palette
        meter.lcdPalette=palette
        val minimal=prefs.hudStyle=="minimal"
        val optical=prefs.hudStyle=="classic"
        overlay.opticalFinder = optical
        status.optical = optical
        status.finderColor=when(prefs.finderColor) {
            "amber" -> 0xFFEFC078.toInt()
            "red" -> 0xFFEF7464.toInt()
            else -> 0xFFB9D99A.toInt()
        }
        overlay.centerMeteringGuide=prefs.finderMeterCircle && shot.metering=="center"
        layoutHud()
        refreshZoom()
        overlay.grid = if(minimal) "off" else prefs.grid
        overlay.levelEnabled = !minimal && prefs.level
        overlay.invalidate()
        histogram.visibility = if (!minimal && prefs.showHistogram) View.VISIBLE else View.GONE
        status.minimal=minimal
        status.invalidate()
        exposureWheel.detentDegrees=prefs.dialDetent
        exposureWheel.tactile=prefs.dialHaptics
        refreshRollCounter()
        controller.configureFinder(prefs.filmDetail, prefs.filmEco, !minimal && prefs.showHistogram)
        if (!prefs.filmDetail) detailBitmap = null
        controller.setPreviewDoubleBuffer(prefs.filmDoubleBuffer)
        controller.setFramesEnabled(framesWanted())
        controller.setShutterSound(prefs.shutterSound)
    }

    /** Preview frames feed the histogram, and the M meter until the HAL reports live metering. */
    private fun framesWanted() = !filmstripOpen && writer.development==null &&
        (shot.film.software != 0 || histogram.visibility==View.VISIBLE ||
            (shot.pasm==Pasm.MANUAL && !hasLiveExposure()))

    /**
     * The HAL publishes the live-* readouts only once the preview runs, so the caps (read at
     * open, before startPreview) miss them; the first poll that carries them counts too.
     */
    private fun hasLiveExposure() = caps?.hasLiveExposure == true || live?.bvSource != null

    private fun hasCameraPermission() = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    // --- Saving and review ---

    private fun save(jpeg: ByteArray, raw: ByteArray?, info: ShotInfo, frame: FrameInfo) {
        val app = applicationContext  // the activity may be gone by the time the save ends
        val t = (if(captureRoll!=null)captureRollTarget else target) ?: run {
            Toast.makeText(app, R.string.toast_save_failed, Toast.LENGTH_SHORT).show()
            raw?.let(controller::recycleRaw)
            return
        }
        // A bracket shares one number: GC100_0042_1.jpg, _2, _3 (the writer picks it, see Sequence)
        val seq = sequence.takeIf { frame.index > 0 }
            ?: PhotoWriter.Sequence(CameraModel.shortName, prefs::nextFileNumber).also { sequence = it }
        if (frame.count > 1) Log.i(TAG, "bracket frame ${frame.index + 1}/${frame.count} ev=${frame.ev} iso=${info.iso} t=${info.exposureSeconds} f=${info.fNumber} bias=${info.biasEv}")
        val fired = flashUp == true && when (shot.flash) {
            Camera.Parameters.FLASH_MODE_ON -> true
            Camera.Parameters.FLASH_MODE_AUTO -> (info.ispFlash ?: 0) and 1 == 1
            else -> false
        }
        val roll=captureRoll
        val stamp=roll?.let {RollCapture(it.id,it.name,java.util.UUID.randomUUID().toString())}
        val meta = ShotMeta(
            info = caps?.let { c -> info.copy(exposureSeconds = info.exposureSeconds?.let(c::nominalSeconds)) } ?: info,
            pasm = shot.pasm,
            takenAt = if (shutterAt > 0) shutterAt else System.currentTimeMillis(),
            exifOrientation = if (shutterOrientation >= 0) shutterOrientation else orientation.exifOrientation,
            rawOrientation = if (captureOrientation >= 0) captureOrientation else orientation.exifOrientation,
            location = if (prefs.geotag) geo.location() else null,
            flashFired = fired,
            flashMode = shot.flash,
            whiteBalanceAuto = (frame.film?.whiteBalance ?: shot.whiteBalance) == Camera.Parameters.WHITE_BALANCE_AUTO,
            metering = shot.metering,
            artist = prefs.artist,
            copyright = prefs.copyright,
            software = software,
            capture = CaptureTags(
                ois = caps?.hasOis == true && shot.ois,
                focusMode = shot.focus,
                afArea = if (overlay.afTouched && caps?.touchAf == true) "touch" else shot.afArea,
                drive = shot.drive,
                bracketEv = shot.bracketEv.takeIf { frame.count > 1 },
                frameIndex = frame.index,
                frameCount = frame.count,
                timer = shot.timer,
                flashPopup = flashUp,
                zoomStep = zoom,
                zoomMax = caps?.maxZoom ?: 0,
                film = frame.film,
                jpegQuality = frame.jpegQuality,
                roll=stamp,
            ),
        )
        // A bracket's frames all carry the time of the shutter
        if (frame.index >= frame.count - 1) {
            shutterAt = 0
            shutterOrientation = -1
            captureOrientation = -1
        }
        if(stamp!=null) {
            raw?.let(controller::recycleRaw)
            savingNegative = true
            refreshFilmSaving()
            refreshRollCounter()
            val folder=checkNotNull(captureRollFolder)
            writer.runLab({
                check(frame.count==1 && frame.film?.look==lockedLook(checkNotNull(roll)))
                lab.capture(t,folder,jpeg,meta,stamp)
            }) { ok ->
                savingNegative = false
                refreshFilmSaving()
                if(!ok) rollToast("Negative save failed; frame not confirmed")
                if(resumed) {
                    refreshActiveRoll(); refreshRollCounter(); refreshStorage(); refreshFormat()
                    if(ok && roll!=null && roll.count+1 == roll.capacity && activeRoll == null && !rollError) {
                        rewindFilm(roll.capacity)
                        rollToast(getString(R.string.roll_in_lab))
                    } else if(ok && roll!=null && activeRoll?.id==roll.id && !rollError) {
                        if(prefs.filmMotion)filmButton.animateFilm(roll.count+1)
                        if(!roll.manualAdvance)FilmTransport.wind(filmButton,prefs.filmHaptics,prefs.filmSound)
                    }
                    if(!ok && activeRoll?.pending==true)recoverRoll()
                }
            }
            return
        }
        val layout = caps?.rawLayout.takeIf { raw != null }
        val jpegBytes = jpeg.size.toLong()
        val rollGeneration=prefs.rollGeneration
        val countOnRoll=prefs.rollLength>0
        // Both callbacks post to the main thread in order, so this is set before done reads it
        var jpegOk = false
        writer.saveShot(t, prefs.folderName, seq, frame.index, frame.count, jpeg, raw, layout, meta, jpegSaved = { uri ->
            main.post {
                jpegOk = uri != null
                if (uri == null) {
                    Toast.makeText(app, R.string.toast_save_failed, Toast.LENGTH_SHORT).show()
                } else {
                    if(countOnRoll) prefs.recordRollFrame(rollGeneration)
                    if(resumed) refreshRollCounter()
                    // A bracket's button shows its first frame, the one the review showed
                    if (frame.index == 0) setLastShot(uri)
                    // JPEG sizes vary with the scene; the DNG is fixed and added in shotsLeft()
                    prefs.averageShotBytes = (prefs.averageShotBytes * 7 + jpegBytes) / 8
                    if (resumed) refreshStorage()
                }
            }
        }) { dngFailed ->
            raw?.let(controller::recycleRaw)
            main.post {
                // A failed JPEG has had its own toast
                if (dngFailed && jpegOk) Toast.makeText(app, R.string.toast_dng_failed, Toast.LENGTH_SHORT).show()
                if (raw != null && resumed) refreshStorage()
                refreshFilmSaving()
            }
        }
        refreshFilmSaving()
    }

    private fun refreshRollCounter() {
        val manual=activeRoll?.takeIf {it.manualAdvance && !rollError}
        advanceButton.visibility=if(manual!=null) View.VISIBLE else View.GONE
        val advanceReady=manual!=null && manual.needsAdvance && !manual.pending &&
            !savingNegative && writer.development==null
        advanceButton.rollLabel="FILM WIND"
        advanceButton.text=when {
            savingNegative || manual?.pending==true -> "WAIT"
            advanceReady -> "WIND ›"
            else -> "READY"
        }
        if(!advanceReady)advanceButton.cancelWind()
        advanceButton.isEnabled=advanceReady
        advanceButton.alpha=if(advanceReady) 1f else .55f
        advanceButton.contentDescription=when {
            advanceReady -> "Slide right to advance film to next exposure"
            savingNegative || manual?.pending==true -> "Negative save pending"
            else -> "Film already advanced"
        }
        activeRoll?.let {
            status.rollCount="%02d/%02d".format(it.count,it.capacity)
            status.rollStatus=when {
                savingNegative -> "SAVE"
                it.pending -> "RECOVER"
                it.count>=it.capacity -> "END"
                it.needsAdvance -> "WIND"
                it.count+1==it.capacity -> "LAST"
                else -> ""
            }
            status.invalidate()
            filmButton.rollLabel=when {
                savingNegative -> "SAVING %02d".format(it.count + 1)
                it.pending -> "RECOVER ROLL"
                it.needsAdvance -> "WIND · %02d LEFT".format(it.capacity - it.count)
                it.count+1 == it.capacity -> "LAST FRAME"
                else -> "FRAME %02d · %02d LEFT".format(it.count + 1, it.capacity - it.count)
            }
            return
        }
        val capacity=prefs.rollLength
        val count=prefs.rollCount
        status.rollCount=if(capacity>0) "%02d/%d".format(count,capacity) else ""
        status.rollStatus=if(capacity>0 && count>=capacity) "END" else ""
        status.invalidate()
        filmButton.rollLabel=when {
            capacity==0 -> ""
            count>=capacity -> getString(R.string.roll_end,count,capacity)
            else -> getString(R.string.roll_progress,count,capacity)
        }
    }

    /** RAW is set in Settings → Image; the status bar shows the format. */
    private fun refreshFormat() {
        // Until the camera answers, the saved setting: it was valid when it was saved
        val on = shot.raw && (caps == null || caps?.rawLayout != null)
        status.format = getString(if (on) R.string.format_jpeg_raw else R.string.format_jpeg)
        status.film = ""
        val box=if(shot.film==FilmSimulation.CUSTOM)shot.recipeId?.let {FilmStockCatalog.find(it)} else null
        filmButton.setBoxColor(box?.let {FilmLibraryDialog.boxColor(it)})
        filmButton.text = if(shot.film==FilmSimulation.CUSTOM) shot.recipeName ?: filmLabel(shot.film) else filmLabel(shot.film)
        status.shotsLeft = target?.freeBytes()?.let { (it / shotBytes()).toInt() } ?: -1
        status.invalidate()
    }

    private fun showReview(jpeg: ByteArray) {
        if(activeRoll!=null || captureRoll!=null) return
        val ms = prefs.reviewMs
        if (ms <= 0) return
        val token = ++reviewToken
        decode {
            // A quarter-size RGB565 decode: about 2 MB instead of 64 MB
            val opts = BitmapFactory.Options().apply {
                inSampleSize = 4
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opts)
            main.post {
                if (token != reviewToken || !resumed || activeRoll!=null || bmp == null) return@post
                review.setImageBitmap(bmp)
                review.visibility = View.VISIBLE
                main.removeCallbacks(hideReviewRunnable)
                main.postDelayed(hideReviewRunnable, ms)
            }
        }
    }

    private val hideReviewRunnable = Runnable { hideReview() }

    // --- Last shot (opens the gallery: GC Gallery, or any app taking ACTION_REVIEW) ---

    private fun setLastShot(uri: Uri) {
        if(activeRoll!=null) return
        lastShotGen++
        lastShot = uri
        decode {
            // The EXIF thumbnail: MediaStore reads it instead of decoding the 16 MP image
            val bmp = runCatching { contentResolver.loadThumbnail(uri, Size(LAST_THUMB_W, LAST_THUMB_H), null) }.getOrNull()
            main.post {
                if (lastShot != uri || activeRoll!=null) return@post
                btnLast.setImageBitmap(bmp)
                btnLast.visibility = if (bmp != null) View.VISIBLE else View.GONE
                refreshFinderInsets()
            }
        }
    }

    /**
     * On resume: the newest JPEG in our folder on the current card. The query leaves out
     * trashed and pending rows, so a photo trashed in the gallery drops off the button.
     */
    private fun findLastShot() {
        if(activeRoll!=null) {clearLastShot();return}
        // A save that lands meanwhile is newer than anything this query can see
        val gen = lastShotGen
        val t = target ?: return clearLastShot()
        val folder = "DCIM/${prefs.folderName}/"
        decode {
            val collection = MediaStore.Images.Media.getContentUri(t.volumeName)
            val cursor = runCatching {
                contentResolver.query(
                    collection,
                    arrayOf(MediaStore.Images.Media._ID),
                    "${MediaStore.Images.Media.RELATIVE_PATH}=? AND ${MediaStore.Images.Media.MIME_TYPE}=? AND ${MediaStore.Images.Media.DISPLAY_NAME} NOT LIKE ?",
                    arrayOf(folder, "image/jpeg", "GC_ROLL_%"),
                    "${MediaStore.Images.Media.DATE_TAKEN} DESC",
                )
            }.getOrNull() ?: return@decode // A failed query keeps the button as it is
            val uri = runCatching {
                cursor.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(collection, c.getLong(0)) else null }
            }.getOrElse { return@decode }
            main.post {
                if (gen != lastShotGen || uri == lastShot) return@post
                if (uri != null) setLastShot(uri) else clearLastShot()
            }
        }
    }

    private fun clearLastShot() {
        lastShotGen++
        lastShot = null
        btnLast.setImageDrawable(null)
        btnLast.visibility = View.GONE
        refreshFinderInsets()
    }

    private fun openLastShot() {
        if(activeRoll!=null) {rollToast("Review is unavailable until development");return}
        if (writer.filmBusy() || (captureHold && shot.film.software != 0)) {
            Toast.makeText(this, R.string.toast_film_busy, Toast.LENGTH_SHORT).show()
            return
        }
        val uri = lastShot ?: return
        val show = Intent(MediaStore.ACTION_REVIEW)
            .setDataAndType(uri, "image/jpeg")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Back from the gallery in a moment: keep the lens out, as for the settings
        keepCameraWarm = true
        try {
            startActivity(show)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(show).setAction(Intent.ACTION_VIEW))
            } catch (_: ActivityNotFoundException) {
                keepCameraWarm = false
                Toast.makeText(this, R.string.toast_no_gallery, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun hideReview() {
        reviewToken++
        main.removeCallbacks(hideReviewRunnable)
        if (review.visibility != View.GONE) {
            review.visibility = View.GONE
            review.setImageDrawable(null)
        }
    }

    // --- Status bar sources ---

    private fun refreshStorage() {
        val t = storage.current(prefs.saveToInternal)
        target = t
        status.storageMissing = t == null
        status.storageLabel = getString(
            when {
                t == null -> R.string.status_no_sd
                t.removable -> R.string.status_sd
                else -> R.string.status_internal
            },
        )
        status.shotsLeft = t?.freeBytes()?.let { (it / shotBytes()).toInt() } ?: -1
        status.invalidate()
        refreshBanner()
    }

    /** Bytes one shot takes with the current format: the JPEG average, plus the DNG with RAW. */
    private fun shotBytes(): Long {
        // Before the camera answers, the size remembered from the last open
        val image = caps?.rawLayout?.let { it.width.toLong() * it.height * 2 }?.also { prefs.dngImageBytes = it }
            ?: prefs.dngImageBytes.takeIf { caps == null }
        // The DNG also embeds the ISP JPEG as its full-size preview
        val dng = image?.takeIf { shot.raw && it > 0 }?.let { it + DNG_OVERHEAD + prefs.averageShotBytes } ?: 0L
        return (prefs.averageShotBytes + dng).coerceAtLeast(1)
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onBattery(intent)
    }

    private fun onBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val pct = if (level >= 0) level * 100 / scale else -1
        status.batteryPct = pct
        status.charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        status.invalidate()
        // An old battery can die before Android's own shutdown at 0%, and that leaves the lens
        // out. Releasing the camera retracts it (after a shot in progress). Even when plugged
        // in: a weak charger does not always keep up with the camera. It comes back only well
        // above the limit, so a reading that wavers does not move the lens in and out.
        if (pct in 0 until LOW_BATTERY_PCT && !batteryLow) {
            batteryLow = true
            cancelCountdown()
            halfPressed = false
            overlay.af = Af.NONE
            releaseZoom()
            controller.pause(0)
            refreshBanner()
        } else if (pct >= BATTERY_OK_PCT && batteryLow) {
            batteryLow = false
            refreshBanner()
            maybeOpen()
        }
    }

    private val clockTick: Runnable = object : Runnable {
        override fun run() {
            status.time = timeFormat.format(Date())
            status.invalidate()
            val now = System.currentTimeMillis()
            main.postDelayed(this, 60_000 - now % 60_000 + 50)
        }
    }

    private fun registerWifi() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = updateWifi(network, true)
            override fun onLost(network: Network) = updateWifi(network, false)
        }
        cm.registerNetworkCallback(request, cb, main)
        wifiCallback = cb
    }

    private fun unregisterWifi() {
        val cb = wifiCallback ?: return
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(cb)
        wifiCallback = null
        wifiNetworks.clear()
    }

    private fun updateWifi(network: Network, up: Boolean) {
        if (up) wifiNetworks.add(network) else wifiNetworks.remove(network)
        status.wifi = wifiNetworks.isNotEmpty()
        status.invalidate()
    }

    private fun updateGps(s: GeoTagger.State) {
        status.gps = when (s) {
            GeoTagger.State.OFF -> StatusBarView.Gps.OFF
            GeoTagger.State.SEARCHING -> StatusBarView.Gps.SEARCHING
            GeoTagger.State.FIX -> StatusBarView.Gps.FIX
        }
        status.invalidate()
    }

    private fun hideSystemBars() {
        window.setDecorFitsSystemWindows(false)
        window.insetsController?.let {
            it.hide(WindowInsets.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    companion object {
        private const val RECIPE_IMPORT=861
        private const val RECIPE_EXPORT=862
        private const val ROLL_SHEET_EXPORT=863
        private const val ROLL_ARCHIVE_EXPORT=864
        private const val ROLL_ARCHIVE_IMPORT=865
        private const val ROLL_PRINTS_EXPORT=866
        private const val TAG = "GcCamera"
        private const val EXTRA_ZOOM = "zoom"
        private const val ACTION_TEST_SHOT = "com.simoneluconi.gccamera.TEST_SHOT"
        private const val LAST_THUMB_W = 160
        private const val LAST_THUMB_H = 120
        private const val REQ_CAMERA = 1
        private const val KEEP_WARM_MS = 30_000L
        private const val REOPEN_DELAY_MS = 1500L
        private const val LOW_BATTERY_PCT = 5
        private const val BATTERY_OK_PCT = 10
        private const val UNDER_RANGE_EV = -10f
        /** The M9MO's compensation step, shown until the camera reports its own. */
        private const val DEFAULT_EV_STEP = 1f / 3f
        /** DNG headers and the 256-px preview, on top of the 16-bit CFA. */
        private const val DNG_OVERHEAD = 200_000L

        // gpio-keys scan codes of the lever's fast stage (keylayout gpio-keys.kl)
        private const val SCAN_TELE_FAST = 545
        private const val SCAN_WIDE_FAST = 546

        private val ASPECTS = listOf("4:3", "3:2", "16:9")
        private val WB_LABELS = mapOf(
            "auto" to R.string.wb_auto,
            "incandescent" to R.string.wb_incandescent,
            "fluorescent" to R.string.wb_fluorescent,
            "daylight" to R.string.wb_daylight,
            "cloudy-daylight" to R.string.wb_cloudy,
        )
        private val METERING_LABELS = mapOf(
            "center" to R.string.metering_center,
            "spot" to R.string.metering_spot,
            "matrix" to R.string.metering_matrix,
        )
        private val AF_AREA_LABELS = mapOf(
            "center" to R.string.af_area_center,
            "multi" to R.string.af_area_multi,
            "face" to R.string.af_area_face,
        )
        private val FOCUS_LABELS = mapOf(
            "auto" to R.string.focus_auto,
            "macro" to R.string.focus_macro,
            "infinity" to R.string.focus_infinity,
        )
    }
}
