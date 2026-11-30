package com.shr3k35.fordhome.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

/** Une session de recharge, telle que Ford la renvoie dans energy-transfer-logs. */
data class ChargeSession(
    val id: String,
    val start: Long,      // secondes epoch
    val end: Long,        // secondes epoch
    val energyKwh: Double,
    val socStart: Int?,
    val socEnd: Int?,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("start", start).put("end", end).put("kwh", energyKwh)
        .put("socStart", socStart ?: JSONObject.NULL).put("socEnd", socEnd ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = ChargeSession(
            id = o.getString("id"),
            start = o.getLong("start"),
            end = o.getLong("end"),
            energyKwh = o.getDouble("kwh"),
            socStart = if (o.isNull("socStart")) null else o.optInt("socStart"),
            socEnd = if (o.isNull("socEnd")) null else o.optInt("socEnd"),
        )

        private fun parseTime(s: String?): Long? =
            s?.takeIf { it.isNotEmpty() }?.let { runCatching { Instant.parse(it).epochSecond }.getOrNull() }

        /** Convertit une entrée Ford ; renvoie null si elle est inutilisable. */
        fun fromFordLog(o: JSONObject?): ChargeSession? {
            if (o == null) return null
            val energy = o.optDouble("energyConsumed", Double.NaN)
            if (energy.isNaN() || energy <= 0) return null
            val duration = o.optJSONObject("energyTransferDuration")
            val plug = o.optJSONObject("plugDetails")
            val end = parseTime(duration?.optString("end"))
                ?: parseTime(o.optString("timeStamp"))
                ?: return null
            val start = parseTime(duration?.optString("begin"))
                ?: parseTime(plug?.optString("plugInTime"))
                ?: (end - 3600)
            val soc = o.optJSONObject("stateOfCharge")
            val id = o.optString("id").ifEmpty { "${start}_$end" }
            return ChargeSession(
                id = id,
                start = minOf(start, end),
                end = end,
                energyKwh = energy,
                socStart = soc?.takeIf { it.has("firstSOC") }?.optInt("firstSOC"),
                socEnd = soc?.takeIf { it.has("lastSOC") }?.optInt("lastSOC"),
            )
        }
    }
}

/**
 * Historique local : Ford ne renvoie que les ~20 dernières recharges, donc l'app
 * les accumule au fil du temps dans un fichier pour pouvoir tracer mois et années.
 */
class ChargeHistoryStore(context: Context) {
    private val file = File(context.filesDir, "charge_history.json")

    @Synchronized
    fun load(): List<ChargeSession> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { ChargeSession.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList()).sortedBy { it.start }

    /** Ajoute les nouvelles sessions (dédoublonnées par id) et renvoie l'historique complet. */
    @Synchronized
    fun merge(newOnes: List<ChargeSession>): List<ChargeSession> {
        val all = LinkedHashMap<String, ChargeSession>()
        load().forEach { all[it.id] = it }
        newOnes.forEach { all[it.id] = it }
        val sorted = all.values.sortedBy { it.start }
        val arr = JSONArray()
        sorted.forEach { arr.put(it.toJson()) }
        file.writeText(arr.toString())
        return sorted
    }
}
