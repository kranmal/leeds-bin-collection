package app.binday

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private fun fmt(p: String) = DateTimeFormatter.ofPattern(p, Locale.UK)
val LONG: DateTimeFormatter = fmt("EEEE d MMMM")
val SHORT: DateTimeFormatter = fmt("EEE d MMM")
val MONTH: DateTimeFormatter = fmt("MMMM yyyy")
private val DATE: DateTimeFormatter = fmt("d MMM")
val DAY: DateTimeFormatter = fmt("EEEE")

fun names(day: List<Collection>): String =
    if (day.size == 1) day[0].bin.title
    else (day.dropLast(1).joinToString(", ") { it.bin.key } + " and " + day.last().bin.key + " bins").replaceFirstChar { it.uppercase() }

/** The day and its date, such as "Tomorrow, Mon 28 Dec" or "Monday, 4 Jan". */
fun dayText(d: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, d)) {
    in 0L..1L -> whenText(d, today).replaceFirstChar { it.uppercase() } + ", " + d.format(SHORT)
    in 2L..6L -> d.format(DAY) + ", " + d.format(DATE)
    else -> d.format(SHORT)
}

fun whenText(d: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, d)) {
    0L -> "today"
    1L -> "tomorrow"
    in 2L..6L -> d.format(DAY)
    else -> d.format(SHORT)
}
