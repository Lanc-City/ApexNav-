package com.example.apexnav

import com.example.apexnav.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.apexnav.map.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp

/**
 * Screenshot runs only (the build starts ApexNav with an extra "demo" saying which screen): puts
 * the app in a known state so the build's emulator can take a picture of each screen.
 */
object DemoScript {
    var step: String? = null; private set
    /** The map drawer, for the made-up Waze reports. */
    var apexnav: ApexNavMap? = null
    val active get() = step != null

    fun start(model: AppModel, s: String) {
        step = s
        Voice.silent = true
        // A drive left over from the last screenshot run isn't one to offer again.
        model.dismissResume()
        val st = AppSettings
        // Past the first-launch pages, unless that's what's being checked.
        if (s != "welcome" && s != "wazeintro") { st.welcomed = true; st.wazeAsked = true }
        // Settings stay between runs: only the trains step has its layers on.
        if (s != "rail") { st.terrain = false; st.transitLines = false }
        // The map button's choice and the zoom setting are kept too: start each shot from the usual view.
        st.driveLook = MapLook.TILTED
        st.mapZoom = if (s == "closer") MapZoom.CLOSER else if (s == "wider") MapZoom.WIDER else MapZoom.NORMAL
        model.scope.launch { run(model, s) }
    }

    private fun center(model: AppModel, lat: Double, lng: Double, zoom: Double, bearing: Double = 0.0) {
        apexnav?.keepCamera()
        model.map?.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder()
            .target(LatLng(lat, lng)).zoom(zoom).bearing(bearing).build()))
    }

    private val home get() = Place("demo-home", "Home", LatLng(40.7580, -73.9855), "demo", address = "Home")
    private val pub get() = Place("demo-pub", "The Corner Table Restaurant and Rooms by the River", LatLng(40.7484, -73.9857), "demo",
        address = "123 Long Address Road, Somewhere Quite Far Away, Fairview")

    /** Moves the car along the drive's current route (a new one after a reroute) at town speed. */
    private suspend fun drive(model: AppModel, leaveAt: Double?, speed0: Double = 14.0, maxSeconds: Int = 900, realistic: Boolean = false) {
        var pos = LocationService.last?.coord ?: return
        LocationService.simulating = true
        var off = 0
        var offBearing = 0.0
        var speed = if (realistic) 3.0 else speed0
        for (t in 0 until maxSeconds) {
            val nav = model.nav ?: break
            if (nav.arrived) break
            val line = nav.route.polyline
            if (line.size < 2) break
            val cum = Geo.cumulative(line)
            val total = cum.last()
            val along = Geo.project(pos, line, cum).along
            if (realistic) {
                // Speed up at about 2 m/s² and slow down as the road asks.
                val want = targetSpeed(nav, along, speed0)
                speed = if (want > speed) kotlin.math.min(want, speed + 2.0) else kotlin.math.max(want, speed - 3.0)
            }
            if (leaveAt != null && off == 0 && along / total > leaveAt) {
                off = 1
                val ahead = Geo.point(line, kotlin.math.min(along + 30, total), cum)
                offBearing = (Geo.bearing(pos, ahead) + 90) % 360
            }
            val next = if (off in 1..20) {
                off++
                val r = toRadians(offBearing)
                LatLng(pos.lat + speed * kotlin.math.cos(r) / 110_540, pos.lng + speed * kotlin.math.sin(r) / (111_320 * kotlin.math.cos(toRadians(pos.lat))))
            } else Geo.point(line, kotlin.math.min(along + speed, total), cum)
            val course = Geo.bearing(pos, next)
            pos = next
            LocationService.inject(Fix(pos.lat, pos.lng, 5.0, speed, course, 0.0, nowMillis()))
            delay(1000)
        }
        klog("ApexNavTrace", "test drive over: ${if (model.nav == null) "arrived" else "still driving"}")
    }

    /**
     * Long test drives for a bug hunt ("-demo long:i95"): the car starts at a real spot and drives the
     * whole route in real time, at the road's speed limit, slowing for turns and roundabouts, with
     * everything ApexNav shows and would say written to the log ("ApexNavTrace").
     * Flags after the name: ":off" leaves the route halfway (rerouting), ":km" kilometers, ":waze" road
     * alerts on, ":dark" dark theme, ":sat" satellite map, ":flat" the same speed the whole way,
     * ":fast" about 15% over the limit (to see the camera warnings turn red).
     */
    private class TestDrive(val start: LatLng, val to: Place, val mode: TravelMode = TravelMode.DRIVE)

    private val longDrives = mapOf(
        // New York to Philadelphia: city streets, highway junctions, merges.
        "i95" to TestDrive(LatLng(40.7128, -74.0060), Place("demo-phl", "Philadelphia", LatLng(39.9526, -75.1652), "demo")),
        // Midtown to the hospital: roundabouts, traffic lights, close turns.
        "town" to TestDrive(LatLng(40.7580, -73.9855), Place("demo-hospital", "Metro Hospital", LatLng(40.7900, -73.9525), "demo")),
        // New York to the shore, ending in one-way streets.
        "shore" to TestDrive(LatLng(40.7128, -74.0060), Place("demo-shore", "Harbor Terminal", LatLng(40.5780, -74.0700), "demo")),
        // New York to Harrisburg on the highway.
        "west" to TestDrive(LatLng(40.7128, -74.0060), Place("demo-harrisburg", "Harrisburg", LatLng(40.2732, -76.8867), "demo")),
        // Boston to Providence on the highway.
        "north" to TestDrive(LatLng(42.3601, -71.0589), Place("demo-providence", "Providence", LatLng(41.8240, -71.4128), "demo")),
        // New York to White Plains on local roads: roundabouts, villages, speed limit changes.
        "aroads" to TestDrive(LatLng(40.7580, -73.9855), Place("demo-whiteplains", "White Plains", LatLng(41.0340, -73.7629), "demo")),
        // New York into the city center across the bridge: many lanes.
        "city" to TestDrive(LatLng(40.7128, -74.0060), Place("demo-bridge", "Brooklyn Bridge", LatLng(40.7061, -73.9969), "demo")),
        // Midtown to the arena.
        "midtown" to TestDrive(LatLng(40.7580, -73.9855), Place("demo-arena", "Metro Arena", LatLng(40.6828, -73.9754), "demo")),
        // Over the bridge into the neighbourhood beyond.
        "bridge" to TestDrive(LatLng(40.6413, -73.7781), Place("demo-bayridge", "Bay Ridge", LatLng(40.6265, -74.0288), "demo")),
        // Up the avenue through town.
        "uptown" to TestDrive(LatLng(40.7128, -74.0060), Place("demo-uptown", "Uptown", LatLng(40.8075, -73.9626), "demo")),
        // On foot across town: Central station to the park.
        "walk" to TestDrive(LatLng(40.7527, -73.9772), Place("demo-park", "Bryant Park", LatLng(40.7536, -73.9832), "demo"), TravelMode.WALK),
        // By bike: across the bridge to the waterfront.
        "bike" to TestDrive(LatLng(40.7128, -74.0060), Place("demo-dumbo", "DUMBO", LatLng(40.7033, -73.9881), "demo"), TravelMode.BIKE),
    )

    private suspend fun longDrive(model: AppModel, what: String) {
        val name = what.substringBefore(":")
        val flags = what.split(":").drop(1).toSet()
        val d = longDrives[name] ?: run { klog("ApexNavTrace", "no test drive called $name"); return }
        val st = AppSettings
        st.units = if ("km" in flags) UnitsMode.METRIC else UnitsMode.IMPERIAL
        st.theme = if ("dark" in flags) ThemeMode.DARK else ThemeMode.LIGHT
        st.satellite = "sat" in flags
        st.waze = "waze" in flags
        limitShare = if ("fast" in flags) 1.15 else 0.95
        LocationService.simulating = true
        LocationService.inject(Fix(d.start.lat, d.start.lng, 5.0, 0.0, 0.0, 0.0, nowMillis()))
        center(model, d.start.lat, d.start.lng, 15.0)
        delay(3000)
        model.select(d.to); delay(2000)
        model.openDirections(d.to)
        delay(1000)
        if (d.mode != TravelMode.DRIVE) model.setMode(d.mode)
        for (i in 0 until 60) { if (model.directions?.route != null) break; delay(1000) }
        val r = model.directions?.route
        klog("ApexNavTrace", "test drive $what (${d.mode}): ${r?.let { "${(it.distanceMeters / 1000).toInt()} km, ${(it.durationSeconds / 60).toInt()} min, ${it.maneuvers.size} steps" } ?: "no route: ${model.directions?.errors}"}")
        if (r == null) return
        delay(2000)
        model.startNavigation(); delay(3000)
        val t0 = nowMillis()
        val average = r.distanceMeters / r.durationSeconds
        val flat = when (d.mode) { TravelMode.WALK -> 1.4; TravelMode.BIKE -> 5.0; TravelMode.DRIVE -> (average * 1.05).coerceIn(8.0, 31.0) }
        drive(model, if ("off" in flags) 0.5 else null, speed0 = flat, maxSeconds = 5 * 3600,
            realistic = d.mode == TravelMode.DRIVE && "flat" !in flags)
        klog("ApexNavTrace", "test drive $what took ${(nowMillis() - t0) / 60_000} min")
    }

    /** How fast a careful driver goes here: the limit (or the route's average), slower into turns and roundabouts. */
    private var limitShare = 0.95
    private fun targetSpeed(nav: Navigator, along: Double, fallback: Double): Double {
        val limit = nav.route.speedLimit(along)?.let { it / 3.6 * limitShare } ?: fallback
        val next = nav.route.maneuvers.firstOrNull { !it.silent && it.alongMeters > along }
        val toTurn = next?.let { it.alongMeters - along } ?: Double.MAX_VALUE
        val slowFor = when (next?.type) {
            ManeuverType.ROUNDABOUT -> 6.0
            ManeuverType.TURN_LEFT, ManeuverType.TURN_RIGHT, ManeuverType.SHARP_LEFT, ManeuverType.SHARP_RIGHT, ManeuverType.UTURN -> 5.0
            ManeuverType.SLIGHT_LEFT, ManeuverType.SLIGHT_RIGHT -> 10.0
            ManeuverType.RAMP_LEFT, ManeuverType.RAMP_RIGHT, ManeuverType.FORK_LEFT, ManeuverType.FORK_RIGHT -> 20.0
            else -> null
        }
        // Braking gently (about 1.5 m/s²) so the slow-down starts in good time.
        val brake = slowFor?.let { kotlin.math.sqrt(it * it + 2 * 1.5 * kotlin.math.max(0.0, toTurn - 15)) } ?: Double.MAX_VALUE
        return kotlin.math.min(limit, brake).coerceIn(3.0, 33.0)
    }

    /** Made-up Waze reports around Fairview, so the badges and the heat map show even if Waze turns the build away. */
    private fun demoWaze(): List<WazeAlert> {
        val c = LatLng(40.7580, -73.9855)
        var seed = 7UL
        fun rnd(): Double { seed = seed * 6364136223846793005UL + 1442695040888963407UL; return (seed shr 11).toDouble() / (1UL shl 53).toDouble() }
        val list = mutableListOf<WazeAlert>()
        val now = nowMillis()
        for (i in 0 until 60) {
            // Most police around two hot spots, a few anywhere.
            val spot = when (i % 3) { 0 -> LatLng(40.7620, -74.0050); 1 -> LatLng(40.7480, -73.9700); else -> c }
            list += WazeAlert("demo-p$i", WazeAlert.Kind.POLICE, location = LatLng(spot.lat + (rnd() - 0.5) * 0.012, spot.lng + (rnd() - 0.5) * 0.02),
                reportedAtMillis = now - (rnd() * 7_200_000).toLong())
        }
        WazeAlert.Kind.entries.forEachIndexed { i, k ->
            if (k != WazeAlert.Kind.POLICE) list += WazeAlert("demo-k$i", k, location = LatLng(c.lat + (i - 3) * 0.004, c.lng + 0.01 * (if (i % 2 == 0) 1 else -1)))
        }
        return list
    }

    private suspend fun run(model: AppModel, step: String) {
        val st = AppSettings
        delay(6000)
        if (step.startsWith("long:")) { longDrive(model, step.removePrefix("long:")); return }
        when (step) {
            "browse", "icons" -> return
            "browse3d", "browse2d" -> {
                // Off a route: the map button follows you in 3D (one tap) or 2D (two taps).
                model.cycleBrowseLook()
                if (step == "browse2d") { delay(2000); model.cycleBrowseLook() }
                return
            }
            "mapsettings" -> { model.tab = AppTab.SETTINGS; return }
            "puckflat", "puckpitch" -> {
                // The car arrow alone on the map, to check it draws the same flat and tilted.
                val m = model.map ?: return
                val at = LatLng(40.7580, -73.9855)
                apexnav?.keepCamera()
                m.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder()
                    .target(at).zoom(17.0).tilt(if (step == "puckpitch") 50.0 else 0.0).bearing(30.0).build()))
                val style = m.style ?: return
                (style.getSource(NavGlide.PUCK) as? GeoJsonSource)?.setGeoJson(Feature.point(at, mapOf("bearing" to 30.0)))
                return
            }
            "welcome" -> { st.welcomed = false; return }
            "wazeintro" -> { st.welcomed = true; st.noGoogle = false; st.wazeAsked = false; return }
            "layers" -> { model.showLayers = true; return }
            "resume" -> {
                // As if the app had closed halfway to Boston: the card offering to carry on.
                model.resumeOffer = SavedTrip(Place("demo-boston", "Boston Common", LatLng(42.3550, -71.0656), "demo"), emptyList(), 0,
                    nowMillis())
                return
            }
            "pickhome" -> { model.picking = PickKind.HOME; return }
            // Choosing an area for an offline map, over Fairview.
            "offlinepick" -> { delay(3000); center(model, 40.7580, -73.9855, 10.5); OfflineMaps.picking = true; return }
            // The saved drives list, with two made-up trips.
            "drives" -> {
                val now = nowMillis()
                if (DriveLog.all.isEmpty()) {
                    DriveLog.add(Drive(now - 5_400_000, now - 3_600_000, 28_400.0, "Home", 0, 3, 0, 240, true))
                    DriveLog.add(Drive(now - 90_000_000, now - 88_900_000, 9_700.0, "The Corner Table", 0, 1, 0, 95, true))
                }
                model.tab = AppTab.SAVED; model.showDrives = true; return
            }
            "settings", "wazesettings", "diagnostics", "offlinesettings" -> { if (step == "wazesettings") st.waze = true; model.tab = AppTab.SETTINGS; return }
            "transit" -> {
                // New York to Boston: trains.
                val to = Place("demo-southstation", "Boston South Station", LatLng(42.3523, -71.0552), "demo")
                model.select(to); delay(2000)
                model.openDirections(to)
                model.showTransit()
                return
            }
            "cameras" -> { center(model, 48.137, 11.575, 12.5); return }
            "livecams", "livecamcard" -> {
                // Scenic webcams around Lake Tahoe; then one opened, as if tapped.
                center(model, 39.0968, -120.0324, 10.5)
                LiveCamStore.loadWindy(LatLng(39.0968, -120.0324), 120.0)
                if (step == "livecams") return
                repeat(40) { if (LiveCamStore.webcams.isEmpty()) delay(1000) }
                val here = LatLng(39.0968, -120.0324)
                LiveCamStore.webcams.minByOrNull { it.location.distanceTo(here) }?.let { model.liveCamRoute = emptyList(); model.liveCam = it }
                return
            }
            "livecamroute", "livecamroutecard" -> {
                // New York to JFK: the webcams on the way, before pressing Go.
                st.units = UnitsMode.IMPERIAL
                val to = Place("demo-jfk", "JFK Airport", LatLng(40.6413, -73.7781), "demo")
                model.select(to); delay(2000)
                model.openDirections(to)
                model.detent = SheetDetent.FULL
                if (step == "livecamroute") return
                delay(25_000)
                model.directions?.route?.let { route ->
                    val cams = LiveCams.along(LiveCamStore.webcams, route.polyline).map { it.cam }
                    model.liveCamRoute = cams
                    model.liveCam = cams.getOrNull(1) ?: cams.firstOrNull()
                }
                return
            }
            "rail" -> {
                // New York with the train and subway lines and hill shading on.
                st.transitLines = true; st.terrain = true
                center(model, 40.7128, -74.0060, 12.6); return
            }
            "wazedemo", "wazetap" -> {
                st.waze = true; st.wazeOnMap = true
                st.wazeKinds = WazeAlert.Kind.entries.toSet(); st.wazeMaxAge = 0
                val list = demoWaze()
                center(model, 40.7580, -73.9855, 13.6)
                delay(2000)
                apexnav?.showDemoWaze(list)
                if (step == "wazetap") {
                    delay(1000)
                    model.wazeInfo = list[list.size - 6].copy(subtype = "ACCIDENT_MAJOR", street = "Broadway", thumbsUp = 4, reliability = 9,
                        reportedAtMillis = nowMillis() - 18 * 60_000)
                }
                return
            }
            "longname", "longdir" -> {
                // A place with a very long name, its sheet and then directions to it.
                val p = pub.copy(category = "Grill and restaurant")
                model.select(p)
                if (step == "longdir") { delay(2000); model.openDirections(p) }
                return
            }
            "searchfocus" -> {
                // The search box open with home set.
                st.waze = true; st.home = home; return
            }
            "routechoice", "routepick" -> {
                // New York to JFK: several ways to go (highway, local streets...), to check the route screen
                // shows the picked one in teal and the others grey; "routepick" then picks the second one.
                val to = Place("demo-jfk", "JFK Airport", LatLng(40.6413, -73.7781), "demo")
                model.select(to); delay(2000)
                model.openDirections(to)
                for (i in 0 until 40) { if ((model.directions?.current?.size ?: 0) > 1) break; delay(1000) }
                if (step == "routepick" && (model.directions?.current?.size ?: 0) > 1) { delay(2000); model.selectRoute(1) }
                return
            }
            "locationoff" -> return
            "cruise" -> {
                // Driving with no route: along Broadway in Lower Manhattan at about 38 mph,
                // so the driving view starts by itself and the car glides low on the screen.
                AppSettings.autoDrive = true
                val road = listOf(LatLng(40.72924, -73.99197), LatLng(40.72975, -73.99154), LatLng(40.72999, -73.99118), LatLng(40.73018, -73.99096), LatLng(40.73064, -73.99063), LatLng(40.73118, -73.99192), LatLng(40.73018, -73.99276), LatLng(40.72298, -73.99885), LatLng(40.71524, -74.00542), LatLng(40.71305, -74.00723), LatLng(40.71148, -74.00858), LatLng(40.71139, -74.00866), LatLng(40.71135, -74.00875), LatLng(40.71097, -74.00906), LatLng(40.71085, -74.00913), LatLng(40.70927, -74.01049), LatLng(40.70580, -74.01336), LatLng(40.70566, -74.01334), LatLng(40.70546, -74.01336), LatLng(40.70532, -74.01335), LatLng(40.70483, -74.01332))
                val cum = Geo.cumulative(road)
                LocationService.simulating = true
                var along = 0.0
                while (along < cum.last() - 20) {
                    val here = Geo.point(road, along, cum)
                    val course = Geo.bearing(here, Geo.point(road, along + 15, cum))
                    LocationService.inject(Fix(here.lat, here.lng, 5.0, 17.0, course, 0.0, nowMillis()))
                    along += 17.0
                    delay(1000)
                }
                return
            }
            "drive", "drivewrong" -> {
                // A test drive: Fairview to the arena, the car moved along the route
                // second by second; "drivewrong" leaves the route halfway to check it finds a new one.
                val to = Place("demo-arena", "Metro Arena", LatLng(40.6828, -73.9754), "demo")
                model.select(to); delay(2000)
                model.openDirections(to); delay(10000)
                model.startNavigation(); delay(3000)
                drive(model, if (step == "drivewrong") 0.45 else null)
                return
            }
            "wazelink" -> { model.search("https://waze.com/ul?ll=40.7484%2C-73.9857&navigate=yes"); return }
            "googlelink" -> {
                model.search("Empire State Building https://www.google.com/maps/place/Empire+State+Building/@40.74844,-73.98566,17z/data=!3m1!4b1!4m6!3m5!1s0x89c259a9b3117469:0xd134e199a405a163!8m2!3d40.74844!4d-73.98566!16zL20vMDpybXA")
                return
            }
            "mine" -> {
                // Home, work and a parked car around Fairview, as icons on the map.
                st.home = home
                st.work = Place("demo-work", "The Arcade", LatLng(40.7484, -73.9857), "demo")
                st.parking = Place("parking:demo", "Parked car", LatLng(40.7500, -73.9880), "osm", category = "Parked at 9:41 AM")
                center(model, 40.7500, -73.9880, 14.2, bearing = 35.0); return
            }
            "board" -> { model.select(Place("demo-grandcentral", "Grand Central Terminal", LatLng(40.7527, -73.9772), "demo", category = "Train station")); return }
            "streetview" -> {
                // A fixed place in the town center, so every run looks the same way.
                val hall = Place("demo-library", "Public Library", LatLng(40.7532, -73.9822), "demo", category = "Library")
                model.select(hall)
                // What Google sends back for the pictures, for the build's log.
                val pano = StreetView.find(hall.location)
                if (pano == null) { klog("ApexNavTrace", "street view: no panorama"); return }
                val thumb = Http.getOrNull(StreetView.thumbnailUrl(pano, 0.0))
                val tile = Http.getOrNull(StreetView.tileUrl(pano, 0, 0, 1))
                klog("ApexNavTrace", "street view: pano ${pano.id} thumbnail ${thumb?.code} ${thumb?.body?.size} bytes ${thumb?.headers?.get("content-type")}; tile ${tile?.code} ${tile?.body?.size} bytes")
                return
            }
            "wazemap" -> {
                st.waze = true; st.wazeOnMap = true
                st.wazeKinds = WazeAlert.Kind.entries.toSet()
                center(model, 40.7580, -73.9855, 12.3)
                delay(22000)
                klog("ApexNavTrace", "waze after 28 s: ${Waze.lastStatus?.summary ?: "no answer yet"}; ${WazeWeb.note}")
                return
            }
            "saved" -> {
                st.saved = listOf(
                    Place("demo-pub", "The Corner Table Restaurant and Rooms by the River", LatLng(40.7484, -73.9857), "demo",
                        category = "Restaurant", address = "123 Long Address Road, Somewhere Quite Far Away, Fairview"),
                    Place("demo-cafe", "Corner Coffee", LatLng(40.7480, -73.9860), "demo"))
                st.home = Place("demo-home", "Home", LatLng(40.7580, -73.9855), "demo", address = "Home")
                model.tab = AppTab.SAVED; return
            }
            "roundabout", "nextlimit", "flat", "northup", "closer", "wider" -> {
                st.units = UnitsMode.IMPERIAL
                // The 2D, north-up and zoom views only need a drive going: a short one starts quicker.
                val to = if (step in setOf("flat", "northup", "closer", "wider")) Place("demo-whiteplains", "White Plains", LatLng(41.0340, -73.7629), "demo")
                    else Place("demo-boston", "Boston", LatLng(42.3601, -71.0589), "demo")
                model.select(to); delay(2000)
                model.openDirections(to)
                // A long drive's route can take a while: wait for it rather than a fixed time.
                for (i in 0 until 40) { if (model.directions?.route != null) break; delay(1000) }
                delay(1000)
                model.startNavigation(); delay(5000)
                if (step == "roundabout") model.nav?.showDemoRoundabout()
                if (step == "roundabout") model.nav?.showDemoAlerts()
                // A 30 coming up in a 60, the 2D and north-up views, and the zoom setting.
                if (step == "nextlimit") model.nav?.showDemoLimitDrop()
                if (step in setOf("flat", "northup", "closer", "wider")) model.nav?.showDemoSpeed(96.6, 57.0)
                if (step == "flat") model.cycleDriveLook()
                if (step == "northup") { model.cycleDriveLook(); model.cycleDriveLook() }
                return
            }
        }
        model.search("restaurants", title = "Restaurants")
        delay(8000)
        if (step == "search") return
        if (step == "listscroll") { model.detent = SheetDetent.FULL; return }
        val first = model.visibleResults.firstOrNull() ?: return
        model.select(first)
        delay(5000)
        if (step == "place") return
        model.openDirections(first)
        if (step == "stops") model.visibleResults.drop(1).firstOrNull()?.let { model.addStop(it) }
        delay(8000)
        if (step == "directions" || step == "stops") return
        if (step == "addstop") { model.addingStop = true; return }
        if (step !in setOf("nav", "camalert", "wazealert", "trafficalert", "allalerts", "faster")) return
        model.startNavigation()
        delay(4000)
        when (step) {
            "camalert" -> model.nav?.showDemoAlerts()
            "wazealert" -> model.nav?.showDemoWaze()
            "trafficalert" -> model.nav?.showDemoTraffic()
            "faster" -> model.nav?.showDemoFaster()
            "allalerts" -> { model.nav?.showDemoAlerts(); model.nav?.showDemoWaze() }
        }
    }
}

/** Screenshot runs only: the map's own pictures on plain backgrounds, to check they draw right. */
@androidx.compose.runtime.Composable
fun DemoIcons() {
    val pics = listOf(MapIcons.puck(false), MapIcons.puck(true), MapIcons.waze(WazeAlert.Kind.POLICE))
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
        for (bg in listOf(androidx.compose.ui.graphics.Color(0xFFF2F0EC), androidx.compose.ui.graphics.Color(0xFF1E293B))) {
            androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.weight(1f).fillMaxWidth().background(bg)) {
                pics.forEach { androidx.compose.foundation.Image(it, null, androidx.compose.ui.Modifier.size(96.dp)) }
            }
        }
    }
}
