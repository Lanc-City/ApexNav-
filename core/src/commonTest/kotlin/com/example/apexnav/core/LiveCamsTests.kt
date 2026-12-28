package com.example.apexnav.core

import kotlin.test.*

class LiveCamsTests {
    @Test fun windy() {
        val json = """
        {"total":2,"webcams":[{"webcamId":1179853135,"title":"Lakeview: Bay","status":"active","lastUpdatedOn":"2026-11-03T13:40:12.000Z",
          "images":{"current":{"icon":"https://i/icon.jpg","thumbnail":"https://i/thumb.jpg","preview":"https://i/preview.jpg"}},
          "location":{"city":"Lakeview","region":"Region","country":"Country","latitude":44.0,"longitude":-110.0},
          "urls":{"detail":"https://www.windy.com/webcams/1179853135"}},
         {"webcamId":2,"title":"Broken","status":"inactive","images":{"current":{"preview":"https://i/p.jpg"}},"location":{"latitude":1,"longitude":1}}]}
        """.trimIndent()
        val cams = assertNotNull(LiveCams.parseWindy(json.toByteArray()))
        assertEquals(1, cams.size)
        assertEquals("windy:1179853135", cams[0].id)
        assertEquals("https://i/preview.jpg", cams[0].imageUrl)
        assertEquals("Webcam · Lakeview", cams[0].detail)
        assertNotNull(cams[0].updatedAtMillis)
        assertTrue(LiveCams.windyOneUrl(cams[0].id)!!.contains("/webcams/api/v3/webcams/1179853135?"))
        assertTrue(LiveCams.windyNearbyUrl(LatLng(44.0, -110.0), 900).contains(",250&"))
    }

    @Test fun alongRouteKeepsOrderAndSpacing() {
        val line = listOf(LatLng(51.0, -1.0), LatLng(51.1, -1.0))
        fun cam(id: String, lat: Double, lng: Double) =
            LiveCam(id, id, location = LatLng(lat, lng), imageUrl = "https://x/$id.jpg")
        val cams = listOf(cam("far", 51.05, -0.9), cam("c", 51.08, -1.0), cam("a", 51.01, -1.0), cam("a2", 51.0105, -1.0005),
            cam("b", 51.04, -1.0))
        assertEquals(listOf("a", "b", "c"), LiveCams.along(cams, line).map { it.cam.id })
    }

    @Test fun alongRouteLeavesOutCamsFarOffOrWhenOff() {
        val line = listOf(LatLng(51.0, -1.0), LatLng(51.1, -1.0))
        fun cam(id: String, lat: Double, lng: Double) =
            LiveCam(id, id, location = LatLng(lat, lng), imageUrl = "https://x/$id.jpg")
        // "town" is about 1.4 km off the road, "hill" about 7 km off.
        val cams = listOf(cam("a", 51.01, -1.0), cam("town", 51.05, -0.98),
            cam("hill", 51.08, -0.9), cam("c", 51.09, -1.0))
        assertEquals(emptyList<String>(), LiveCams.along(cams, line, webcamOffset = 0.0).map { it.cam.id })
        assertEquals(listOf("a", "town", "c"), LiveCams.along(cams, line).map { it.cam.id })
    }

    @Test fun windyRouteAsksCoverTheRoute() {
        // About 11 km: one ask in the middle.
        val short = LiveCams.windyRouteAsks(listOf(LatLng(51.0, -1.0), LatLng(51.1, -1.0)))
        assertEquals(1, short.size)
        assertTrue(short[0].radiusKm >= 6)
        // About 555 km: capped at 8 asks, end to end, each circle wide enough for its stretch.
        val line = listOf(LatLng(50.0, -1.0), LatLng(55.0, -1.0))
        val long = LiveCams.windyRouteAsks(line)
        assertEquals(8, long.size)
        assertEquals(0.0, long.first().from, 0.001)
        assertEquals(Geo.length(line), long.last().to, 1.0)
        for (a in long) {
            assertTrue(a.radiusKm * 1000.0 >= a.center.distanceTo(Geo.point(line, a.from)))
            assertTrue(a.radiusKm <= 250)
        }
        assertTrue(LiveCams.windyRouteAsks(listOf(LatLng(51.0, -1.0))).isEmpty())
    }

    @Test fun windySplitHalvesAFullAsk() {
        val line = listOf(LatLng(50.0, -1.0), LatLng(51.0, -1.0))
        val cum = Geo.cumulative(line)
        val ask = LiveCams.windyRouteAsks(line)[0]
        val halves = LiveCams.windySplit(ask, line, cum)!!
        assertEquals(2, halves.size)
        assertEquals(halves[0].to, halves[1].from, 0.001)
        assertTrue(halves[0].radiusKm < ask.radiusKm)
        // Small enough already: not split again.
        assertNull(LiveCams.windySplit(LiveCams.windyRouteAsk(line, cum, 0.0, 8000.0), line, cum))
    }

    @Test fun windyPlanCarriesOnAfterAnInterruptedLook() {
        val line = listOf(LatLng(50.0, -1.0), LatLng(50.36, -1.0))
        val cum = Geo.cumulative(line)
        val parent = LiveCams.windyRouteAsks(line)[0]
        val asked = ArrayList<LiveCams.WindyAsked>()
        assertEquals(LiveCams.WindyPlan.Fetch, LiveCams.windyPlan(parent, asked, line, cum))
        // Its answer was full; then the look was cut short before the halves were asked.
        asked += LiveCams.WindyAsked(parent.center, parent.radiusKm.toDouble(), parent.radiusKm * 0.8)
        // Shown again: the full answer sends its halves on instead of counting as done.
        val plan = LiveCams.windyPlan(parent, asked, line, cum)
        assertTrue(plan is LiveCams.WindyPlan.Closer)
        val halves = (plan as LiveCams.WindyPlan.Closer).asks
        assertEquals(2, halves.size)
        assertEquals(LiveCams.WindyPlan.Fetch, LiveCams.windyPlan(halves[0], asked, line, cum))
        // Once a half has its own answer with room to spare, it's done.
        asked += LiveCams.WindyAsked(halves[0].center, halves[0].radiusKm.toDouble(), 0.0)
        assertEquals(LiveCams.WindyPlan.Skip, LiveCams.windyPlan(halves[0], asked, line, cum))
        assertEquals(LiveCams.WindyPlan.Fetch, LiveCams.windyPlan(halves[1], asked, line, cum))
    }

    @Test fun windyPlanAsksASmallStretchAWiderFullAnswerCovered() {
        // An 8 km route inside a full 15 km map answer: too small to split, so it's asked once itself.
        val line = listOf(LatLng(51.0, -1.0), LatLng(51.072, -1.0))
        val cum = Geo.cumulative(line)
        val ask = LiveCams.windyRouteAsks(line)[0]
        val asked = arrayListOf(LiveCams.WindyAsked(ask.center, 15.0, 8.0))
        assertNull(LiveCams.windySplit(ask, line, cum))
        assertEquals(LiveCams.WindyPlan.Fetch, LiveCams.windyPlan(ask, asked, line, cum))
        // Then not again, even though its own answer was full too.
        asked += LiveCams.WindyAsked(ask.center, ask.radiusKm.toDouble(), ask.radiusKm * 0.8)
        assertEquals(LiveCams.WindyPlan.Skip, LiveCams.windyPlan(ask, asked, line, cum))
        // A reroute 50 m over makes nearly the same circle: not asked again.
        val shifted = line.map { LatLng(it.lat, it.lng + 0.0007) }
        val again = LiveCams.windyRouteAsks(shifted)[0]
        assertTrue(again.center.distanceTo(ask.center) > 30)
        assertEquals(LiveCams.WindyPlan.Skip, LiveCams.windyPlan(again, asked, shifted, Geo.cumulative(shifted)))
        // Nor when the earlier answer had room to spare.
        assertEquals(LiveCams.WindyPlan.Skip, LiveCams.windyPlan(again, listOf(LiveCams.WindyAsked(ask.center, ask.radiusKm.toDouble(), 0.0)),
            shifted, Geo.cumulative(shifted)))
    }

    @Test fun alongRouteFindsWebcamsFarNorth() {
        // Shetland, 60.5°N: a webcam 2.4 km east of a road running north.
        val line = listOf(LatLng(60.4, -1.2), LatLng(60.6, -1.2))
        val east = -1.2 + 2400 / (111_320 * kotlin.math.cos(60.5 * Math.PI / 180))
        val cams = listOf(LiveCam("w", "w", location = LatLng(60.5, east), imageUrl = "https://x/w.jpg"))
        assertEquals(listOf("w"), LiveCams.along(cams, line).map { it.cam.id })
    }
}
