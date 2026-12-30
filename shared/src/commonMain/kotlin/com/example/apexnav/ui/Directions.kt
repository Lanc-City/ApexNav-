@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.apexnav.ui

import kotlinx.coroutines.IO
import kotlinx.datetime.toLocalDateTime

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.apexnav.*
import com.example.apexnav.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/** Route preview: the from/to card on top, routes on the map, the trip sheet below. */
@Composable
fun DirectionsOverlay(model: AppModel) {
    val density = LocalDensity.current
    var cardHeight by remember { mutableStateOf(130.dp) }
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val d = model.directions
        val full = maxHeight
        Box(Modifier.align(Alignment.BottomCenter)) {
            BottomSheet(model.detent, { model.detent = it }, full, tripPeek(d),
                topClearance = statusTop + 6.dp + (if (d != null && slimTrip(d)) 0.dp else cardHeight + 16.dp),
                header = { TripHeader(model) }, content = { TripBody(model) })
        }
        if (d != null) {
            // The plain trip keeps the top of the map clear: its from/to row is in the island (see TripHeader).
            // With stops or another start, the full box is back at the top so each can be changed.
            val top = if (slimTrip(d)) 0.dp else cardHeight
            if (!slimTrip(d)) Box(Modifier.statusBarsPadding().padding(top = 6.dp).fromTop().onSizeChanged { cardHeight = with(density) { it.height.toDp() } }) {
                EndpointsCard(model, d)
            }
            Box(Modifier.statusBarsPadding().padding(top = 6.dp + top + (if (slimTrip(d)) 0.dp else 14.dp)).padding(horizontal = 16.dp).fillMaxWidth(),
                contentAlignment = Alignment.TopCenter) {
                AvoidRoadCard(model, d)
            }
        }
    }
    androidx.compose.ui.backhandler.BackHandler { model.closeDirections() }
}

@Composable
fun EndpointsCard(model: AppModel, state: DirectionsState) {
    val dark = LocalDark.current
    Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(start = 6.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(48.dp).clip(CircleShape).tap { model.closeDirections() }, contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = primaryText, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f)) {
            if (state.reversed) Endpoint(Icons.Outlined.Circle, Vela.tealLight, state.destination.name) else OriginRow(model, state)
            state.stops.forEachIndexed { i, stop ->
                HorizontalDivider(Modifier.padding(start = 30.dp))
                Row(Modifier.height(52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(secondaryText), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Text(stop.name, fontSize = KType.body, fontWeight = FontWeight.Medium, color = primaryText, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.Close, "Remove stop", tint = secondaryText, modifier = Modifier.size(20.dp).clip(CircleShape).tap { model.removeStop(i) })
                }
            }
            HorizontalDivider(Modifier.padding(start = 30.dp))
            if (state.reversed) OriginRow(model, state) else Endpoint(Icons.Filled.Place, Vela.closed, state.destination.name)
            if (state.stops.size < 8) {
                HorizontalDivider(Modifier.padding(start = 30.dp))
                Row(Modifier.fillMaxWidth().height(44.dp).tap { model.addingStop = true }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.Add, null, tint = Vela.accentText(dark), modifier = Modifier.size(18.dp))
                    Text("Add stop", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Vela.accentText(dark))
                }
            }
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(Vela.chip(dark)).tap { model.reverseDirections() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.SwapVert, "Swap start and end", tint = primaryText, modifier = Modifier.size(24.dp))
        }
    }
}

/**
 * The plain trip (from where you are, no stops) in one slim row, so most of the screen is map
 * (route screen "A · Map first", Matteo 2026-11-22). Tap the names to start from somewhere else;
 * with a stop or another start, the full box comes back so each can be changed or removed.
 */
@Composable
private fun SlimEndpoints(model: AppModel, state: DirectionsState) {
    val dark = LocalDark.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 6.dp, end = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(48.dp).clip(CircleShape).tap { model.closeDirections() }, contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = primaryText, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f).tap { model.pickingOrigin = true }, verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(if (state.reversed) "From ${state.destination.name}" else "From your location", fontSize = 14.sp,
                fontWeight = FontWeight.Medium, color = secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (state.reversed) "Your location" else state.destination.name, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                color = primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(48.dp).clip(CircleShape).tap { model.addingStop = true }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, "Add stop", tint = Vela.accentText(dark), modifier = Modifier.size(26.dp))
        }
        Box(Modifier.size(48.dp).clip(CircleShape).background(Vela.chip(dark)).tap { model.reverseDirections() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.SwapVert, "Swap start and end", tint = primaryText, modifier = Modifier.size(24.dp))
        }
    }
}

/**
 * "Your location", or the place picked to start from instead: tap to pick one (GitHub #55),
 * ✕ to go back to where you are.
 */
@Composable
private fun OriginRow(model: AppModel, state: DirectionsState) {
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(if (state.origin == null) Icons.Filled.MyLocation else Icons.Outlined.Circle, null,
            tint = if (state.reversed) Vela.closed else Vela.tealLight, modifier = Modifier.size(18.dp))
        Text(state.origin?.name ?: "Your location", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = primaryText, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).tap { model.pickingOrigin = true })
        if (state.origin != null) {
            Icon(Icons.Filled.Close, "Start from your location", tint = secondaryText,
                modifier = Modifier.size(20.dp).clip(CircleShape).tap { model.setOrigin(null) })
        }
    }
}

/**
 * Tap the route to avoid a road (GitHub idea, 0.7.17): "Avoid Main Street?", then while it looks
 * for a way round, then "Avoiding Main Street" with Undo. Small, under the from/to box.
 */
@Composable
fun AvoidRoadCard(model: AppModel, state: DirectionsState) {
    val dark = LocalDark.current
    val ask = model.avoidAsk
    when {
        ask != null -> Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).glass(RoundedCornerShape(27.dp)).padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Block, null, tint = Vela.closed, modifier = Modifier.size(22.dp))
            // Two lines rather than a cut-off name ("Avoid Russell Boule…").
            Text("Avoid ${ask.road ?: "this road"}?", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = primaryText, maxLines = 2, lineHeight = 20.sp,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("Cancel", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = secondaryText, modifier = Modifier.tap { model.avoidAsk = null }.padding(6.dp))
            Box(Modifier.height(40.dp).clip(CircleShape).background(Vela.accent(dark)).tap { model.avoidRoad() }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center) {
                Text("Avoid", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Vela.onAccent(dark))
            }
        }
        model.avoidBusy -> Row(Modifier.height(46.dp).glass(CircleShape).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Finding a way round…", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = primaryText)
        }
        state.avoidNames.isNotEmpty() && state.mode == TravelMode.DRIVE -> Row(Modifier.height(44.dp).glass(CircleShape).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Block, null, tint = Vela.closed, modifier = Modifier.size(18.dp))
            Text("Avoiding ${avoidNames(state.avoidNames)}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = primaryText,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Text("Undo", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Vela.accentText(dark), modifier = Modifier.tap { model.undoAvoid() })
        }
    }
}

fun avoidNames(list: List<String>): String {
    val seen = list.distinct()
    return if (seen.size <= 2) seen.joinToString(" and ") else "${seen[0]} and ${seen.size - 1} more"
}

@Composable
private fun Endpoint(icon: ImageVector, color: Color, text: String) {
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
        Text(text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

fun delayColor(r: Route, dark: Boolean): Color = when (r.delayLevel) {
    2 -> if (dark) Vela.closedDark else Vela.closed
    1 -> Color(0xFFE37400)
    else -> Vela.accentText(dark)
}


/** The place shuts before, or just as, this trip gets there. */
fun closingWarning(d: DirectionsState): ClosingCheck.Warning? {
    val r = d.route ?: return null
    if (d.previewOnly) return null
    val now = kotlin.time.Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
    return ClosingCheck.warning(d.destination.statusText, now.hour * 60 + now.minute, r.durationSeconds)
}

/** A plain trip: from where you are, no stops. Its from/to row lives in the island, not in a box at the top. */
fun slimTrip(d: DirectionsState): Boolean = d.stops.isEmpty() && d.origin == null

/** How tall the sheet sits at rest, so everything above the fold (cards, Go, modes) is in view. */
fun tripPeek(d: DirectionsState?): androidx.compose.ui.unit.Dp {
    if (d == null) return 300.dp
    val row = if (slimTrip(d)) 62 else 0
    val r = d.route
    // The picked route, the other route cards, the route options and Go: the rest of the screen is map.
    val cards = if (r != null && d.current.size > 1) 110 else 0
    val base = if (r == null) 280 else 222 + cards + if (slowNow(r)) 24 else 0
    return (base + row + if (closingWarning(d) != null) 36 else 0).dp
}

@Composable
private fun RouteOptionsButton(model: AppModel, large: Boolean = false) {
    val dark = LocalDark.current
    val s = AppSettings
    var menu by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.size(if (large) 68.dp else 48.dp).clip(CircleShape).background(Vela.chip(dark)).tap { menu = true }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Tune, "Route options", tint = primaryText, modifier = Modifier.size(if (large) 26.dp else 22.dp))
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Avoid tolls") }, trailingIcon = { Checkbox(s.avoidTolls, null) },
                onClick = { s.avoidTolls = !s.avoidTolls; model.reloadRoutes() })
            DropdownMenuItem(text = { Text("Avoid highways") }, trailingIcon = { Checkbox(s.avoidHighways, null) },
                onClick = { s.avoidHighways = !s.avoidHighways; model.reloadRoutes() })
        }
    }
}

@Composable
private fun GoButton(model: AppModel) {
    val dark = LocalDark.current
    Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).press { model.startNavigation() }.clip(CircleShape).background(Vela.accent(dark)),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Navigation, null, tint = Vela.onAccent(dark), modifier = Modifier.size(28.dp))
        Text("Go", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Vela.onAccent(dark))
    }
}

@Composable
private fun ClosingLine(d: DirectionsState) {
    val w = closingWarning(d) ?: return
    val dark = LocalDark.current
    val red = if (dark) Vela.closedDark else Vela.closed
    Row(Modifier.height(22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.Schedule, null, tint = red, modifier = Modifier.size(20.dp))
        Text(if (w.before) "Closes at ${w.closes}, before you arrive" else "Closes at ${w.closes}, just after you arrive",
            fontSize = 17.sp, fontWeight = FontWeight.Bold, color = red, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Traffic is worth a mention only when it's slowing this route down. */
fun slowNow(r: Route): Boolean = r.mode == TravelMode.DRIVE && r.trafficSeconds != null && r.delayLevel > 0

/** The picked route, small: its time big, the road it takes, when you'd arrive and how far. */
@Composable
private fun PickedRoute(r: Route) {
    val dark = LocalDark.current
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(Fmt.duration(r.durationSeconds), fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = delayColor(r, dark),
                maxLines = 1, lineHeight = 44.sp)
            Text(r.summary?.let { "via $it" } ?: Fmt.miles(r.distanceMeters), fontSize = 17.sp, fontWeight = FontWeight.Medium,
                color = Vela.muted(dark), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (slowNow(r)) Text("+${Fmt.duration(r.durationSeconds - r.typicalSeconds)} traffic", fontSize = 16.sp,
                fontWeight = FontWeight.Bold, color = delayColor(r, dark), maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(Fmt.arrivalTime(r.durationSeconds), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = primaryText, maxLines = 1)
                // "arrive tomorrow" on a trip that runs past midnight.
                Text(Fmt.arrivalDay(r.durationSeconds).let { if (it.isEmpty()) "arrive" else "arrive $it" }, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Vela.muted(dark), maxLines = 1)
            }
            if (r.summary != null) Text(Fmt.miles(r.distanceMeters), fontSize = 15.sp, fontWeight = FontWeight.Medium,
                color = Vela.muted(dark), maxLines = 1)
        }
    }
}

/** The driving routes as selectable cards, like Waze or Google Maps: time, miles, road, tolls. */
@Composable
private fun RouteOptionCards(model: AppModel, d: DirectionsState) {
    val routes = d.current
    if (routes.size <= 1) return
    val best = routes.minOfOrNull { it.durationSeconds } ?: 0.0
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        routes.forEachIndexed { i, route ->
            RouteOptionCard(route, selected = route.id == d.route?.id, bestSeconds = best, active = d.route) { model.selectRoute(i) }
        }
    }
}

@Composable
private fun RouteOptionCard(route: Route, selected: Boolean, bestSeconds: Double, active: Route?, onClick: () -> Unit) {
    val dark = LocalDark.current
    val shape = RoundedCornerShape(18.dp)
    val bg = if (selected) Vela.tonal(dark) else Vela.chip(dark).copy(alpha = if (dark) 0.55f else 0.65f)
    val border = if (selected) Vela.accent(dark) else Vela.border(dark).copy(alpha = 0.45f)
    val title = if (selected) Vela.onTonal(dark) else primaryText
    val sub = if (selected) Vela.onTonal(dark).copy(alpha = 0.85f) else Vela.muted(dark)
    val diff = route.durationSeconds - bestSeconds
    val vsActive = active?.let { route.durationSeconds - it.durationSeconds }
    val label = when {
        diff <= 30 -> if (route.trafficSeconds != null) "Fastest now" else "Fastest"
        vsActive != null && abs(vsActive) < 30 -> "Same time"
        vsActive != null && vsActive > 0 -> "+${Fmt.duration(vsActive)}"
        vsActive != null && vsActive < 0 -> "−${Fmt.duration(-vsActive)}"
        else -> "+${Fmt.duration(diff)}"
    }
    Column(
        Modifier.width(164.dp).clip(shape).background(bg).border(if (selected) 1.5.dp else 1.dp, border, shape)
            .tap(onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (selected) Vela.accentText(dark) else Vela.muted(dark), maxLines = 1)
        Text(Fmt.duration(route.durationSeconds), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = title, maxLines = 1, lineHeight = 26.sp)
        Text("${Fmt.arrivalTime(route.durationSeconds)} · ${Fmt.miles(route.distanceMeters)}", fontSize = 13.sp,
            fontWeight = FontWeight.Medium, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        route.summary?.takeIf { it.isNotBlank() }?.let {
            Text("via $it", fontSize = 13.sp, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RouteBadges(route)
    }
}

/** Toll and highway chips for a route card, when they apply. */
@Composable
private fun RouteBadges(route: Route) {
    var tolls by remember(route.id) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(route.id) {
        if (route.mode == TravelMode.DRIVE) tolls = withContext(Dispatchers.IO) { Valhalla.tolls(route.polyline) }
    }
    val highway = remember(route.id) { RouteLabels.usesHighway(route) }
    val hasTolls = tolls?.isNotEmpty() == true
    if (!highway && !hasTolls) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (highway) RouteTag("Highways", Icons.Filled.AddRoad)
        if (hasTolls) RouteTag("Tolls", Icons.Filled.Toll, warn = true)
    }
}

@Composable
private fun RouteTag(text: String, icon: ImageVector, warn: Boolean = false) {
    val dark = LocalDark.current
    val tint = if (warn) Vela.warnText(dark) else Vela.accentText(dark)
    val bg = if (warn) Vela.warnFill(dark) else Vela.chip(dark)
    Row(Modifier.clip(CircleShape).background(bg).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(12.dp))
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1)
    }
}

/** Light route facts for the cards: does it use a motorway, and its summary. */
object RouteLabels {
    private val highway = Regex("""\b(?:I|US|CA|SR|Hwy|Highway|Pkwy|Parkway|Fwy|Freeway|Motorway|Turnpike|Tpke|Interstate)[- ]?\d{0,4}\b|\b(?:Highway|Freeway|Motorway|Turnpike|Parkway)\b""", RegexOption.IGNORE_CASE)
    fun usesHighway(r: Route): Boolean {
        val s = r.summary
        if (!s.isNullOrBlank() && highway.containsMatchIn(s)) return true
        return r.maneuvers.any { m -> listOfNotNull(m.road, m.instruction).any { highway.containsMatchIn(it) } }
    }
}

/** The part of the trip sheet always in view: the picked route, other choices, and one Go. */
@Composable
fun TripHeader(model: AppModel) {
    val d = model.directions ?: return
    val dark = LocalDark.current
    val picked = d.route
    if (slimTrip(d)) SlimEndpoints(model, d)
    Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (picked != null) {
            PickedRoute(picked)
            ClosingLine(d)
            RouteOptionCards(model, d)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RouteOptionsButton(model, large = true)
                Box(Modifier.weight(1f)) { if (!d.previewOnly) GoButton(model) else PreviewLine(d) }
            }
        } else {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(1f)) {
                    if (TravelMode.DRIVE in d.loading) Row(Modifier.heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp, color = Vela.accent(dark))
                        Column(Modifier.weight(1f)) {
                            Text("Finding routes…", fontSize = KType.body, fontWeight = FontWeight.Medium, color = primaryText)
                            if (d.slow) Text("The signal looks weak. Routes need the internet.", fontSize = 15.sp, lineHeight = 19.sp, color = Vela.muted(dark))
                        }
                    } else Column(Modifier.heightIn(min = 52.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(d.errors[TravelMode.DRIVE] ?: "No route found.", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Vela.muted(dark))
                        if (model.location.denied) PillButton("Open Settings", Icons.Filled.MyLocation, filled = true) { LocationService.openSettings() }
                        // Not when it says why (too far, sea in the way): trying again wouldn't change that.
                        else if (d.errors[TravelMode.DRIVE]?.let { it == "No route found." || it.startsWith("Couldn't") || it.startsWith("No internet") || it.startsWith("No signal") } == true)
                            PillButton("Try again", Icons.Filled.Refresh) { model.reloadRoutes() }
                    }
                }
                Spacer(Modifier.width(8.dp))
                RouteOptionsButton(model)
            }
            ClosingLine(d)
        }
    }
}

/** Instead of Go when the trip doesn't start where you are. */
@Composable
private fun PreviewLine(d: DirectionsState) {
    if (d.origin == null) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.Visibility, null, tint = secondaryText, modifier = Modifier.size(18.dp))
        Text("Just a preview: to drive it, start from your location", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = secondaryText)
    }
}

@Composable
fun TripBody(model: AppModel) {
    val d = model.directions ?: return
    val dark = LocalDark.current
    val ctx = Phone
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val r = d.route ?: return@Column
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val best = d.current.minOfOrNull { it.durationSeconds } ?: r.durationSeconds
            val lead = if (r.durationSeconds <= best + 30) (if (r.trafficSeconds != null) "Fastest route now" else "Best route") else "Slower route"
            // The road and any traffic hold-up are on the card above; this just says how it compares.
            Text(lead, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = primaryText)
            Box(Modifier.padding(top = 2.dp)) { RouteTolls(r) }
            Box(Modifier.padding(top = 2.dp)) { ArrivalRows(model, d) }
            if (d.avoidNames.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.TouchApp, null, tint = secondaryText, modifier = Modifier.size(16.dp))
                    Text("Tap a road on the route to avoid it", fontSize = 15.sp, color = secondaryText)
                }
            }
            Box(Modifier.padding(top = 4.dp)) {
                RouteWazeSummary(r, onShow = { model.showSpot(it.location) }, onFound = { model.routeReports = it })
            }
        }
        HorizontalDivider()
        Text("Steps", fontSize = KType.headline, fontWeight = FontWeight.SemiBold, color = primaryText)
        StepsList(r)
        Row(Modifier.height(52.dp).clip(CircleShape).background(Vela.tonal(dark)).tap { ctx.share(d.destination.shareUrl) }.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Share, null, tint = Vela.onTonal(dark), modifier = Modifier.size(20.dp))
            Text("Share place", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Vela.onTonal(dark))
        }
    }
}

/**
 * With "Avoid tolls" on: a quiet "No tolls" when the route is clear, or a plain warning naming the toll
 * road when there was no way round it. Checked against the road map's own toll marks; nothing at all
 * when the map server doesn't answer.
 */
@Composable
fun RouteTolls(route: Route) {
    val avoid = AppSettings.avoidTolls
    var tolls by remember(route.id, avoid) { mutableStateOf(RouteTollsDemo.tolls) }
    LaunchedEffect(route.id, avoid) {
        if (RouteTollsDemo.tolls != null || !avoid || route.mode != TravelMode.DRIVE) return@LaunchedEffect
        tolls = withContext(Dispatchers.IO) { Valhalla.tolls(route.polyline) }
    }
    val t = tolls ?: return
    if (!avoid) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
        if (t.isEmpty()) {
            Icon(Icons.Filled.CheckCircle, null, tint = Vela.open, modifier = Modifier.size(18.dp))
            Text("No tolls on this route", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Vela.open)
        } else {
            Icon(Icons.Filled.Warning, null, tint = Color(0xFFE37400), modifier = Modifier.size(18.dp))
            Text("No toll-free way found. This route uses ${tollList(t)}.", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE37400))
        }
    }
}

/** "the Golden Gate Bridge", "the Golden Gate Bridge and the Bay Bridge". */
fun tollList(names: List<String>): String {
    val n = names.take(3).map { if (it == "A toll road") "a toll road" else "the $it" }
    return if (n.size <= 1) n.firstOrNull() ?: "a toll road" else n.dropLast(1).joinToString(", ") + " and " + n.last()
}

object RouteTollsDemo { var tolls: List<String>? = null }

/** The steps worth saying, each with the length of the quiet name changes after it added on. */
@Composable
fun StepsList(route: Route, from: Int = 0) {
    val shown = remember(route.id, from) {
        val out = mutableListOf<Maneuver>()
        for (m in route.maneuvers.drop(from.coerceIn(0, route.maneuvers.size))) {
            if (m.silent && out.isNotEmpty()) out[out.size - 1] = out.last().copy(distanceMeters = out.last().distanceMeters + m.distanceMeters)
            else if (!m.silent) out += m
        }
        out
    }
    Column {
        shown.forEach { m ->
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(maneuverIcon(m.type), null, tint = primaryText, modifier = Modifier.size(30.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(SpokenText.forScreen(m.instruction), fontSize = 18.sp, fontWeight = FontWeight.Medium, color = primaryText)
                    m.laneHint?.let { Text(it, fontSize = KType.subheadline, color = secondaryText) }
                    if (m.distanceMeters > 0) Text(Fmt.distance(m.distanceMeters), fontSize = KType.subheadline, color = secondaryText)
                }
            }
            HorizontalDivider(Modifier.padding(start = 44.dp))
        }
    }
}

/** A full-screen page with a title bar and Cancel, used for the pickers. */
@Composable
fun PickerPage(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    FullScreenDialog(close) {
        val dark = LocalDark.current
        Column(Modifier.fillMaxSize().background(Vela.ground(dark)).systemBarsPadding().imePadding()) {
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                Text("Cancel", fontSize = KType.body, color = Vela.accentText(dark), modifier = Modifier.align(Alignment.CenterStart)
                    .padding(start = 8.dp).clip(RoundedCornerShape(8.dp)).tap(close).padding(horizontal = 10.dp, vertical = 8.dp))
                Text(title, fontSize = KType.headline, fontWeight = FontWeight.SemiBold, color = primaryText, modifier = Modifier.align(Alignment.Center))
            }
            content()
        }
    }
}

/** The search box at the top of a picker. */
@Composable
fun PickerSearchField(query: String, onQuery: (String) -> Unit, prompt: String, onSearch: () -> Unit) {
    val dark = LocalDark.current
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
        .background(Vela.chip(dark)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.Search, null, tint = secondaryText, modifier = Modifier.size(22.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(prompt, fontSize = KType.body, color = secondaryText)
            BasicTextField(query, onQuery, Modifier.fillMaxWidth().focusRequester(requester), singleLine = true,
                textStyle = TextStyle(fontSize = KType.body, color = primaryText, fontFamily = Rounded), cursorBrush = SolidColor(Vela.accent(dark)),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSearch() }))
        }
        if (query.isNotEmpty()) Icon(Icons.Filled.Cancel, "Clear", tint = secondaryText, modifier = Modifier.size(20.dp).tap { onQuery("") })
    }
}

/** A section title in a picker list. */
@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = KType.subheadline, fontWeight = FontWeight.SemiBold, color = secondaryText,
        modifier = Modifier.padding(horizontal = 18.dp).padding(top = 16.dp, bottom = 4.dp))
}

/**
 * At the other end (GitHub #63): a big place's main entrance, to drive to the door instead of the
 * middle of the building, and the parking lots near it. Two slim rows, only when there's something to say.
 */
@Composable
fun ArrivalRows(model: AppModel, state: DirectionsState) {
    val dark = LocalDark.current
    val place = state.original ?: state.destination
    var door by remember(place.id) { mutableStateOf<LatLng?>(null) }
    var parks by remember(place.id) { mutableStateOf<List<CarPark>>(emptyList()) }
    var showParks by remember { mutableStateOf(false) }
    LaunchedEffect(place.id) {
        val found = async(Dispatchers.IO) { ArrivalHelp.parking(place.location) }
        if (ArrivalHelp.isBigPlace(place.category)) door = withContext(Dispatchers.IO) { ArrivalHelp.mainEntrance(place.location) }
        // In the order ArrivalHelp ranks them: nearest first, but a tiny unnamed lot doesn't beat a real parking lot.
        parks = found.await() ?: emptyList()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val note = state.endNote
        if (note != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(if (note == "Main entrance") Icons.Filled.DoorFront else Icons.Filled.LocalParking, null, tint = Vela.routeBlue, modifier = Modifier.size(20.dp))
                Text(if (note == "Main entrance") "Going to the main entrance" else "Parking at $note", fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    color = primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text("Undo", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Vela.accentText(dark), modifier = Modifier.tap { model.endAt(null, null) })
            }
        } else {
            door?.let { dr ->
                Row(Modifier.fillMaxWidth().tap { model.endAt(dr, "Main entrance") }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.DoorFront, null, tint = Vela.routeBlue, modifier = Modifier.size(20.dp))
                    Text("Drive to the main entrance", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = primaryText)
                    Text("${Fmt.distance(dr.distanceTo(place.location))} from the pin", fontSize = 14.sp, color = secondaryText)
                }
            }
            if (parks.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().tap { showParks = true }, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // The nearest one straight away ("Parking · 3 min walk · Free"); the whole list is a tap away.
                    val near = parks.first()
                    Icon(Icons.Filled.LocalParking, null, tint = Vela.routeBlue, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(listOfNotNull(near.name ?: "Parking", "${Fmt.walkMinutes(near.meters)} walk", near.fee?.let { if (it) "Paid" else "Free" })
                            .joinToString(" · "), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (parks.size > 1) Text("Nearest of ${parks.size} near there", fontSize = 14.sp, color = secondaryText, maxLines = 1)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = secondaryText, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
    if (showParks) {
        ModalBottomSheet(onDismissRequest = { showParks = false }, containerColor = Vela.sheet(dark), dragHandle = null) {
            Column(Modifier.padding(20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Parking near ${place.name}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = primaryText,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    CircleIconButton(Icons.Filled.Close) { showParks = false }
                }
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(parks, key = { it.id }) { c ->
                        Row(Modifier.fillMaxWidth().tap { showParks = false; model.endAt(c.location, c.name ?: "a parking lot") },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Filled.LocalParking, null, tint = Vela.routeBlue, modifier = Modifier.size(28.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name ?: "Parking", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(c.kind, c.spaces?.let { "$it spaces" }, c.fee?.let { if (it) "Paid" else "Free" }).joinToString(" · "),
                                    fontSize = KType.caption, color = secondaryText)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${Fmt.walkMinutes(c.meters)} walk", fontSize = KType.subheadline, fontWeight = FontWeight.Medium, color = primaryText)
                                Text("Park here", fontSize = KType.caption, fontWeight = FontWeight.SemiBold, color = Vela.accentText(LocalDark.current))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Search for a place to stop at on the way. Home, work and saved places are one tap. */
@Composable
fun StopPicker(model: AppModel, origin: Boolean = false) {
    val s = AppSettings
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun close() { if (origin) model.pickingOrigin = false else model.addingStop = false }
    fun run() {
        val q = query.trim()
        if (q.isEmpty()) return
        searching = true
        found = emptyList()
        // Look between you and where you're going, so stops fall along the way.
        val a = model.userLatLng ?: model.viewport.first
        val b = model.directions?.destination?.location ?: a
        val mid = LatLng((a.lat + b.lat) / 2, (a.lng + b.lng) / 2)
        val span = max(a.distanceTo(b) * 1.2, 5_000.0)
        job?.cancel()
        job = scope.launch {
            val r = withContext(Dispatchers.IO) { PlaceSearch.search(q, mid, span, !s.noGoogle) }
            if (query.trim() != q) return@launch
            found = r.places.take(30)
            searching = false
        }
    }
    // Results come while typing, like the main search box (a short pause first, so not every letter searches).
    LaunchedEffect(query) {
        if (query.trim().length < 3) { job?.cancel(); found = emptyList(); searching = false; return@LaunchedEffect }
        kotlinx.coroutines.delay(450)
        run()
    }
    PickerPage(if (origin) "Start from" else "Add stop", ::close) {
        PickerSearchField(query, { query = it }, if (origin) "Search for a place to start from" else "Search for a stop", ::run)
        LazyColumn(Modifier.fillMaxSize()) {
            fun pick(p: Place) { if (origin) model.setOrigin(p) else model.addStop(p); close() }
            if (found.isNotEmpty()) {
                item { SectionTitle("Results") }
                items(found, key = { it.id }) { p ->
                    IconRow(Icons.Filled.Place, p.name, p.address, model.userLatLng?.let { Fmt.distance(it.distanceTo(p.location)) }) { pick(p) }
                }
            } else if (searching) {
                item {
                    Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text("Searching…", color = secondaryText)
                    }
                }
            }
            val mine = listOfNotNull(s.home?.let { it to Icons.Filled.Home }, s.work?.let { it to Icons.Filled.Work }) +
                s.saved.take(12).map { it to Icons.Filled.Bookmark }
            if (mine.isNotEmpty() && found.isEmpty()) {
                item { SectionTitle("Your places") }
                items(mine, key = { "mine-" + it.first.id }) { (p, icon) ->
                    IconRow(icon, p.name, p.address, model.userLatLng?.let { Fmt.distance(it.distanceTo(p.location)) }) { pick(p) }
                }
            }
            if (found.isEmpty() && !searching && !origin) {
                item { SectionTitle("Along the way") }
                items(listOf("Gas stations", "Coffee", "Restaurants", "EV charging")) { c ->
                    IconRow(Icons.Filled.Search, c) { query = c; run() }
                }
            }
        }
    }
}
