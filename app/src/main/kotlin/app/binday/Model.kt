package app.binday

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class Bin(val key: String, val title: String, val use: String) {
    Black("black", "Black bin", "General waste"),
    Green("green", "Green bin", "Recycling"),
    Brown("brown", "Brown bin", "Garden waste");

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } }
}

data class Address(val id: String, val label: String)

data class Collection(val bin: Bin, val date: LocalDate) { val id get() = "${bin.key}|$date" }

data class Reminder(val at: LocalDateTime, val key: String, val collection: Collection)

/** Everything the app remembers. Immutable; saved as key=value lines. */
data class Data(
    val home: Address? = null,
    val dates: Map<Bin, List<LocalDate>> = emptyMap(),
    val fetched: LocalDate? = null,
    val out: Set<String> = emptySet(),
    val done: Set<String> = emptySet(),
    val reported: Set<String> = emptySet(),
    val reminded: Set<String> = emptySet(),
    val evening: Boolean = true,
    val eveningTime: LocalTime = LocalTime.of(19, 0),
    val morning: Boolean = false,
    val iconAsked: Boolean = false,
) {
    val all: List<Collection> by lazy {
        dates.flatMap { (b, ds) -> ds.map { Collection(b, it) } }.sortedWith(compareBy({ it.date }, { it.bin }))
    }
    val lastDate get() = all.lastOrNull()?.date

    fun on(day: LocalDate) = all.filter { it.date == day }

    fun upcoming(today: LocalDate) = all.filter { it.date >= today && it.id !in done }

    /** The next collection day: usually one bin, sometimes two. */
    fun nextDay(today: LocalDate): List<Collection> =
        upcoming(today).let { u -> u.takeWhile { it.date == u.first().date } }

    /** The latest collection that could have been missed: today after 5pm, or in the last six days. */
    fun missable(now: LocalDateTime): List<Collection> {
        val today = now.toLocalDate()
        val past = all.filter {
            it.id !in done && it.date > today.minusDays(6) &&
                (it.date < today || it.date == today && now.toLocalTime() >= REPORT_FROM)
        }
        return past.filter { it.date == past.last().date }
    }

    fun isOut(day: List<Collection>) = day.isNotEmpty() && day.all { it.id in out }

    fun reminders(today: LocalDate): List<Reminder> = upcoming(today).filter { it.id !in out }.flatMap { c ->
        listOfNotNull(
            if (evening) Reminder(c.date.minusDays(1).atTime(eveningTime), c.id + "|e", c) else null,
            if (morning) Reminder(c.date.atTime(MORNING), c.id + "|m", c) else null,
        )
    }

    /** Reminders whose time has come but whose bin isn't out, until the 6:30am deadline. */
    fun due(now: LocalDateTime) = reminders(now.toLocalDate())
        .filter { it.at <= now && now < it.collection.date.atTime(DEADLINE) && it.key !in reminded }

    fun nextAlarm(now: LocalDateTime): LocalDateTime? = reminders(now.toLocalDate()).map { it.at }.filter { it > now }.minOrNull()

    fun withHome(a: Address, fresh: Map<Bin, List<LocalDate>>, today: LocalDate): Data {
        val same = home?.id == a.id
        // Keep days already gone for the calendar; take everything else fresh.
        val merged = Bin.entries.associateWith { b ->
            val old = if (same) dates[b].orEmpty().filter { it < today && it > today.minusDays(60) } else emptyList()
            (old + fresh[b].orEmpty()).distinct().sorted()
        }
        val next = copy(home = a, dates = merged, fetched = today)
        return if (same) next else next.copy(out = emptySet(), done = emptySet(), reported = emptySet(), reminded = emptySet())
    }

    fun write(today: LocalDate) = buildString {
        fun recent(s: Set<String>) = s.filter { x -> runCatching { LocalDate.parse(x.split('|')[1]) > today.minusDays(60) }.getOrDefault(false) }
        home?.let { appendLine("home=${it.id}|${it.label}") }
        fetched?.let { appendLine("fetched=$it") }
        dates.forEach { (b, d) -> appendLine("dates.${b.key}=${d.joinToString(",")}") }
        recent(out).forEach { appendLine("out=$it") }
        recent(done).forEach { appendLine("done=$it") }
        recent(reported).forEach { appendLine("reported=$it") }
        recent(reminded).forEach { appendLine("reminded=$it") }
        appendLine("evening=$evening")
        appendLine("eveningTime=$eveningTime")
        appendLine("morning=$morning")
        appendLine("iconAsked=$iconAsked")
    }

    companion object {
        val DEADLINE: LocalTime = LocalTime.of(6, 30)
        val MORNING: LocalTime = LocalTime.of(6, 0)
        val REPORT_FROM: LocalTime = LocalTime.of(17, 0)

        fun read(text: String): Data {
            val m = text.lines().filter { '=' in it }.groupBy({ it.substringBefore('=') }, { it.substringAfter('=').trim() })
            fun one(k: String) = m[k]?.firstOrNull()
            fun date(s: String) = runCatching { LocalDate.parse(s) }.getOrNull()
            return Data(
                home = one("home")?.takeIf { '|' in it }?.let { Address(it.substringBefore('|'), it.substringAfter('|')) },
                dates = Bin.entries.associateWith { b -> one("dates.${b.key}").orEmpty().split(',').mapNotNull(::date) },
                fetched = one("fetched")?.let(::date),
                out = m["out"].orEmpty().toSet(), done = m["done"].orEmpty().toSet(),
                reported = m["reported"].orEmpty().toSet(), reminded = m["reminded"].orEmpty().toSet(),
                evening = one("evening") != "false",
                eveningTime = runCatching { LocalTime.parse(one("eveningTime")) }.getOrDefault(LocalTime.of(19, 0)),
                morning = one("morning") == "true",
                iconAsked = one("iconAsked") == "true",
            )
        }
    }
}