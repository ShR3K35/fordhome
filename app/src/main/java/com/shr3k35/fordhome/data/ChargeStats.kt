package com.shr3k35.fordhome.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class Period(val label: String) { DAY("Jour"), WEEK("Semaine"), MONTH("Mois"), YEAR("Année"), CUSTOM("Perso") }

data class Bucket(val tick: String, val longLabel: String, val kwh: Double)

data class ChartData(
    val rangeLabel: String,
    val buckets: List<Bucket>,
    val totalKwh: Double,
    val sessions: List<ChargeSession>,
)

/**
 * Regroupe l'énergie des recharges par heure, jour ou mois. L'énergie d'une
 * recharge est répartie uniformément entre son début et sa fin (Ford ne donne
 * pas le détail minute par minute).
 */
object ChargeStats {
    private val fr = Locale.FRENCH
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** Décale la date de référence d'une période en avant ou en arrière. */
    fun shift(period: Period, anchor: LocalDate, steps: Long): LocalDate = when (period) {
        Period.DAY -> anchor.plusDays(steps)
        Period.WEEK -> anchor.plusWeeks(steps)
        Period.MONTH -> anchor.plusMonths(steps)
        Period.YEAR -> anchor.plusYears(steps)
        Period.CUSTOM -> anchor
    }

    fun compute(
        sessions: List<ChargeSession>,
        period: Period,
        anchor: LocalDate,
        customFrom: LocalDate,
        customTo: LocalDate,
    ): ChartData {
        // Chaque intervalle : [début, fin) en secondes epoch + libellés
        data class Slot(val from: Long, val to: Long, val tick: String, val long: String)

        fun startOf(d: LocalDate) = d.atStartOfDay(zone).toEpochSecond()
        val slots = mutableListOf<Slot>()
        val rangeLabel: String

        fun dailySlots(from: LocalDate, toInclusive: LocalDate, tickEvery: Int) {
            var d = from
            var i = 0
            while (!d.isAfter(toInclusive)) {
                val tick = if (i % tickEvery == 0) d.dayOfMonth.toString() else ""
                slots += Slot(startOf(d), startOf(d.plusDays(1)), tick, d.format(DateTimeFormatter.ofPattern("EEE d MMM", fr)))
                d = d.plusDays(1); i++
            }
        }

        fun monthlySlots(from: LocalDate, toInclusive: LocalDate) {
            var m = from.withDayOfMonth(1)
            while (!m.isAfter(toInclusive)) {
                val name = m.format(DateTimeFormatter.ofPattern("MMMM yyyy", fr))
                slots += Slot(
                    maxOf(startOf(m), startOf(from)),
                    minOf(startOf(m.plusMonths(1)), startOf(toInclusive.plusDays(1))),
                    m.format(DateTimeFormatter.ofPattern("MMMMM", fr)).uppercase(fr),
                    name.replaceFirstChar { it.titlecase(fr) },
                )
                m = m.plusMonths(1)
            }
        }

        when (period) {
            Period.DAY -> {
                val base = anchor.atStartOfDay(zone)
                for (h in 0 until 24) {
                    slots += Slot(
                        base.plusHours(h.toLong()).toEpochSecond(),
                        base.plusHours(h + 1L).toEpochSecond(),
                        if (h % 6 == 0) "${h}h" else "",
                        "${h}h – ${h + 1}h",
                    )
                }
                rangeLabel = anchor.format(DateTimeFormatter.ofPattern("EEE d MMMM", fr)).replaceFirstChar { it.titlecase(fr) }
            }
            Period.WEEK -> {
                val monday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val sunday = monday.plusDays(6)
                val letters = listOf("L", "M", "M", "J", "V", "S", "D")
                for (i in 0 until 7) {
                    val d = monday.plusDays(i.toLong())
                    slots += Slot(startOf(d), startOf(d.plusDays(1)), letters[i],
                        d.format(DateTimeFormatter.ofPattern("EEEE d MMM", fr)).replaceFirstChar { it.titlecase(fr) })
                }
                rangeLabel = "${monday.dayOfMonth} – " + sunday.format(DateTimeFormatter.ofPattern("d MMMM", fr))
            }
            Period.MONTH -> {
                val first = anchor.withDayOfMonth(1)
                dailySlots(first, first.plusMonths(1).minusDays(1), 5)
                rangeLabel = first.format(DateTimeFormatter.ofPattern("MMMM yyyy", fr)).replaceFirstChar { it.titlecase(fr) }
            }
            Period.YEAR -> {
                val first = anchor.withDayOfYear(1)
                monthlySlots(first, first.plusYears(1).minusDays(1))
                rangeLabel = first.year.toString()
            }
            Period.CUSTOM -> {
                val from = minOf(customFrom, customTo)
                val to = maxOf(customFrom, customTo)
                val days = ChronoUnit.DAYS.between(from, to) + 1
                if (days <= 62) dailySlots(from, to, if (days <= 14) 1 else 5) else monthlySlots(from, to)
                val f = DateTimeFormatter.ofPattern("d MMM yyyy", fr)
                rangeLabel = "Du ${from.format(f)} au ${to.format(f)}"
            }
        }

        val rangeStart = slots.first().from
        val rangeEnd = slots.last().to
        val values = DoubleArray(slots.size)
        val inRange = mutableListOf<ChargeSession>()
        for (s in sessions) {
            if (s.end < rangeStart || s.start >= rangeEnd) continue
            inRange += s
            val duration = (s.end - s.start).coerceAtLeast(1)
            slots.forEachIndexed { i, slot ->
                if (s.end == s.start) {
                    if (s.start >= slot.from && s.start < slot.to) values[i] += s.energyKwh
                } else {
                    val overlap = minOf(s.end, slot.to) - maxOf(s.start, slot.from)
                    if (overlap > 0) values[i] += s.energyKwh * overlap / duration
                }
            }
        }

        val buckets = slots.mapIndexed { i, sl -> Bucket(sl.tick, sl.long, values[i]) }
        return ChartData(rangeLabel, buckets, values.sum(), inRange.sortedByDescending { it.start })
    }
}
