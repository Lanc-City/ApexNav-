package com.example.apexnav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.apexnav.core.*
import androidx.compose.runtime.withFrameNanos
import com.example.apexnav.map.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.*

/**
 * Moves the navigation arrow and the camera every screen frame instead of once per GPS fix.
 * Between fixes it keeps the arrow rolling along the route at the current speed, then eases
 * onto each new fix, so driving looks smooth like Google Maps or Waze.
 */
class NavGlide {
    var map: MapHandle? = null
    /** The map screen's own scope, whose frame clock paces the glide (one step per screen frame). */
    var frames: CoroutineScope? = null
        set(value) {
            if (field === value) return
            field = value
            // A new map surface (for example after switching Android Auto apps) gives a new frame scope.
            // The old loop died with the old scope, so start one on the new scope.
            restartLoop()
        }
    private var loop: Job? = null
    /** The map's height in dp. */
    var heightDp = 800f
    /** On a car's screen: how much of each edge (left, top, right, bottom, in dp) the car's own cards cover. */
    var carInsets: FloatArray? by mutableStateOf(null)

    /** How far the camera's middle is pushed in from each edge (left, top, right, bottom, in dp): the car arrow sits in what's left. */
    private fun pads(north: Double): DoubleArray {
        val car = carInsets
        // On a car's screen the turn card sits at the side: the arrow goes low in the part left clear.
        return if (car != null) doubleArrayOf(car[0].toDouble(), car[1] + (heightDp - car[1] - car[3]) * 0.45 * (1 - north), car[2].toDouble(), car[3] + 24.0)
        else doubleArrayOf(0.0, topInset(heightDp) * (1 - north), 0.0, BOTTOM_INSET.toDouble())
    }

    /** Where the car arrow is on a screen [widthDp] wide, in dp from the top left. */
    fun carSpot(widthDp: Float): Pair<Float, Float> {
        val p = pads(carNorth.toDouble())
        return Pair(((p[0] + widthDp - p[2]) / 2).toFloat(), ((p[1] + heightDp - p[3]) / 2).toFloat())
    }
    /**
     * True while the camera follows the car: the car then always sits at the same spot on screen,
     * so the navigation screen draws it there itself (steady, never fading) instead of the map.
     */
    var carOnScreen by mutableStateOf(false); private set
    /** On a car screen: the puck is drawn as map layers so it shares the map's frame through layout switches. */
    var carMapPuck = false
    private var puckOnMap = false
    private var carPuckDrawn = false
    private var carPuckAt = 0L
    private var puckPushedAt = 0L
    private var puckPushed: LatLng? = null
    private var puckPushedBearing = 0.0

    companion object {
        /** Where the car sits on screen while following: 70% of the way down. */
        const val TOP_FRACTION = 0.7f
        const val BOTTOM_INSET = 170f
        fun topInset(height: Float): Float =
            if (height < 500) max(0f, min(height * TOP_FRACTION, height - BOTTOM_INSET - 100)) else height * TOP_FRACTION
        /** The car's height on a screen [height] dp tall, for things drawn next to it. */
        fun carY(height: Float, north: Float = 0f): Float = (topInset(height) * (1 - north) + height - BOTTOM_INSET) / 2
        const val PUCK = "vela-puck"
        const val CAR_PUCK = "vela-car"
    }

    private var nav: Navigator? = null
    /** Driving with no route: no line to roll along, the camera just follows the car ahead of it. */
    private var cruising = false
    /** While cruising: whether the camera follows the car (false once the map is moved by hand). */
    var cruiseFollowing: () -> Boolean = { true }
    private var running = false
    private var lastFrame = 0L

    private var fixAt = 0L
    private var fixAlong = 0.0
    private var fixCoord = LatLng(0.0, 0.0)
    private var fixBearing = 0.0
    private var fixSpeed = 0.0
    private var fixCourse = -1.0
    private var onRoute = false
    private var line: List<LatLng> = emptyList()
    private var cum = DoubleArray(1)
    /** Recent fixes while driving with no route: the car rolls along this trail instead of jumping between fixes. */
    private var trail = mutableListOf<LatLng>()
    private var trailCum = doubleArrayOf(0.0)
    /** How far along [trail] the car has rolled. */
    private var trailAlong = 0.0
    /** Seconds between recent fixes, so the car reaches each fix just as the next one comes. */
    private var fixPeriod = 1.0
    private var targetAcross = 600.0
    /** Meters across the screen right now, for things on the map drawn to a size on screen. */
    val across: Double get() = shownAcross
    private var targetPitch = 50.0
    /** 3D, 2D or north up, from the map button. */
    var look = MapLook.TILTED
    /** 0 facing the way you go, 1 north up; eased so a tap turns the map rather than jumping. */
    private var northBlend = 0.0

    /**
     * For the car drawn on screen: how far up toward the middle it has moved (1 in north up), how far it
     * turns (only north up turns it), and how flat it lies (squashed on the tilted map, round in 2D).
     * Read inside drawing lambdas, so each frame only redraws the car.
     */
    var carNorth by mutableFloatStateOf(0f); private set
    var carTurn by mutableFloatStateOf(0f); private set
    var carSquash by mutableFloatStateOf(0.64f); private set

    private var shownAlong: Double? = null
    private var shownCoord: LatLng? = null
    private var shownBearing = 0.0
    private var shownAcross = 600.0
    private var shownPitch = 50.0

    /** Called on every GPS fix while navigating. */
    fun fix(n: Navigator, loc: Fix, across: Double, pitch: Double = 50.0, jump: Boolean) {
        nav = n
        cruising = false
        val p = n.progress
        val poly = n.route.polyline
        if (poly.size != line.size || poly.firstOrNull() != line.firstOrNull() || poly.lastOrNull() != line.lastOrNull()) {
            line = poly
            cum = Geo.cumulative(poly)
            shownAlong = null
        }
        onRoute = p?.let { !it.offRoute && it.offsetMeters < 40 } ?: false
        noteFixTime()
        fixAlong = p?.alongMeters ?: 0.0
        fixCoord = loc.coord
        fixSpeed = if (loc.speed > 0.5) loc.speed else 0.0
        fixCourse = if (loc.courseKnown && loc.speed > 2) loc.course else -1.0
        fixBearing = if (fixCourse >= 0) fixCourse else (p?.routeBearing ?: shownBearing)
        targetAcross = across
        targetPitch = pitch
        if (onRoute) {
            if (trail.isNotEmpty()) { trail.clear(); trailCum = doubleArrayOf(0.0); trailAlong = 0.0 }
        } else {
            updateTrail(reset = jump, from = shownCoord)
        }
        if (jump || shownCoord == null) {
            shownAlong = if (onRoute) fixAlong else null
            shownCoord = if (onRoute) coord(fixAlong) else fixCoord
            shownBearing = fixBearing
            shownAcross = across
            shownPitch = pitch
            northBlend = if (look == MapLook.NORTH) 1.0 else 0.0
        }
        start()
        if (jump) step(0.0)
    }

    /**
     * Called on every GPS fix while driving with no route: the same glide and the same car spot low on
     * the screen as on a trip, so the road ahead fills the view.
     */
    fun cruise(loc: Fix, across: Double, pitch: Double, jump: Boolean) {
        nav = null
        val fresh = !cruising
        if (fresh) { cruising = true; line = emptyList(); cum = DoubleArray(1); shownAlong = null }
        onRoute = false
        noteFixTime()
        fixAlong = 0.0
        fixCoord = loc.coord
        updateTrail(reset = jump || fresh, from = shownCoord)
        fixSpeed = if (loc.speed > 0.5) loc.speed else 0.0
        fixCourse = if (loc.courseKnown && loc.speed > 2) loc.course else -1.0
        fixBearing = if (fixCourse >= 0) fixCourse else shownBearing
        targetAcross = across
        targetPitch = pitch
        if (jump || shownCoord == null) {
            shownCoord = fixCoord
            shownBearing = fixBearing
            shownAcross = across
            shownPitch = pitch
            northBlend = if (look == MapLook.NORTH) 1.0 else 0.0
        }
        start()
        if (jump) step(0.0)
    }

    fun stop() {
        loop?.cancel(); loop = null
        cruising = false
        running = false
        nav = null
        shownAlong = null
        shownCoord = null
        trail.clear(); trailCum = doubleArrayOf(0.0); trailAlong = 0.0
        fixPeriod = 1.0
        fixAt = 0L
        lastFrame = 0
        carOnScreen = false
        clearPuck()
        clearCarPuck()
        puckOnMap = false
        carPuckDrawn = false
        carPuckAt = 0L
        puckPushed = null
    }

    private fun clearPuck() {
        (map?.style?.getSource(PUCK) as? GeoJsonSource)?.setGeoJson(emptyList())
    }

    private fun clearCarPuck() {
        if (carPuckDrawn) (map?.style?.getSource(CAR_PUCK) as? GeoJsonSource)?.setGeoJson(emptyList())
    }

    private fun drawCarPuck(style: Style, coordNow: LatLng, halo: Boolean) {
        val zoom = MapCam.zoomFor(shownAcross, coordNow.lat, 400f) + 0.35
        val mpp = 40_075_016.686 * cos(coordNow.lat * PI / 180) / (512.0 * 2.0.pow(zoom))
        val f = shownBearing * PI / 180
        val fx = sin(f); val fy = cos(f)
        val rx = cos(f); val ry = -sin(f)
        fun vertex(rightPx: Double, forwardPx: Double): LatLng {
            val rightM = rightPx * mpp; val fwdM = forwardPx * mpp
            val east = rx * rightM + fx * fwdM
            val north = ry * rightM + fy * fwdM
            return LatLng(coordNow.lat + north / 111_320.0, coordNow.lng + east / (111_320.0 * max(0.2, cos(coordNow.lat * PI / 180))))
        }
        val arrow = listOf(vertex(0.0, 19.0), vertex(15.0, -14.0), vertex(0.0, -6.0), vertex(-15.0, -14.0))
        val features = ArrayList<Feature>(5)
        if (halo) features += Feature.point(coordNow, mapOf("kind" to "halo"))
        features += Feature.point(coordNow, mapOf("kind" to "ink"))
        features += Feature.point(coordNow, mapOf("kind" to "teal"))
        features += Feature.point(coordNow, mapOf("kind" to "white"))
        features += Feature.polygon(arrow, mapOf("kind" to "arrow"))
        (style.getSource(CAR_PUCK) as? GeoJsonSource)?.setGeoJson(features)
    }

    private fun start() {
        running = true
        if (loop?.isActive == true) return
        launchLoop()
    }

    /** Restarts the loop on the current frame scope, if glide is running and that scope is alive. */
    private fun restartLoop() {
        loop?.cancel()
        launchLoop()
    }

    private fun launchLoop() {
        loop = null
        lastFrame = 0
        if (!running) return
        val scope = frames?.takeIf { it.isActive } ?: return
        loop = scope.launch {
            while (isActive && running) withFrameNanos { doFrame(it) }
        }
    }

    private fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        val dt = if (lastFrame == 0L) 0.0 else min(0.1, (frameTimeNanos - lastFrame) / 1e9)
        lastFrame = frameTimeNanos
        step(dt)
    }

    private fun nanoNow() = elapsedRealtime() * 1_000_000

    /** Notes when this fix came, and how long it was since the last one. */
    private fun noteFixTime() {
        val now = nanoNow()
        if (fixAt != 0L) {
            val d = (now - fixAt) / 1e9
            if (d in 0.15..5.0) fixPeriod = (fixPeriod * 0.7 + d * 0.3).coerceIn(0.3, 3.0)
        }
        fixAt = now
    }

    /** Adds the newest fix to the trail the car rolls along while there is no route. */
    private fun updateTrail(reset: Boolean, from: LatLng? = null) {
        val last = trail.lastOrNull()
        if (reset || last == null || last.distanceTo(fixCoord) > 200) {
            trail.clear()
            if (!reset && from != null && from.distanceTo(fixCoord) in 0.5..200.0) trail.add(from)
            trail.add(fixCoord)
            trailAlong = 0.0
            trailCum = Geo.cumulative(trail)
            return
        }
        if (last.distanceTo(fixCoord) >= 0.8) {
            trail.add(fixCoord)
            trailCum = Geo.cumulative(trail)
            // Drop the oldest part well behind the car, so the trail never grows without end.
            if (trail.size > 240) {
                var cut = 0
                while (cut < trail.size - 2 && trailCum[cut] < trailAlong - 80.0) cut++
                if (cut > 0) {
                    val shift = trailCum[cut]
                    repeat(cut) { trail.removeAt(0) }
                    trailAlong = (trailAlong - shift).coerceAtLeast(0.0)
                    trailCum = Geo.cumulative(trail)
                }
            }
        }
    }

    private fun step(dt: Double) {
        val n = nav; val m = map
        if ((n == null && !cruising) || m == null) { stop(); return }
        val following = n?.following ?: cruiseFollowing()
        val ahead = fixSpeed * min(2.0, max(0.0, (nanoNow() - fixAt) / 1e9))
        val k = if (dt == 0.0) 1.0 else 1 - exp(-dt / 0.35)

        val coordNow: LatLng
        var bearingTarget = fixBearing
        if (onRoute && line.isNotEmpty()) {
            val want = min(fixAlong + ahead, cum.last())
            var along = shownAlong ?: want
            if (abs(want - along) > 150) along = want
            val next = along + (want - along) * k
            along = if (next < along && along - want < 15) along else next
            shownAlong = along
            coordNow = coord(along)
            bearingTarget = roadBearing(along)
        } else {
            shownAlong = null
            // Driving with no route: roll along the trail of fixes at the car's own pace, reaching
            // each fix about when the next one comes. This keeps the car moving steadily between
            // fixes (no stop-start each second) and keeps it on the recorded road, never off it.
            val end = trailCum.lastOrNull() ?: 0.0
            if (trail.size < 2) {
                trailAlong = 0.0
                coordNow = fixCoord
            } else {
                val since = ((nanoNow() - fixAt) / 1e9).coerceAtLeast(0.0)
                val remain = max(0.05, fixPeriod - since + 0.05)
                val gap = (end - trailAlong).coerceAtLeast(0.0)
                if (dt > 0.0) trailAlong += gap * min(1.0, dt / remain)
                trailAlong = trailAlong.coerceIn(0.0, end)
                coordNow = Geo.point(trail, trailAlong, trailCum)
                val a = Geo.point(trail, max(0.0, trailAlong - 5.0), trailCum)
                val b = Geo.point(trail, min(end, trailAlong + 15.0), trailCum)
                bearingTarget = if (a == b) fixBearing else Geo.bearing(a, b)
            }
        }
        shownCoord = coordNow
        var turn = (bearingTarget - shownBearing) % 360
        if (turn > 180) turn -= 360 else if (turn < -180) turn += 360
        shownBearing = (shownBearing + turn * (if (dt == 0.0) 1.0 else 1 - exp(-dt / 0.4)) + 360) % 360
        // Zooming in for a turn takes about a second; easing back out afterwards is gentler.
        val zoomTime = if (targetAcross < shownAcross) 1.0 else 2.0
        shownAcross += (targetAcross - shownAcross) * (if (dt == 0.0) 1.0 else 1 - exp(-dt / zoomTime))
        shownPitch += (targetPitch - shownPitch) * (if (dt == 0.0) 1.0 else 1 - exp(-dt / zoomTime))

        val style = m.style ?: return
        if (following) {
            if (!carOnScreen) carOnScreen = true
            if (puckOnMap) { clearPuck(); puckOnMap = false }
            if (carMapPuck) {
                val now = nanoNow()
                if (!carPuckDrawn || now - carPuckAt > 33_000_000L) {
                    drawCarPuck(style, coordNow, n != null)
                    carPuckDrawn = true; carPuckAt = now
                }
            } else if (carPuckDrawn) {
                clearCarPuck(); carPuckDrawn = false
            }
        } else {
            if (carPuckDrawn) { clearCarPuck(); carPuckDrawn = false }
            if (carOnScreen) carOnScreen = false
            // On the map, moved only now and then: each new spot makes the map fade the arrow in again.
            val now = nanoNow()
            val last = puckPushed
            val turned = abs(((shownBearing - puckPushedBearing + 540) % 360) - 180)
            if (last == null || now - puckPushedAt > 1_000_000_000L || last.distanceTo(coordNow) > 25 || turned > 20) {
                (style.getSource(PUCK) as? GeoJsonSource)?.setGeoJson(Feature.point(coordNow, mapOf("bearing" to shownBearing)))
                puckPushed = coordNow; puckPushedAt = now; puckPushedBearing = shownBearing; puckOnMap = true
            }
        }
        val northTarget = if (look == MapLook.NORTH) 1.0 else 0.0
        northBlend += (northTarget - northBlend) * (if (dt == 0.0) 1.0 else 1 - exp(-dt / 0.3))
        if (abs(northTarget - northBlend) < 0.001) northBlend = northTarget
        if (following) {
            // North up: the map turns to face north and the car moves up to the middle, as the road
            // ahead can be any way round. Otherwise it faces the way you go with the car low down.
            var toNorth = (-shownBearing) % 360
            if (toNorth > 180) toNorth -= 360 else if (toNorth < -180) toNorth += 360
            val heading = (shownBearing + toNorth * northBlend + 360) % 360
            var carAngle = (shownBearing - heading) % 360
            if (carAngle > 180) carAngle -= 360 else if (carAngle < -180) carAngle += 360
            carNorth = northBlend.toFloat()
            carTurn = carAngle.toFloat()
            carSquash = (1 - 0.36 * (shownPitch / 50.0).coerceIn(0.0, 1.0)).toFloat()
            // A pitched camera sees farther than the same zoom flat: zoom in a little to match the iPhone's distance.
            val zoom = MapCam.zoomFor(shownAcross, coordNow.lat, 400f) + 0.35
            m.moveCamera(CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder().target(coordNow).zoom(zoom).tilt(shownPitch).bearing(heading)
                    .let { b -> val p = pads(northBlend); b.padding(p[0], p[1], p[2], p[3]) }.build()))
        }
    }

    private fun coord(along: Double): LatLng = Geo.point(line, along, cum)

    private fun roadBearing(along: Double): Double {
        val a = Geo.point(line, max(0.0, along - 5), cum)
        val b = Geo.point(line, along + 15, cum)
        return if (a == b) shownBearing else Geo.bearing(a, b)
    }

    private fun moved(c: LatLng, meters: Double, bearing: Double): LatLng {
        val r = bearing * PI / 180
        val dLat = meters * cos(r) / 111_320
        val dLng = meters * sin(r) / (111_320 * max(0.2, cos(c.lat * PI / 180)))
        return LatLng(c.lat + dLat, c.lng + dLng)
    }
}
