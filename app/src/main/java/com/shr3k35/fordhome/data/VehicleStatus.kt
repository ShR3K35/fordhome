package com.shr3k35.fordhome.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

enum class LockState { LOCKED, PARTLY, UNLOCKED, UNKNOWN }
enum class ChargeState { DISCONNECTED, PLUGGED, CHARGING, PAUSED, SCHEDULED, UNKNOWN }

/** Ce que l'écran Véhicule affiche, extrait des « metrics » de la télémétrie. */
data class VehicleStatus(
    val lock: LockState = LockState.UNKNOWN,
    val batterySoc: Double? = null,
    val batteryRangeKm: Double? = null,
    val fuelLevel: Double? = null,
    val fuelRangeKm: Double? = null,
    val chargeState: ChargeState = ChargeState.UNKNOWN,
    val chargePowerKw: Double? = null,
    val minutesToFull: Int? = null,
    val odometerKm: Double? = null,
    val doorsOpen: List<String> = emptyList(),
    val windowsOpen: Boolean? = null,
    val tiresOk: Boolean? = null,
    val lvBatteryOk: Boolean? = null,
    val ignitionOn: Boolean? = null,
    val remoteStartActive: Boolean = false,
    val remoteStartEndsAt: Long? = null,
    val cabinTempC: Double? = null,
    val outsideTempC: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val lastUpdate: Long? = null,
) {
    val totalRangeKm: Double?
        get() = if (batteryRangeKm == null && fuelRangeKm == null) null else (batteryRangeKm ?: 0.0) + (fuelRangeKm ?: 0.0)

    companion object {
        private fun time(s: String?): Long? =
            s?.takeIf { it.isNotEmpty() }?.let { runCatching { Instant.parse(it).epochSecond }.getOrNull() }

        private fun JSONObject.num(key: String): Double? {
            val o = optJSONObject(key) ?: return null
            val v = o.opt("value")
            return (v as? Number)?.toDouble() ?: (v as? String)?.toDoubleOrNull()
        }

        private fun JSONObject.str(key: String): String? =
            optJSONObject(key)?.opt("value")?.let { if (it is String) it.uppercase() else null }

        private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

        fun fromMetrics(m: JSONObject): VehicleStatus {
            // Verrouillage (même logique que ha-fordpass)
            val locks = m.optJSONArray("doorLockStatus")?.objects().orEmpty()
            val lock = if (locks.isEmpty()) LockState.UNKNOWN else {
                var required = locks.size
                var locked = 0
                var all: LockState? = null
                for (d in locks) {
                    val v = d.optString("value").uppercase()
                    val door = d.optString("vehicleDoor").uppercase()
                    val mechanical = d.optJSONObject("tags")?.optString("DOOR_LATCH_TYPE") == "MECHANICAL"
                    if (v == "LOCKED" || v == "DOUBLE_LOCKED") {
                        if (door == "ALL_DOORS") { all = LockState.LOCKED; break }
                        locked++
                    } else if (v == "UNKNOWN" || mechanical) {
                        required--
                    }
                }
                all ?: when {
                    locked == 0 -> LockState.UNLOCKED
                    locked >= required -> LockState.LOCKED
                    else -> LockState.PARTLY
                }
            }

            // Portes ouvertes
            val doors = m.optJSONArray("doorStatus")?.objects().orEmpty()
                .filter { it.optString("value").uppercase() !in listOf("CLOSED", "INVALID", "UNKNOWN", "") }
                .map { it.optString("vehicleDoor").ifEmpty { "porte" } }
            val hood = m.str("hoodStatus")
            val openings = if (hood == "OPEN") doors + "HOOD" else doors

            // Vitres : ouvertes si la plage de position n'est pas 0
            val windowList = m.optJSONArray("windowStatus")?.objects().orEmpty()
            val windowsOpen = if (windowList.isEmpty()) null else windowList.any { w ->
                val r = w.optJSONObject("value")?.optJSONObject("doubleRange")
                r != null && (r.optDouble("lowerBound", 0.0) != 0.0 || r.optDouble("upperBound", 0.0) != 0.0)
            }

            // Pneus : on compare à la pression recommandée quand elle est connue
            val tires = m.optJSONArray("tirePressure")?.objects().orEmpty()
            val tiresOk = if (tires.isEmpty()) null else tires.all { t ->
                val v = (t.opt("value") as? Number)?.toDouble() ?: return@all true
                val placard = (t.opt("wheelPlacardFront") as? Number)?.toDouble()
                    ?: (t.opt("wheelPlacardRear") as? Number)?.toDouble()
                placard == null || v >= placard * 0.85
            }
            val tireWarning = m.str("tirePressureSystemStatus")
            val tiresFinal = when {
                tireWarning != null && tireWarning != "NORMAL" && tireWarning != "OK" -> false
                else -> tiresOk
            }

            // Charge
            val plug = m.str("xevPlugChargerStatus")
            val display = m.str("xevBatteryChargeDisplayStatus")
            val charge = when {
                plug == null -> ChargeState.UNKNOWN
                plug == "DISCONNECTED" -> ChargeState.DISCONNECTED
                plug == "CHARGING" || plug == "CHARGINGAC" || display == "IN_PROGRESS" -> ChargeState.CHARGING
                display == "PAUSED" -> ChargeState.PAUSED
                display == "SCHEDULED" -> ChargeState.SCHEDULED
                else -> ChargeState.PLUGGED
            }
            val volts = m.num("xevBatteryChargerVoltageOutput")
            val amps = m.num("xevBatteryChargerCurrentOutput")
            val power = if (charge == ChargeState.CHARGING && volts != null && amps != null && volts * amps > 0)
                volts * amps / 1000.0 else null

            // Batterie 12 V
            val lv = m.optJSONObject("batteryLoadStatus")?.optString("value")?.uppercase()
            val lvSoc = m.num("batteryStateOfCharge")
            val lvOk = when {
                lv != null && lv.isNotEmpty() -> lv in listOf("NORMAL", "OK", "STATUS_NORMAL") || !lv.contains("LOW") && !lv.contains("SHED")
                lvSoc != null -> lvSoc >= 50
                else -> null
            }

            // Démarrage à distance
            val countdown = m.optJSONObject("remoteStartCountdownTimer")
            val cdValue = (countdown?.opt("value") as? Number)?.toLong()
            val cdEnds = if (cdValue != null && cdValue > 0) (time(countdown?.optString("updateTime")) ?: (System.currentTimeMillis() / 1000)) + cdValue else null
            val remoteActive = cdEnds != null && cdEnds > System.currentTimeMillis() / 1000

            // Températures
            val cabin = m.num("cabinTemperature")
            val outside = m.num("outsideTemperature") ?: m.num("ambientTemp")

            // Position GPS : position.value.location.{lat,lon}
            val loc = m.optJSONObject("position")?.optJSONObject("value")?.optJSONObject("location")
            fun coord(vararg keys: String): Double? = keys.firstNotNullOfOrNull { k ->
                loc?.opt(k)?.let { (it as? Number)?.toDouble() ?: (it as? String)?.toDoubleOrNull() }
            }
            val lat = coord("lat", "latitude")
            val lon = coord("lon", "lng", "longitude")

            // Dernière mise à jour connue
            val last = listOf("xevBatteryStateOfCharge", "fuelLevel", "odometer", "ignitionStatus")
                .mapNotNull { k -> time(m.optJSONObject(k)?.optString("updateTime")) }
                .maxOrNull()

            return VehicleStatus(
                lock = lock,
                batterySoc = m.num("xevBatteryStateOfCharge"),
                batteryRangeKm = m.num("xevBatteryRange"),
                fuelLevel = m.num("fuelLevel"),
                fuelRangeKm = m.num("fuelRange"),
                chargeState = charge,
                chargePowerKw = power,
                minutesToFull = m.num("xevBatteryTimeToFullCharge")?.toInt()?.takeIf { it > 0 },
                odometerKm = m.num("odometer"),
                doorsOpen = openings,
                windowsOpen = windowsOpen,
                tiresOk = tiresFinal,
                lvBatteryOk = lvOk,
                ignitionOn = m.str("ignitionStatus")?.let { it == "ON" || it == "RUN" || it == "START" },
                remoteStartActive = remoteActive,
                remoteStartEndsAt = cdEnds,
                cabinTempC = cabin,
                outsideTempC = outside,
                latitude = lat,
                longitude = lon,
                lastUpdate = last,
            )
        }
    }
}
