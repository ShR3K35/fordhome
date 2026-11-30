package com.shr3k35.fordhome.data

import org.json.JSONObject
import java.util.Locale

/** Réglages de climatisation envoyés avant un démarrage à distance. */
data class ClimateSettings(
    val temperatureC: Double = 21.0,
    val defrost: Boolean = false,
    val heatedSeats: Boolean = false,
    val heatedWheel: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("temp", temperatureC).put("defrost", defrost)
        .put("seats", heatedSeats).put("wheel", heatedWheel)

    /** Valeur attendue par Ford pour SetPointTemp_Rq : « 21_0 », « 20_5 »… */
    val tempPreference: String get() = String.format(Locale.US, "%.1f", temperatureC).replace('.', '_')

    companion object {
        fun fromJson(o: JSONObject?): ClimateSettings {
            if (o == null) return ClimateSettings()
            return ClimateSettings(
                temperatureC = o.optDouble("temp", 21.0),
                defrost = o.optBoolean("defrost", false),
                heatedSeats = o.optBoolean("seats", false),
                heatedWheel = o.optBoolean("wheel", false),
            )
        }
    }
}
