package com.shr3k35.fordhome.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shr3k35.fordhome.data.ChargeState
import com.shr3k35.fordhome.data.Connection
import com.shr3k35.fordhome.data.LockState
import com.shr3k35.fordhome.data.VehicleStatus
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun fmt(v: Double, digits: Int = 0) = String.format(Locale.FRANCE, "%,.${digits}f", v)

@Composable
fun VehicleScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val status by vm.status.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val mode by vm.climateMode.collectAsStateWithLifecycle()
    val temp by vm.temperature.collectAsStateWithLifecycle()
    val s = status ?: VehicleStatus()

    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) { delay(20_000); now = System.currentTimeMillis() / 1000 }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // En-tête
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(vm.vehicleName, color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(updateText(status, connection, now), color = C.Muted, fontSize = 12.sp)
            }
            RoundIconButton(Ico.Refresh, "Actualiser", busy == Busy.REFRESH) { vm.refresh() }
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Ico.Logout, "Se déconnecter", false) { vm.logout() }
        }

        LockCard(s, busy == Busy.LOCK, enabled = busy == null && status != null) { vm.toggleLock() }
        EnergyCard(s)
        ControlsCard(
            s = s, busy = busy, mode = mode, temp = temp, enabled = status != null,
            onEngine = vm::toggleEngine, onMode = vm::setClimateMode,
            onTemp = vm::changeTemperature, onClimate = vm::toggleClimate,
        )

        // Petites cases d'état
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoTile("Vitres", when (s.windowsOpen) { null -> "—"; true -> "Ouvertes"; false -> "Fermées" }, Modifier.weight(1f))
            InfoTile("Pneus", when (s.tiresOk) { null -> "—"; true -> "Pression OK"; false -> "À vérifier" }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoTile("Kilométrage", s.odometerKm?.let { fmt(it) + " km" } ?: "—", Modifier.weight(1f))
            InfoTile("Batterie 12 V", when (s.lvBatteryOk) { null -> "—"; true -> "Bonne"; false -> "Faible" }, Modifier.weight(1f))
        }
    }
}

private fun updateText(status: VehicleStatus?, connection: Connection, now: Long): String {
    if (status == null) {
        return if (connection == Connection.CONNECTED) "Connecté, en attente des données…" else "Connexion à la voiture…"
    }
    val last = status.lastUpdate ?: return "Connecté"
    val minutes = (now - last) / 60
    val ago = when {
        minutes < 1 -> "à l'instant"
        minutes < 60 -> "il y a $minutes min"
        minutes < 24 * 60 -> "il y a ${minutes / 60} h"
        else -> "le " + DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH).format(Instant.ofEpochSecond(last).atZone(ZoneId.systemDefault()))
    }
    val live = if (connection == Connection.CONNECTED) "" else " · hors ligne"
    return "Mis à jour $ago$live"
}

@Composable
private fun RoundIconButton(icon: ImageVector, label: String, busy: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = !busy,
        modifier = Modifier.size(44.dp).clip(CircleShape).background(C.Surface).border(1.dp, C.Surface2, CircleShape)
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = C.Text, strokeWidth = 2.dp)
        else Icon(icon, contentDescription = label, tint = C.Text, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.Surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) { content() }
}

@Composable
private fun LockCard(s: VehicleStatus, busy: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val locked = s.lock == LockState.LOCKED
    val known = s.lock != LockState.UNKNOWN
    val bg = if (!known) C.Surface else if (locked) C.OkBg else C.WarnBg
    val border = if (!known) C.Surface2 else if (locked) C.OkBorder else C.WarnBorder
    val accent = if (!known) C.Muted else if (locked) C.Ok else C.Heat
    val title = when (s.lock) {
        LockState.LOCKED -> "Verrouillée"
        LockState.PARTLY -> "Partiellement verrouillée"
        LockState.UNLOCKED -> "Déverrouillée"
        LockState.UNKNOWN -> "Verrouillage inconnu"
    }
    val subtitle = when {
        s.doorsOpen.isNotEmpty() -> "Ouvert : " + s.doorsOpen.joinToString { doorName(it) }
        s.windowsOpen == true -> "Une vitre est ouverte"
        s.doorsOpen.isEmpty() && s.windowsOpen == false -> "Portes, coffre et vitres fermés"
        else -> "Portes et coffre fermés"
    }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(bg)
            .border(1.dp, border, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
            Icon(if (locked) Ico.Lock else Ico.LockOpen, contentDescription = null, tint = C.Ground, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFFB6BFCC), fontSize = 13.sp)
        }
        OutlinedButton(
            onClick = onToggle,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, C.Border),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = C.Ground, contentColor = C.Text),
            modifier = Modifier.height(44.dp)
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = C.Text, strokeWidth = 2.dp)
            else Text(if (locked) "Déverrouiller" else "Verrouiller", fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun doorName(code: String) = when (code.uppercase()) {
    "DRIVER", "FRONT_LEFT" -> "avant gauche"
    "PASSENGER", "FRONT_RIGHT" -> "avant droite"
    "REAR_LEFT" -> "arrière gauche"
    "REAR_RIGHT" -> "arrière droite"
    "TAILGATE", "REAR_HATCH", "LIFTGATE", "TRUNK" -> "coffre"
    "HOOD" -> "capot"
    else -> code.lowercase().replace('_', ' ')
}

@Composable
private fun EnergyCard(s: VehicleStatus) {
    Card {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Autonomie totale", color = C.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(s.totalRangeKm?.let { fmt(it) + " km" } ?: "—", color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Gauge(Ico.Battery, C.Accent, "Batterie", s.batterySoc, s.batteryRangeKm)
        val chargeLine = when (s.chargeState) {
            ChargeState.CHARGING -> buildString {
                append("En charge")
                s.chargePowerKw?.let { append(" · ").append(fmt(it, 1)).append(" kW") }
                s.minutesToFull?.let {
                    val end = Instant.now().plusSeconds(it * 60L).atZone(ZoneId.systemDefault())
                    append(" · pleine vers ").append(DateTimeFormatter.ofPattern("HH:mm").format(end))
                }
            }
            ChargeState.PLUGGED -> "Branchée, pas en charge"
            ChargeState.PAUSED -> "Branchée, charge en pause"
            ChargeState.SCHEDULED -> "Branchée, charge programmée"
            ChargeState.DISCONNECTED -> "Non branchée"
            ChargeState.UNKNOWN -> null
        }
        if (chargeLine != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.size(7.dp).clip(CircleShape)
                        .background(if (s.chargeState == ChargeState.CHARGING) C.Ok else C.Faint)
                )
                Text(chargeLine, color = C.AccentSoft, fontSize = 12.sp)
            }
        }
        Gauge(Ico.Fuel, C.Fuel, "Essence", s.fuelLevel, s.fuelRangeKm)
    }
}

@Composable
private fun Gauge(icon: ImageVector, color: Color, label: String, percent: Double?, rangeKm: Double?) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Text(label, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(rangeKm?.let { fmt(it) + " km" } ?: "—", color = C.Muted, fontSize = 14.sp)
            Text(
                percent?.let { fmt(it) + " %" } ?: "—", color = C.Text, fontSize = 16.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(56.dp)
            )
        }
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(C.Surface2)) {
            val f = ((percent ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat()
            if (f > 0f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(color))
        }
    }
}

@Composable
private fun ControlsCard(
    s: VehicleStatus, busy: Busy?, mode: ClimateMode, temp: Double, enabled: Boolean,
    onEngine: () -> Unit, onMode: (ClimateMode) -> Unit, onTemp: (Double) -> Unit, onClimate: () -> Unit,
) {
    val running = s.remoteStartActive
    val modeColor = if (mode == ClimateMode.HEAT) C.Heat else C.Cool
    Card {
        Text("Commandes à distance", color = C.Muted, fontSize = 13.sp)

        // Démarrage / arrêt
        Button(
            onClick = onEngine,
            enabled = enabled && busy == null,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, if (running) C.StopBorder else C.Accent),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (running) C.StopBg else C.Accent,
                contentColor = if (running) C.StopText else C.OnAccent,
                disabledContainerColor = C.Surface2, disabledContentColor = C.Muted,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (busy == Busy.ENGINE) CircularProgressIndicator(Modifier.size(22.dp), color = spinnerColor(running), strokeWidth = 2.dp)
                else Icon(Ico.Power, contentDescription = null, modifier = Modifier.size(24.dp))
                Column {
                    Text(if (running) "Arrêter le moteur" else "Démarrer le moteur", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (running) remoteStartText(s) else "Démarrage à distance",
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Chauffage / clim
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Ground).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Segment("Chauffage", mode == ClimateMode.HEAT, C.Heat, Modifier.weight(1f)) { onMode(ClimateMode.HEAT) }
            Segment("Climatisation", mode == ClimateMode.COOL, C.Cool, Modifier.weight(1f)) { onMode(ClimateMode.COOL) }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepButton("−", "Baisser la température") { onTemp(-0.5) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(fmt(temp, if (temp % 1.0 == 0.0) 0 else 1) + " °C", color = modeColor, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text("Température cible", color = C.Muted, fontSize = 11.sp)
            }
            StepButton("+", "Augmenter la température") { onTemp(0.5) }
        }

        val climLabel = when {
            running -> if (mode == ClimateMode.HEAT) "Arrêter le chauffage" else "Arrêter la clim"
            mode == ClimateMode.HEAT -> "Lancer le chauffage"
            else -> "Lancer la clim"
        }
        Button(
            onClick = onClimate,
            enabled = enabled && busy == null,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, modeColor),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (running) C.Ground else modeColor,
                contentColor = if (running) modeColor else C.Ground,
                disabledContainerColor = C.Surface2, disabledContentColor = C.Muted,
            ),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (busy == Busy.CLIMATE) CircularProgressIndicator(Modifier.size(20.dp), color = if (running) modeColor else C.Ground, strokeWidth = 2.dp)
            else Text(climLabel, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun spinnerColor(running: Boolean): Color = if (running) C.StopText else C.OnAccent

private fun remoteStartText(s: VehicleStatus): String {
    val end = s.remoteStartEndsAt ?: return "En marche"
    val mins = ((end - System.currentTimeMillis() / 1000) / 60).coerceAtLeast(0)
    return "En marche · arrêt auto dans $mins min"
}

@Composable
private fun Segment(label: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) C.Surface2 else Color.Transparent,
            contentColor = if (selected) color else C.Muted,
        ),
        elevation = null,
        modifier = modifier.height(44.dp)
    ) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun StepButton(symbol: String, label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, C.Border),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = C.Ground, contentColor = C.Text),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.size(48.dp)
    ) {
        Text(symbol, fontSize = 22.sp, modifier = Modifier.semanticsLabel(label))
    }
}

@Composable
private fun InfoTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(C.Surface).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, color = C.Muted, fontSize = 12.sp)
        Text(value, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp))
    }
}

/** Libellé lu par TalkBack pour les boutons qui n'affichent qu'un symbole. */
private fun Modifier.semanticsLabel(label: String): Modifier =
    this.semantics { contentDescription = label }
