package com.shr3k35.fordhome.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shr3k35.fordhome.data.AuthExpiredException
import com.shr3k35.fordhome.data.ChargeHistoryStore
import com.shr3k35.fordhome.data.CarMessage
import com.shr3k35.fordhome.data.ChargeSession
import com.shr3k35.fordhome.data.ClimateSettings
import com.shr3k35.fordhome.data.LogEntry
import com.shr3k35.fordhome.data.MetricRow
import com.shr3k35.fordhome.data.CommandResult
import com.shr3k35.fordhome.data.Connection
import com.shr3k35.fordhome.data.FordApi
import com.shr3k35.fordhome.data.GarageVehicle
import com.shr3k35.fordhome.data.LockState
import com.shr3k35.fordhome.data.Pkce
import com.shr3k35.fordhome.data.Schedule
import com.shr3k35.fordhome.data.ScheduleStore
import com.shr3k35.fordhome.data.SecureStore
import com.shr3k35.fordhome.data.TelemetryStream
import com.shr3k35.fordhome.data.VehicleStatus
import com.shr3k35.fordhome.schedule.ScheduleScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Login : Screen
    data class PickVehicle(val vehicles: List<GarageVehicle>) : Screen
    data object Main : Screen
}

/** Action en cours d'exécution (pour afficher un indicateur sur le bon bouton). */
enum class Busy { LOCK, CLIMATE, REFRESH }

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
    val streamError: StateFlow<String?> = stream.error
    val metricsRows: StateFlow<List<MetricRow>> = stream.metricsRows
    val liveLog: StateFlow<List<LogEntry>> = stream.log

    private val _messages = MutableStateFlow<List<CarMessage>>(emptyList())
    val messages: StateFlow<List<CarMessage>> = _messages.asStateFlow()
    private val _messagesNote = MutableStateFlow<String?>(null)
    val messagesNote: StateFlow<String?> = _messagesNote.asStateFlow()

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

    private val _defrost = MutableStateFlow(prefs.getBoolean("climate_defrost", false))
    val defrost: StateFlow<Boolean> = _defrost.asStateFlow()

    private val _temperature = MutableStateFlow(prefs.getFloat("climate_temp", 21f).toDouble())
    val temperature: StateFlow<Double> = _temperature.asStateFlow()

    private val _heatedSeats = MutableStateFlow(prefs.getBoolean("climate_seats", false))
    val heatedSeats: StateFlow<Boolean> = _heatedSeats.asStateFlow()

    private val _heatedWheel = MutableStateFlow(prefs.getBoolean("climate_wheel", false))
    val heatedWheel: StateFlow<Boolean> = _heatedWheel.asStateFlow()

    private val scheduleStore = ScheduleStore(app)
    private val _schedules = MutableStateFlow(scheduleStore.load())
    val schedules: StateFlow<List<Schedule>> = _schedules.asStateFlow()

    val vehicleName: String get() = api.vehicleName ?: "Mon véhicule"
    val vehicleImageUrl: String? get() = api.vehicleImageUrl

    private fun currentClimate() = ClimateSettings(
        temperatureC = _temperature.value,
        defrost = _defrost.value,
        heatedSeats = _heatedSeats.value,
        heatedWheel = _heatedWheel.value,
    )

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
            refreshMessages()
        }
    }

    fun refreshMessages() {
        viewModelScope.launch {
            try {
                _messages.value = api.messages()
                _messagesNote.value = null
            } catch (e: AuthExpiredException) {
                sessionExpired()
            } catch (e: Exception) {
                _messagesNote.value = "Messages indisponibles (${e.message})."
            }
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

    fun setDefrost(on: Boolean) {
        _defrost.value = on
        prefs.edit().putBoolean("climate_defrost", on).apply()
    }

    fun setHeatedSeats(on: Boolean) {
        _heatedSeats.value = on
        prefs.edit().putBoolean("climate_seats", on).apply()
    }

    fun setHeatedWheel(on: Boolean) {
        _heatedWheel.value = on
        prefs.edit().putBoolean("climate_wheel", on).apply()
    }

    fun changeTemperature(delta: Double) {
        val t = (_temperature.value + delta).coerceIn(16.0, 28.0)
        _temperature.value = t
        prefs.edit().putFloat("climate_temp", t.toFloat()).apply()
    }

    /**
     * Climatisation à distance : Ford n'a qu'une commande, le démarrage à distance.
     * On règle d'abord le profil de climatisation (température, dégivrage, sièges et
     * volant chauffants) puis on lance le démarrage ; la voiture chauffe ou refroidit
     * selon la température.
     */
    fun toggleClimate() {
        if (status.value?.remoteStartActive == true) {
            runCommand(Busy.CLIMATE, "cancelRemoteStart", "Climatisation arrêtée.")
            return
        }
        val settings = currentClimate()
        if (_busy.value != null) return
        _busy.value = Busy.CLIMATE
        viewModelScope.launch {
            try {
                _message.value = when (stream.execute("remoteStart") { api.startWithClimate(settings) }) {
                    CommandResult.SUCCESS -> "Climatisation lancée."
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

    // ------------------------------------------------------------------
    // Démarrages programmés
    // ------------------------------------------------------------------

    val canScheduleExact: Boolean get() = ScheduleScheduler.canScheduleExact(getApplication())

    fun saveSchedule(schedule: Schedule) {
        val list = _schedules.value.filter { it.id != schedule.id } + schedule
        persistSchedules(list)
        ScheduleScheduler.arm(getApplication(), schedule)
    }

    fun deleteSchedule(id: String) {
        persistSchedules(_schedules.value.filter { it.id != id })
        ScheduleScheduler.cancel(getApplication(), id)
    }

    fun toggleSchedule(id: String, enabled: Boolean) {
        val list = _schedules.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        persistSchedules(list)
        val s = list.first { it.id == id }
        if (enabled) ScheduleScheduler.arm(getApplication(), s) else ScheduleScheduler.cancel(getApplication(), id)
    }

    private fun persistSchedules(list: List<Schedule>) {
        val sorted = list.sortedWith(compareBy({ it.hour }, { it.minute }))
        scheduleStore.save(sorted)
        _schedules.value = sorted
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
