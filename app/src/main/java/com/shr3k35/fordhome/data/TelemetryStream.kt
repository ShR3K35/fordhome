package com.shr3k35.fordhome.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

enum class Connection { DISCONNECTED, CONNECTING, CONNECTED }
enum class CommandResult { SUCCESS, FAILED, TIMEOUT, SENT }

/**
 * Flux temps réel de la voiture (websocket Autonomic, comme l'app FordPass).
 * Le premier message contient l'état complet, les suivants les changements.
 */
class TelemetryStream(private val api: FordApi, private val scope: CoroutineScope) {

    private val _connection = MutableStateFlow(Connection.DISCONNECTED)
    val connection: StateFlow<Connection> = _connection.asStateFlow()

    private val _status = MutableStateFlow<VehicleStatus?>(null)
    val status: StateFlow<VehicleStatus?> = _status.asStateFlow()

    /** Toutes les valeurs brutes de la voiture (écran Avancé). */
    private val _metricsRows = MutableStateFlow<List<MetricRow>>(emptyList())
    val metricsRows: StateFlow<List<MetricRow>> = _metricsRows.asStateFlow()

    /** Journal des changements reçus (écran Journal), plus récent en premier. */
    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())
    val log: StateFlow<List<LogEntry>> = _log.asStateFlow()

    /** Dernière erreur de connexion au flux (null quand tout va bien). */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _authExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val authExpired: SharedFlow<Unit> = _authExpired.asSharedFlow()

    private val stateEvents = MutableSharedFlow<Pair<String, JSONObject>>(extraBufferCapacity = 64)

    private val lock = Any()
    private val metrics = JSONObject()
    @Volatile private var socket: WebSocket? = null
    private var connectJob: Job? = null
    @Volatile private var wanted = false
    private var retryDelayMs = 3_000L

    fun start() {
        wanted = true
        if (socket == null && connectJob?.isActive != true) connect()
    }

    fun stop() {
        wanted = false
        connectJob?.cancel()
        socket?.close(1000, null)
        socket = null
        _connection.value = Connection.DISCONNECTED
    }

    /** Ferme et rouvre la connexion (bouton « actualiser »). */
    fun reconnect() {
        socket?.close(1000, null)
        socket = null
        connectJob?.cancel()
        wanted = true
        connect()
    }

    private fun connect() {
        val vin = api.vin ?: return
        _connection.value = Connection.CONNECTING
        connectJob = scope.launch {
            try {
                val token = api.telemetryToken()
                val req = Request.Builder()
                    .url("${FordConfig.AUTONOMIC_WS_URL}/telemetry/sources/fordpass/vehicles/$vin/ws")
                    .header("Authorization", "Bearer $token")
                    .build()
                socket = api.http.newWebSocket(req, listener)
                launch { api.inventoryCheck() }
            } catch (e: AuthExpiredException) {
                _connection.value = Connection.DISCONNECTED
                _authExpired.tryEmit(Unit)
            } catch (e: Exception) {
                _connection.value = Connection.DISCONNECTED
                _error.value = e.message ?: "Connexion à Ford impossible"
                scheduleReconnect()
            }
        }
    }

    private fun scheduleReconnect() {
        if (!wanted) return
        val wait = retryDelayMs
        retryDelayMs = (retryDelayMs * 2).coerceAtMost(60_000L)
        connectJob = scope.launch {
            delay(wait)
            if (wanted && socket == null) connect()
        }
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            _connection.value = Connection.CONNECTED
            _error.value = null
            retryDelayMs = 3_000L
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
            when {
                msg.has("_data") -> msg.optJSONObject("_data")?.let { handleData(it) }
                msg.has("_error") -> {
                    // jeton expiré, véhicule non autorisé... : on garde le détail et on se reconnecte
                    _error.value = "Flux temps réel : " + msg.opt("_error").toString().take(160)
                    webSocket.close(1000, null)
                }
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = onEnded(webSocket)

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (socket === webSocket) {
                _error.value = if (response != null) {
                    val body = runCatching { response.body?.string() }.getOrNull()
                    FordApi.httpError("Flux temps réel", response.code, body).message
                } else {
                    "Flux temps réel : " + (t.message ?: t.javaClass.simpleName)
                }
            }
            onEnded(webSocket)
        }

        private fun onEnded(webSocket: WebSocket) {
            if (socket === webSocket) {
                socket = null
                _connection.value = Connection.DISCONNECTED
                scheduleReconnect()
            }
        }
    }

    private fun handleData(data: JSONObject) {
        synchronized(lock) {
            // metrics : on remplace clé par clé (customMetrics et configurations sont fusionnés)
            data.optJSONObject("metrics")?.let { newMetrics ->
                for (key in newMetrics.keys()) {
                    val value = newMetrics.get(key)
                    if ((key == "customMetrics" || key == "configurations") && value is JSONObject) {
                        val target = metrics.optJSONObject(key) ?: JSONObject().also { metrics.put(key, it) }
                        for (sub in value.keys()) target.put(sub, value.get(sub))
                    } else {
                        metrics.put(key, value)
                    }
                }
                // Journal des changements reçus (plus récent en premier, 300 max)
                val entries = MetricsFormat.logEntries(newMetrics, System.currentTimeMillis())
                if (entries.isNotEmpty()) {
                    _log.value = (entries.reversed() + _log.value).take(300)
                }
            }
            // states : contient le suivi des commandes envoyées
            data.optJSONObject("states")?.let { states ->
                val flat = JSONObject()
                for (key in states.keys()) flat.put(key, states.get(key))
                states.optJSONObject("commands")?.let { cmds ->
                    flat.remove("commands")
                    for (key in cmds.keys()) flat.put(key, cmds.get(key))
                }
                for (key in flat.keys()) {
                    val obj = flat.optJSONObject(key) ?: continue
                    // Une commande réussie peut porter des metrics à jour
                    obj.optJSONObject("value")?.optJSONObject("metrics")?.let { m ->
                        for (k in m.keys()) metrics.put(k, m.get(k))
                    }
                    stateEvents.tryEmit(key to obj)
                }
            }
            _status.value = VehicleStatus.fromMetrics(metrics)
            _metricsRows.value = MetricsFormat.rows(metrics)
        }
    }

    /**
     * Envoie une commande et attend que la voiture confirme (via le websocket).
     * La voiture peut mettre 10 à 60 secondes à répondre.
     */
    suspend fun execute(type: String, send: suspend () -> String): CommandResult = coroutineScope {
        val received = Channel<JSONObject>(Channel.UNLIMITED)
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            stateEvents.collect { (key, obj) ->
                if (key == type || key == "${type}Command") received.trySend(obj)
            }
        }
        try {
            val id = send()
            if (_connection.value != Connection.CONNECTED) return@coroutineScope CommandResult.SENT
            withTimeoutOrNull(120_000L) {
                var result: CommandResult? = null
                while (result == null) {
                    val obj = received.receive()
                    val cmdId = obj.optString("commandId")
                    if (id.isNotEmpty() && cmdId.isNotEmpty() && cmdId != id) continue
                    val to = obj.optJSONObject("value")?.optString("toState")?.uppercase().orEmpty()
                    result = when {
                        to == "SUCCESS" || to == "COMMAND_SUCCEEDED_ON_DEVICE" -> CommandResult.SUCCESS
                        to == "FAILURE" || to == "COMMAND_FAILED_ON_DEVICE" || to == "EXPIRED" -> CommandResult.FAILED
                        else -> null
                    }
                }
                result
            } ?: CommandResult.TIMEOUT
        } finally {
            collector.cancel()
        }
    }
}
