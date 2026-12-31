// SPDX-License-Identifier: GPL-3.0-or-later
package com.simoneluconi.gccamera.ui

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import android.view.Gravity
import android.view.View
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import android.widget.FrameLayout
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
    // Reserve the slot before the worker starts. A wrap-content ImageView can
    // initially measure zero in the scrolling roll panel.
    private val slot = FrameLayout(activity)
    private val qrView = RollQrView(activity)
    private val alternate = TextView(activity).apply {
        gravity = Gravity.CENTER
        setTextColor(activity.getColor(R.color.slr_ink))
        typeface = android.graphics.Typeface.MONOSPACE
        textSize = 14f
        text = "Checking Wi-Fi…"
        breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
        hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
    }
    private var link: String? = null

    private fun showLink(asText: Boolean) {
        val url = link ?: return
        alternate.text = url
        alternate.visibility = if (asText || qrView.code == null) View.VISIBLE else View.GONE
        qrView.visibility = if (asText || qrView.code == null) View.GONE else View.VISIBLE
    }

    private fun unavailable(reason: String) {
        link = null
        qrView.visibility = View.GONE
        alternate.visibility = View.VISIBLE
        alternate.text = reason
        status.text = "Transfer offline"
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
        slot.addView(qrView, FrameLayout.LayoutParams(-1, -1))
        slot.addView(alternate, FrameLayout.LayoutParams(-1, -1))
        panel.add(slot)
        slot.layoutParams.height = panel.dp(158)
        panel.footer("QR / URL", close = false) {
            showLink(qrView.visibility == View.VISIBLE)
        }
        panel.note("Same trusted Wi-Fi · Scan with iPhone Camera. Safari may warn about the camera’s self-signed certificate. Anyone with this link can download this roll, including GPS tags.")
        panel.footer("Stop transfer", primary = true) {}
        panel.dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    fun start() {
        timer.schedule({
            close()
            activity.runOnUiThread {
                unavailable("Link expired · Open Send again")
            }
        }, 15, java.util.concurrent.TimeUnit.MINUTES)
        thread(name = "gc-roll-send", isDaemon = true) {
            var stage = "Wi-Fi"
            try {
                Log.i("GcSend", "start")
                val cm = checkNotNull(activity.getSystemService(ConnectivityManager::class.java))
                val wifi = cm.activeNetwork
                val address = wifi?.takeIf {
                    cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                }?.let { cm.getLinkProperties(it) }?.linkAddresses?.map { it.address }
                    ?.filterIsInstance<Inet4Address>()?.firstOrNull { it.isSiteLocalAddress }
                if (address == null) {
                    Log.w("GcSend", "No private Wi-Fi IPv4 address")
                    activity.runOnUiThread {
                        if (!closed) unavailable("Join a private Wi-Fi network and reopen Send")
                    }
                    return@thread
                }
                stage = "Certificate"
                update("Preparing certificate…")
                val tls = synchronized(TlsCert) { TlsCert.context(activity.applicationContext, "gcfilms.local") }
                stage = "HTTPS listener"
                (tls.serverSocketFactory.createServerSocket() as SSLServerSocket).use { server ->
                    listener = server
                    if (closed) return@thread
                    server.enabledProtocols = server.supportedProtocols.filter {
                        it == "TLSv1.2" || it == "TLSv1.3"
                    }.toTypedArray()
                    server.bind(InetSocketAddress(address, 0), 4)
                    val host = "${address.hostAddress}:${server.localPort}"
                    val url = "https://$host${delivery.path()}"
                    val qr = runCatching { QrCode.encode(url) }.getOrNull()
                    Log.i("GcSend", "listener ready, QR modules=${qr?.size ?: 0}")
                    activity.runOnUiThread {
                        if (!closed) {
                            link = url
                            qrView.code = qr
                            showLink(qr == null)
                            status.text = "$host · 15 min"
                            slot.post {
                                if (!closed) Log.i("GcSend", "slot=${slot.width}x${slot.height}")
                            }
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
            } catch (e: Exception) {
                if (!closed) {
                    Log.w("GcSend", "$stage failed: ${e.javaClass.simpleName}")
                    activity.runOnUiThread {
                        if (!closed) unavailable("$stage failed · Check Wi-Fi and reopen Send")
                    }
                }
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

/** Draw at integer pixel boundaries with a four-module quiet zone on every side. */
private class RollQrView(activity: Activity) : View(activity) {
    private val ink = Paint().apply { color = Color.BLACK; isAntiAlias = false }
    private var reported = false
    var code: QrCode? = null
        set(value) {
            field = value
            invalidate()
        }

    init {
        visibility = View.GONE
        isForceDarkAllowed = false
        contentDescription = "Scan to download developed JPEGs"
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    }

    override fun onDraw(canvas: Canvas) {
        val qr = code ?: return
        val step = minOf(width, height) / (qr.size + 8)
        if (step < 1) return
        val side = step * (qr.size + 8)
        val left = (width - side) / 2
        val top = (height - side) / 2
        canvas.save()
        canvas.clipRect(left, top, left + side, top + side)
        canvas.drawColor(Color.WHITE)
        for (y in 0 until qr.size) for (x in 0 until qr.size) {
            if (!qr[x, y]) continue
            val l = left + (x + 4) * step
            val t = top + (y + 4) * step
            canvas.drawRect(l.toFloat(), t.toFloat(), (l + step).toFloat(), (t + step).toFloat(), ink)
        }
        canvas.restore()
        if (!reported) {
            reported = true
            Log.i("GcSend", "QR drawn side=$side step=$step")
        }
    }
}
