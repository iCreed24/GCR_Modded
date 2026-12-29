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
            val bytes = ByteArray(FilmLutCatalog.BYTES)
            var offset = 0
            for (name in FilmLutCatalog.assetNames) {
                val chunk = assets.open("film_luts/$name").bufferedReader().use {
                    Base64.decode(it.readText(), Base64.DEFAULT)
                }
                check(chunk.size <= bytes.size-offset)
                chunk.copyInto(bytes,offset)
                offset += chunk.size
            }
            check(offset == bytes.size)
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it.toInt() and 255) }
            check(digest == FilmLutCatalog.SHA256)
            NativeFilm.installLuts(bytes)
        }.onFailure { Log.e("GcFilm", "Stock LUT initialization failed", it) }.getOrDefault(false)
        Log.i("GcFilm", "stockLutsReady=${FilmLutCatalog.ready} lutCount=${if (FilmLutCatalog.ready) FilmLutCatalog.COUNT else 0} lutKernel=${runCatching { NativeFilm.lutKernel() }.getOrDefault("unavailable")}")
    }
}
