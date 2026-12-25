package app.binday

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.start(this)
    }
}

/** The one copy of the saved data, shared by the screens, reminders and weekly update. */
object Repo {
    private lateinit var app: Context
    private lateinit var file: File
    private val state = MutableStateFlow(Data())
    val data: StateFlow<Data> get() = state

    fun start(c: Context) {
        app = c.applicationContext
        file = File(app.filesDir, "bin-day.txt")
        state.value = runCatching { Data.read(file.readText()) }.getOrDefault(Data())
    }

    @Synchronized fun update(change: (Data) -> Data) {
        val next = change(state.value)
        if (next == state.value) return
        // Write beside the old file, then swap, so a crash can't leave half a file.
        val fresh = File(file.path + ".new")
        fresh.writeText(next.write(LocalDate.now()))
        Files.move(fresh.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        state.value = next
        Reminders.schedule(app)
        Widgets.refresh(app)
    }

    /** Check for changed dates once a week, on Wi-Fi only: the council's file is about 150MB. */
    fun scheduleUpdates() {
        val on = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build()
        val work = PeriodicWorkRequest.Builder(UpdateWorker::class.java, 7, TimeUnit.DAYS)
            .setConstraints(on).setInitialDelay(7, TimeUnit.DAYS).build()
        WorkManager.getInstance(app).enqueueUniquePeriodicWork("update", ExistingPeriodicWorkPolicy.KEEP, work)
    }
}

class UpdateWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val home = Repo.data.value.home ?: return Result.success()
        return try {
            val fresh = Lookup.dates(home.id, check = { if (isStopped) throw InterruptedException() })
            val today = LocalDate.now()
            // Nothing ahead means the data has a gap: keep the old dates rather than lose them.
            if (fresh.values.any { d -> d.any { it >= today } }) Repo.update { if (it.home?.id == home.id) it.withHome(home, fresh, today) else it }
            Result.success()
        } catch (e: Exception) { Result.retry() }
    }
}

object Reminders {
    private const val CHANNEL = "reminders"
    const val PUT_OUT = "app.binday.PUT_OUT"
    const val UNDO = "app.binday.UNDO"
    const val EMPTIED = "app.binday.EMPTIED"

    fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun intent(c: Context, code: Int, i: Intent) =
        PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** One alarm at a time, for the next reminder. It may land a few minutes late, which saves battery. */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = intent(c, 1, Intent(c, ReminderReceiver::class.java))
        val at = Repo.data.value.nextAlarm(LocalDateTime.now())
        if (at == null) am.cancel(pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
    }

    fun show(c: Context) {
        val now = LocalDateTime.now()
        val due = Repo.data.value.due(now)
        val day = due.map { it.collection }.distinct().let { d -> d.filter { it.date == d.first().date } }
        if (day.isEmpty() || !allowed(c)) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Bin reminders", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val ids = day.map { it.id }.toTypedArray()
        val out = intent(c, 3, Intent(c, ReminderReceiver::class.java).setAction(PUT_OUT).putExtra("ids", ids))
        val them = if (day.size > 1) "them" else "it"
        nm.notify(1, NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify).setColor(0xFF1B7A43.toInt())
            .setContentTitle("${names(day)} ${whenText(day.first().date, now.toLocalDate())}")
            .setContentText("Put $them out by 6:30am.")
            .setContentIntent(open).setAutoCancel(true)
            .addAction(0, "I’ve put $them out", out).build())
        Repo.update { d -> d.copy(reminded = d.reminded + due.map { it.key }) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val ids = i.getStringArrayExtra("ids").orEmpty().toSet()
        when (i.action) {
            Reminders.PUT_OUT -> {
                Repo.update { it.copy(out = it.out + ids) }
                c.getSystemService(NotificationManager::class.java).cancel(1)
            }
            Reminders.UNDO -> Repo.update { it.copy(out = it.out - ids) }
            Reminders.EMPTIED -> Repo.update { it.copy(done = it.done + ids) }
            else -> { Reminders.show(c); Widgets.refresh(c) } // an alarm, a restart, or a changed clock
        }
        Reminders.schedule(c)
    }
}