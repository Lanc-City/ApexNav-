package com.example.apexnav.core

import kotlin.test.*

class DiagnosticZipTests {
    @Test fun storedZip() {
        val zip = DiagnosticZip.archive(listOf(DiagnosticZip.Entry("a.txt", "123456789".toByteArray())))
        fun bytes(vararg v: Int) = v.map { it.toByte() }
        assertEquals(bytes(0x50, 0x4b, 0x03, 0x04), zip.take(4))
        assertEquals(bytes(0x26, 0x39, 0xf4, 0xcb), zip.slice(14 until 18))
        assertTrue(zip.toList().windowed(4).any { it == bytes(0x50, 0x4b, 0x01, 0x02) })
        assertEquals(bytes(0x50, 0x4b, 0x05, 0x06), zip.takeLast(22).take(4))
    }
    @Test fun rejectsPaths() {
        assertFails { DiagnosticZip.archive(listOf(DiagnosticZip.Entry("../x", ByteArray(0)))) }
    }
    @Test fun systemUnzipReadsIt() {
        val f = java.io.File.createTempFile("apexnav", ".zip")
        try {
            f.writeBytes(DiagnosticZip.archive(listOf(DiagnosticZip.Entry("diagnostics.txt", "test".toByteArray()),
                DiagnosticZip.Entry("heatmap.webp", byteArrayOf(0, 1, -1)))))
            java.util.zip.ZipFile(f).use { z ->
                assertEquals(2, z.size())
                assertEquals("test", z.getInputStream(z.getEntry("diagnostics.txt")).readBytes().decodeToString())
            }
        } finally { f.delete() }
    }
}

class MapLinksTests {
    private fun target(s: String) = MapLinks.link(s)?.let { MapLinks.parse(it) }
    private fun spot(t: MapLinks.Target?, lat: Double, lng: Double, name: String? = null) {
        val s = t as? MapLinks.Target.Spot ?: fail("not a spot: $t")
        assertEquals(lat, s.at.lat, 0.001); assertEquals(lng, s.at.lng, 0.001)
        if (name != null) assertEquals(name, s.name)
    }

    @Test fun googlePlace() {
        spot(target("https://www.google.com/maps/place/Empire+State+Building/@40.74844,-73.98566,17z/data=!3m1!4b1!4m6!3m5!1s0x89c259a9b3117469:0xd134e199a405a163!8m2!3d40.74844!4d-73.98566!16zL20vMDpybXA"),
            40.7484, -73.9857, "Empire State Building")
        spot(target("https://www.google.com/maps/place/Eiffel+Tower/@48.8584,2.2945,15z"), 48.8584, 2.2945, "Eiffel Tower")
    }
    @Test fun googleQueryAndCoords() {
        spot(target("https://maps.google.com/?q=40.7580,-73.9857"), 40.7580, -73.9857)
        spot(target("https://www.google.com/maps/search/?api=1&query=40.7128,-74.006"), 40.7128, -74.006)
        assertEquals(MapLinks.Target.Search("Corner Market", null), target("https://www.google.com/maps/search/?api=1&query=Corner+Market"))
        spot(target("https://www.google.com/maps/@41.8781,-87.6298,14z"), 41.8781, -87.6298)
    }
    @Test fun shareTextWithShortLink() {
        assertEquals("maps.app.goo.gl", MapLinks.link("Empire State Building\nhttps://maps.app.goo.gl/abcDEF123")?.host)
        assertTrue(MapLinks.looksLikeLink("maps.app.goo.gl/abc"))
        assertFalse(MapLinks.looksLikeLink("pizza near me"))
    }
    @Test fun consentWrapper() {
        val inner = "https://www.google.com/maps/place/X/@40.7,-74.0,17z/data=!3d40.712!4d-74.006"
        val enc = inner.map { if (it.isLetterOrDigit()) "$it" else "%%%02X".format(it.code) }.joinToString("")
        spot(MapLinks.parse(Link("https://consent.google.com/m?continue=$enc")), 40.712, -74.006)
    }
    @Test fun waze() {
        spot(target("https://waze.com/ul?ll=40.7484%2C-73.9857&navigate=yes"), 40.7484, -73.9857)
        spot(target("https://www.waze.com/live-map/directions?to=ll.41.8781%2C-87.6298"), 41.8781, -87.6298)
    }
    @Test fun appleGeoPlain() {
        spot(target("https://maps.apple.com/?ll=40.7128,-74.006&q=Pin"), 40.7128, -74.006, "Pin")
        spot(MapLinks.parse(Link("geo:40.7128,-74.006?q=40.7128,-74.006(Home)")), 40.7128, -74.006, "Home")
        assertEquals(40.7128, MapLinks.coordinates("40.7128, -74.006")!!.lat, 1e-6)
        assertNull(MapLinks.coordinates("10 20"))
    }
    @Test fun geohash() {
        val p = MapLinks.geohash("dr5regw3")!!
        assertEquals(40.7128, p.lat, 0.001); assertEquals(-74.0060, p.lng, 0.001)
    }
}

class PlaceMatchingTests {
    @Test fun nearbyCopiesMatch() {
        val osm = Place("osm", "Perth Airport", LatLng(-31.93908, 115.968171), "osm")
        val google = Place("google", "perth airport", LatLng(-31.93920, 115.9683), "google")
        assertTrue(osm.matchesNearby(google))
    }
    @Test fun differentPlacesStayDistinct() {
        val first = Place("a", "Perth Airport", LatLng(-31.939, 115.968), "osm")
        assertFalse(first.matchesNearby(Place("b", "Airport Cafe", LatLng(-31.939, 115.968), "google")))
        assertFalse(first.matchesNearby(Place("c", "Perth Airport", LatLng(-31.95, 115.97), "google")))
    }
    @Test fun sameIdAfterRename() {
        assertTrue(Place("a", "Old", LatLng(0.0, 0.0), "osm").matchesNearby(Place("a", "New", LatLng(1.0, 1.0), "osm")))
    }
}

class SpeedingTests {
    @Test fun speaksOnceAfterHold() {
        val a = SpeedingAlerts()
        assertFalse(a.update(70.0, 50.0, 0.0))
        assertFalse(a.update(70.0, 50.0, 2.0))
        assertTrue(a.update(70.0, 50.0, 4.5))
        assertFalse(a.update(70.0, 50.0, 30.0))
        assertFalse(a.update(52.0, 50.0, 31.0))
        assertFalse(a.update(45.0, 50.0, 40.0))
        assertFalse(a.update(70.0, 50.0, 50.0))
        assertTrue(a.update(70.0, 50.0, 55.0))
        assertFalse(a.update(70.0, null, 200.0))
    }
}

class SuggestTests {
    @Test fun parse() {
        val place = listOf(listOf("Pier 50 Sushi"), listOf("Pier 50 Sushi", listOf(listOf(0L, 4L))), listOf("226 F St, Davis, CA"),
            null, null, null, null, null, null, null, null, listOf(null, null, 38.5446, -121.7409))
        val query = listOf(listOf("pizza near me"), listOf("pizza near me"))
        val inner = listOf(listOf("pi", listOf(listOf(null, place), listOf(query))))
        val env = Json.write(mapOf("c" to 0L, "d" to ")]}'\n" + Json.write(inner)))
        val body = env + "/*\"\"*/{\"c\":0,\"d\":\"\",\"e\":\"x\"}"
        val r = SuggestParser.parse(body, LatLng(38.5449, -121.7405))
        assertEquals(1, r.places.size)
        assertEquals("Pier 50 Sushi", r.places[0].name)
        assertEquals("226 F St, Davis, CA", r.places[0].address)
        assertEquals(listOf("pizza near me"), r.queries)
    }
    @Test fun closeNameMatchComesFirst() {
        fun place(n: String) = Place(n, n, LatLng(40.75, -73.98), "google")
        val google = listOf("The Grooming Shop", "Oak Village", "Oak Shopping Center", "Corner Books").map(::place)
        assertEquals(listOf("Oak Shopping Center", "Oak Village", "The Grooming Shop", "Corner Books"),
            SuggestParser.closeMatchesFirst(google, "Oak Shopping Center").map { it.name })
        assertEquals("Oak Shopping Center", SuggestParser.closeMatchesFirst(google, "oak shop").first().name)
        assertEquals(google.map { it.name }, SuggestParser.closeMatchesFirst(google, "pharmacy").map { it.name })
        val stores = listOf("Corner Express", "Corner Extra", "City Grocery").map(::place)
        assertEquals(listOf("Corner Express", "Corner Extra", "City Grocery"), SuggestParser.closeMatchesFirst(stores, "corner").map { it.name })
        assertEquals("City Grocery", SuggestParser.closeMatchesFirst(stores, "grocery").first().name)
    }
}

class SurveillanceCameraTests {
    @Test fun genericVsPlateReaders() {
        val json = """{"elements":[{"id":1,"lat":-31.78,"lon":115.97,"tags":{"man_made":"surveillance","operator":"Public Transport Authority","surveillance":"public","camera:direction":"SE"}},{"id":2,"lat":-31.79,"lon":115.98,"tags":{"surveillance:type":"ALPR","manufacturer":"Example"}},{"id":2,"lat":-31.79,"lon":115.98,"tags":{"surveillance:type":"ALPR"}},{"id":3,"lat":-31.8,"lon":115.9,"tags":{"highway":"traffic_signals"}}]}"""
        val items = SurveillanceCameras.parse(json.toByteArray())!!
        assertEquals(2, items.size)
        assertFalse(items[0].isALPR)
        assertEquals("SE", items[0].direction)
        assertTrue(items[1].isALPR)
        assertEquals("Example", items[1].manufacturer)
    }
    @Test fun malformed() { assertNull(SurveillanceCameras.parse("{}".toByteArray())) }
}

class SearchParserTests {
    private fun entry(name: String, lat: Double, lng: Double, status: String?): List<Any?> {
        val node = MutableList<Any?>(210) { null }
        node[11] = name
        node[9] = listOf(null, null, lat, lng)
        node[39] = "$name, 1 Main St, Springfield"
        node[13] = listOf("Pizza restaurant")
        val four = MutableList<Any?>(9) { null }
        four[7] = 4.5; four[8] = 120L
        node[4] = four
        node[10] = "0x1:0x${name.length}"
        if (status != null) {
            val meta = MutableList<Any?>(9) { null }
            meta[4] = listOf(status)
            val day = listOf("Monday", 1L, listOf(2026L, 10L, 19L), listOf(listOf("11 AM–10 PM")))
            node[203] = listOf(listOf(day), meta)
        }
        return listOf(null, node)
    }
    @Test fun parsesListReply() {
        val root = MutableList<Any?>(65) { null }
        root[64] = listOf(entry("Far Pizza", 40.80, -73.98, "Closed · Opens 11 AM"), entry("Near Pizza", 40.7485, -73.9857, "Open · Closes 10 PM"))
        val places = SearchParser.parse(root, LatLng(40.7484, -73.9857))
        assertEquals(listOf("Far Pizza", "Near Pizza"), places.map { it.name })
        val near = places[1]
        assertEquals("1 Main St, Springfield", near.address)
        assertEquals("Pizza restaurant", near.category)
        assertEquals(4.5, near.rating)
        assertEquals(120, near.reviewCount)
        assertEquals(true, near.openNow)
        assertEquals(listOf("Monday: 11 AM–10 PM"), near.hours)
        assertEquals(false, places[0].openNow)
    }
    @Test fun opensIsClosed() {
        assertEquals(false, SearchParser.openNow("Opens 5 AM"))
        assertEquals(true, SearchParser.openNow("Open 24 hours"))
        assertEquals(true, SearchParser.openNow("Closes soon · 9 PM"))
        assertNull(SearchParser.openNow(null))
    }
    @Test fun stripNamePrefix() {
        assertEquals("1451 W Covell Blvd", SearchParser.stripNamePrefix("Safeway, 1451 W Covell Blvd", "Safeway"))
        assertEquals("Safeway Plaza, 1 Rd", SearchParser.stripNamePrefix("Safeway Plaza, 1 Rd", "Safeway"))
    }
    @Test fun xssiGuard() { assertEquals("a", gstr(at(GoogleJSON.parse(")]}'\n[1,[\"a\"]]"), 1, 0))) }
    @Test fun pbTemplate() {
        val pb = SearchPb.build("pizza!", LatLng(1.5, 2.5), 3000.0)
        assertTrue(pb.startsWith("!1spizza!4m8!1m3!1d3000.0!2d2.5!3d1.5!3m2"), pb)
        assertFalse(pb.contains(" ")); assertFalse(pb.contains("\n"))
        assertTrue(pb.endsWith("!69i782!77b1"))
    }
}
