package com.simoneluconi.gccamera.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.AudioManager
import android.util.Log
import android.view.View
import android.view.HapticFeedbackConstants
import java.util.concurrent.Executors
import kotlin.random.Random

/** One short burst of ratchet teeth. No always-open audio device. */
internal object FilmTransport {
    private val worker=Executors.newSingleThreadExecutor()
    fun wind(view:View,haptics:Boolean,sound:Boolean,rewind:Boolean=false) {
        if(haptics)view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if(!sound || view.context.getSystemService(AudioManager::class.java)?.ringerMode!=AudioManager.RINGER_MODE_NORMAL)return
        worker.execute {
            runCatching {
                val rate=22050
                val noise=Random(200)
                val samples=ShortArray(if(rewind)13230 else 4410) { i ->
                    val phase=i%(if(rewind)850 else 630)
                    val envelope=(135-phase).coerceAtLeast(0)
                    (noise.nextInt(-50,51)*envelope).toShort()
                }
                val track=AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size*2).build()
                try {
                    if(track.write(samples,0,samples.size)==samples.size) {
                        track.play()
                        Thread.sleep(samples.size*1000L/rate+50L)
                    }
                } finally {track.release()}
            }.onFailure {Log.w("GcRoll","Film sound unavailable",it)}
        }
    }
}
