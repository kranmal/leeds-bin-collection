package app.binday

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime
import java.time.ZoneId

/** The three entries in the widget picker. Each can be resized, and shows whatever fits. */
open class SmallWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = Widgets.refresh(c)
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = Widgets.refresh(c)
    override fun onReceive(c: Context, i: Intent) { if (i.action == Widgets.TICK) Widgets.refresh(c) else super.onReceive(c, i) }
}
class WideWidget : SmallWidget()
class LargeWidget : SmallWidget()

object Widgets {
    const val TICK = "app.binday.TICK"
    private val KINDS = listOf(SmallWidget::class.java, WideWidget::class.java, LargeWidget::class.java)

    /** A layout, the least space it needs in dp, and how many later collections it lists. */
    enum class Size(val layout: Int, val w: Int, val h: Int, val rows: Int = 0) {
        Strip(R.layout.widget_strip, 110, 40), Small(R.layout.widget_small, 110, 130), Wide(R.layout.widget_wide, 250, 130),
        Large(R.layout.widget_large, 250, 215, 2), Taller(R.layout.widget_large, 250, 255, 3), Tallest(R.layout.widget_large, 250, 330, 5);

        companion object { fun fitting(w: Int, h: Int) = entries.lastOrNull { it.w <= w && it.h <= h } ?: Strip }
    }

    fun refresh(c: Context) {
        val m = AppWidgetManager.getInstance(c) ?: return
        val ids = KINDS.flatMap { m.getAppWidgetIds(ComponentName(c, it)).toList() }
        if (ids.isEmpty()) return
        val now = LocalDateTime.now(); val data = Repo.data.value
        if (Build.VERSION.SDK_INT >= 31) {
            val all = RemoteViews(Size.entries.associate { SizeF(it.w.toFloat(), it.h.toFloat()) to views(c, data, now, it) })
            ids.forEach { m.updateAppWidget(it, all) }
        } else ids.forEach { id ->
            val o = m.getAppWidgetOptions(id)
            val size = Size.fitting(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT))
            m.updateAppWidget(id, views(c, data, now, size))
        }
        // "Tomorrow" becomes "today" at midnight, and the question changes at 5pm. No need to wake the phone for it.
        val next = nextChange(now).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val tick = PendingIntent.getBroadcast(c, 10, Intent(c, SmallWidget::class.java).setAction(TICK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC, next, 600_000, tick)
    }

    fun nextChange(now: LocalDateTime): LocalDateTime {
        val five = now.toLocalDate().atTime(Data.REPORT_FROM)
        return if (now < five) five else now.toLocalDate().plusDays(1).atStartOfDay()
    }

    fun views(c: Context, data: Data, now: LocalDateTime, size: Size): RemoteViews {
        val v = RemoteViews(c.packageName, size.layout)
        val today = now.toLocalDate()
        val day = data.nextDay(today)
        val open = PendingIntent.getActivity(c, 11, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        v.setOnClickPendingIntent(R.id.card, open)
        v.setOnClickPendingIntent(R.id.sheet, open)
        v.removeAllViews(R.id.rows)
        val first = day.firstOrNull()?.bin ?: Bin.Green
        v.setInt(R.id.card, "setBackgroundResource", first.card)
        v.setImageViewResource(R.id.bin1, first.picture)
        v.setViewVisibility(R.id.bin2, if (day.size > 1) View.VISIBLE else View.GONE)
        if (day.isEmpty()) {
            val fresh = data.home == null
            v.setTextViewText(R.id.name, if (fresh) "Leeds Bin Collection" else "No dates left")
            v.setTextViewText(R.id.`when`, if (fresh) "Tap to set up" else "Tap to update")
            v.setViewVisibility(R.id.button, View.GONE)
            return v
        }
        if (day.size > 1) v.setImageViewResource(R.id.bin2, day[1].bin.picture)
        val evening = day[0].date == today && now.toLocalTime() >= Data.REPORT_FROM
        val reported = day.all { it.id in data.reported }
        val out = data.isOut(day)
        val them = if (day.size > 1) "them" else "it"
        val narrow = size == Size.Strip || size == Size.Small
        v.setTextViewText(R.id.name, names(day).removeSuffix(" bins")) // two bins are named without "bins", to fit
        v.setTextViewText(R.id.`when`, when {
            evening && reported -> "Reported as missed"
            evening -> "Emptied yet?"
            out -> "Out for " + whenText(day[0].date, today)
            narrow -> whenText(day[0].date, today).replaceFirstChar { it.uppercase() }
            else -> dayText(day[0].date, today)
        })
        v.setTextViewText(R.id.button, if (evening) "Yes, emptied" else if (out) "Undo" else "I’ve put $them out")
        v.setViewVisibility(R.id.button, View.VISIBLE)
        val quiet = out && !evening
        v.setInt(R.id.button, "setBackgroundResource", if (quiet) R.drawable.button_quiet else R.drawable.button_main)
        v.setTextColor(R.id.button, if (quiet) 0xFFFFFFFF.toInt() else 0xFF15191C.toInt())
        // The button carries the collections it was drawn for, so a late tap can't mark a different day.
        val action = if (evening) Reminders.EMPTIED else if (out) Reminders.UNDO else Reminders.PUT_OUT
        v.setOnClickPendingIntent(R.id.button, PendingIntent.getBroadcast(
            c, 12, Intent(c, ReminderReceiver::class.java).setAction(action).putExtra("ids", day.map { it.id }.toTypedArray()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ))
        if (size.rows > 0) data.upcoming(today).drop(day.size).take(size.rows).forEach {
            val row = RemoteViews(c.packageName, R.layout.widget_row)
            row.setImageViewResource(R.id.row_bin, it.bin.picture)
            row.setTextViewText(R.id.row_name, it.bin.title)
            row.setTextViewText(R.id.row_when, it.date.format(SHORT))
            v.addView(R.id.rows, row)
        }
        return v
    }

    private val Bin.picture get() = when (this) { Bin.Black -> R.drawable.bin_black; Bin.Green -> R.drawable.bin_green; Bin.Brown -> R.drawable.bin_brown }
    private val Bin.card get() = when (this) { Bin.Black -> R.drawable.card_black; Bin.Green -> R.drawable.card_green; Bin.Brown -> R.drawable.card_brown }
}

/** Android won't let an app place things on the home screen itself: these show its "Add to home screen" question. */
object Pin {
    fun icon(c: Context): Boolean {
        val m = c.getSystemService(ShortcutManager::class.java)
        if (!m.isRequestPinShortcutSupported) return false
        val s = ShortcutInfo.Builder(c, "open").setShortLabel(c.getString(R.string.app_name)).setIcon(Icon.createWithResource(c, R.mipmap.ic_launcher))
            .setIntent(Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN)).build()
        return runCatching { m.requestPinShortcut(s, null) }.getOrDefault(false)
    }

    fun widget(c: Context, kind: Class<out SmallWidget>): Boolean {
        val m = AppWidgetManager.getInstance(c)
        return m.isRequestPinAppWidgetSupported && runCatching { m.requestPinAppWidget(ComponentName(c, kind), null, null) }.getOrDefault(false)
    }
}
