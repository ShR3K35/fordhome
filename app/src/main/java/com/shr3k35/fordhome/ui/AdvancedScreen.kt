package com.shr3k35.fordhome.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shr3k35.fordhome.data.Connection

/** Écran Avancé : toutes les valeurs brutes remontées par la voiture, en lecture seule. */
@Composable
fun AdvancedScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val rows by vm.metricsRows.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("Avancé", color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Toutes les valeurs remontées par la voiture. Lecture seule.", color = C.Muted, fontSize = 12.sp)
        }

        if (rows.isEmpty()) {
            Text(
                if (connection == Connection.CONNECTED) "En attente des données de la voiture…"
                else "Connexion à la voiture…",
                color = C.Faint, fontSize = 13.sp
            )
        } else {
            Text("${rows.size} indicateurs", color = C.Faint, fontSize = 12.sp)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Surface)
            ) {
                rows.forEachIndexed { i, r ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(r.label, color = C.Text, fontSize = 13.sp)
                            r.time?.let { Text(shortTime(it), color = C.Faint, fontSize = 10.sp) }
                        }
                        Text(r.value, color = C.AccentSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
                    }
                    if (i < rows.lastIndex) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                            androidx.compose.material3.HorizontalDivider(color = C.Ground)
                        }
                    }
                }
            }
        }
    }
}

/** Raccourcit un horodatage ISO en « 30/11 18:42 » si possible. */
private fun shortTime(iso: String): String = runCatching {
    val t = java.time.Instant.parse(iso).atZone(java.time.ZoneId.systemDefault())
    java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm").format(t)
}.getOrDefault(iso.take(16))
