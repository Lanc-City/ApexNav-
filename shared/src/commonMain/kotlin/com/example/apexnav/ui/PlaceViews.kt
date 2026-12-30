package com.example.apexnav.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.apexnav.*
import com.example.apexnav.core.*
import coil3.compose.AsyncImage

@Composable
fun PlaceHeader(model: AppModel, place: Place) {
    val dark = LocalDark.current
    val ctx = Phone
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                Copyable(place.name) {
                    Text(place.name, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = primaryText, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, lineHeight = 30.sp)
                }
            }
            CircleIconButton(if (AppSettings.isSaved(place)) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder) { AppSettings.toggleSaved(place) }
            CircleIconButton(Icons.Filled.Share) { ctx.share(place.shareUrl) }
            CircleIconButton(Icons.Filled.Close) { model.closePlace() }
        }
        StatusText(place)
        Row(Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 56.dp).clip(CircleShape).background(Vela.accent(dark))
            .clickable { model.openDirections(place); model.autoStart = true },
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Navigation, null, tint = Vela.onAccent(dark), modifier = Modifier.size(24.dp))
            Text("Go", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Vela.onAccent(dark))
        }
    }
}

private data class DriveEta(val durationSeconds: Double?, val distanceMeters: Double?)

@Composable
fun PlaceBody(model: AppModel, place: Place) {
    var eta by remember(place.id) { mutableStateOf<DriveEta?>(null) }
    var hoursOpen by remember(place.id) { mutableStateOf(false) }
    LaunchedEffect(place.id) {
        val from = model.userLatLng ?: return@LaunchedEffect
        val straight = from.distanceTo(place.location)
        val s = model.settings
        var best: Route? = null
        if (straight > 300 && straight < 300_000.0) {
            var routes: List<Route>? = null
            if (!s.noGoogle) routes = runCatching { GoogleClient.shared.directions(from, place.location, TravelMode.DRIVE, s.avoidHighways, s.avoidTolls) }.getOrNull()
            if (routes.isNullOrEmpty()) routes = runCatching { OSRM.route(from, place.location, TravelMode.DRIVE) }.getOrNull()
            best = routes?.minByOrNull { it.durationSeconds }
        }
        eta = DriveEta(best?.durationSeconds, best?.distanceMeters?.takeIf { it > 0 } ?: straight)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        eta?.let { e ->
            val label = listOfNotNull(
                e.durationSeconds?.let { Fmt.duration(it) },
                e.distanceMeters?.let { Fmt.distance(it) },
            ).joinToString(" · ")
            if (label.isNotEmpty()) InfoRow(Icons.Filled.DirectionsCar, label)
        }
        place.address?.let { a -> Copyable(a) { InfoRow(Icons.Outlined.Place, a) } }
        if (place.hours.isNotEmpty()) Copyable(place.hours.joinToString("\n"), onClick = { hoursOpen = !hoursOpen }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.Schedule, null, tint = secondaryText, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        val first = place.hours.firstOrNull()?.let { Fmt.clock(it) }
                        Text(if (hoursOpen) "Hours" else first ?: "Hours", fontSize = KType.subheadline, color = secondaryText)
                    }
                    Icon(if (hoursOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = secondaryText)
                }
                if (hoursOpen) for (h in place.hours) {
                    val parts = h.split(":", limit = 2)
                    Row(Modifier.padding(start = 36.dp)) {
                        Text(parts.first(), fontSize = KType.subheadline, color = primaryText, modifier = Modifier.width(110.dp))
                        // In the phone's own clock style, the same as "Closes 23:00" above.
                        Text(if (parts.size > 1) Fmt.clock(parts[1].trim()) else "", fontSize = KType.subheadline, color = primaryText)
                    }
                }
            }
        }
        Text(if (place.source == "google") "Place details from Google Maps" else "Map data © OpenStreetMap contributors",
            fontSize = KType.caption, color = secondaryText)
    }
}

@Composable
fun InfoRow(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = secondaryText, modifier = Modifier.size(22.dp))
        Text(text, fontSize = KType.subheadline, color = primaryText, modifier = Modifier.weight(1f))
    }
}

@Composable
fun PhotoStrip(all: List<String>, height: Dp = 130.dp) {
    // "Use ApexNav without Google": a place saved earlier still has Google's photo links; don't load them.
    val urls = if (AppSettings.noGoogle) all.filterNot(::isGooglePhoto) else all
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        urls.forEach { u ->
            AsyncImage(u, null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(height * 1.4f, height).clip(RoundedCornerShape(10.dp)).background(secondaryText.copy(alpha = 0.15f)))
        }
    }
}

fun isGooglePhoto(u: String): Boolean {
    val host = u.substringAfter("://", "").substringBefore("/").substringBefore("?").substringAfter("@").substringBefore(":").lowercase().ifEmpty { return false }
    return "google" in host || "gstatic" in host || "ggpht" in host
}

/** A transit line's badge in its own colors. */
@Composable
fun LineChip(leg: TransitLeg) {
    val bg = leg.color?.let { Color(0xFF000000 or it) } ?: Vela.routeBlue
    val fg = leg.textColor?.let { Color(0xFF000000 or it) } ?: Color.White
    Row(Modifier.height(22.dp).clip(RoundedCornerShape(5.dp)).background(bg).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(vehicleIcon(leg.vehicle), null, tint = fg, modifier = Modifier.size(12.dp))
        Text(leg.line.ifEmpty { leg.mode.lowercase().replaceFirstChar { it.uppercase() } }, fontSize = KType.caption, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
    }
}

fun vehicleIcon(v: TransitLeg.Vehicle) = when (v) {
    TransitLeg.Vehicle.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk
    TransitLeg.Vehicle.BUS -> Icons.Filled.DirectionsBus
    TransitLeg.Vehicle.METRO -> Icons.Filled.Subway
    TransitLeg.Vehicle.TRAM -> Icons.Filled.Tram
    TransitLeg.Vehicle.TRAIN -> Icons.Filled.Train
    TransitLeg.Vehicle.FERRY -> Icons.Filled.DirectionsBoat
    TransitLeg.Vehicle.OTHER -> Icons.Filled.DirectionsTransit
}
