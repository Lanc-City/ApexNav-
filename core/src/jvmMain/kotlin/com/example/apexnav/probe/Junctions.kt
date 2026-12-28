package com.example.apexnav.probe

import com.example.apexnav.core.LatLng

/** The drives the junction checks use: tricky junctions and highway ramps. */
object Junctions {
    val set1 = listOf(
        Triple("Fifth Avenue and 42nd Street, New York", LatLng(40.7536, -73.9832), LatLng(40.7545, -73.9840)),
        Triple("I-95 to I-80 at Fort Lee", LatLng(40.8500, -73.9700), LatLng(40.8300, -74.0000)),
        Triple("Columbus Circle, New York", LatLng(40.7681, -73.9819), LatLng(40.7650, -73.9800)),
        Triple("I-278 to I-495 at Long Island City", LatLng(40.7400, -73.9500), LatLng(40.7300, -73.9200)),
        Triple("Holland Tunnel approach, Jersey City", LatLng(40.7200, -74.0400), LatLng(40.7100, -74.0500)),
        Triple("Brooklyn Bridge to Manhattan", LatLng(40.7061, -73.9969), LatLng(40.7128, -74.0060)),
        Triple("George Washington Bridge to I-95", LatLng(40.8510, -73.9520), LatLng(40.8600, -73.9700)),
        Triple("I-678 to I-495 at Queens", LatLng(40.7500, -73.8500), LatLng(40.7400, -73.8200)),
        Triple("I-95 to I-287 at Rye", LatLng(41.0100, -73.6800), LatLng(41.0300, -73.7100)),
        Triple("Massachusetts Turnpike to I-90", LatLng(42.3500, -71.1000), LatLng(42.3400, -71.0800)),
        Triple("I-90 to I-93 in Boston", LatLng(42.3400, -71.0600), LatLng(42.3300, -71.0500)),
        Triple("Market Street and Van Ness, San Francisco", LatLng(37.7750, -122.4194), LatLng(37.7850, -122.4250)),
        Triple("US 101 to I-280, San Francisco", LatLng(37.7400, -122.4000), LatLng(37.7300, -122.4100)),
        Triple("Santa Monica Freeway to I-405", LatLng(34.0300, -118.4500), LatLng(34.0200, -118.4300)),
        Triple("US 101 to I-110, Los Angeles", LatLng(34.0500, -118.2500), LatLng(34.0400, -118.2400)),
        Triple("Chicago Loop, Wacker and Michigan", LatLng(41.8850, -87.6350), LatLng(41.8800, -87.6300)),
        Triple("I-90 to I-94, Chicago", LatLng(41.8700, -87.6500), LatLng(41.8600, -87.6700)),
        Triple("I-35 to US 290, Austin", LatLng(30.2700, -97.7300), LatLng(30.2800, -97.7200)),
        Triple("I-95 to I-395, Washington", LatLng(38.8800, -77.0200), LatLng(38.8700, -77.0100)),
        Triple("US 50 to I-66, Arlington", LatLng(38.8700, -77.1000), LatLng(38.8800, -77.1100)),
    )

    /** A second batch for `TURNSET=2 probe turns`: more interchanges and city roundabouts. */
    val set2 = listOf(
        Triple("I-405 to US 101, Los Angeles", LatLng(34.0600, -118.4400), LatLng(34.0500, -118.4000)),
        Triple("I-5 to I-10, Los Angeles", LatLng(34.0500, -118.2300), LatLng(34.0400, -118.2600)),
        Triple("I-95 to I-76, Philadelphia", LatLng(39.9300, -75.1900), LatLng(39.9500, -75.1700)),
        Triple("I-90 to I-93, Boston", LatLng(42.3500, -71.0600), LatLng(42.3600, -71.0400)),
        Triple("I-25 to I-70, Denver", LatLng(39.7500, -105.0000), LatLng(39.7400, -104.9800)),
        Triple("I-35 to I-30, Dallas", LatLng(32.7900, -96.8200), LatLng(32.7800, -96.8000)),
        Triple("I-10 to I-45, Houston", LatLng(29.7600, -95.3600), LatLng(29.7500, -95.3400)),
        Triple("I-95 to I-595, Fort Lauderdale", LatLng(26.1000, -80.1400), LatLng(26.0900, -80.1200)),
        Triple("I-75 to I-85, Atlanta", LatLng(33.7700, -84.3900), LatLng(33.7600, -84.3700)),
        Triple("US 101 to I-80, San Francisco", LatLng(37.7700, -122.4000), LatLng(37.7800, -122.3900)),
        Triple("I-5 to I-84, Portland", LatLng(45.5300, -122.6700), LatLng(45.5200, -122.6500)),
        Triple("I-90 to I-5, Seattle", LatLng(47.6000, -122.3300), LatLng(47.5900, -122.3100)),
    )

    val ramps = listOf(
        Triple("New Jersey Turnpike onto I-95", LatLng(40.7200, -74.1000), LatLng(40.7000, -74.0700)),
        Triple("I-80 onto I-287", LatLng(40.9000, -74.3500), LatLng(40.8800, -74.3200)),
        Triple("I-95 onto I-278", LatLng(40.8200, -73.9000), LatLng(40.8100, -73.8800)),
        Triple("I-495 onto I-678", LatLng(40.7400, -73.8300), LatLng(40.7300, -73.8100)),
        Triple("US 101 onto I-280", LatLng(37.7700, -122.4100), LatLng(37.7500, -122.4000)),
        Triple("I-10 onto I-110", LatLng(34.0300, -118.2800), LatLng(34.0200, -118.2700)),
        Triple("I-90 onto I-94", LatLng(41.8800, -87.6400), LatLng(41.8600, -87.6600)),
        Triple("I-35 onto US 290", LatLng(30.2900, -97.7400), LatLng(30.2800, -97.7200)),
        Triple("I-95 onto I-395", LatLng(38.8900, -77.0300), LatLng(38.8800, -77.0100)),
        Triple("I-75 onto I-85", LatLng(33.7800, -84.4000), LatLng(33.7700, -84.3800)),
    )
}
