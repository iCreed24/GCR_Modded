// SPDX-License-Identifier: GPL-3.0-or-later
package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import com.simoneluconi.gccamera.R
import com.simoneluconi.gccamera.storage.JpegMeta
import com.simoneluconi.gccamera.storage.RollFrame
import com.simoneluconi.gctransfer.QrCode
import com.simoneluconi.gctransfer.TlsCert
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import javax.net.ssl.SSLServerSocket
import kotlin.concurrent.thread

/** Visible only while the roll dialog owns the screen. No background service or saved share links. */
internal class RollSender(private val activity: Activity, id: String, frames: List<RollFrame>) {
    val panel = RollPanel(activity, "Send to phone")
    private val status = TextView(activity).apply {
        setTextColor(activity.getColor(R.color.slr_amber))
        textSize = 14f
        text = "Preparing secure link…"
    }
    private val image = ImageView(activity).apply {
        adjustViewBounds = true
        maxHeight = panel.dp(158)
        contentDescription = "Scan to download developed JPEGs"
    }
    private val delivery = RollDelivery(id.take(8), frames.size) { number ->
        val frame = frames[number - 1]
        check(frame.committed && frame.number == number && frame.rollId == id)
        val uri = Uri.parse(checkNotNull(frame.output))
        check(uri.scheme == "content" && uri.authority == "media")
        val descriptor = checkNotNull(activity.contentResolver.openFileDescriptor(uri, "r"))
        val stream = ParcelFileDescriptor.AutoCloseInputStream(descriptor)
        try {
            // Verify identity on the same descriptor used for transmission, even after a card rescan.
            check(frame.outputBytes in 4L..33554432L && stream.channel.size() == frame.outputBytes)
            stream.channel.position(frame.outputBytes - 2)
            check(stream.read() == 255 && stream.read() == 217)
            stream.channel.position(0)
            check(JpegMeta.matchesRoll(stream.buffered(), frame.id, true, frame.imprintDate, id))
            stream.channel.position(0)
            stream
        } catch (failure: Throwable) {
            stream.close()
            throw failure
        }
    }
    private val timer = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var closed = false
    @Volatile private var listener: SSLServerSocket? = null
    @Volatile private var client: Socket? = null

    init {
        panel.add(status)
        panel.add(image)
        panel.note("Same trusted Wi-Fi · Scan with iPhone Camera. Safari may warn about the camera’s self-signed certificate. Anyone with this link can download this roll, including GPS tags.")
        panel.footer("Stop transfer", primary = true) {}
        panel.dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    fun start() {
        timer.schedule({
            close()
            activity.runOnUiThread {
                status.text = "Link expired · Open Send again"
                image.setImageDrawable(null)
            }
        }, 15, java.util.concurrent.TimeUnit.MINUTES)
        thread(name = "gc-roll-send", isDaemon = true) {
            try {
                val cm = checkNotNull(activity.getSystemService(ConnectivityManager::class.java))
                val wifi = cm.activeNetwork
                val address = wifi?.takeIf {
                    cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                }?.let { cm.getLinkProperties(it) }?.linkAddresses?.map { it.address }
                    ?.filterIsInstance<Inet4Address>()?.firstOrNull { it.isSiteLocalAddress }
                if (address == null) {
                    update("Join a private Wi-Fi network and reopen Send")
                    return@thread
                }
                val tls = synchronized(TlsCert) { TlsCert.context(activity.applicationContext, "gcfilms.local") }
                (tls.serverSocketFactory.createServerSocket() as SSLServerSocket).use { server ->
                    listener = server
                    if (closed) return@thread
                    server.enabledProtocols = server.supportedProtocols.filter {
                        it == "TLSv1.2" || it == "TLSv1.3"
                    }.toTypedArray()
                    server.bind(InetSocketAddress(address, 0), 4)
                    val host = "${address.hostAddress}:${server.localPort}"
                    val qr = checkNotNull(QrCode.encode("https://$host${delivery.path()}"))
                    val scale = (panel.dp(158) / (qr.size + 8)).coerceAtLeast(1)
                    val side = scale * (qr.size + 8)
                    val pixels = IntArray(side * side) { -1 }
                    for (y in 0 until qr.size) for (x in 0 until qr.size) {
                        if (qr[x,y]) for (dy in 0 until scale) {
                            val start = ((y + 4) * scale + dy) * side + (x + 4) * scale
                            pixels.fill(0xff000000.toInt(), start, start + scale)
                        }
                    }
                    val bitmap = Bitmap.createBitmap(pixels, side, side, Bitmap.Config.RGB_565)
                    activity.runOnUiThread {
                        if (!closed) {
                            image.setImageBitmap(bitmap)
                            status.text = "$host · 15 min"
                        }
                    }
                    while (!closed) {
                        server.accept().use { socket ->
                            client = socket
                            if (!closed) try {
                                socket.soTimeout = 5000
                                delivery.serve(socket.getInputStream().buffered(), socket.getOutputStream().buffered()) {
                                    message -> update(message)
                                }
                            } catch (_: Exception) {
                                // Browsers can abandon speculative connections and retry TLS after the warning.
                            }
                            client = null
                        }
                    }
                }
            } catch (_: Exception) {
                update("Unable to start · Check Wi-Fi and reopen Send")
            }
        }
    }

    private fun update(message: String) = activity.runOnUiThread { if (!closed) status.text = message }

    fun close() {
        closed = true
        timer.shutdownNow()
        thread(name = "gc-roll-close", isDaemon = true) {
            runCatching { listener?.close() }
            runCatching { client?.close() }
        }
    }
}
