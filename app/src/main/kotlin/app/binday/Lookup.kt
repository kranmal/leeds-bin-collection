package app.binday

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Leeds City Council's open bin data (Open Government Licence v3).
 * Both files are read as a stream and filtered here, so the postcode never leaves the phone.
 */
object Lookup {
    private const val BASE = "https://opendata.leeds.gov.uk/downloads/bins/"
    private val DATE = DateTimeFormatter.ofPattern("dd/MM/yy")

    /** "ls11ur" -> "LS1 1UR"; null if it isn't a full postcode. */
    fun postcode(s: String): String? =
        Regex("^([A-Z]{1,2}[0-9][A-Z0-9]?)([0-9][A-Z]{2})$").find(s.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' })
            ?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }

    /** [check] runs for every block read; throw from it to cancel. */
    private fun lines(file: String, progress: (Float) -> Unit, check: () -> Unit, each: (ByteArray, Int) -> Unit) {
        val c = URL(BASE + file).openConnection() as HttpURLConnection
        c.connectTimeout = 30_000; c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "BinDayApp/1.0")
        c.setRequestProperty("Accept-Encoding", "identity") // keeps Content-Length meaningful
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong
            var got = 0L; var shown = -1
            val buf = ByteArray(1 shl 16); val line = ByteArray(1024); var len = 0
            c.inputStream.use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    check(); got += n
                    for (i in 0 until n) when (val b = buf[i]) {
                        10.toByte() -> { each(line, len); len = 0 }
                        13.toByte(), 0.toByte() -> {} // the file has null bytes in empty fields
                        else -> if (len < line.size) line[len++] = b
                    }
                    if (total > 0) (got * 100 / total).toInt().let { if (it != shown) { shown = it; progress(it / 100f) } }
                }
            }
            if (len > 0) each(line, len)
            // A dropped connection can look like a normal end: never accept part of a schedule.
            if (total > 0 && got != total) throw IOException("The download stopped early.")
        } finally { c.disconnect() }
    }

    fun find(postcode: String, progress: (Float) -> Unit = {}, check: () -> Unit = {}): List<Address> {
        val tail = postcode.toByteArray(Charsets.ISO_8859_1)
        val found = LinkedHashMap<String, Address>()
        lines("dm_premises.csv", progress, check) { b, n ->
            if (n > tail.size && tail.indices.all { b[n - tail.size + it] == tail[it] }) {
                val f = String(b, 0, n, Charsets.ISO_8859_1).split(',').map { it.trim().trim('"').trim() }
                if (f.size >= 7 && f.last() == postcode) {
                    val home = f.subList(1, 4).filter { it != "" }.joinToString(" ")
                    val rest = f.subList(4, f.size - 1).filter { it != "" }
                    found[f[0]] = Address(f[0], (listOf(home) + rest).joinToString(", ") { nice(it) })
                }
            }
        }
        // Pad the numbers so 9 comes before 10.
        return found.values.sortedBy { a -> Regex("[0-9]+").replace(a.label) { it.value.padStart(6, '0') } }
    }

    private fun nice(s: String) = Regex("(^|[\\s\\-(/])([a-z])|([0-9][a-z]\\b)").replace(s.lowercase()) { it.value.uppercase() }

    fun dates(id: String, progress: (Float) -> Unit = {}, check: () -> Unit = {}): Map<Bin, List<LocalDate>> {
        val head = "$id,".toByteArray(Charsets.ISO_8859_1)
        val r = Bin.entries.associateWith { sortedSetOf<LocalDate>() }
        lines("dm_jobs.csv", progress, check) { b, n ->
            if (n > head.size && head.indices.all { b[it] == head[it] }) {
                val f = String(b, 0, n, Charsets.ISO_8859_1).split(',')
                val bin = Bin.of(f[1].trim().lowercase())
                val day = runCatching { LocalDate.parse(f[2].trim(), DATE) }.getOrNull()
                if (bin != null && day != null) r.getValue(bin) += day
            }
        }
        return r.mapValues { it.value.toList() }
    }
}