package com.shr3k35.fordhome.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class FordApiException(message: String, val httpCode: Int = 0) : Exception(message)

/** La session Ford n'est plus valable : il faut se reconnecter. */
class AuthExpiredException : Exception("Session Ford expirée, reconnecte-toi.")

data class GarageVehicle(val vin: String, val name: String, val imageUrl: String? = null)

/** Un message / événement envoyé par la voiture (centre de messages FordPass). */
data class CarMessage(val title: String, val body: String, val date: String, val type: String)

/**
 * Client de l'API FordPass non officielle (celle qu'utilise l'app FordPass).
 * Deux jetons : le jeton « Ford » (api.vehicle.ford.com) et le jeton « Autonomic »
 * (télémétrie et commandes), obtenu à partir du refresh token Ford.
 */
class FordApi(private val store: SecureStore) {

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", FordConfig.USER_AGENT).build())
        }
        .build()

    private val json = "application/json".toMediaType()
    private val tokenLock = Mutex()

    // --- état de la session, persisté chiffré ---
    private var accessToken: String? = store.get("access_token")
    private var refreshToken: String? = store.get("refresh_token")
    private var expiresAt: Long = store.get("expires_at")?.toLongOrNull() ?: 0
    private var autoToken: String? = store.get("auto_token")
    private var autoExpiresAt: Long = store.get("auto_expires_at")?.toLongOrNull() ?: 0

    var vin: String? = store.get("vin")
        private set
    var vehicleName: String? = store.get("vehicle_name")
        private set
    var vehicleImageUrl: String? = store.get("vehicle_image")
        private set

    val isLoggedIn: Boolean get() = refreshToken != null
    val hasVehicle: Boolean get() = vin != null

    fun selectVehicle(v: GarageVehicle) {
        vin = v.vin
        vehicleName = v.name
        vehicleImageUrl = v.imageUrl
        store.put("vin", v.vin)
        store.put("vehicle_name", v.name)
        store.put("vehicle_image", v.imageUrl)
    }

    fun logout() {
        accessToken = null; refreshToken = null; autoToken = null
        expiresAt = 0; autoExpiresAt = 0
        vin = null; vehicleName = null; vehicleImageUrl = null
        store.clear()
    }

    private fun saveTokens() {
        store.put("access_token", accessToken)
        store.put("refresh_token", refreshToken)
        store.put("expires_at", expiresAt.toString())
        store.put("auto_token", autoToken)
        store.put("auto_expires_at", autoExpiresAt.toString())
    }

    private fun now() = System.currentTimeMillis() / 1000

    // ------------------------------------------------------------------
    // Connexion
    // ------------------------------------------------------------------

    /** Termine la connexion à partir de l'URL fordapp://userauthorized?code=... */
    suspend fun completeLogin(redirectUrl: String, codeVerifier: String) = withContext(Dispatchers.IO) {
        val code = Uri.parse(redirectUrl.trim()).getQueryParameter("code")
            ?: throw FordApiException("Pas de code d'autorisation dans l'URL de retour.")

        // 1. code -> jeton B2C
        val form = FormBody.Builder()
            .add("client_id", FordConfig.CLIENT_ID)
            .add("scope", "${FordConfig.CLIENT_ID} openid")
            .add("redirect_uri", FordConfig.REDIRECT_URI)
            .add("grant_type", "authorization_code")
            .add("resource", "")
            .add("code", code)
            .add("code_verifier", codeVerifier)
            .build()
        val b2c = http.newCall(
            Request.Builder().url(FordConfig.tokenUrl).post(form).build()
        ).execute().use { readJson(it) }
        val idpToken = b2c.optString("access_token").ifEmpty {
            throw FordApiException("Connexion refusée : " + errorText(b2c))
        }

        // 2. jeton B2C -> jeton Ford
        val body = JSONObject().put("idpToken", idpToken).toString().toByteArray().toRequestBody(json)
        val ford = http.newCall(
            Request.Builder().url("${FordConfig.FOUNDATIONAL_API}/token/v2/cat-with-b2c-access-token")
                .header("Application-Id", FordConfig.APP_ID)
                .post(body).build()
        ).execute().use { readJson(it) }
        applyFordToken(ford)

        // 3. jeton Autonomic
        tokenLock.withLock { requestAutoToken() }
        Unit
    }

    private fun applyFordToken(obj: JSONObject) {
        val token = obj.optString("access_token")
        if (token.isEmpty()) throw FordApiException("Jeton Ford non reçu : " + errorText(obj))
        accessToken = token
        if (obj.has("refresh_token")) refreshToken = obj.getString("refresh_token")
        expiresAt = now() + obj.optLong("expires_in", 1800)
        saveTokens()
    }

    private fun refreshFordToken() {
        val rt = refreshToken ?: throw AuthExpiredException()
        val body = JSONObject().put("refresh_token", rt).toString().toByteArray().toRequestBody(json)
        http.newCall(
            Request.Builder().url("${FordConfig.FOUNDATIONAL_API}/token/v2/cat-with-refresh-token")
                .header("Application-Id", FordConfig.APP_ID)
                .post(body).build()
        ).execute().use { resp ->
            if (resp.code == 400 || resp.code == 401) throw AuthExpiredException()
            applyFordToken(readJson(resp))
        }
    }

    private fun requestAutoToken() {
        val rt = refreshToken ?: throw AuthExpiredException()
        val form = FormBody.Builder()
            .add("subject_token", rt)
            .add("subject_issuer", "fordpass")
            .add("client_id", "fordpass-prod")
            .add("grant_type", "urn:ietf:params:oauth:grant-type:token-exchange")
            .add("subject_token_type", "urn:ietf:params:oauth:token-type:jwt")
            .build()
        http.newCall(
            Request.Builder().url("${FordConfig.AUTONOMIC_ACCOUNT_URL}/auth/oidc/token")
                .header("accept", "*/*")
                .post(form).build()
        ).execute().use { resp ->
            if (resp.code == 401) throw AuthExpiredException()
            val obj = readJson(resp)
            autoToken = obj.optString("access_token").ifEmpty {
                throw FordApiException("Jeton Autonomic non reçu : " + errorText(obj))
            }
            autoExpiresAt = now() + obj.optLong("expires_in", 1800)
            saveTokens()
        }
    }

    /** Renouvelle les jetons s'ils expirent dans moins d'une minute. */
    private suspend fun ensureTokens() {
        tokenLock.withLock {
            if (refreshToken == null) throw AuthExpiredException()
            val soon = now() + 60
            if (accessToken == null || soon > expiresAt) {
                refreshFordToken()
                requestAutoToken()
            }
            if (autoToken == null || soon > autoExpiresAt) {
                requestAutoToken()
            }
        }
    }

    suspend fun fordToken(): String = withContext(Dispatchers.IO) { ensureTokens(); accessToken!! }
    suspend fun telemetryToken(): String = withContext(Dispatchers.IO) { ensureTokens(); autoToken!! }

    private fun Request.Builder.fordHeaders(token: String) = this
        .header("auth-token", token)
        .header("Application-Id", FordConfig.APP_ID)

    // ------------------------------------------------------------------
    // Garage, recharges, climatisation, commandes
    // ------------------------------------------------------------------

    suspend fun garage(): List<GarageVehicle> {
        val token = fordToken()
        return withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${FordConfig.VEHICLE_API}/fpcpl-user-garage-service/v1/user/garage")
                .fordHeaders(token)
                .header("countryCode", FordConfig.COUNTRY_CODE)
                .header("locale", FordConfig.LOCALE)
                .get().build()
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.code !in listOf(200, 207)) throw httpError("Garage", resp.code, text)
                val trimmed = text.trim()
                val arr: JSONArray = when {
                    trimmed.startsWith("[") -> JSONArray(trimmed)
                    else -> JSONObject(trimmed).let { o ->
                        o.optJSONArray("vehicles") ?: o.optJSONArray("garage") ?: JSONArray().put(o)
                    }
                }
                (0 until arr.length()).mapNotNull { i ->
                    val v = arr.optJSONObject(i) ?: return@mapNotNull null
                    val vin = v.optString("vin").ifEmpty { return@mapNotNull null }
                    val profile = v.optJSONObject("profile")
                    val model = profile?.optString("model").orEmpty()
                        .ifEmpty { v.optString("vehicleType").ifEmpty { v.optString("modelName") } }
                    val nick = profile?.optString("nickName").orEmpty().ifEmpty { v.optString("nickName") }
                    val image = (profile?.optString("vehicleImage").orEmpty().ifEmpty { v.optString("vehicleImage") })
                        .takeIf { it.startsWith("http") }
                    GarageVehicle(vin, nick.ifEmpty { model.ifEmpty { "Mon véhicule" } }, image)
                }
            }
        }
    }

    /** Dernières sessions de recharge enregistrées par Ford (20 au maximum). */
    suspend fun energyTransferLogs(maxRecords: Int = 20): List<ChargeSession> {
        val token = fordToken()
        val vin = vin ?: return emptyList()
        return withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${FordConfig.VEHICLE_API}/electrification/experiences/v2/devices/energy-transfer-logs?maxRecords=$maxRecords")
                .fordHeaders(token)
                .header("deviceId", vin)
                .get().build()
            http.newCall(req).execute().use { resp ->
                if (resp.code != 200) throw httpError("Historique de charge", resp.code, resp.body?.string())
                val obj = readJson(resp)
                val arr = obj.optJSONArray("energyTransferLogs") ?: JSONArray()
                (0 until arr.length()).mapNotNull { ChargeSession.fromFordLog(arr.optJSONObject(it)) }
            }
        }
    }

    /** Messages et événements du véhicule (centre de messages FordPass). */
    suspend fun messages(): List<CarMessage> {
        val token = fordToken()
        return withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${FordConfig.FOUNDATIONAL_API}/messagecenter/v3/messages")
                .fordHeaders(token)
                .get().build()
            http.newCall(req).execute().use { resp ->
                if (resp.code != 200) throw httpError("Messages", resp.code, resp.body?.string())
                val obj = readJson(resp)
                val arr = obj.optJSONObject("result")?.optJSONArray("messages")
                    ?: obj.optJSONArray("messages") ?: JSONArray()
                (0 until arr.length()).mapNotNull { i ->
                    val m = arr.optJSONObject(i) ?: return@mapNotNull null
                    val title = listOf("messageSubject", "subject", "title", "messageType")
                        .firstNotNullOfOrNull { k -> m.optString(k).takeIf { it.isNotBlank() } } ?: "Message"
                    val body = listOf("messageBody", "body", "message", "messageText")
                        .firstNotNullOfOrNull { k -> m.optString(k).takeIf { it.isNotBlank() } } ?: ""
                    val date = listOf("createdDate", "messageDate", "date", "timestamp")
                        .firstNotNullOfOrNull { k -> m.optString(k).takeIf { it.isNotBlank() } } ?: ""
                    CarMessage(title, body, date, m.optString("messageType"))
                }
            }
        }
    }

    /** Profil de climatisation à distance (température, dégivrage...). */
    suspend fun remoteClimateProfile(): JSONArray {
        val token = fordToken()
        val vin = vin ?: throw FordApiException("Aucun véhicule choisi")
        return withContext(Dispatchers.IO) {
            val body = JSONObject().put("vin", vin).toString().toByteArray().toRequestBody(json)
            val req = Request.Builder().url("${FordConfig.VEHICLE_API}/rcc/profile/status")
                .fordHeaders(token).post(body).build()
            http.newCall(req).execute().use { resp ->
                if (resp.code != 200) throw httpError("Profil clim", resp.code, resp.body?.string())
                readJson(resp).optJSONArray("rccUserProfiles") ?: JSONArray()
            }
        }
    }

    suspend fun updateRemoteClimateProfile(preferences: JSONArray) {
        val token = fordToken()
        val vin = vin ?: throw FordApiException("Aucun véhicule choisi")
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("crccStateFlag", "On")
                .put("userPreferences", preferences)
                .put("vin", vin)
                .toString().toByteArray().toRequestBody(json)
            val req = Request.Builder().url("${FordConfig.VEHICLE_API}/rcc/profile/update")
                .fordHeaders(token).put(body).build()
            http.newCall(req).execute().use { resp ->
                if (resp.code !in 200..205) throw httpError("Mise à jour clim", resp.code, resp.body?.string())
            }
        }
    }

    /**
     * Applique les réglages de climatisation (température, dégivrage, sièges et
     * volant chauffants s'ils existent sur le véhicule) puis lance le démarrage à
     * distance. Utilisé par l'écran et par les démarrages programmés.
     * Si le profil ne peut pas être mis à jour, on démarre quand même avec les
     * derniers réglages de la voiture.
     */
    suspend fun startWithClimate(settings: ClimateSettings): String {
        runCatching {
            val profile = remoteClimateProfile()
            // Valeurs qu'on gère, par type de préférence Ford
            val wanted = buildMap {
                put("SetPointTemp_Rq", settings.tempPreference)
                put("RccRearDefrost_Rq", if (settings.defrost) "On" else "Off")
                put("RccHeatedWindshield_Rq", if (settings.defrost) "On" else "Off")
                put("RccHeatedSteeringWheel_Rq", if (settings.heatedWheel) "On" else "Off")
                put("RccLeftFrontClimateSeat_Rq", if (settings.heatedSeats) "Heat2" else "Off")
                put("RccRightFrontClimateSeat_Rq", if (settings.heatedSeats) "Heat2" else "Off")
            }
            val updated = JSONArray()
            var hasTemp = false
            for (i in 0 until profile.length()) {
                val p = profile.optJSONObject(i) ?: continue
                val type = p.optString("preferenceType")
                val copy = JSONObject(p.toString())
                // On ne touche qu'aux préférences déjà présentes = celles que la voiture gère.
                wanted[type]?.let { copy.put("preferenceValue", it) }
                if (type == "SetPointTemp_Rq") hasTemp = true
                updated.put(copy)
            }
            if (!hasTemp) {
                updated.put(JSONObject().put("preferenceType", "SetPointTemp_Rq").put("preferenceValue", settings.tempPreference))
            }
            updateRemoteClimateProfile(updated)
        }.onFailure { if (it is AuthExpiredException) throw it }
        return sendCommand("remoteStart")
    }

    /**
     * Envoie une commande au véhicule (lock, unlock, remoteStart, cancelRemoteStart,
     * statusRefresh...). Renvoie l'identifiant de la commande.
     */
    suspend fun sendCommand(type: String, properties: JSONObject = JSONObject()): String {
        val token = telemetryToken()
        val vin = vin ?: throw FordApiException("Aucun véhicule choisi")
        return withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("properties", properties)
                .put("tags", JSONObject())
                .put("type", type)
                .put("wakeUp", true)
                .toString().toByteArray().toRequestBody(json)
            val req = Request.Builder()
                .url("${FordConfig.AUTONOMIC_URL}/command/vehicles/$vin/commands")
                .header("Authorization", "Bearer $token")
                .post(body).build()
            http.newCall(req).execute().use { resp ->
                if (resp.code !in 200..205) throw httpError("Commande « $type »", resp.code, resp.body?.string())
                val obj = readJson(resp)
                listOf("id", "commandId", "correlationId").firstNotNullOfOrNull { k ->
                    obj.optString(k).takeIf { it.isNotEmpty() }
                } ?: ""
            }
        }
    }

    /** Appel fait par l'app FordPass juste après l'ouverture du websocket. */
    suspend fun inventoryCheck() {
        val token = telemetryToken()
        val vin = vin ?: return
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("${FordConfig.AUTONOMIC_URL}/inventory/vehicles:getByVin?vin=$vin&includeRelations=groups")
                .header("Authorization", "Bearer $token")
                .get().build()
            runCatching { http.newCall(req).execute().close() }
        }
    }

    // ------------------------------------------------------------------

    private fun readJson(resp: Response): JSONObject {
        if (resp.code == 403) throw httpError("Accès", 403, resp.body?.string())
        val text = resp.body?.string().orEmpty()
        return try {
            JSONObject(text)
        } catch (e: Exception) {
            throw FordApiException("Réponse inattendue (HTTP ${resp.code})", resp.code)
        }
    }

    private fun errorText(obj: JSONObject): String =
        obj.optString("error_description").ifEmpty {
            obj.optString("message").ifEmpty { obj.optString("error").ifEmpty { "erreur inconnue" } }
        }

    companion object {
        /**
         * Construit un message d'erreur lisible avec le détail renvoyé par Ford.
         * Cas connu : 403 « not authorized to perform » = le véhicule n'est pas
         * autorisé pour ce compte FordPass.
         */
        fun httpError(what: String, code: Int, body: String?): FordApiException {
            val detail = body?.trim().orEmpty().let { raw ->
                runCatching {
                    val o = JSONObject(raw)
                    listOf("message", "error_description", "description", "error")
                        .firstNotNullOfOrNull { k -> o.optString(k).takeIf { it.isNotBlank() } }
                }.getOrNull() ?: raw.take(160).takeIf { it.isNotBlank() && !it.startsWith("<") }
            }
            if (code == 403 && detail?.uppercase()?.contains("NOT AUTHORIZED") == true) {
                return FordApiException(NOT_AUTHORIZED_MESSAGE, code)
            }
            return FordApiException("$what : HTTP $code" + (detail?.let { " – $it" } ?: ""), code)
        }

        const val NOT_AUTHORIZED_MESSAGE =
            "Ford refuse l'accès à ce véhicule pour ce compte (403). Ouvre FordPass avec ce même compte : " +
                "le véhicule doit y apparaître et être autorisé (invitation acceptée, ou autorisation " +
                "confirmée sur l'écran de la voiture)."
    }
}
