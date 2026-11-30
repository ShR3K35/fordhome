package com.shr3k35.fordhome.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import java.util.Locale

private fun temp(v: Double?): String =
    v?.let { String.format(Locale.FRANCE, "%.0f°", it) } ?: "—"

/**
 * Image du véhicule avec la température intérieure posée dessus, et la température
 * extérieure dans un coin, en dehors de la voiture.
 */
@Composable
fun VehicleImageCard(imageUrl: String?, cabinTempC: Double?, outsideTempC: Double?) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.Surface)
    ) {
        // Température extérieure : coin haut-gauche, hors de la voiture
        Column(Modifier.align(Alignment.TopStart).padding(14.dp)) {
            Text("Extérieur", color = C.Muted, fontSize = 11.sp)
            Text(temp(outsideTempC), color = C.Cool, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        Box(
            Modifier.fillMaxWidth().padding(top = 8.dp).height(150.dp),
            contentAlignment = Alignment.Center
        ) {
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl, contentDescription = "Image du véhicule",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 70.dp)
                )
            } else {
                Icon(Ico.Car, contentDescription = null, tint = C.Surface2, modifier = Modifier.size(96.dp))
            }
            // Température intérieure : au centre, sur la voiture
            Column(
                Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xCC0E1116)).padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Intérieur", color = C.Muted, fontSize = 10.sp)
                Text(temp(cabinTempC), color = C.Heat, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Carte avec la dernière position GPS connue de la voiture. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LocationCard(lat: Double?, lon: Double?) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.Surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Position", color = C.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (lat != null && lon != null) {
                Text(
                    "Ouvrir dans Maps", color = C.AccentSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                        val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(Voiture)")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    }.padding(4.dp)
                )
            }
        }

        if (lat == null || lon == null) {
            Box(
                Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(14.dp)).background(C.Ground),
                contentAlignment = Alignment.Center
            ) {
                Text("Position non disponible", color = C.Faint, fontSize = 13.sp)
            }
            return@Column
        }

        // Coordonnées en texte : visibles même si la carte ne charge pas.
        Text(
            String.format(Locale.US, "%.5f, %.5f", lat, lon),
            color = C.Faint, fontSize = 12.sp
        )

        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp)).background(C.Ground)) {
            // key() : on ne (re)crée la WebView que si la position change, sinon elle
            // se rechargerait à chaque donnée reçue et resterait blanche.
            key(lat, lon) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = WebViewClient()
                            setBackgroundColor(0xFF0E1116.toInt())
                            loadDataWithBaseURL("https://unpkg.com", mapHtml(lat, lon), "text/html", "utf-8", null)
                        }
                    }
                )
            }
        }
    }
}

private fun mapHtml(lat: Double, lon: Double): String = """
<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"/>
<style>html,body,#m{height:100%;margin:0;background:#0E1116}</style></head>
<body><div id="m"></div>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<script>
  var map=L.map('m',{zoomControl:false,attributionControl:false}).setView([$lat,$lon],15);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19}).addTo(map);
  L.circleMarker([$lat,$lon],{radius:9,color:'#5B9BFF',fillColor:'#5B9BFF',fillOpacity:1,weight:3}).addTo(map);
</script></body></html>
""".trimIndent()
