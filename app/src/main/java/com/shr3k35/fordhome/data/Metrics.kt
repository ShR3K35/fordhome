package com.shr3k35.fordhome.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Une ligne de l'écran Avancé : un indicateur et sa valeur, en lecture seule. */
data class MetricRow(val key: String, val label: String, val value: String, val time: String?)

/** Une entrée du journal : un changement reçu de la voiture. */
data class LogEntry(val timeMillis: Long, val label: String, val value: String)

/** Mise en forme générique des « metrics » de la télémétrie Ford. */
object MetricsFormat {

    /** Libellés français pour les indicateurs les plus courants. */
    private val labels = mapOf(
        "xevBatteryStateOfCharge" to "Batterie (%)",
        "xevBatteryRange" to "Autonomie électrique",
        "xevBatteryChargeDisplayStatus" to "État de charge",
        "xevPlugChargerStatus" to "Prise de charge",
        "xevBatteryChargerVoltageOutput" to "Tension de charge",
        "xevBatteryChargerCurrentOutput" to "Courant de charge",
        "xevBatteryTimeToFullCharge" to "Temps jusqu'à charge pleine",
        "xevBatteryActualStateOfCharge" to "Batterie réelle (%)",
        "fuelLevel" to "Niveau d'essence (%)",
        "fuelRange" to "Autonomie essence",
        "odometer" to "Kilométrage",
        "ignitionStatus" to "Contact",
        "remoteStartCountdownTimer" to "Démarrage à distance (reste)",
        "doorLockStatus" to "Verrouillage des portes",
        "doorStatus" to "Portes",
        "windowStatus" to "Vitres",
        "hoodStatus" to "Capot",
        "tirePressure" to "Pression des pneus",
        "tirePressureSystemStatus" to "État pression pneus",
        "batteryStateOfCharge" to "Batterie 12 V (%)",
        "batteryLoadStatus" to "État batterie 12 V",
        "cabinTemperature" to "Température intérieure",
        "outsideTemperature" to "Température extérieure",
        "ambientTemp" to "Température extérieure",
        "position" to "Position GPS",
        "speed" to "Vitesse",
        "engineCoolantTemp" to "Température liquide de refroidissement",
        "oilLifeRemaining" to "Durée de vie de l'huile",
        "engineOilLife" to "Durée de vie de l'huile",
        "alarmStatus" to "Alarme",
    )

    private fun pretty(key: String): String =
        labels[key] ?: key.replace(Regex("([a-z])([A-Z])"), "$1 $2").replaceFirstChar { it.uppercase() }

    private fun valueOf(node: Any?): String? = when (node) {
        null -> null
        is JSONObject -> {
            val v = node.opt("value")
            when {
                v is JSONObject && v.has("location") -> v.optJSONObject("location")?.let {
                    val lat = it.opt("lat") ?: it.opt("latitude")
                    val lon = it.opt("lon") ?: it.opt("lng") ?: it.opt("longitude")
                    "$lat, $lon"
                }
                v is JSONObject && v.has("doubleRange") -> v.optJSONObject("doubleRange")?.let {
                    "${it.opt("lowerBound")} – ${it.opt("upperBound")}"
                }
                v is JSONObject -> v.toString().take(80)
                v != null -> {
                    val unit = node.optString("unit").takeIf { it.isNotBlank() && it != "null" }
                    num(v) + (unit?.let { " $it" } ?: "")
                }
                else -> null
            }
        }
        is JSONArray -> null // traité à part (sous-lignes)
        else -> num(node)
    }

    private fun num(v: Any?): String = when (v) {
        is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.FRANCE, "%.1f", v)
        is Number -> v.toString()
        else -> v.toString()
    }

    private fun timeOf(node: Any?): String? =
        (node as? JSONObject)?.optString("updateTime")?.takeIf { it.isNotBlank() }

    /** Toutes les lignes affichables, triées par libellé. */
    fun rows(metrics: JSONObject): List<MetricRow> {
        val out = mutableListOf<MetricRow>()
        for (key in metrics.keys()) {
            if (key == "customMetrics" || key == "configurations") continue
            val node = metrics.opt(key)
            if (node is JSONArray) {
                // Listes (portes, pneus...) : une sous-ligne par élément
                for (i in 0 until node.length()) {
                    val e = node.optJSONObject(i) ?: continue
                    val part = listOf("vehicleDoor", "vehicleWheel", "vehicleWindow", "aspect")
                        .firstNotNullOfOrNull { e.optString(it).takeIf { s -> s.isNotBlank() } }
                    val v = valueOf(e) ?: (e.opt("value")?.let { num(it) }) ?: continue
                    out += MetricRow("$key$i", pretty(key) + (part?.let { " — ${friendlyPart(it)}" } ?: " ${i + 1}"), v, timeOf(e))
                }
            } else {
                val v = valueOf(node) ?: continue
                out += MetricRow(key, pretty(key), v, timeOf(node))
            }
        }
        return out.sortedBy { it.label.lowercase() }
    }

    /** Entrées de journal pour les metrics reçues dans un message websocket. */
    fun logEntries(newMetrics: JSONObject, nowMillis: Long): List<LogEntry> {
        val out = mutableListOf<LogEntry>()
        for (key in newMetrics.keys()) {
            if (key == "customMetrics" || key == "configurations") continue
            val node = newMetrics.opt(key)
            val v = if (node is JSONArray) "(${node.length()})" else valueOf(node) ?: continue
            out += LogEntry(nowMillis, pretty(key), v)
        }
        return out
    }

    private fun friendlyPart(code: String) = when (code.uppercase()) {
        "DRIVER", "FRONT_LEFT" -> "avant gauche"
        "PASSENGER", "FRONT_RIGHT" -> "avant droite"
        "REAR_LEFT" -> "arrière gauche"
        "REAR_RIGHT" -> "arrière droite"
        "TAILGATE", "LIFTGATE", "REAR_HATCH" -> "coffre"
        "HOOD" -> "capot"
        else -> code.lowercase().replace('_', ' ')
    }
}
