package com.example.apexnav

import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.decodeToImageBitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.example.apexnav.core.*
import kotlinx.coroutines.*
import kotlinx.datetime.format.DateTimeComponents

/**
 * The free Windy Webcams API key (api.windy.com/keys, "Webcams API", Free plan). Empty means no
 * scenic webcams. Same as the iPhone's.
 */
object WindyKey {
    const val VALUE = "oCX0gC54CF52fMI1VoXtP9BBNxKW94mn"
    val present: Boolean get() = VALUE.isNotEmpty()
}

/**
 * Scenic webcams (GitHub issue #15): Windy's webcams around what's on screen.
 * Photos are only fetched when someone opens a webcam. Same as the iPhone's.
 */
object LiveCamStore {
    const val USER_AGENT = "ApexNav (https://github.com/Lanc-City/ApexNav-6.0)"
    private val scope = MainScope()
    private val client by lazy { Http.client(25) }

    private val windy = HashMap<String, Pair<LiveCam, Long>>()
    /** What Windy was asked about: [minReach] > 0 when its answer hit the 50-webcam limit, so only views as wide as that count as covered. */
    private class Asked(val center: LatLng, val km: Double, val at: Long, val minReach: Double)
    private val windyAsked = ArrayList<Asked>()
    /** The latest view asked for while another ask was still out: asked as soon as that one ends. */
    private var windyPending: Pair<LatLng, Double>? = null
    private var windyFetch: Job? = null
    private var windyFailedAt = 0L
    var version by mutableIntStateOf(0); private set

    private fun bump() { version++ }

    private suspend fun get(url: String, headers: Map<String, String> = emptyMap()): ByteArray? =
        Http.getOrNull(url, mapOf("User-Agent" to USER_AGENT) + headers, client)?.takeIf { it.code == 200 }?.body

    /**
     * Ask Windy about the webcams around [center] (a view [spanKm] corner to corner), unless an ask in
     * the last 10 minutes already covered all of it. A view asked for while another ask is out is
     * kept and asked next, so a quick pan never leaves the new place empty.
     */
    fun loadWindy(center: LatLng, spanKm: Double) {
        val now = nowMillis()
        if (!WindyKey.present) return
        // In the minute's pause after a failure: remember the newest view and ask once the pause is over.
        if (now - windyFailedAt < 60_000) { windyPending = center to spanKm; retryWindyLater(); return }
        windyAsked.removeAll { now - it.at >= 600_000 }
        // Windy answers at most 250 km out; a wider view only needs its middle covered.
        val reach = minOf(spanKm / 2, 250.0)
        if (windyAsked.any { it.center.distanceTo(center) / 1000 + reach <= it.km && reach >= it.minReach }) return
        if (windyFetch != null) { windyPending = center to spanKm; return }
        // A margin around the view, so small pans ask nothing.
        val radius = (reach * 1.4).coerceIn(15.0, 250.0).toInt()
        windyFetch = scope.launch {
            val data = withContext(Dispatchers.IO) { get(LiveCams.windyNearbyUrl(center, radius), mapOf("x-windy-api-key" to WindyKey.VALUE)) }
            windyFetch = null
            val cams = data?.let { LiveCams.parseWindy(it) }
            if (cams != null) {
                val t = nowMillis()
                // A full answer (the 50 limit) may have left webcams out: zooming in asks again.
                windyAsked += Asked(center, radius.toDouble(), t, if (LiveCams.windyListed(data) >= 50) reach * 0.8 else 0.0)
                cams.forEach { windy[it.id] = it to t }
                bump()
            } else {
                windyFailedAt = nowMillis()
                // The view asked for meanwhile is tried again after the minute's pause, not dropped.
                if (windyPending != null) retryWindyLater()
                return@launch
            }
            windyPending?.let { (c, sp) -> windyPending = null; loadWindy(c, sp) }
        }
    }

    private var windyRetry: Job? = null

    /** One retry at the end of the pause, with the newest view asked for in it. */
    private fun retryWindyLater() {
        if (windyRetry != null) return
        val wait = (61_000 - (nowMillis() - windyFailedAt)).coerceAtLeast(1_000)
        windyRetry = scope.launch {
            delay(wait)
            windyRetry = null
            windyPending?.let { (c, sp) -> windyPending = null; loadWindy(c, sp) }
        }
    }

    /** The route last asked about, so reopening the same route asks Windy nothing new. */
    private var windyRouteKey: String? = null
    private var windyRouteFetch: Job? = null

    /** Every Windy webcam seen in the last while (their photo links are renewed when opened). */
    val webcams: List<LiveCam> get() = windy.values.map { it.first }

    /**
     * Before you go: ask Windy about the webcams along a route, a few circles spread along it,
     * once per route. Stretches already asked about in the last 10 minutes are skipped.
     */
    fun loadWindyRoute(key: String, line: List<LatLng>) {
        if (!WindyKey.present || line.size < 2 || key == windyRouteKey) return
        if (nowMillis() - windyFailedAt < 60_000) return
        windyRouteKey = key
        windyRouteFetch?.cancel()
        windyRouteFetch = scope.launch {
            val cum = Geo.cumulative(line)
            val queue = ArrayDeque(LiveCams.windyRouteAsks(line))
            // A full answer (Windy's 50 limit) is split into halves and asked again, up to this many asks in all.
            var budget = 16
            while (queue.isNotEmpty() && budget > 0) {
                val ask = queue.removeFirst()
                val radius = ask.radiusKm.toDouble()
                val now = nowMillis()
                windyAsked.removeAll { now - it.at >= 600_000 }
                when (val plan = LiveCams.windyPlan(ask, windyAsked.map { LiveCams.WindyAsked(it.center, it.km, it.minReach) }, line, cum)) {
                    LiveCams.WindyPlan.Skip -> continue
                    is LiveCams.WindyPlan.Closer -> { queue.addAll(plan.asks); continue }
                    LiveCams.WindyPlan.Fetch -> {}
                }
                budget--
                val data = withContext(Dispatchers.IO) { get(LiveCams.windyNearbyUrl(ask.center, ask.radiusKm), mapOf("x-windy-api-key" to WindyKey.VALUE)) }
                val cams = data?.let { LiveCams.parseWindy(it) }
                if (data == null || cams == null) {
                    // Asked again next time the route is shown, after the minute's pause.
                    windyFailedAt = nowMillis()
                    windyRouteKey = null
                    return@launch
                }
                val t = nowMillis()
                val full = LiveCams.windyListed(data) >= 50
                windyAsked += Asked(ask.center, radius, t, if (full) radius * 0.8 else 0.0)
                cams.forEach { windy[it.id] = it to t }
                if (full) LiveCams.windySplit(ask, line, cum)?.let { queue.addAll(it) }
                // Shown as each stretch arrives.
                bump()
            }
            // Out of asks with stretches still to look at: carry on the next time this route is shown.
            if (queue.isNotEmpty() && isActive) windyRouteKey = null
        }
    }

    /** The webcams to draw in a box. */
    fun cams(south: Double, west: Double, north: Double, east: Double): List<LiveCam> =
        windy.values.map { it.first }.filter { it.location.lat in south..north && it.location.lng in west..east }

    fun cam(id: String): LiveCam? = windy[id]?.first

    /** A Windy webcam with a photo link that still works (they last about 15 minutes). */
    suspend fun current(cam: LiveCam): LiveCam {
        windy[cam.id]?.let { if (nowMillis() - it.second < 600_000) return it.first }
        val url = LiveCams.windyOneUrl(cam.id) ?: return cam
        val fresh = withContext(Dispatchers.IO) { get(url, mapOf("x-windy-api-key" to WindyKey.VALUE)) }
            ?.let { LiveCams.parseWindy(it)?.firstOrNull() } ?: return cam
        windy[cam.id] = fresh to nowMillis()
        return fresh
    }

    /** The photo, and when the webcam took it (from the server's Last-Modified, when it says). */
    suspend fun photo(cam: LiveCam): Pair<ImageBitmap, Long?>? = withContext(Dispatchers.IO) {
        val r = Http.getOrNull(cam.imageUrl, mapOf("User-Agent" to USER_AGENT, "Cache-Control" to "no-cache"), client)
            ?.takeIf { it.code == 200 } ?: return@withContext null
        val bmp = runCatching { r.body.decodeToImageBitmap() }.getOrNull()?.takeIf { it.width > 8 } ?: return@withContext null
        val taken = r.headers["Last-Modified"]?.let { lm ->
            runCatching {
                DateTimeComponents.Formats.RFC_1123.parse(lm).toInstantUsingOffset().toEpochMilliseconds()
            }.getOrNull()
        } ?: cam.updatedAtMillis
        bmp to taken
    }
}
