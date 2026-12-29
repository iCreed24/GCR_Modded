package com.simoneluconi.gccamera

import android.app.Application
import android.util.Base64
import android.util.Log
import com.simoneluconi.gccamera.camera.NativeFilm
import com.simoneluconi.gccamera.camera.FilmLutCatalog
import com.simoneluconi.gccamera.settings.Prefs

class GcApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs(this).applyTheme()
        FilmLutCatalog.ready = runCatching {
            val bytes = assets.open("film_luts/stocks.b64").bufferedReader().use { Base64.decode(it.readText(), Base64.DEFAULT) }
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it.toInt() and 255) }
            check(digest == "e2f02a4b5781b4f056463d0e38a147ab72c0bfd95a5cfb29a97268cb6019d173")
            NativeFilm.installLuts(bytes)
        }.onFailure { Log.e("GcFilm", "Stock LUT initialization failed", it) }.getOrDefault(false)
        Log.i("GcFilm", "stockLutsReady=${FilmLutCatalog.ready} lutKernel=${runCatching { NativeFilm.lutKernel() }.getOrDefault("unavailable")}")
    }
}
