package com.shr3k35.fordhome.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.shr3k35.fordhome.data.FordConfig
import com.shr3k35.fordhome.data.GarageVehicle

/**
 * Connexion au compte Ford dans une page web intégrée. Quand Ford redirige vers
 * fordapp://userauthorized?code=..., on récupère le code et on termine la connexion.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(vm: AppViewModel, loading: Boolean) {
    var manual by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    val authUrl = remember(vm.pkce) { FordConfig.authorizeUrl(vm.pkce.challenge) }
    val uriHandler = LocalUriHandler.current

    Column(
        Modifier.fillMaxSize().background(C.Ground).statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text("Connexion Ford", color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                "Connecte-toi avec ton compte FordPass. Conseil : utilise un second compte partagé avec ta voiture.",
                color = C.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (loading) {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = C.Accent)
                    Text("Connexion en cours…", color = C.Muted, modifier = Modifier.padding(top = 12.dp))
                }
            } else if (!manual) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        CookieManager.getInstance().setAcceptCookie(true)
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            // Ford refuse parfois les WebView : on se présente comme Chrome mobile.
                            settings.userAgentString = settings.userAgentString.replace("; wv", "")
                            webViewClient = object : WebViewClient() {
                                private fun intercept(url: String?): Boolean {
                                    if (url != null && url.startsWith("fordapp://")) {
                                        vm.completeLogin(url)
                                        return true
                                    }
                                    return false
                                }

                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                    intercept(request.url.toString())

                                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                    if (intercept(url)) view.stopLoading() else super.onPageStarted(view, url, favicon)
                                }
                            }
                            loadUrl(authUrl)
                        }
                    },
                )
            } else {
                Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Si la connexion ne revient pas toute seule : ouvre le lien de connexion dans Chrome, " +
                            "connecte-toi, puis colle ici l'adresse qui commence par fordapp://",
                        color = C.Muted, fontSize = 13.sp
                    )
                    TextButton(onClick = { uriHandler.openUri(authUrl) }) {
                        Text("Ouvrir le lien de connexion dans le navigateur", color = C.AccentSoft)
                    }
                    OutlinedTextField(
                        value = pasted, onValueChange = { pasted = it },
                        label = { Text("fordapp://userauthorized?code=…") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { vm.completeLogin(pasted) },
                        enabled = pasted.contains("code="),
                        colors = ButtonDefaults.buttonColors(containerColor = C.Accent, contentColor = C.OnAccent),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) { Text("Valider", fontWeight = FontWeight.Bold) }
                }
            }
        }

        TextButton(onClick = { manual = !manual }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(if (manual) "Revenir à la page de connexion" else "La connexion ne marche pas ?", color = C.AccentSoft)
        }
    }
}

@Composable
fun PickVehicleScreen(vehicles: List<GarageVehicle>, onPick: (GarageVehicle) -> Unit, onLogout: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(C.Ground).statusBarsPadding().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Choisis ta voiture", color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (vehicles.isEmpty()) {
            Text("Aucun véhicule n'est associé à ce compte Ford.", color = C.Muted)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
            items(vehicles) { v ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Surface)
                        .clickable { onPick(v) }.padding(16.dp)
                ) {
                    Column {
                        Text(v.name, color = C.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(v.vin, color = C.Muted, fontSize = 12.sp)
                    }
                }
            }
        }
        TextButton(onClick = onLogout) { Text("Se déconnecter", color = C.AccentSoft) }
    }
}
