package com.shr3k35.fordhome.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Un démarrage programmé : soit ponctuel (une date + heure précises), soit
 * hebdomadaire (certains jours de la semaine à une heure donnée). À l'heure
 * dite, l'app lance le démarrage à distance avec les réglages enregistrés.
 */
data class Schedule(
    val id: String,
    val enabled: Boolean = true,
    val weekly: Boolean,
    val hour: Int,
    val minute: Int,
    val days: Set<DayOfWeek> = emptySet(), // pour weekly
    val dateEpochDay: Long = 0,            // pour ponctuel
    val climate: ClimateSettings = ClimateSettings(),
) {
    /** Prochain déclenchement après [fromMillis], ou null si passé (ponctuel écoulé). */
    fun nextTrigger(fromMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (!enabled) return null
        val time = LocalTime.of(hour, minute)
        val from = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(fromMillis), zone)
        if (!weekly) {
            val dt = LocalDate.ofEpochDay(dateEpochDay).atTime(time)
            val millis = dt.atZone(zone).toInstant().toEpochMilli()
            return if (millis > fromMillis) millis else null
        }
        if (days.isEmpty()) return null
        for (offset in 0..7) {
            val day = from.toLocalDate().plusDays(offset.toLong())
            if (day.dayOfWeek !in days) continue
            val dt = day.atTime(time)
            val millis = dt.atZone(zone).toInstant().toEpochMilli()
            if (millis > fromMillis) return millis
        }
        return null
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("enabled", enabled).put("weekly", weekly)
        .put("hour", hour).put("minute", minute)
        .put("days", JSONArray(days.map { it.value }))
        .put("dateEpochDay", dateEpochDay)
        .put("climate", climate.toJson())

    companion object {
        fun fromJson(o: JSONObject): Schedule {
            val daysArr = o.optJSONArray("days") ?: JSONArray()
            val days = (0 until daysArr.length()).map { DayOfWeek.of(daysArr.getInt(it)) }.toSet()
            return Schedule(
                id = o.getString("id"),
                enabled = o.optBoolean("enabled", true),
                weekly = o.optBoolean("weekly", true),
                hour = o.optInt("hour", 8),
                minute = o.optInt("minute", 0),
                days = days,
                dateEpochDay = o.optLong("dateEpochDay", 0),
                climate = ClimateSettings.fromJson(o.optJSONObject("climate")),
            )
        }
    }
}

/** Stockage des programmations dans un fichier JSON. */
class ScheduleStore(context: Context) {
    private val file = File(context.filesDir, "schedules.json")

    @Synchronized
    fun load(): List<Schedule> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { Schedule.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(list: List<Schedule>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        file.writeText(arr.toString())
    }

    @Synchronized
    fun find(id: String): Schedule? = load().firstOrNull { it.id == id }
}
