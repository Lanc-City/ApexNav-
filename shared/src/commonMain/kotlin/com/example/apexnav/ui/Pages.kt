@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.apexnav.ui

import kotlinx.coroutines.IO

import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.apexnav.*
import com.example.apexnav.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun hex(v: Long) = Color(0xFF000000 or v)

private fun iconBadgeTint(color: Long, dark: Boolean): Color {
    if (!dark) return hex(color)
    return when (color) {
        0x334155L, 0x475569L, 0x64748BL, 0x6B7280L -> Color(0xFF94A3B8)
        0x1D4ED8L, 0x2563EBL, 0x0F766EL, 0x3B82F6L -> Color(0xFF60A5FA)
        0xC62828L, 0xDC2626L, 0xEF4444L -> Color(0xFFF87171)
        0x7C3AEDL, 0x9333EAL -> Color(0xFFA78BFA)
        0x16A34AL -> Color(0xFF4ADE80)
        0x0284C7L, 0x0891B2L, 0x06B6D4L -> Color(0xFF22D3EE)
        0xEA580CL, 0xF97316L -> Color(0xFFFB923C)
        0xF59E0BL -> Color(0xFFFBBF24)
        else -> hex(color)
    }
}

@Composable
private fun TintedIconBadge(icon: ImageVector, color: Long, size: Dp = 40.dp, iconSize: Dp = 21.dp) {
    val dark = LocalDark.current
    val tint = iconBadgeTint(color, dark)
    Box(
        Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = if (dark) 0.18f else 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** The Saved page of the dock: Home and Work as big tiles, then every saved place with its own Go. */
@Composable
fun SavedPage(model: AppModel) {
    val dark = LocalDark.current
    val s = AppSettings
    var renaming by remember { mutableStateOf<Place?>(null) }
    // The cursor starts at the end of the name, ready to type (Android put it at the start).
    var newName by remember { mutableStateOf(TextFieldValue("")) }
    // Just removed: "Removed · Undo" for a few seconds, then it's gone for good.
    var undo by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    LaunchedEffect(undo) { if (undo != null) { delay(5_000); undo = null } }
    fun go(p: Place) { model.tab = AppTab.MAP; model.openDirections(p) }
    fun show(p: Place) { model.tab = AppTab.MAP; model.openSaved(p) }
    fun distance(p: Place) = model.userLatLng?.let { Fmt.distance(it.distanceTo(p.location)) }

    if (model.showDrives) { DrivesPage(model); return }
    Box(Modifier.fillMaxSize().background(Vela.ground(dark))) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = { model.tab = AppTab.MAP },
                    modifier = Modifier.testTag("saved_back_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to map",
                        tint = primaryText,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Text("Saved", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MineTile(model, Icons.Filled.Home, Vela.routeBlue, "Home", s.home, PickKind.HOME, ::go, ::distance) {
                        val was = s.home ?: return@MineTile
                        model.setHome(null); undo = "Home removed" to { model.setHome(was); model.notice = null }
                    }
                    MineTile(model, Icons.Filled.Work, hex(0x8B5CF6), "Work", s.work, PickKind.WORK, ::go, ::distance) {
                        val was = s.work ?: return@MineTile
                        model.setWork(null); undo = "Work removed" to { model.setWork(was); model.notice = null }
                    }
                }
                s.parking?.let { car ->
                    Box(Modifier.clip(RoundedCornerShape(24.dp)).background(Vela.surface(dark)).border(1.dp, Vela.border(dark), RoundedCornerShape(24.dp))) {
                        SavedRow(car, Icons.Filled.LocalParking, Vela.routeBlue, distance(car), null, ::show, ::go)
                    }
                }
                // My drives: only once there is one, so a new ApexNav's Saved page stays as clean as before.
                val drives = DriveLog.all
                if (drives.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Vela.surface(dark))
                        .border(1.dp, Vela.border(dark), RoundedCornerShape(24.dp)).tap { model.showDrives = true }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(Vela.tonal(dark)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.History, null, tint = Vela.onTonal(dark), modifier = Modifier.size(24.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text("My drives", fontSize = KType.body, fontWeight = FontWeight.Bold, color = primaryText)
                            Text("${drives.size} ${if (drives.size == 1) "trip" else "trips"}, ${Fmt.distance(drives.sumOf { it.meters })} in all", fontSize = KType.subheadline, color = Vela.muted(dark))
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Vela.muted(dark))
                    }
                }
                if (s.saved.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.BookmarkBorder, null, tint = Vela.muted(dark), modifier = Modifier.size(44.dp))
                        Text("No saved places yet", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = primaryText)
                        Text("Open any place and tap Save to keep it here.", fontSize = KType.body, color = Vela.muted(dark), textAlign = TextAlign.Center)
                    }
                } else {
                    Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Vela.surface(dark)).border(1.dp, Vela.border(dark), RoundedCornerShape(24.dp))) {
                        s.saved.forEachIndexed { i, p ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 78.dp), color = Vela.border(dark))
                            SavedRow(p, Icons.Filled.Bookmark, hex(0xF59E0B), distance(p), { action ->
                                if (action == 0) { newName = TextFieldValue(p.name, TextRange(p.name.length)); renaming = p } else {
                                    s.saved = s.saved.filter { it.id != p.id }
                                    // Back where it was in the list.
                                    undo = "Removed" to { if (s.saved.none { it.id == p.id }) s.saved = s.saved.toMutableList().apply { add(minOf(i, size), p) } }
                                }
                            }, ::show, ::go)
                        }
                    }
                    Text("Hold a place to rename or remove it.", fontSize = KType.subheadline, color = Vela.muted(dark), modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
        undo?.let { (text, restore) ->
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp).padding(horizontal = 16.dp)
                .clip(CircleShape).background(if (dark) Color(0xFFE2E8F0) else Color(0xFF1E293B)).padding(start = 20.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (dark) Color(0xFF0F172A) else Color.White)
                TextButton({ restore(); undo = null }) {
                    Text("Undo", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) Color(0xFF2563EB) else Color(0xFF60A5FA))
                }
            }
        }
    }
    renaming?.let { p ->
        AlertDialog(onDismissRequest = { renaming = null }, title = { Text("Rename") },
            text = { OutlinedTextField(newName, { newName = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = { TextButton({ s.renameSaved(p.id, newName.text); renaming = null }) { Text("Save") } },
            dismissButton = { TextButton({ renaming = null }) { Text("Cancel") } })
    }
    BackHandler { model.tab = AppTab.MAP }
}

/** Saved › My drives: every finished trip, newest first. Tap one for its figures; all of it stays on the phone. */
@Composable
private fun DrivesPage(model: AppModel) {
    val dark = LocalDark.current
    val drives = DriveLog.all
    var open by remember { mutableStateOf<Drive?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Vela.ground(dark))) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                Row(Modifier.align(Alignment.CenterStart).padding(start = 4.dp).clip(RoundedCornerShape(8.dp)).tap { model.showDrives = false }
                    .padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Vela.accentText(dark))
                    Text("Saved", fontSize = KType.body, color = Vela.accentText(dark), modifier = Modifier.padding(start = 4.dp))
                }
                Text("My drives", fontSize = KType.headline, fontWeight = FontWeight.SemiBold, color = primaryText, modifier = Modifier.align(Alignment.Center))
            }
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (drives.isEmpty()) item {
                    Text(if (AppSettings.driveLog) "No drives yet. Each trip you finish with LancNav shows here." else "LancNav isn't keeping your drives.",
                        fontSize = KType.body, color = Vela.muted(dark), modifier = Modifier.padding(vertical = 30.dp, horizontal = 4.dp))
                }
                items(drives, key = { it.startMillis }) { d ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Vela.surface(dark))
                        .border(1.dp, Vela.border(dark), RoundedCornerShape(22.dp))
                        .tap { open = if (open == d) null else d }.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(d.to.ifBlank { "Drive" }, fontSize = KType.body, fontWeight = FontWeight.Bold, color = primaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(LocalFormat.dateTime(d.startMillis) + (if (d.arrived) "" else " · ended early"), fontSize = KType.subheadline, color = Vela.muted(dark))
                            }
                            Text("${Fmt.duration(d.seconds.toDouble())} · ${Fmt.distance(d.meters)}", fontSize = KType.subheadline, fontWeight = FontWeight.SemiBold, color = primaryText)
                        }
                        if (open == d) {
                            DriveSummary(d)
                            Text("Remove this drive", fontSize = KType.subheadline, fontWeight = FontWeight.Bold, color = if (dark) Vela.closedDark else Vela.closed,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).tap { DriveLog.remove(d); open = null }.padding(vertical = 6.dp))
                        }
                    }
                }
                item {
                    SettingsGroup(footer = "Your drives stay on this phone and are never sent anywhere.") {
                        ToggleRow("Keep my drives", Icons.Filled.History, 0x3B82F6, AppSettings.driveLog) { AppSettings.driveLog = it }
                        if (drives.isNotEmpty()) {
                            HorizontalDivider(Modifier.padding(start = 58.dp), color = Vela.border(dark))
                            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap { confirmClear = true }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                SettingLabel("Remove all drives", Icons.Filled.Delete, 0xDC2626)
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text("Remove all drives?") },
        text = { Text("This can't be undone.") },
        confirmButton = { TextButton({ DriveLog.clear(); confirmClear = false }) { Text("Remove all") } },
        dismissButton = { TextButton({ confirmClear = false }) { Text("Cancel") } })
    BackHandler { model.showDrives = false }
}

@Composable
private fun RowScope.MineTile(model: AppModel, icon: ImageVector, color: Color, title: String, place: Place?, kind: PickKind,
                              go: (Place) -> Unit, distance: (Place) -> String?, remove: () -> Unit) {
    val dark = LocalDark.current
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.weight(1f)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 118.dp).clip(RoundedCornerShape(24.dp)).background(Vela.surface(dark))
            .border(1.dp, Vela.border(dark), RoundedCornerShape(24.dp))
            .combinedClickable(onClick = { if (place != null) go(place) else model.picking = kind }, onLongClick = { if (place != null) menu = true })
            .padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(if (place == null) Color.Gray else color), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.height(8.dp))
            val dist = place?.let(distance) ?: (if (place == null) "Set" else "")
            // With big text the distance goes under the name, so "Home" never breaks into "Hom / e".
            if (LocalDensity.current.fontScale > 1.15f) {
                Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = primaryText, maxLines = 1)
                if (dist.isNotEmpty()) Text(dist, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Vela.muted(dark))
            } else Row(verticalAlignment = Alignment.Bottom) {
                Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = primaryText, modifier = Modifier.weight(1f))
                Text(dist, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Vela.muted(dark))
            }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Change ${title.lowercase()}") }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                onClick = { menu = false; model.picking = kind })
            // Remove straight from the hold menu, like a saved place.
            DropdownMenuItem(text = { Text("Remove ${title.lowercase()}") }, leadingIcon = { Icon(Icons.Filled.Delete, null) },
                onClick = { menu = false; remove() })
        }
    }
}

/** [edit]: 0 rename, 1 remove; null when the row can't be changed. */
@Composable
private fun SavedRow(p: Place, icon: ImageVector, color: Color, distance: String?, edit: ((Int) -> Unit)?, show: (Place) -> Unit, go: (Place) -> Unit) {
    val dark = LocalDark.current
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.weight(1f).combinedClickable(onClick = { show(p) }, onLongClick = { if (edit != null) menu = true }),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(p.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = primaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    (distance ?: p.address ?: p.category)?.let { Text(it, fontSize = 16.sp, color = Vela.muted(dark), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            Box(Modifier.size(60.dp).clip(CircleShape).background(Vela.accent(dark)).tap { go(p) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Navigation, "Go to ${p.name}", tint = Vela.onAccent(dark), modifier = Modifier.size(28.dp))
            }
        }
        if (edit != null) DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { menu = false; edit(0) })
            DropdownMenuItem(text = { Text("Remove") }, leadingIcon = { Icon(Icons.Filled.Delete, null) }, onClick = { menu = false; edit(1) })
        }
    }
}

// Settings

private enum class SettingsScreen(val title: String) {
    MENU("Settings"), DRIVING("Driving"), CAMERAS("Cameras & speed"), WAZE("Waze reports"), APPEARANCE("Appearance"), MAP("Map"),
    PLACES("Home and work"), PRIVACY("Privacy"), ABOUT("About"), DIAGNOSTICS("Diagnostics"), CREDITS("Credits and licences");

    /** Where the back button goes. */
    val parent: SettingsScreen get() = if (this == DIAGNOSTICS || this == CREDITS) ABOUT else MENU
}

/** The Settings page of the dock: a short menu like Waze's, each row opening a page with its switches. */
@Composable
fun SettingsPage(model: AppModel) {
    val dark = LocalDark.current
    var screen by rememberSaveable { mutableStateOf(when (DemoScript.step) {
        "wazesettings" -> SettingsScreen.WAZE
        "diagnostics" -> SettingsScreen.DIAGNOSTICS
        "mapsettings" -> SettingsScreen.MAP
        else -> SettingsScreen.MENU
    }) }
    var homeSeen by remember { mutableStateOf(model.settingsHome) }
    if (model.settingsHome != homeSeen) { homeSeen = model.settingsHome; screen = SettingsScreen.MENU }
    Box(Modifier.fillMaxSize().background(Vela.ground(dark))) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (screen == SettingsScreen.MENU) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = { model.reloadRoutes(); model.tab = AppTab.MAP },
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to map",
                            tint = primaryText,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = primaryText)
                }
            } else {
                // With big text the back label is just the arrow, and the title shrinks to fit between,
                // so "Settings" never runs into a long title like "Credits and licences".
                val bigText = LocalDensity.current.fontScale > 1.15f
                Box(Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Row(Modifier.align(Alignment.CenterStart).padding(start = 4.dp).clip(RoundedCornerShape(8.dp)).tap { screen = screen.parent }
                        .padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to ${screen.parent.title}", tint = Vela.accentText(dark), modifier = Modifier.size(28.dp))
                        if (!bigText) Text(screen.parent.title, fontSize = KType.body, color = Vela.accentText(dark), maxLines = 1, modifier = Modifier.padding(start = 4.dp))
                    }
                    Text(screen.title, fontSize = KType.headline, fontWeight = FontWeight.SemiBold, color = primaryText, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = if (bigText) 56.dp else 108.dp))
                }
            }
            AnimatedContent(screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "settings") { sc ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (sc) {
                        SettingsScreen.MENU -> SettingsMenu { screen = it }
                        SettingsScreen.DRIVING -> DrivingSettings()
                        SettingsScreen.CAMERAS -> CameraSettings()
                        SettingsScreen.WAZE -> WazeSettings()
                        SettingsScreen.APPEARANCE -> AppearanceSettings()
                        SettingsScreen.MAP -> MapSettings()
                        SettingsScreen.PLACES -> PlacesSettings(model)
                        SettingsScreen.PRIVACY -> PrivacySettings()
                        SettingsScreen.ABOUT -> AboutSettings({ screen = SettingsScreen.DIAGNOSTICS }, { screen = SettingsScreen.CREDITS })
                        SettingsScreen.CREDITS -> CreditsSettings()
                        SettingsScreen.DIAGNOSTICS -> DiagnosticsSettings(model)
                    }
                }
            }
        }
    }
    BackHandler { if (screen != SettingsScreen.MENU) screen = screen.parent else { model.reloadRoutes(); model.tab = AppTab.MAP } }
}

/** A filled tonal card of settings rows, with a soft section label and muted footer. */
@Composable
fun SettingsGroup(header: String? = null, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalDark.current
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.padding(top = 12.dp)) {
        if (header != null) Text(header.uppercase(), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium,
            letterSpacing = 0.8.sp, color = Vela.muted(dark).copy(alpha = 0.9f),
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
        Column(Modifier.fillMaxWidth().shadow(if (dark) 0.dp else 1.dp, shape).clip(shape).background(Vela.card(dark))) { content() }
        if (footer != null) Text(footer, fontSize = KType.caption, color = secondaryText,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
    }
}

/** A settings row's name with a soft circular tinted icon badge in front. */
@Composable
fun SettingLabel(title: String, icon: ImageVector?, color: Long, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (icon != null) TintedIconBadge(icon, color)
        Text(title, fontSize = KType.body, color = primaryText)
    }
}

@Composable
fun ToggleRow(title: String, icon: ImageVector?, color: Long, on: Boolean, enabled: Boolean = true, subtitle: String? = null, leading: (@Composable () -> Unit)? = null, set: (Boolean) -> Unit) {
    val dark = LocalDark.current
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).tap { if (enabled) set(!on) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (leading != null) Text(title, fontSize = KType.body, color = primaryText)
            else SettingLabel(title, icon, color)
            if (subtitle != null) Text(subtitle, fontSize = KType.caption, color = Vela.muted(dark),
                modifier = Modifier.padding(start = if (leading == null && icon != null) 52.dp else 0.dp))
        }
        Switch(
            checked = on,
            onCheckedChange = { if (enabled) set(it) },
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Vela.onAccent(dark),
                checkedTrackColor = Vela.accent(dark),
                checkedBorderColor = Vela.accent(dark),
                uncheckedThumbColor = if (dark) Vela.muted(true) else Color.White,
                uncheckedTrackColor = Vela.chip(dark),
                uncheckedBorderColor = if (dark) Color(0xFF334155) else Color(0xFFCBD5E1),
                disabledCheckedTrackColor = Vela.accent(dark).copy(alpha = 0.45f),
                disabledUncheckedTrackColor = Vela.chip(dark).copy(alpha = 0.5f),
            ),
        )
    }
}

@Composable
fun <T> PickRow(title: String, icon: ImageVector?, color: Long, value: T, options: List<T>, label: (T) -> String, set: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    // The menu hangs off the value on the right, where the finger is, not the far left.
    val picker: @Composable (Modifier) -> Unit = { m ->
        Box(m) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label(value), fontSize = KType.body, color = secondaryText)
                Icon(Icons.Filled.UnfoldMore, null, tint = secondaryText, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(open, { open = false }) {
                options.forEach { o ->
                    DropdownMenuItem(text = { Text(label(o)) }, trailingIcon = { if (o == value) Icon(Icons.Filled.Check, null) }, onClick = { set(o); open = false })
                }
            }
        }
    }
    // With big text the name and the value don't both fit on one line (it broke "Distance units"
    // letter by letter), so the value goes on its own line under the name.
    if (LocalDensity.current.fontScale > 1.15f) {
        Column(Modifier.fillMaxWidth().heightIn(min = 58.dp).tap { open = true }.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SettingLabel(title, icon, color)
            picker(Modifier.padding(start = if (icon != null) 52.dp else 0.dp))
        }
    } else {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).tap { open = true }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingLabel(title, icon, color, Modifier.weight(1f))
            picker(Modifier)
        }
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), color = Vela.border(LocalDark.current).copy(alpha = 0.55f))

@Composable
private fun SettingsMenu(open: (SettingsScreen) -> Unit) {
    val dark = LocalDark.current
    val s = AppSettings
    @Composable
    fun item(sc: SettingsScreen, detail: String?, value: String?, icon: ImageVector, color: Long, last: Boolean = false) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 68.dp)
                .testTag("settings_row_${sc.name.lowercase()}")
                .tap { open(sc) }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TintedIconBadge(icon, color)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(sc.title, fontSize = KType.body, fontWeight = FontWeight.Medium, color = primaryText)
                if (detail != null) Text(detail, fontSize = KType.caption, color = secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (value != null) {
                if (sc == SettingsScreen.WAZE) {
                    // The Waze switch state as a soft tinted status pill, next to the chevron.
                    val tint = if (s.wazeOn) iconBadgeTint(0x16A34AL, dark) else Vela.muted(dark)
                    Row(
                        Modifier.clip(CircleShape).background(tint.copy(alpha = if (dark) 0.18f else 0.12f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(tint))
                        Text(value, fontSize = KType.caption2, fontWeight = FontWeight.Medium, color = tint)
                    }
                } else {
                    Text(value, fontSize = KType.caption, color = secondaryText)
                }
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = secondaryText.copy(alpha = 0.7f), modifier = Modifier.size(22.dp))
        }
        if (!last) RowDivider()
    }
    // Things for the drive first, the app's own bits after.
    SettingsGroup("While driving") {
        item(SettingsScreen.DRIVING, "Routes, tolls", null, Icons.Rounded.DirectionsCar, 0x3B82F6)
        item(SettingsScreen.CAMERAS, "Warnings, cameras", null, Icons.Rounded.Speed, 0xEF4444)
        item(SettingsScreen.WAZE, if (WazeAlert.Kind.POLICE in Waze.shares) "Police, crashes" else "Closures, hazards",
            if (s.wazeOn) "On" else "Off", Icons.Rounded.WarningAmber, 0x7C3AED, last = true)
    }
    SettingsGroup("The app") {
        item(SettingsScreen.APPEARANCE, "Material You, map style", null, Icons.Rounded.Palette, 0x9333EA)
        item(SettingsScreen.MAP, "Theme, units", null, Icons.Rounded.Map, 0x0891B2)
        item(SettingsScreen.PLACES, null, null, Icons.Rounded.Home, 0x16A34A)
        item(SettingsScreen.PRIVACY, null, if (s.noGoogle) "No Google" else null, Icons.Rounded.Lock, 0x475569)
        item(SettingsScreen.ABOUT, Phone.appVersion.substringBefore(" ("), null, Icons.Rounded.Info, 0x64748B, last = true)
    }
}

@Composable
private fun DrivingSettings() {
    val s = AppSettings
    SettingsGroup("Routes") {
        ToggleRow("Avoid tolls", Icons.Filled.Toll, 0xF59E0B, s.avoidTolls) { s.avoidTolls = it }
        RowDivider()
        ToggleRow("Avoid highways", Icons.Filled.AddRoad, 0x1D4ED8, s.avoidHighways) { s.avoidHighways = it }
    }
    SettingsGroup(footer = if (isIos) "The next turn on the lock screen and in the Dynamic Island while you drive."
        else "The next turn in a notification while you drive. Turned off, Android still shows one small silent line while LancNav is guiding you.") {
        ToggleRow("Notifications", Icons.Filled.Notifications, 0x7C3AED, s.notifications) { s.notifications = it }
    }
    SettingsGroup("Voice") {
        ToggleRow("Voice guidance", Icons.AutoMirrored.Filled.VolumeUp, 0x3B82F6, s.voice) {
            // Switched here it means everything or nothing: "Alerts only" is the drive screen's button.
            s.voice = it; s.voiceAlertsOnly = false
        }
    }
}

@Composable
private fun CameraSettings() {
    val s = AppSettings
    SettingsGroup("Warnings") {
        ToggleRow("Say when a speed camera is ahead", Icons.Filled.RecordVoiceOver, 0xDC2626, s.cameraWarnings) { s.cameraWarnings = it }
        RowDivider()
        ToggleRow("Say when I'm over the speed limit", Icons.Filled.Speed, 0xEA580C, s.speedingAlert) { s.speedingAlert = it }
    }
    SettingsGroup("Show on the map and route", "Camera locations come from OpenStreetMap, and speed and red light cameras from Waze's map too. General surveillance cameras are not necessarily plate readers and are shown only on the map. These cameras and speed warnings work separately from Waze reports, and stay on when Waze reports are off. Some countries, like France and Germany, don't allow warnings of speed cameras, so check before you turn the voice on there.") {
        ToggleRow("Speed cameras", Icons.Filled.PhotoCamera, 0xDC2626, s.speedCameras) { s.speedCameras = it }
        RowDivider()
        ToggleRow("Red light cameras", Icons.Filled.Traffic, 0xC62828, s.redLightCameras) { s.redLightCameras = it }
        RowDivider()
        ToggleRow("Surveillance cameras", Icons.Filled.Videocam, 0x16A34A, s.surveillanceCameras) { s.surveillanceCameras = it }
        RowDivider()
        ToggleRow("License plate cameras (Flock)", Icons.Filled.Pin, 0x6B7280, s.plateCameras) { s.plateCameras = it }
    }
}

@Composable
private fun AppearanceSettings() {
    val s = AppSettings
    val active = LocalMapStyle.current
    var picker by remember { mutableStateOf(false) }
    fun choose(mode: MapStyleMode) {
        s.mapStyle = mode
        s.autoMapStyle = false
        picker = false
    }
    SettingsGroup {
        ToggleRow("Material You dynamic color", Icons.Filled.Palette, 0x7C3AED, s.materialYou,
            subtitle = "Wallpaper colors apply to buttons, switches, cards, and sheets") { s.materialYou = it }
        RowDivider()
        ToggleRow("Automatic Map Style", Icons.Filled.Contrast, 0x334155, s.autoMapStyle) { s.autoMapStyle = it }
        RowDivider()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).testTag("map_style_picker").tap { picker = true }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TintedIconBadge(Icons.Rounded.Map, 0x0891B2)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (s.autoMapStyle) active.label else "Manual style selection (${s.mapStyle.label})",
                    fontSize = KType.body, fontWeight = FontWeight.SemiBold, color = primaryText,
                )
                Text("Current: ${active.label} - ${active.description} (Tap to switch)",
                    fontSize = KType.caption, color = secondaryText)
            }
            Icon(Icons.Filled.UnfoldMore, null, tint = secondaryText, modifier = Modifier.size(20.dp))
        }
    }
    SettingsGroup(footer = "Automatic mode follows the time of day and the Theme setting. Choosing a style here switches to manual mode.") {
        Text("Automatic mode switches between Day 3D, Dusk Slate, and Night 3D. Manual mode keeps the selected map style.",
            fontSize = KType.caption, color = secondaryText, modifier = Modifier.padding(16.dp))
    }
    if (picker) {
        AlertDialog(
            onDismissRequest = { picker = false },
            title = { Text("Map Style") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MapStyleMode.entries.forEach { mode ->
                        val selected = active == mode
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).tap { choose(mode) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = { choose(mode) })
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(mode.label, fontSize = KType.body, fontWeight = FontWeight.SemiBold, color = primaryText)
                                Text(mode.description, fontSize = KType.caption, color = secondaryText)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton({ picker = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun MapSettings() {
    val s = AppSettings
    SettingsGroup {
        PickRow("Theme", Icons.Filled.Contrast, 0x334155, s.theme, ThemeMode.entries.toList(), { it.label }) { s.theme = it }
        RowDivider()
        PickRow("Distance units", Icons.Filled.Straighten, 0x0891B2, s.units, UnitsMode.entries.toList(), { it.label }) { s.units = it }
        RowDivider()
        ToggleRow("Parking button on the map", Icons.Filled.LocalParking, 0x3B82F6, s.parkingButton) { s.parkingButton = it }
    }
}

/** A row of choices like the iPhone's segmented control: the picked one lifted on a white tile. */
@Composable
fun <T> Segmented(options: List<T>, value: T, label: (T) -> String, set: (T) -> Unit) {
    val dark = LocalDark.current
    Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp)).background(Vela.chip(dark)).padding(2.dp)) {
        options.forEach { o ->
            val on = o == value
            Box(Modifier.weight(1f).fillMaxHeight().then(if (on) Modifier.shadow(1.dp, RoundedCornerShape(8.dp)) else Modifier)
                .clip(RoundedCornerShape(8.dp)).background(if (on) Vela.surface(dark) else Color.Transparent).tap { set(o) }
                .semantics { selected = on; contentDescription = label(o) },
                contentAlignment = Alignment.Center) {
                Text(label(o), fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = primaryText)
            }
        }
    }
}

@Composable
private fun PlacesSettings(model: AppModel) {
    val s = AppSettings
    SettingsGroup {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap { model.picking = PickKind.HOME }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingLabel("Home", Icons.Filled.Home, 0x16A34A, Modifier.weight(1f))
            Text(s.home?.name ?: "Set", color = secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
        }
        RowDivider()
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap { model.picking = PickKind.WORK }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingLabel("Work", Icons.Filled.Work, 0x9333EA, Modifier.weight(1f))
            Text(s.work?.name ?: "Set", color = secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
        }
    }
}

@Composable
private fun PrivacySettings() {
    val s = AppSettings
    SettingsGroup(footer = "Off (the usual): search, place details, routes and live traffic come from Google, asked anonymously with no account. On: everything comes from free open-data services instead and nothing goes to Google, but search and routes are less complete.") {
        ToggleRow("Use LancNav without Google", Icons.Filled.Lock, 0x475569, s.noGoogle) { s.noGoogle = it }
    }
}

@Composable
private fun AboutSettings(openDiagnostics: () -> Unit, openCredits: () -> Unit) {
    val dark = LocalDark.current
    @Composable
    fun next(title: String, icon: ImageVector, color: Long, go: () -> Unit) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap(go).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingLabel(title, icon, color, Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = secondaryText)
        }
    }
    SettingsGroup {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("Version", fontSize = KType.body, color = primaryText, modifier = Modifier.weight(1f))
            Text(Phone.appVersion.substringBefore(" ("), color = secondaryText)
        }
        HorizontalDivider(color = Vela.border(dark))
        Text("LancNav on GitHub", fontSize = KType.body, color = Vela.accentText(dark),
            modifier = Modifier.fillMaxWidth().tap { Phone.open("https://github.com/Lanc-City/ApexNav-") }.padding(horizontal = 16.dp, vertical = 14.dp))
    }
    SettingsGroup(footer = "Diagnostics makes a small file to send with a bug report.") {
        next("Share diagnostics", Icons.Filled.BugReport, 0x64748B, openDiagnostics)
        RowDivider()
        next("Credits and licences", Icons.Filled.Info, 0x475569, openCredits)
    }
}

/** Settings › About › Credits and licences: who ApexNav's maps, data and code come from. */
@Composable
private fun CreditsSettings() {
    val dark = LocalDark.current
    @Composable
    fun link(text: String, url: String) {
        Text(text, fontSize = KType.body, color = Vela.accentText(dark), modifier = Modifier.fillMaxWidth().tap { Phone.open(url) }.padding(horizontal = 16.dp, vertical = 14.dp))
    }
    SettingsGroup("Maps and data") {
        Text("Map \u00A9 OpenFreeMap, OpenMapTiles, OpenStreetMap contributors. Routing \u00A9 FOSSGIS OSRM. Imagery \u00A9 Esri.",
            fontSize = KType.subheadline, color = primaryText, modifier = Modifier.padding(16.dp))
    }
    SettingsGroup("Code", footer = "LancNav is based on ApexNav and is free software under the GPL-3.0.") {
        link("Live Waze reports the way SABRE Plus gets them (MIT)", "https://github.com/nicglazkov/highway-radar-sabre-plus")
        HorizontalDivider(color = Vela.border(dark))
        link("Ideas from Ausbloke's ApexNav fork", "https://github.com/NotDiscordOfficial/apexnav-maps")
        HorizontalDivider(color = Vela.border(dark))
        link("Google search and route reading built on Vela Maps (GPL-3.0)", "https://github.com/PimpinPumpkin/Vela")
    }
}

/** Is Waze answering? Two coloured lines, shown on Settings › About › Diagnostics. */
@Composable
fun WazeConnectionGroup() {
    fun whenText(at: Long): String { val m = ((nowMillis() - at) / 60_000).toInt(); return if (m < 1) "just now" else "$m min ago" }
    val connection: Pair<String, Color> = Waze.lastStatus?.let { st ->
        val w = whenText(st.atMillis)
        when (st.code) {
            200 -> "Closures working: ${st.count} reports, $w" to hex(0x188038)
            0 -> "Closures: no connection ($w)" to hex(0xF59E0B)
            401, 403 -> "Closures: Waze turned LancNav away ($w). It may work again later." to Color.Red
            -1 -> "Closures: Waze sent something LancNav can't read ($w)" to Color.Red
            else -> "Closures: Waze error ${st.code} ($w)" to hex(0xF59E0B)
        }
    } ?: ("Closures: checked once you open the map at city zoom" to Color.Gray)
    val live: Pair<String, Color> = WazeLive.lastStatus?.let { st ->
        val w = whenText(st.atMillis)
        when (st.code) {
            200 -> "Driver reports working: ${st.summary}, $w" to hex(0x188038)
            0 -> "Driver reports: no connection ($w)" to hex(0xF59E0B)
            401 -> "Driver reports: Waze turned LancNav away ($w). It may work again later." to Color.Red
            440 -> "Driver reports: reconnecting to Waze ($w)" to hex(0xF59E0B)
            -1 -> "Driver reports: Waze sent something LancNav can't read ($w)" to Color.Red
            else -> "Driver reports: Waze error ${st.code} ($w)" to hex(0xF59E0B)
        }
    } ?: ("Driver reports: checked once you open the map at city zoom" to Color.Gray)
    // What the hidden live map page saw, to send to whoever looks into it.
    SettingsGroup("Waze connection", footer = Waze.lastStatus?.takeIf { it.code != 200 }?.let { "Details: " + WazeWeb.note }) {
        for ((text, color) in listOf(connection, live)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                Text(text, fontSize = KType.subheadline, color = primaryText)
            }
        }
        Waze.lastStatus?.takeIf { it.code == 200 }?.let { st ->
            // What Waze actually sent, so it's easy to see if a kind has gone missing.
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text("Closures, last answer", fontSize = KType.subheadline, color = primaryText, modifier = Modifier.weight(1f))
                Text(st.summary, fontSize = KType.subheadline, color = secondaryText)
            }
        }
    }
}

/** Settings › Waze reports: which live Waze reports to show and warn about. */
@Composable
private fun WazeSettings() {
    val s = AppSettings
    val kinds = listOf(
        Triple(WazeAlert.Kind.POLICE, "Police & speed traps", null),
        Triple(WazeAlert.Kind.ACCIDENT, "Crashes", null),
        Triple(WazeAlert.Kind.HAZARD, "Road hazards", "Stopped cars, objects, potholes"),
        Triple(WazeAlert.Kind.WEATHER, "Weather", "Fog, ice, flooding"),
        Triple(WazeAlert.Kind.ROADWORKS, "Construction", null),
        Triple(WazeAlert.Kind.CLOSURE, "Road closures", null),
        Triple(WazeAlert.Kind.JAM, "Traffic jams", null),
    )
    SettingsGroup(footer = if (s.noGoogle) "Off while \"Use LancNav without Google\" is on, since Waze belongs to Google."
        else "Pulls live driver reports and closures anonymously from Waze (no account info shared). Uses your approximate location and may change if Waze updates its feed.") {
        ToggleRow("Use Waze reports", null, 0, s.waze, enabled = !s.noGoogle) { s.waze = it }
    }
    if (s.wazeOn) {
        val dark = LocalDark.current
        SettingsGroup("Show and warn about") {
            // Only what Waze still shares: no switches that can't do anything.
            kinds.filter { it.first in Waze.shares }.forEachIndexed { i, (k, label, subtitle) ->
                if (i > 0) RowDivider()
                ToggleRow(label, null, 0, k in s.wazeKinds, subtitle = subtitle, leading = { WazeSettingBadge(k) }) { on ->
                    s.wazeKinds = if (on) s.wazeKinds + k else s.wazeKinds - k
                }
            }
        }
        SettingsGroup("Alerts", "While navigating, a card pops up for reports on your route, only ones made by drivers going your way.") {
            ToggleRow("Show reports on the map", null, 0, s.wazeOnMap) { s.wazeOnMap = it }
            HorizontalDivider(color = Vela.border(dark))
            ToggleRow("Chime and say them while navigating", null, 0, s.wazeVoice) { s.wazeVoice = it }
        }
    }
}

/** Circular tinted badge for a Waze report kind in settings: soft tinted circle with a rounded icon. */
@Composable
private fun WazeSettingBadge(kind: WazeAlert.Kind) {
    val icon = when (kind) {
        WazeAlert.Kind.POLICE -> Icons.Rounded.LocalPolice
        WazeAlert.Kind.ACCIDENT -> Icons.Rounded.CarCrash
        WazeAlert.Kind.HAZARD -> Icons.Rounded.Warning
        WazeAlert.Kind.WEATHER -> Icons.Rounded.Thunderstorm
        WazeAlert.Kind.ROADWORKS -> Icons.Rounded.Construction
        WazeAlert.Kind.CLOSURE -> Icons.Rounded.Block
        WazeAlert.Kind.JAM -> Icons.Rounded.Traffic
    }
    val color = when (kind) {
        WazeAlert.Kind.POLICE -> 0x3B82F6L
        WazeAlert.Kind.ACCIDENT -> 0xDC2626L
        WazeAlert.Kind.HAZARD -> 0xF59E0BL
        WazeAlert.Kind.WEATHER -> 0x06B6D4L
        WazeAlert.Kind.ROADWORKS -> 0xF97316L
        WazeAlert.Kind.CLOSURE -> 0xDC2626L
        WazeAlert.Kind.JAM -> 0xEF4444L
    }
    TintedIconBadge(icon, color)
}

// Layers

@Composable
fun LayersSheet(liveCount: Int? = null, close: () -> Unit) {
    val s = AppSettings
    val dark = LocalDark.current
    // Opens fully, so its second row of buttons is never left under the gesture bar.
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Vela.sheet(dark), dragHandle = null) {
        Column(Modifier.padding(20.dp).navigationBarsPadding().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Layers", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = primaryText, modifier = Modifier.weight(1f))
                CircleIconButton(Icons.Filled.Close, onClick = close)
            }
            Text("Map type", fontSize = KType.subheadline, fontWeight = FontWeight.SemiBold, color = secondaryText)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LayerTile("Default", !s.satellite, { Icon(Icons.Outlined.Map, null, tint = primaryText, modifier = Modifier.size(28.dp)) }) { s.satellite = false }
                LayerTile("Satellite", s.satellite, { Icon(Icons.Filled.Public, null, tint = primaryText, modifier = Modifier.size(28.dp)) }) { s.satellite = true }
            }
            Text("Map theme", fontSize = KType.subheadline, fontWeight = FontWeight.SemiBold, color = secondaryText)
            Segmented(
                listOf(ThemeMode.AUTO, ThemeMode.LIGHT, ThemeMode.DUSK, ThemeMode.DARK),
                s.theme,
                { when (it) { ThemeMode.AUTO -> "Auto"; ThemeMode.LIGHT -> "Day"; ThemeMode.DUSK -> "Dusk"; ThemeMode.DARK -> "Night"; else -> it.label } },
            ) { s.theme = it }
            Text("Map details", fontSize = KType.subheadline, fontWeight = FontWeight.SemiBold, color = secondaryText)
            val tiles = mutableListOf<@Composable () -> Unit>()
            @Composable fun ic(v: ImageVector) = Icon(v, null, tint = primaryText, modifier = Modifier.size(28.dp))
            tiles += { LayerTile("Traffic", s.traffic, { ic(Icons.Filled.Traffic) }) { s.traffic = !s.traffic } }
            tiles += { LayerTile("Transit", s.transitLines, { ic(Icons.Filled.Tram) }) { s.transitLines = !s.transitLines } }
            tiles += { LayerTile("Terrain", s.terrain, { ic(Icons.Filled.Terrain) }) { s.terrain = !s.terrain } }
            tiles += { LayerTile("Speed cameras", s.speedCameras, { CameraBadge(RoadCamera.Kind.SPEED, 34.dp) }) { s.speedCameras = !s.speedCameras } }
            tiles += { LayerTile("Red light cameras", s.redLightCameras, { CameraBadge(RoadCamera.Kind.RED_LIGHT, 34.dp) }) { s.redLightCameras = !s.redLightCameras } }
            tiles += { LayerTile("Plate cameras", s.plateCameras, { CameraBadge(RoadCamera.Kind.PLATE, 34.dp) }) { s.plateCameras = !s.plateCameras } }
            tiles += { LayerTile("Surveillance", s.surveillanceCameras, { ic(Icons.Filled.Videocam) }) { s.surveillanceCameras = !s.surveillanceCameras } }
            // Waze belongs to Google: with "Use ApexNav without Google" on, its tiles would do nothing, so they're left out.
            if (!s.noGoogle) tiles += {
                LayerTile("Waze reports", s.wazeOn && s.wazeOnMap, { WazeBadge(if (WazeAlert.Kind.POLICE in Waze.shares) WazeAlert.Kind.POLICE else WazeAlert.Kind.CLOSURE, 34.dp) }) {
                    if (s.waze && s.wazeOnMap) s.wazeOnMap = false else { s.waze = true; s.wazeOnMap = true }
                }
            }
            tiles.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) { row.forEach { t -> Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { t() } }; repeat(3 - row.size) { Spacer(Modifier.weight(1f)) } }
            }
            // How many live Waze reports are on the map now (it used to be a label on the map itself).
            if (liveCount != null && s.wazeOn && s.wazeOnMap) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF22C55E)))
                    Text("Live from Waze · $liveCount report${if (liveCount == 1) "" else "s"} on the map", fontSize = KType.subheadline,
                        fontWeight = FontWeight.SemiBold, color = secondaryText)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun LayerTile(title: String, on: Boolean, icon: @Composable () -> Unit, onClick: () -> Unit) {
    val dark = LocalDark.current
    // The whole cell wide, so a two-word name has room and every tile lines up with the ones above.
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).tap(onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(74.dp, 64.dp).clip(RoundedCornerShape(14.dp)).background(Vela.chip(dark))
            .border(3.dp, if (on) Vela.accent(dark) else Color.Transparent, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { icon() }
        Text(title, fontSize = KType.caption, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) Vela.accent(dark) else primaryText,
            textAlign = TextAlign.Center, maxLines = 2)
    }
}

// Choosing home or work

/** Choosing home or work: type an address or place, or use where you are now. */
@Composable
fun PlacePicker(model: AppModel, kind: PickKind) {
    val s = AppSettings
    val title = if (kind == PickKind.HOME) "Home" else "Work"
    val current = if (kind == PickKind.HOME) s.home else s.work
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var task by remember { mutableStateOf<Job?>(null) }
    fun close() { model.picking = null }
    fun pick(p: Place) { if (kind == PickKind.HOME) model.setHome(p) else model.setWork(p); close() }

    /** As you type: quick suggestions. On Search: a full search. */
    fun lookUp(text: String, full: Boolean) {
        task?.cancel()
        val q = text.trim()
        if (q.length < 2) { found = emptyList(); searching = false; return }
        searching = true
        val center = model.userLatLng ?: model.viewport.first
        val useGoogle = !s.noGoogle
        task = scope.launch {
            if (!full) delay(300)
            val places = withContext(Dispatchers.IO) {
                if (full) PlaceSearch.search(q, center, 50_000.0, useGoogle).places
                else {
                    var out = if (useGoogle) runCatching { GoogleClient.shared.suggest(q, center, 50_000.0).places }.getOrDefault(emptyList()) else emptyList()
                    if (out.isEmpty()) out = runCatching { Photon.search(q, center, 10) }.getOrDefault(emptyList())
                    out
                }
            }
            found = places.take(20)
            searching = false
        }
    }

    @Composable
    fun row(p: Place) {
        Row(Modifier.fillMaxWidth().tap { pick(p) }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Filled.Place, null, tint = Vela.closed, modifier = Modifier.size(28.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = primaryText, maxLines = 2)
                p.address?.takeIf { it != p.name }?.let { Text(it, fontSize = 15.sp, color = secondaryText, maxLines = 2) }
            }
            model.userLatLng?.let { Text(Fmt.distance(it.distanceTo(p.location)), fontSize = 15.sp, color = secondaryText) }
        }
    }

    PickerPage("Set ${title.lowercase()}", ::close) {
        PickerSearchField(query, { query = it; lookUp(it, false) }, "Address or place") { lookUp(query, true) }
        LazyColumn(Modifier.fillMaxSize()) {
            if (query.isBlank()) {
                item {
                    val can = model.userLatLng != null && !locating
                    Row(Modifier.fillMaxWidth().tap {
                        val me = model.userLatLng ?: return@tap
                        if (locating) return@tap
                        locating = true
                        scope.launch {
                            val near = withContext(Dispatchers.IO) { runCatching { Photon.reverse(me) }.getOrNull() }
                            val p = Place(id = "${kind.name.lowercase()}:${me.lat},${me.lng}", name = near?.name ?: title, location = me, source = "osm", address = near?.address)
                            locating = false
                            pick(p)
                        }
                    }.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Vela.routeBlue.copy(alpha = if (can) 1f else 0.4f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.MyLocation, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Text("Use where I am now", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = primaryText.copy(alpha = if (can) 1f else 0.4f), modifier = Modifier.weight(1f))
                        if (locating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                    Text(if (model.location.denied) "Location is off for LancNav, so type the address instead." else "Or type the address or place above.",
                        fontSize = KType.caption, color = secondaryText, modifier = Modifier.padding(horizontal = 18.dp))
                }
                if (current != null) {
                    item { SectionTitle("Now set to") }
                    item { row(current) }
                    item {
                        Row(Modifier.fillMaxWidth().tap { if (kind == PickKind.HOME) model.setHome(null) else model.setWork(null); close() }
                            .padding(horizontal = 18.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.Delete, null, tint = Vela.closed)
                            Text("Remove ${title.lowercase()}", color = Vela.closed)
                        }
                    }
                }
            } else if (found.isNotEmpty()) {
                items(found, key = { it.id }) { row(it) }
            } else if (searching) {
                item {
                    Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text("Searching…", color = secondaryText)
                    }
                }
            } else item {
                Text(Connectivity.explain("Nothing found yet. Keep typing, or try an address or place."), color = secondaryText, modifier = Modifier.padding(18.dp))
            }
        }
    }
}
