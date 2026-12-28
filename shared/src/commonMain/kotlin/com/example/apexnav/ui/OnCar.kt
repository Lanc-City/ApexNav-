package com.example.apexnav.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.example.apexnav.*

/** The phone while ApexNav is on the car's screen (Android Auto): the map is over there, so here is just a card. */
@Composable
fun OnCarScreen(model: AppModel) {
    val dark = LocalDark.current
    Column(Modifier.fillMaxSize().background(Vela.ground(dark)).systemBarsPadding().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.DirectionsCar, null, Modifier.size(72.dp), tint = Vela.accent(dark))
        Text("LancNav is on your car's screen", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = primaryText, textAlign = TextAlign.Center)
        val nav = model.nav
        Text(if (nav != null && !nav.arrived) "Driving to ${nav.destination.name}" else "Pick where to go on the car's screen. Unplug to use LancNav here again.",
            fontSize = KType.body, color = secondaryText, textAlign = TextAlign.Center)
        if (nav != null) PillButton("End trip", Icons.Filled.Close, modifier = Modifier.padding(top = 10.dp)) { model.endNavigation() }
    }
}

/** The car arrow over the map on a car's screen: the same disc as on the phone, at the spot the driving camera keeps the car. */
@Composable
fun CarScreenPuck(model: AppModel, widthDp: Float) {
    if (model.glide.carMapPuck || (model.nav == null && model.cruise == null) || !model.glide.carOnScreen) return
    val dark = LocalDark.current
    val puck = remember(dark) { MapIcons.puck(dark) }
    val (x, y) = model.glide.carSpot(widthDp)
    Box(Modifier.offset((x - 92).dp, (y - 92).dp).size(184.dp), contentAlignment = Alignment.Center) {
        if (model.nav != null) Box(Modifier.fillMaxSize().graphicsLayer { scaleY = model.glide.carSquash }.clip(CircleShape)
            .background((if (dark) Color(0xFF60A5FA) else Color(0xFF2563EB)).copy(alpha = 0.13f)))
        Image(puck, null, Modifier.size(80.dp).graphicsLayer {
            scaleY = model.glide.carSquash
            rotationZ = model.glide.carTurn
        })
    }
}
