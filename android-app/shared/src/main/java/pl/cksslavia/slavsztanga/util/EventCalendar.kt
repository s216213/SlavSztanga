package pl.cksslavia.slavsztanga.util

import pl.cksslavia.slavsztanga.data.SportEvent
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Czysta logika siatki kalendarza zawodów i wydarzeń (obie aplikacje).
 * Tydzień zaczyna się w poniedziałek; siatka ma zawsze 6 wierszy × 7 dni,
 * żeby wysokość kalendarza nie skakała przy zmianie miesiąca.
 */
object EventCalendar {
    val zone: ZoneId = ZoneId.of("Europe/Warsaw")

    /** 42 dni siatki miesiąca: od poniedziałku tygodnia z 1. dniem miesiąca. */
    fun monthGrid(month: YearMonth): List<LocalDate> {
        val first = month.atDay(1)
        val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
        return (0 until 42).map { start.plusDays(it.toLong()) }
    }

    /** Dzień wydarzenia w strefie Europe/Warsaw; null dla uszkodzonej daty. */
    fun eventDay(event: SportEvent): LocalDate? = runCatching {
        Instant.parse(event.startsAt).atZone(zone).toLocalDate()
    }.getOrNull()

    /** Wydarzenia pogrupowane po dniu, w obrębie dnia posortowane po godzinie. */
    fun eventsByDay(events: List<SportEvent>): Map<LocalDate, List<SportEvent>> =
        events
            .mapNotNull { event -> eventDay(event)?.let { day -> day to event } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, dayEvents) -> dayEvents.sortedBy { it.startsAt } }

    fun eventsOnDay(events: List<SportEvent>, day: LocalDate): List<SportEvent> =
        eventsByDay(events)[day].orEmpty()

    /** Rodzaje wydarzeń danego dnia (do kropek w siatce), bez powtórzeń, w stałej kolejności. */
    fun kindsOnDay(events: List<SportEvent>): List<String> {
        val order = listOf("competition", "camp", "medical", "other")
        val present = events.map { it.kind }.toSet()
        return order.filter { it in present }
    }

    /**
     * Nadchodzące wydarzenia od dziś (włącznie), rosnąco po dacie.
     * Odwołane pomijamy — nie ma sensu odliczać do odwołanych zawodów.
     */
    fun upcoming(events: List<SportEvent>, today: LocalDate = LocalDate.now(zone)): List<SportEvent> =
        events
            .filter { event ->
                val day = eventDay(event)
                day != null && !day.isBefore(today) && event.status != "cancelled"
            }
            .sortedBy { it.startsAt }

    /** Minione wydarzenia (przed dziś), malejąco po dacie — sekcja wyników. */
    fun past(events: List<SportEvent>, today: LocalDate = LocalDate.now(zone)): List<SportEvent> =
        events
            .filter { event -> eventDay(event)?.isBefore(today) == true }
            .sortedByDescending { it.startsAt }
}
