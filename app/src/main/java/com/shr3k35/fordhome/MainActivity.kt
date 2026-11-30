package com.shr3k35.fordhome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shr3k35.fordhome.ui.AdvancedScreen
import com.shr3k35.fordhome.ui.AppViewModel
import com.shr3k35.fordhome.ui.C
import com.shr3k35.fordhome.ui.ConsumptionScreen
import com.shr3k35.fordhome.ui.LogScreen
import com.shr3k35.fordhome.ui.FordHomeTheme
import com.shr3k35.fordhome.ui.Ico
import com.shr3k35.fordhome.ui.LoginScreen
import com.shr3k35.fordhome.ui.PickVehicleScreen
import com.shr3k35.fordhome.ui.Screen
import com.shr3k35.fordhome.ui.ScheduleScreen
import com.shr3k35.fordhome.ui.VehicleScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FordHomeTheme { App(vm) }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.onForeground()
    }

    override fun onStop() {
        vm.onBackground()
        super.onStop()
    }
}

@Composable
private fun App(vm: AppViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    val scope = rememberCoroutineScope()
    LaunchedEffect(message) {
        message?.let {
            vm.consumeMessage()
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(it)
            }
        }
    }

    Scaffold(
        containerColor = C.Ground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding().padding(bottom = 72.dp)) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (val s = screen) {
                is Screen.Login -> LoginScreen(vm, loading)
                is Screen.PickVehicle -> PickVehicleScreen(s.vehicles, vm::selectVehicle, vm::logout)
                is Screen.Main -> MainTabs(vm)
            }
        }
    }
}

@Composable
private fun MainTabs(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(C.Ground)) {
        Box(Modifier.weight(1f).statusBarsPadding()) {
            when (tab) {
                0 -> VehicleScreen(vm)
                1 -> ScheduleScreen(vm)
                2 -> AdvancedScreen(vm)
                3 -> LogScreen(vm)
                else -> ConsumptionScreen(vm)
            }
        }
        HorizontalDivider(color = C.Surface2)
        Row(
            Modifier.fillMaxWidth().background(C.NavBar).navigationBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            NavItem("Véhicule", Ico.Car, tab == 0, Modifier.weight(1f)) { tab = 0 }
            NavItem("Départs", Ico.Calendar, tab == 1, Modifier.weight(1f)) { tab = 1 }
            NavItem("Avancé", Ico.Gauge, tab == 2, Modifier.weight(1f)) { tab = 2 }
            NavItem("Journal", Ico.Journal, tab == 3, Modifier.weight(1f)) { tab = 3 }
            NavItem("Conso", Ico.Chart, tab == 4, Modifier.weight(1f)) { tab = 4 }
        }
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (selected) C.Accent else C.Muted
    Column(
        modifier.clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
