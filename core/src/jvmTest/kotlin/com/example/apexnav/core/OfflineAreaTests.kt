package com.example.apexnav.core

import kotlin.test.*

class OfflineAreaTests {
    @Test fun roundTrip() {
        val a = OfflineArea("a1", "Springfield", 39.70, -75.20, 39.90, -74.90, 99L, "20261122_124456_pt")
        assertEquals(a, OfflineArea.decode(a.encode()))
        assertNull(OfflineArea.decode("nope".encodeToByteArray()))
        assertNull(OfflineArea.decode(null))
        val g = a.copy(group = "region")
        assertEquals(g, OfflineArea.decode(g.encode()))
        // A piece of a big download remembers the whole box and how many pieces it has.
        val p = g.copy(id = "region-3", parts = 43, whole = listOf(39.70, -75.20, 39.90, -74.90))
        assertEquals(p, OfflineArea.decode(p.encode()))
        assertTrue(a.contains(LatLng(39.80, -75.00)))
        assertFalse(a.contains(LatLng(40.50, -75.00)))
    }

    @Test fun tileCounts() {
        assertEquals(1, OfflineMath.tilesAt(39.70, -75.20, 39.90, -74.90, 0))
        // A town and around: a few hundred street-level tiles, far under the cap.
        val n = OfflineMath.tilesAt(39.70, -75.20, 39.90, -74.90, 14)
        assertTrue(n in 100..600, "$n")
        assertFalse(OfflineMath.tooBig(39.70, -75.20, 39.90, -74.90))
        assertEquals(1, OfflineMath.pieces(39.70, -75.20, 39.90, -74.90).size)
        val big = OfflineMath.pieces(35.0, -10.0, 55.0, 20.0)
        assertTrue(big.size > 1, "${big.size}")
        assertTrue(big.all { OfflineMath.tiles(it[0], it[1], it[2], it[3]) <= OfflineMath.pieceTiles })
        assertTrue(OfflineMath.tooBig(36.0, -10.0, 60.0, 25.0))
        assertEquals("84 MB", OfflineMath.size(84_300_000))
    }

    @Test fun pinning() {
        val json = Json.obj("""{"tiles":["https://tiles.openfreemap.org/planet/20261122_124456_pt/{z}/{x}/{y}.pbf"],"maxzoom":14}""")
        assertEquals("20261122_124456_pt", OfflineMath.issue(json))
        assertNull(OfflineMath.issue(mapOf("tiles" to listOf("https://example.org/{z}/{x}/{y}.pbf"))))
        val style = Json.obj("""{"version":8,"sources":{"ne2_shaded":{"type":"raster","tiles":["x"]},"openmaptiles":{"type":"vector","url":"https://tiles.openfreemap.org/planet"}},"layers":[]}""")!!
        val p = OfflineMath.pinned(style, "20261122_124456_pt")!!
        val src = p["sources"].asMap()!!["openmaptiles"].asMap()!!
        assertEquals(listOf("https://tiles.openfreemap.org/planet/20261122_124456_pt/{z}/{x}/{y}.pbf"), src["tiles"])
        assertNull(src["url"])
        assertNotNull(p["sources"].asMap()!!["ne2_shaded"])
        assertNull(OfflineMath.pinned(mapOf("sources" to mapOf("a" to mapOf("type" to "vector", "url" to "https://example.org"))), "x"))
    }

    @Test fun issueAge() {
        // 22 Nov 2026 is day 20779 since 1970.
        assertEquals(0L, OfflineMath.ageDays("20261122_124456_pt", 20779L * 86_400_000L + 5))
        assertEquals(20L, OfflineMath.ageDays("20261122_124456_pt", 20799L * 86_400_000L))
        assertEquals(0L, OfflineMath.ageDays("19700101_x", 0L))
        assertNull(OfflineMath.ageDays("latest", 0L))
    }
}
