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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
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
    val defrost by vm.defrost.collectAsStateWithLifecycle()
    val heatedSeats by vm.heatedSeats.collectAsStateWithLifecycle()
    val heatedWheel by vm.heatedWheel.collectAsStateWithLifecycle()
    val streamError by vm.streamError.collectAsStateWithLifecycle()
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(7.dp).clip(CircleShape)
                            .background(if (connection == Connection.CONNECTED) C.Ok else C.Heat)
                    )
                    Text(updateText(status, connection, now), color = C.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
                }
            }
            RoundIconButton(Ico.Refresh, "Actualiser", busy == Busy.REFRESH) { vm.refresh() }
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Ico.Logout, "Se déconnecter", false) { vm.logout() }
        }

        streamError?.let { err ->
            if (connection != Connection.CONNECTED) {
                Text(
                    err, color = Color(0xFFFFC9A3), fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.WarnBg)
                        .border(1.dp, C.WarnBorder, RoundedCornerShape(14.dp)).padding(12.dp)
                )
            }
        }

        VehicleImageCard(vm.vehicleImageUrl, s.cabinTempC, s.outsideTempC)
        LockCard(s, busy == Busy.LOCK, enabled = busy == null && status != null) { vm.toggleLock() }
        EnergyCard(s)
        ClimateCard(
            s = s, busy = busy, temp = temp, defrost = defrost,
            heatedSeats = heatedSeats, heatedWheel = heatedWheel, enabled = status != null,
            onTemp = vm::changeTemperature, onDefrost = vm::setDefrost,
            onSeats = vm::setHeatedSeats, onWheel = vm::setHeatedWheel, onToggle = vm::toggleClimate,
        )
        LocationCard(s.latitude, s.longitude)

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
    val live = connection == Connection.CONNECTED
    if (status == null) {
        return if (live) "Connecté, en attente des données…" else "Connexion à la voiture…"
    }
    val last = status.lastUpdate ?: return if (live) "En direct" else "Hors ligne · reconnexion…"
    val minutes = ((now - last) / 60).coerceAtLeast(0)
    val ago = when {
        minutes < 1 -> "à l'instant"
        minutes < 60 -> "il y a $minutes min"
        minutes < 24 * 60 -> "il y a ${minutes / 60} h"
        else -> "du " + DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH).format(Instant.ofEpochSecond(last).atZone(ZoneId.systemDefault()))
    }
    return if (live) "En direct · mis à jour $ago" else "Hors ligne · données " + (if (ago.startsWith("il y a")) "d'$ago" else ago)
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
            if (busy) {
                CircularProgressIndicator(Modifier.size(14.dp), color = C.Text, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Envoi…", fontWeight = FontWeight.SemiBold)
            } else {
                Text(if (locked) "Déverrouiller" else "Verrouiller", fontWeight = FontWeight.SemiBold)
            }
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
private fun ClimateCard(
    s: VehicleStatus, busy: Busy?, temp: Double, defrost: Boolean,
    heatedSeats: Boolean, heatedWheel: Boolean, enabled: Boolean,
    onTemp: (Double) -> Unit, onDefrost: (Boolean) -> Unit,
    onSeats: (Boolean) -> Unit, onWheel: (Boolean) -> Unit, onToggle: () -> Unit,
) {
    val running = s.remoteStartActive
    val pending = busy == Busy.CLIMATE
    val stateColor = when {
        pending -> C.Muted
        running -> C.Ok
        else -> C.Faint
    }
    val stateText = when {
        pending -> "Envoi à la voiture"
        running -> remoteStartText(s)
        else -> "Arrêtée"
    }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Climatisation à distance", color = C.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Box(Modifier.size(7.dp).clip(CircleShape).background(stateColor))
            Text(stateText, color = stateColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepButton("−", "Baisser la température") { onTemp(-0.5) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    fmt(temp, if (temp % 1.0 == 0.0) 0 else 1) + " °C",
                    color = if (temp >= 20.0) C.Heat else C.Cool, fontSize = 30.sp, fontWeight = FontWeight.Bold
                )
                Text("La voiture chauffe ou refroidit pour l'atteindre", color = C.Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
            StepButton("+", "Augmenter la température") { onTemp(0.5) }
        }

        ToggleRow("Dégivrage", "Pare-brise et lunette arrière chauffants", defrost, onDefrost)
        ToggleRow("Sièges chauffants", "Sièges avant, si équipés", heatedSeats, onSeats)
        ToggleRow("Volant chauffant", "Si équipé", heatedWheel, onWheel)

        Button(
            onClick = onToggle,
            enabled = enabled && busy == null,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, if (running) C.StopBorder else C.Accent),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (running) C.StopBg else C.Accent,
                contentColor = if (running) C.StopText else C.OnAccent,
                disabledContainerColor = C.Surface2, disabledContentColor = C.Text,
            ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            if (pending) {
                CircularProgressIndicator(Modifier.size(18.dp), color = C.Text, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Envoi à la voiture…", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            } else {
                Icon(Ico.Power, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(if (running) "Arrêter" else "Lancer la climatisation", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            when {
                pending -> "La voiture répond en 10 à 60 secondes"
                running -> "Démarrage à distance en cours"
                else -> "Démarre la voiture à distance, elle s'arrête seule"
            },
            color = C.Faint, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun remoteStartText(s: VehicleStatus): String {
    val end = s.remoteStartEndsAt ?: return "En marche"
    val mins = ((end - System.currentTimeMillis() / 1000) / 60).coerceAtLeast(0)
    return "En marche · arrêt auto dans $mins min"
}

@Composable
fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = C.Muted, fontSize = 12.sp)
        }
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = C.Accent, checkedThumbColor = C.Text,
                uncheckedTrackColor = C.Border, uncheckedThumbColor = C.Text, uncheckedBorderColor = C.Border,
            )
        )
    }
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
