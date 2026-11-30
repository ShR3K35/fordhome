package com.shr3k35.fordhome.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shr3k35.fordhome.data.ChargeSession
import com.shr3k35.fordhome.data.ChargeStats
import com.shr3k35.fordhome.data.Period
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil

private fun num(v: Double, digits: Int) = String.format(Locale.FRANCE, "%,.${digits}f", v)
private fun kwh(v: Double) = (if (v >= 100) num(v, 0) else num(v, 1)) + " kWh"
private fun euros(v: Double) = num(v, 2) + " €"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsumptionScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val tariff by vm.tariff.collectAsStateWithLifecycle()
    val note by vm.historyNote.collectAsStateWithLifecycle()

    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    var anchorEpochDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var fromEpochDay by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(1).toEpochDay()) }
    var toEpochDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var selected by remember { mutableIntStateOf(-1) }
    var showRangePicker by remember { mutableStateOf(false) }
    var showTariff by remember { mutableStateOf(false) }

    val anchor = LocalDate.ofEpochDay(anchorEpochDay)
    val data = remember(sessions, period, anchorEpochDay, fromEpochDay, toEpochDay) {
        ChargeStats.compute(sessions, period, anchor, LocalDate.ofEpochDay(fromEpochDay), LocalDate.ofEpochDay(toEpochDay))
    }
    val lastNonZero = data.buckets.indexOfLast { it.kwh > 0.0 }
    val sel = if (selected in data.buckets.indices) selected else lastNonZero

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("Consommation", color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Énergie consommée pendant la recharge", color = C.Muted, fontSize = 12.sp)
        }

        // Sélecteur de période
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Surface).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Period.entries.forEach { p ->
                val on = p == period
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(9.dp))
                        .background(if (on) Color(0xFF2B3442) else Color.Transparent)
                        .clickable { period = p; selected = -1 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(p.label, color = if (on) C.Text else C.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }

        if (period == Period.CUSTOM) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Surface)
                    .border(1.dp, C.Border, RoundedCornerShape(12.dp))
                    .clickable { showRangePicker = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Ico.Calendar, contentDescription = null, tint = C.AccentSoft, modifier = Modifier.size(20.dp))
                Text(data.rangeLabel, color = C.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("Modifier", color = C.AccentSoft, fontSize = 13.sp)
            }
        } else {
            val next = ChargeStats.shift(period, anchor, 1)
            val nextStart = when (period) {
                Period.WEEK -> next.minusDays((next.dayOfWeek.value - 1).toLong())
                Period.MONTH -> next.withDayOfMonth(1)
                Period.YEAR -> next.withDayOfYear(1)
                else -> next
            }
            val canGoNext = !nextStart.isAfter(LocalDate.now())
            Row(verticalAlignment = Alignment.CenterVertically) {
                NavButton(Ico.Left, "Période précédente", true) {
                    anchorEpochDay = ChargeStats.shift(period, anchor, -1).toEpochDay(); selected = -1
                }
                Text(data.rangeLabel, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                NavButton(Ico.Right, "Période suivante", canGoNext) {
                    anchorEpochDay = ChargeStats.shift(period, anchor, 1).toEpochDay(); selected = -1
                }
            }
        }

        // Totaux
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Énergie", kwh(data.totalKwh), C.AccentSoft, Modifier.weight(1f))
            StatTile("Coût estimé", euros(data.totalKwh * tariff), C.Text, Modifier.weight(1f))
            StatTile("Recharges", data.sessions.size.toString(), C.Text, Modifier.weight(1f))
        }

        // Graphique
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.Surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (sel >= 0) data.buckets[sel].longLabel else "Aucune recharge sur cette période",
                    color = C.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (sel >= 0) Text(kwh(data.buckets[sel].kwh), color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            BarChart(data.buckets.map { it.kwh }, data.buckets.map { it.tick }, data.buckets.map { it.longLabel }, sel) { selected = it }
        }

        note?.let { Text(it, color = C.Faint, fontSize = 12.sp) }

        // Dernières recharges de la période
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Recharges de la période", color = C.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(
                    "Tarif ${num(tariff, 2)} €/kWh · modifier", color = C.AccentSoft, fontSize = 12.sp,
                    modifier = Modifier.clickable { showTariff = true }.padding(4.dp)
                )
            }
            if (data.sessions.isEmpty()) {
                Text("Aucune recharge enregistrée.", color = C.Faint, fontSize = 13.sp)
            }
            data.sessions.take(10).forEach { SessionRow(it, tariff) }
            if (sessions.isEmpty()) {
                Text(
                    "L'historique se remplit au fil des recharges : Ford ne donne que les 20 dernières, " +
                        "l'app les garde ensuite sur ton téléphone.",
                    color = C.Faint, fontSize = 12.sp
                )
            }
        }
    }

    if (showRangePicker) {
        val zoneUtc = ZoneOffset.UTC
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = LocalDate.ofEpochDay(fromEpochDay).atStartOfDay(zoneUtc).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = LocalDate.ofEpochDay(toEpochDay).atStartOfDay(zoneUtc).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showRangePicker = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null && state.selectedEndDateMillis != null,
                    onClick = {
                        val s = state.selectedStartDateMillis
                        val e = state.selectedEndDateMillis
                        if (s != null && e != null) {
                            fromEpochDay = Instant.ofEpochMilli(s).atZone(zoneUtc).toLocalDate().toEpochDay()
                            toEpochDay = Instant.ofEpochMilli(e).atZone(zoneUtc).toLocalDate().toEpochDay()
                            selected = -1
                        }
                        showRangePicker = false
                    }
                ) { Text("Valider") }
            },
            dismissButton = { TextButton(onClick = { showRangePicker = false }) { Text("Annuler") } }
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f))
        }
    }

    if (showTariff) {
        var text by remember { mutableStateOf(num(tariff, 4).trimEnd('0').trimEnd(',')) }
        AlertDialog(
            onDismissRequest = { showTariff = false },
            title = { Text("Prix du kWh") },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    suffix = { Text("€/kWh") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    text.replace(',', '.').replace(" ", "").toDoubleOrNull()?.takeIf { it >= 0 }?.let { vm.setTariff(it) }
                    showTariff = false
                }) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { showTariff = false }) { Text("Annuler") } }
        )
    }
}

@Composable
private fun NavButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(C.Surface)
            .border(1.dp, C.Surface2, RoundedCornerShape(12.dp))
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) C.Text else C.Surface2, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(C.Surface).padding(12.dp)) {
        Text(label, color = C.Muted, fontSize = 12.sp, maxLines = 1)
        Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun BarChart(values: List<Double>, ticks: List<String>, labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val max = values.maxOrNull() ?: 0.0
    val top = when {
        max <= 0.0 -> 2.0
        max > 60 -> ceil(max / 50.0) * 50.0
        else -> ceil(max / 2.0) * 2.0
    }
    val gap = if (values.size > 20) 2.dp else 6.dp
    val chartHeight = 150.dp

    Column {
        Text(num(top, 0) + " kWh", color = C.Faint, fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
        Box(Modifier.fillMaxWidth().height(chartHeight)) {
            // lignes de repère
            HorizontalDivider(Modifier.align(Alignment.TopStart), color = Color(0xFF2A313C))
            HorizontalDivider(Modifier.align(Alignment.CenterStart), color = Color(0xFF2A313C))
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
                values.forEachIndexed { i, v ->
                    val fraction = if (v <= 0.0) 0f else (v / top).toFloat().coerceIn(0.02f, 1f)
                    val color = when {
                        v <= 0.0 -> C.Surface2
                        i == selected -> C.Accent
                        else -> C.AccentDim
                    }
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .clickable { onSelect(i) }
                            .semantics { contentDescription = labels[i] + " : " + kwh(v) },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .then(if (fraction > 0f) Modifier.fillMaxHeight(fraction) else Modifier.height(2.dp))
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(color)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = Color(0xFF2A313C))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            ticks.forEach { t ->
                Text(t, color = C.Faint, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                    modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SessionRow(s: ChargeSession, tariff: Double) {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochSecond(s.start).atZone(zone)
    val end = Instant.ofEpochSecond(s.end).atZone(zone)
    val day = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH).format(start).replaceFirstChar { it.titlecase(Locale.FRENCH) }
    val hm = DateTimeFormatter.ofPattern("HH:mm")
    val minutes = (s.end - s.start) / 60
    val duration = if (minutes >= 60) "${minutes / 60} h ${"%02d".format(minutes % 60)}" else "$minutes min"
    val soc = if (s.socStart != null && s.socEnd != null) " · ${s.socStart} → ${s.socEnd} %" else ""
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Surface).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(day, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("${hm.format(start)} → ${hm.format(end)} · $duration$soc", color = C.Muted, fontSize = 12.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(kwh(s.energyKwh), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(euros(s.energyKwh * tariff), color = C.Muted, fontSize = 12.sp)
        }
    }
}
