package app.binday

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class ModelTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalDateTime.parse(s)
    private val home = Address("1", "14 Sample Terrace, Leeds")
    private val data = Data().withHome(home, mapOf(Bin.Black to listOf(d("2026-12-28"), d("2027-01-10")), Bin.Brown to listOf(d("2026-12-28")), Bin.Green to listOf(d("2027-01-04"))), d("2026-12-25"))
    private val both = data.nextDay(d("2026-12-27"))

    @Test fun postcodes() {
        assertEquals("LS1 1UR", Lookup.postcode(" ls11ur"))
        assertEquals("LS1 1UR", Lookup.postcode("Ls1  1ur "))
        assertNull(Lookup.postcode("LS1")); assertNull(Lookup.postcode(""))
    }

    @Test fun twoBinsOnOneDay() {
        assertEquals(listOf(Bin.Black, Bin.Brown), both.map { it.bin })
        assertEquals("Black and brown bins", names(both))
        assertEquals(emptyList<Collection>(), Data().nextDay(d("2026-12-27")))
    }

    @Test fun remindersRunFromTheEveningToTheDeadline() {
        assertEquals(t("2026-12-27T19:00"), data.nextAlarm(t("2026-12-25T10:00")))
        assertEquals(0, data.due(t("2026-12-27T18:59")).size)
        assertEquals(2, data.due(t("2026-12-27T19:00")).size)
        assertEquals(2, data.due(t("2026-12-28T06:29")).size)
        assertEquals(0, data.due(t("2026-12-28T06:30")).size)
        val told = data.copy(reminded = data.due(t("2026-12-27T19:00")).map { it.key }.toSet())
        assertEquals(0, told.due(t("2026-12-27T19:05")).size)
        assertEquals(2, told.copy(morning = true).due(t("2026-12-28T06:00")).size)
        assertEquals(0, data.copy(out = both.map { it.id }.toSet()).due(t("2026-12-27T19:00")).size)
        assertNull(data.copy(evening = false).nextAlarm(t("2026-12-25T10:00")))
    }

    @Test fun missedOnlyAfterFive() {
        assertEquals(0, data.missable(t("2026-12-28T16:59")).size)
        assertEquals(2, data.missable(t("2026-12-28T17:00")).size)
        assertEquals(2, data.missable(t("2026-12-30T09:00")).size)
        assertEquals(0, data.missable(t("2027-01-03T09:00")).size)
        assertEquals(0, data.copy(done = both.map { it.id }.toSet()).missable(t("2026-12-28T18:00")).size)
    }

    @Test fun savingKeepsEverything() {
        val x = data.copy(out = setOf(both[0].id), done = setOf(both[1].id), morning = true, evening = false)
        assertEquals(x, Data.read(x.write(d("2026-12-25"))))
        assertEquals(Data().home, Data.read("rubbish\nhome=\ndates.black=x").home)
    }

    @Test fun updateDropsOldFutureDatesButKeepsTicks() {
        val x = data.copy(out = setOf(both[0].id)).withHome(home, mapOf(Bin.Black to listOf(d("2027-01-11"))), d("2026-12-29"))
        assertEquals(listOf(d("2026-12-28"), d("2027-01-11")), x.dates[Bin.Black])
        assertEquals(setOf(both[0].id), x.out)
        assertTrue(x.withHome(Address("2", "x"), emptyMap(), d("2026-12-29")).out.isEmpty())
    }

    /** Runs against the council's live files when LIVE_ADDRESS is set to "postcode|start of address". */
    @Test fun live() {
        val q = System.getenv("LIVE_ADDRESS"); assumeTrue(q != null)
        val list = Lookup.find(q!!.substringBefore('|'))
        list.forEach { println("LIVE " + it.label) }
        val a = list.single { it.label.startsWith(q.substringAfter('|')) }
        Lookup.dates(a.id).forEach { (b, ds) -> println("LIVE ${b.key}: ${ds.joinToString(" ")}") }
    }
}
