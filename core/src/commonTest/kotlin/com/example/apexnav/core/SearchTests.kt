package com.example.apexnav.core

import kotlin.test.*

class SearchTests {
    private val here = LatLng(40.7128, -74.0060)
    private fun p(id: String, lat: Double, lng: Double, cat: String? = "Supermarket") =
        Place(id, id, LatLng(lat, lng), "osm").also { it.category = cat }

    @Test fun withoutGoogleNearestFirstNoStreets() {
        val far = p("lakeside", 40.85, -73.85)
        val near2 = p("hillcrest", 40.72, -73.99)
        val near1 = p("riverside", 40.713, -74.007)
        val street = p("corner road", 40.712, -74.005, "Street")
        val out = Photon.merge(listOf(near2, street), listOf(far, near1, near2), here, "corner")
        assertEquals(listOf("riverside", "hillcrest", "lakeside"), out.map { it.id })
    }

    @Test fun streetsKeptWhenAskedFor() {
        val street = p("main street", 40.712, -74.005, "Street")
        val shop = p("main street shoes", 40.72, -73.99)
        assertTrue(Photon.merge(listOf(street, shop), emptyList(), here, "main street").any { it.id == "main street" })
    }
}
