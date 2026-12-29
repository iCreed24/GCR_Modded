package com.simoneluconi.gccamera.camera

import java.util.concurrent.atomic.AtomicReference

/** Camera thread counters; UI completion publishes one immutable timing sample.
 * No per-frame log spam or extra camera-thread messages. All clocks are uptime ms. */
internal class FilmPreviewMetrics {
    private data class UiSample(val generation: Int, val queue: Long, val work: Long)
    private val uiSample = AtomicReference<UiSample?>(null)
    var generation = 0
        private set
    private var from = -1L
    private var previousCallback = -1L
    private var queuedAt = -1L
    private var rearmAt = -1L
    private var dueAt = -1L
    private var callbacks = 0
    private var frames = 0
    private var skipped = 0
    private var invalid = 0
    private var stale = 0
    private var renderSum = 0L
    private var workSum = 0L
    private var workN = 0
    private var pollSum = 0L
    private var pollMax = 0L
    private var pollN = 0
    private var gapSum = 0L
    private var gapN = 0
    private var waitSum = 0L
    private var waitN = 0
    private var rearmSum = 0L
    private var lateSum = 0L
    private var rearmN = 0
    private var analysisSum = 0L
    private var analysisN = 0
    private var uiQueueSum = 0L
    private var uiWorkSum = 0L
    private var uiN = 0

    fun reset() {
        generation++
        from = -1L; previousCallback = -1L; queuedAt = -1L
        rearmAt = -1L; dueAt = -1L
        uiSample.set(null)
        clear()
    }
    private fun clear() {
        callbacks=0; frames=0; skipped=0; invalid=0; stale=0; renderSum=0
        workSum=0; workN=0; pollSum=0; pollMax=0; pollN=0
        gapSum=0; gapN=0; waitSum=0; waitN=0
        rearmSum=0; lateSum=0; rearmN=0; analysisSum=0; analysisN=0
        uiQueueSum=0; uiWorkSum=0; uiN=0
    }
    fun scheduled(now: Long, delay: Long) { rearmAt=now; dueAt=now+delay }
    fun bufferQueued(now: Long) {
        if (rearmAt >= 0) {
            rearmSum += (now-rearmAt).coerceAtLeast(0L)
            lateSum += (now-dueAt).coerceAtLeast(0L)
            rearmN++
        }
        rearmAt=-1; dueAt=-1; queuedAt=now
    }
    fun callback(now: Long, bufferQueuedAt: Long = queuedAt) {
        if (from < 0) from=now
        callbacks++
        if (previousCallback >= 0) {
            gapSum += (now-previousCallback).coerceAtLeast(0L)
            gapN++
        }
        previousCallback=now
        if (bufferQueuedAt >= 0) {
            waitSum += (now-bufferQueuedAt).coerceAtLeast(0L)
            waitN++
        }
        queuedAt=-1
        uiSample.getAndSet(null)?.takeIf { it.generation==generation }?.let {
            uiQueueSum += it.queue; uiWorkSum += it.work; uiN++
        }
    }
    fun finished(ms: Long) { workSum+=ms; workN++ }
    fun polled(ms: Long) { pollSum+=ms; pollMax=maxOf(pollMax,ms); pollN++ }
    fun analysed(ms: Long) { analysisSum+=ms; analysisN++ }
    fun rendered(ms: Long, valid: Boolean) {
        if (valid) { renderSum+=ms; frames++ } else invalid++
    }
    fun skipped() { skipped++ }
    fun invalid() { invalid++ }
    fun stale() { stale++ }
    // Called on the main thread. The generation was captured before posting the UI work.
    fun uiDone(generation: Int, posted: Long, started: Long, ended: Long) {
        uiSample.set(UiSample(generation,(started-posted).coerceAtLeast(0L),(ended-started).coerceAtLeast(0L)))
    }
    private fun avg(sum: Long,n: Int): Long = if(n==0) -1 else sum/n
    /** -1 means no samples; callbacks include invalid and UI-backpressured ones. */
    fun take(now: Long): String? {
        if (from < 0 || now-from < 2000) return null
        val result="frames=$frames windowMs=${now-from} avgRenderMs=${avg(renderSum,frames)} " +
            "callbacks=$callbacks avgCallbackGapMs=${avg(gapSum,gapN)} " +
            "avgBufferWaitMs=${avg(waitSum,waitN)} avgRearmMs=${avg(rearmSum,rearmN)} " +
            "avgHandlerLateMs=${avg(lateSum,rearmN)} avgAnalysisMs=${avg(analysisSum,analysisN)} " +
            "avgCallbackWorkMs=${avg(workSum,workN)} pollSamples=$pollN avgPollMs=${avg(pollSum,pollN)} maxPollMs=${if(pollN==0) -1 else pollMax} " +
            "uiSkipped=$skipped invalid=$invalid stale=$stale uiSamples=$uiN avgUiQueueMs=${avg(uiQueueSum,uiN)} avgUiWorkMs=${avg(uiWorkSum,uiN)}"
        from=now
        clear()
        return result
    }
}

/** Only LUTs get the faster rearm policy. Savings/legacy paths keep their old throttle. */
internal object FilmPreviewPacing {
    fun delay(lut: Boolean, saving: Boolean, elapsedMs: Long, hardwareOnly: Boolean,
              hardwarePeriodMs: Long): Long {
        val period=when {
            hardwareOnly -> hardwarePeriodMs
            saving -> 85L
            lut -> 25L
            else -> 40L
        }
        val minimum=if(lut && !saving && !hardwareOnly) 4L else 8L
        return (period-elapsedMs).coerceAtLeast(minimum)
    }
}
