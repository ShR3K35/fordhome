package com.shr3k35.fordhome.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shr3k35.fordhome.data.ClimateSettings
import com.shr3k35.fordhome.data.Schedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private val DAY_LETTERS = listOf(
    DayOfWeek.MONDAY to "L", DayOfWeek.TUESDAY to "M", DayOfWeek.WEDNESDAY to "M",
    DayOfWeek.THURSDAY to "J", DayOfWeek.FRIDAY to "V", DayOfWeek.SATURDAY to "S", DayOfWeek.SUNDAY to "D",
)

@Composable
fun ScheduleScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Schedule?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("Démarrages programmés", color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(
                "À l'heure choisie, l'app démarre la voiture avec tes réglages. Le démarrage à distance " +
                    "dure environ 15 min : pour partir à 8:15 au chaud, programme 8:00.",
                color = C.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (!vm.canScheduleExact) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.WarnBg)
                    .border(1.dp, C.WarnBorder, RoundedCornerShape(14.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Pour un déclenchement à l'heure exacte, autorise les « alarmes et rappels » pour FordHome.",
                    color = Color(0xFFFFC9A3), fontSize = 13.sp
                )
                Text(
                    "Ouvrir les réglages", color = C.AccentSoft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${context.packageName}")))
                        }
                    }.padding(4.dp)
                )
            }
        }

        if (schedules.isEmpty()) {
            Text("Aucun démarrage programmé.", color = C.Faint, fontSize = 13.sp)
        }

        schedules.forEach { s ->
            ScheduleRow(
                s,
                onToggle = { vm.toggleSchedule(s.id, it) },
                onEdit = { editing = s; showEditor = true },
                onDelete = { vm.deleteSchedule(s.id) },
            )
        }

        Button(
            onClick = { editing = null; showEditor = true },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.Accent, contentColor = C.OnAccent),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("Ajouter un démarrage", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }

    if (showEditor) {
        ScheduleEditor(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { vm.saveSchedule(it); showEditor = false },
        )
    }
}

@Composable
private fun ScheduleRow(s: Schedule, onToggle: (Boolean) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Surface)
            .clickable(onClick = onEdit).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "%02d:%02d".format(s.hour, s.minute),
                color = if (s.enabled) C.Text else C.Faint, fontSize = 26.sp, fontWeight = FontWeight.Bold
            )
            Text(whenText(s), color = C.Muted, fontSize = 13.sp)
            Text(climateText(s.climate), color = C.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Switch(
                checked = s.enabled, onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = C.Accent, checkedThumbColor = C.Text,
                    uncheckedTrackColor = C.Border, uncheckedThumbColor = C.Text, uncheckedBorderColor = C.Border,
                )
            )
            Text("Supprimer", color = C.StopText, fontSize = 12.sp, modifier = Modifier.clickable(onClick = onDelete).padding(4.dp))
        }
    }
}

private fun whenText(s: Schedule): String {
    if (!s.weekly) {
        val d = LocalDate.ofEpochDay(s.dateEpochDay)
        return "Le " + d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
    }
    if (s.days.size == 7) return "Tous les jours"
    if (s.days == setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)) return "En semaine"
    return DayOfWeek.values().filter { it in s.days }
        .joinToString(" ") { it.getDisplayName(java.time.format.TextStyle.SHORT, Locale.FRENCH).replaceFirstChar { c -> c.uppercase() } }
        .ifEmpty { "Aucun jour" }
}

private fun climateText(c: ClimateSettings): String = buildList {
    add(String.format(Locale.FRANCE, "%.0f°", c.temperatureC))
    if (c.defrost) add("dégivrage")
    if (c.heatedSeats) add("sièges")
    if (c.heatedWheel) add("volant")
}.joinToString(" · ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleEditor(initial: Schedule?, onDismiss: () -> Unit, onSave: (Schedule) -> Unit) {
    var weekly by remember { mutableStateOf(initial?.weekly ?: true) }
    var days by remember { mutableStateOf(initial?.days ?: setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)) }
    var dateEpochDay by remember { mutableStateOf(initial?.dateEpochDay?.takeIf { it > 0 } ?: LocalDate.now().toEpochDay()) }
    var temp by remember { mutableStateOf(initial?.climate?.temperatureC ?: 21.0) }
    var defrost by remember { mutableStateOf(initial?.climate?.defrost ?: true) }
    var seats by remember { mutableStateOf(initial?.climate?.heatedSeats ?: false) }
    var wheel by remember { mutableStateOf(initial?.climate?.heatedWheel ?: false) }
    val timeState = rememberTimePickerState(
        initialHour = initial?.hour ?: 8, initialMinute = initial?.minute ?: 0, is24Hour = true
    )
    var showTime by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    Schedule(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        enabled = true, weekly = weekly,
                        hour = timeState.hour, minute = timeState.minute,
                        days = if (weekly) days else emptySet(),
                        dateEpochDay = if (weekly) 0 else dateEpochDay,
                        climate = ClimateSettings(temp, defrost, seats, wheel),
                    )
                )
            }, enabled = !weekly || days.isNotEmpty()) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
        title = { Text(if (initial == null) "Nouveau démarrage" else "Modifier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Type
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.Ground).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegItem("Hebdomadaire", weekly, Modifier.weight(1f)) { weekly = true }
                    SegItem("Une fois", !weekly, Modifier.weight(1f)) { weekly = false }
                }

                // Heure
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Heure", color = C.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(
                        "%02d:%02d".format(timeState.hour, timeState.minute),
                        color = C.Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { showTime = true }.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                if (weekly) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DAY_LETTERS.forEach { (day, letter) ->
                            val on = day in days
                            Box(
                                Modifier.weight(1f).height(40.dp).clip(CircleShape)
                                    .background(if (on) C.Accent else C.Surface2)
                                    .clickable { days = if (on) days - day else days + day },
                                contentAlignment = Alignment.Center
                            ) { Text(letter, color = if (on) C.OnAccent else C.Muted, fontWeight = FontWeight.Bold) }
                        }
                    }
                } else {
                    val d = LocalDate.ofEpochDay(dateEpochDay)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Date", color = C.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text("−1 j", color = C.AccentSoft, modifier = Modifier.clickable { if (dateEpochDay > LocalDate.now().toEpochDay()) dateEpochDay-- }.padding(8.dp))
                        Text(d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH)), color = C.Text, fontSize = 14.sp)
                        Text("+1 j", color = C.AccentSoft, modifier = Modifier.clickable { dateEpochDay++ }.padding(8.dp))
                    }
                }

                // Climat
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Température", color = C.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text("−", color = C.Text, fontSize = 22.sp, modifier = Modifier.clickable { temp = (temp - 0.5).coerceAtLeast(16.0) }.padding(horizontal = 12.dp))
                    Text(String.format(Locale.FRANCE, if (temp % 1.0 == 0.0) "%.0f °C" else "%.1f °C", temp), color = C.Text, fontWeight = FontWeight.Bold)
                    Text("+", color = C.Text, fontSize = 22.sp, modifier = Modifier.clickable { temp = (temp + 0.5).coerceAtMost(28.0) }.padding(horizontal = 12.dp))
                }
                ToggleRow("Dégivrage", "Pare-brise et lunette arrière", defrost) { defrost = it }
                ToggleRow("Sièges chauffants", "Si équipés", seats) { seats = it }
                ToggleRow("Volant chauffant", "Si équipé", wheel) { wheel = it }
            }
        }
    )

    if (showTime) {
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = { TextButton(onClick = { showTime = false }) { Text("OK") } },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state = timeState) } }
        )
    }
}

@Composable
private fun SegItem(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(8.dp))
            .background(if (selected) C.Surface2 else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (selected) C.Text else C.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}
