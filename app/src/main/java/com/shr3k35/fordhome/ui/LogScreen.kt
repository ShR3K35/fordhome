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
import com.shr3k35.fordhome.data.CarMessage
import com.shr3k35.fordhome.data.LogEntry
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Écran Journal : messages de la voiture + journal technique des changements reçus. */
@Composable
fun LogScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val messages by vm.messages.collectAsStateWithLifecycle()
    val messagesNote by vm.messagesNote.collectAsStateWithLifecycle()
    val log by vm.liveLog.collectAsStateWithLifecycle()

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("Journal", color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Messages de la voiture et changements reçus en direct.", color = C.Muted, fontSize = 12.sp)
        }

        Text("Messages de la voiture", color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        messagesNote?.let { Text(it, color = C.Faint, fontSize = 12.sp) }
        if (messages.isEmpty() && messagesNote == null) {
            Text("Aucun message.", color = C.Faint, fontSize = 13.sp)
        }
        messages.forEach { MessageCard(it) }

        Text("Journal technique", color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
        Text("Chaque valeur reçue de la voiture depuis l'ouverture de l'app.", color = C.Faint, fontSize = 11.sp)
        if (log.isEmpty()) {
            Text("En attente de données…", color = C.Faint, fontSize = 13.sp)
        } else {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Surface).padding(vertical = 4.dp)) {
                log.forEach { LogRow(it) }
            }
        }
    }
}

@Composable
private fun MessageCard(m: CarMessage) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Surface).padding(14.dp)
    ) {
        Text(m.title, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (m.body.isNotBlank()) Text(m.body, color = C.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp))
        val date = prettyDate(m.date)
        if (date.isNotBlank()) Text(date, color = C.Faint, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun LogRow(e: LogEntry) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(clock(e.timeMillis), color = C.Faint, fontSize = 11.sp, modifier = Modifier.padding(end = 10.dp))
        Text(e.label, color = C.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(e.value, color = C.AccentSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.padding(start = 8.dp))
    }
}

private fun clock(millis: Long): String =
    DateTimeFormatter.ofPattern("HH:mm:ss").format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

private fun prettyDate(raw: String): String = runCatching {
    val t = Instant.parse(raw).atZone(ZoneId.systemDefault())
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").format(t)
}.getOrDefault(raw.take(25))
