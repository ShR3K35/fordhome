package com.shr3k35.fordhome.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shr3k35.fordhome.data.AuthExpiredException
import com.shr3k35.fordhome.data.ChargeHistoryStore
import com.shr3k35.fordhome.data.ChargeSession
import com.shr3k35.fordhome.data.CommandResult
import com.shr3k35.fordhome.data.Connection
import com.shr3k35.fordhome.data.FordApi
import com.shr3k35.fordhome.data.GarageVehicle
import com.shr3k35.fordhome.data.LockState
import com.shr3k35.fordhome.data.Pkce
import com.shr3k35.fordhome.data.SecureStore
import com.shr3k35.fordhome.data.TelemetryStream
import com.shr3k35.fordhome.data.VehicleStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

sealed interface Screen {
    data object Login : Screen
    data class PickVehicle(val vehicles: List<GarageVehicle>) : Screen
    data object Main : Screen
}

enum class ClimateMode { HEAT, COOL }

/** Action en cours d'exécution (pour afficher un indicateur sur le bon bouton). */
enum class Busy { LOCK, ENGINE, CLIMATE, REFRESH }

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val store = SecureStore(app)
    private val api = FordApi(store)
    private val stream = TelemetryStream(api, viewModelScope)
    private val history = ChargeHistoryStore(app)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** PKCE de la tentative de connexion en cours. */
    var pkce: Pkce = Pkce.create()
        private set

    private val _screen = MutableStateFlow<Screen>(Screen.Login)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    val status: StateFlow<VehicleStatus?> = stream.status
    val connection: StateFlow<Connection> = stream.connection

    private val _busy = MutableStateFlow<Busy?>(null)
    val busy: StateFlow<Busy?> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _sessions = MutableStateFlow(history.load())
    val sessions: StateFlow<List<ChargeSession>> = _sessions.asStateFlow()

    private val _historyNote = MutableStateFlow<String?>(null)
    val historyNote: StateFlow<String?> = _historyNote.asStateFlow()

    private val _tariff = MutableStateFlow(prefs.getFloat("tariff", 0.20f).toDouble())
    val tariff: StateFlow<Double> = _tariff.asStateFlow()

    private val _climateMode = MutableStateFlow(
        if (prefs.getString("climate_mode", "HEAT") == "COOL") ClimateMode.COOL else ClimateMode.HEAT
    )
    val climateMode: StateFlow<ClimateMode> = _climateMode.asStateFlow()

    private val _temperature = MutableStateFlow(prefs.getFloat("climate_temp", 21f).toDouble())
    val temperature: StateFlow<Double> = _temperature.asStateFlow()

    val vehicleName: String get() = api.vehicleName ?: "Mon véhicule"

    private var foreground = false

    init {
        when {
            !api.isLoggedIn -> _screen.value = Screen.Login
            !api.hasVehicle -> loadGarage()
            else -> _screen.value = Screen.Main
        }
        viewModelScope.launch {
            stream.authExpired.collect { sessionExpired() }
        }
    }

    fun consumeMessage() { _message.value = null }

    // ------------------------------------------------------------------
    // Connexion et choix du véhicule
    // ------------------------------------------------------------------

    fun completeLogin(redirectUrl: String) {
        if (_loading.value) return
        _loading.value = true
        viewModelScope.launch {
            try {
                api.completeLogin(redirectUrl, pkce.verifier)
                loadGarageInternal()
            } catch (e: Exception) {
                _message.value = "Connexion impossible : ${e.message}"
                pkce = Pkce.create()
                _screen.value = Screen.Login
            } finally {
                _loading.value = false
            }
        }
    }

    private fun loadGarage() {
        _loading.value = true
        viewModelScope.launch {
            try { loadGarageInternal() } catch (e: Exception) { handleError(e) } finally { _loading.value = false }
        }
    }

    private suspend fun loadGarageInternal() {
        val vehicles = api.garage()
        when (vehicles.size) {
            0 -> {
                _message.value = "Aucun véhicule trouvé sur ce compte Ford."
                _screen.value = Screen.PickVehicle(emptyList())
            }
            1 -> selectVehicle(vehicles.first())
            else -> _screen.value = Screen.PickVehicle(vehicles)
        }
    }

    fun selectVehicle(v: GarageVehicle) {
        api.selectVehicle(v)
        _screen.value = Screen.Main
        if (foreground) onForeground()
    }

    fun logout() {
        stream.stop()
        api.logout()
        pkce = Pkce.create()
        _screen.value = Screen.Login
    }

    private fun sessionExpired() {
        stream.stop()
        api.logout()
        pkce = Pkce.create()
        _screen.value = Screen.Login
        _message.value = "Ta session Ford a expiré, reconnecte-toi."
    }

    private fun handleError(e: Exception) {
        if (e is AuthExpiredException) {
            sessionExpired()
        } else {
            _message.value = e.message ?: "Erreur inconnue"
        }
    }

    // ------------------------------------------------------------------
    // Cycle de vie
    // ------------------------------------------------------------------

    fun onForeground() {
        foreground = true
        if (_screen.value == Screen.Main) {
            stream.start()
            refreshHistory()
        }
    }

    fun onBackground() {
        foreground = false
        stream.stop()
    }

    // ------------------------------------------------------------------
    // Commandes
    // ------------------------------------------------------------------

    private fun runCommand(which: Busy, type: String, ok: String, before: (suspend () -> Unit)? = null) {
        if (_busy.value != null) return
        _busy.value = which
        viewModelScope.launch {
            try {
                before?.invoke()
                _message.value = when (stream.execute(type) { api.sendCommand(type) }) {
                    CommandResult.SUCCESS -> ok
                    CommandResult.SENT -> "Commande envoyée à la voiture."
                    CommandResult.FAILED -> "La voiture a refusé la commande."
                    CommandResult.TIMEOUT -> "Pas de réponse de la voiture (elle est peut-être hors réseau)."
                }
            } catch (e: Exception) {
                handleError(e)
            } finally {
                _busy.value = null
            }
        }
    }

    fun toggleLock() {
        val locked = status.value?.lock == LockState.LOCKED
        if (locked) runCommand(Busy.LOCK, "unlock", "Voiture déverrouillée.")
        else runCommand(Busy.LOCK, "lock", "Voiture verrouillée.")
    }

    fun toggleEngine() {
        if (status.value?.remoteStartActive == true) runCommand(Busy.ENGINE, "cancelRemoteStart", "Démarrage à distance arrêté.")
        else runCommand(Busy.ENGINE, "remoteStart", "Voiture démarrée à distance.")
    }

    fun setClimateMode(mode: ClimateMode) {
        _climateMode.value = mode
        prefs.edit().putString("climate_mode", mode.name).apply()
    }

    fun changeTemperature(delta: Double) {
        val t = (_temperature.value + delta).coerceIn(16.0, 28.0)
        _temperature.value = t
        prefs.edit().putFloat("climate_temp", t.toFloat()).apply()
    }

    /**
     * Climatisation à distance : on règle le profil de climatisation de la voiture
     * (température, dégivrage) puis on lance le démarrage à distance.
     */
    fun toggleClimate() {
        if (status.value?.remoteStartActive == true) {
            runCommand(Busy.CLIMATE, "cancelRemoteStart", "Climatisation arrêtée.")
            return
        }
        val heat = _climateMode.value == ClimateMode.HEAT
        val temp = _temperature.value
        runCommand(Busy.CLIMATE, "remoteStart", if (heat) "Chauffage lancé." else "Climatisation lancée.") {
            runCatching {
                val profile = api.remoteClimateProfile()
                val updated = JSONArray()
                val wanted = mapOf(
                    "SetPointTemp_Rq" to String.format(Locale.US, "%.1f", temp).replace('.', '_'),
                    "RccRearDefrost_Rq" to if (heat) "On" else "Off",
                    "RccHeatedWindshield_Rq" to if (heat) "On" else "Off",
                )
                val seen = mutableSetOf<String>()
                for (i in 0 until profile.length()) {
                    val p = profile.optJSONObject(i) ?: continue
                    val type = p.optString("preferenceType")
                    val copy = JSONObject(p.toString())
                    wanted[type]?.let { copy.put("preferenceValue", it); seen += type }
                    updated.put(copy)
                }
                if ("SetPointTemp_Rq" !in seen) {
                    updated.put(JSONObject().put("preferenceType", "SetPointTemp_Rq").put("preferenceValue", wanted["SetPointTemp_Rq"]))
                }
                api.updateRemoteClimateProfile(updated)
            }.onFailure { if (it is AuthExpiredException) throw it }
            // Si le profil n'a pas pu être mis à jour, la voiture utilisera ses derniers réglages.
        }
    }

    /**
     * Demande à la voiture de renvoyer son état. Ford limite ces réveils :
     * on s'autorise 20 demandes par 24 h.
     */
    fun refresh() {
        val now = System.currentTimeMillis()
        val recent = (prefs.getString("refresh_calls", "") ?: "")
            .split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < 24 * 3600_000L }
        stream.reconnect()
        refreshHistory()
        if (recent.size >= 20) {
            _message.value = "Données rechargées. Réveil de la voiture limité à 20 fois par jour."
            return
        }
        prefs.edit().putString("refresh_calls", (recent + now).joinToString(",")).apply()
        runCommand(Busy.REFRESH, "statusRefresh", "État de la voiture mis à jour.")
    }

    // ------------------------------------------------------------------
    // Historique de charge
    // ------------------------------------------------------------------

    fun refreshHistory() {
        viewModelScope.launch {
            try {
                val logs = api.energyTransferLogs(20)
                _sessions.value = history.merge(logs)
                _historyNote.value = null
            } catch (e: AuthExpiredException) {
                sessionExpired()
            } catch (e: Exception) {
                _historyNote.value = "Historique Ford indisponible pour le moment (${e.message})."
            }
        }
    }

    fun setTariff(value: Double) {
        _tariff.value = value
        prefs.edit().putFloat("tariff", value.toFloat()).apply()
    }
}
