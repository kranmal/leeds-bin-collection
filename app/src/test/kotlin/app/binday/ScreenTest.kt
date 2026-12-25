package app.binday

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Uses every screen as a person would and saves a picture of each to build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi", application = Application::class)
class ScreenTest {
    @get:Rule val rule = createComposeRule()
    private fun d(s: String) = LocalDate.parse(s)
    private var data by mutableStateOf(Data().withHome(Address("1", "14 Sample Terrace, Leeds"), mapOf(
        Bin.Black to listOf(d("2026-12-28"), d("2027-01-10"), d("2027-01-23")), Bin.Green to listOf(d("2027-01-04"), d("2027-01-16"), d("2027-01-30"))), d("2026-12-25")))
    private var setup by mutableStateOf(Setup())
    private var now by mutableStateOf(LocalDateTime.parse("2026-12-27T19:00"))
    private var opened = ""

    private fun show(settingUp: Boolean = false, notify: Boolean = true) = rule.setContent {
        BinTheme { BinApp(data, now, setup, settingUp, notify, null, null, Actions(change = { f -> data = f(data) }, type = { setup = setup.copy(postcode = it) }, open = { opened = it })) }
    }
    private fun shot(name: String) {
        rule.waitForIdle()
        val f = File("build/screens/$name.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun nextAndMissed() {
        show(); shot("next")
        rule.onNodeWithText("I’ve put it out").performClick()
        assertEquals(setOf("black|2026-12-28"), data.out); shot("next-out")
        rule.onNodeWithText("It’s out. Undo").assertExists()
        now = LocalDateTime.parse("2026-12-28T17:30")
        rule.onNodeWithText("No, missed").performClick(); shot("missed")
        rule.onNodeWithText("Report on leeds.gov.uk").performClick()
        assertEquals(MISSED, opened); assertEquals(setOf("black|2026-12-28"), data.reported)
        rule.onNodeWithText("It’s been emptied").performClick()
        rule.onNodeWithText("Next").performClick()
        rule.onNodeWithText("Green bin\nMon 4 Jan").assertExists()
    }

    @Test fun calendarAndSort() {
        show()
        rule.onNodeWithText("Calendar").performClick()
        rule.onNodeWithContentDescription("Next month").performClick()
        rule.onNodeWithContentDescription("Sunday 10 January, Black bin").assertExists(); shot("calendar")
        rule.onNodeWithText("Sort").performClick()
        rule.onNodeWithText("Search for an item").performTextInput("glass")
        rule.onNodeWithText("Glass bottles and jars").assertExists(); rule.onNodeWithText("Cardboard").assertDoesNotExist(); shot("sort")
    }

    @Test fun reminders() {
        show(notify = false)
        rule.onNodeWithText("Reminders").performClick()
        rule.onNodeWithText("8pm").performClick(); assertEquals(20, data.eveningTime.hour)
        rule.onNodeWithText("Collection morning").performClick(); assertTrue(data.morning); shot("reminders")
    }

    @Test fun settingUp() {
        show(settingUp = true); shot("setup1")
        setup = Setup("LS1 1UR", (1..6).map { Address("$it", "${it * 2} Sample Terrace, Leeds") }); shot("setup2")
        setup = setup.copy(chosen = setup.addresses[0], busy = "Getting your bin dates", progress = .4f); shot("setup3")
        setup = setup.copy(busy = null, dates = mapOf(Bin.Black to listOf(LocalDate.now().plusDays(3)))); shot("setup4")
    }

    @Test @Config(qualifiers = "w400dp-h860dp-night-xhdpi") fun dark() { show(); shot("dark-next"); rule.onNodeWithText("Calendar").performClick(); shot("dark-calendar") }

    @Test @Config(qualifiers = "w320dp-h600dp-xhdpi", fontScale = 1.5f) fun smallPhoneBigText() { show(); shot("small-next"); rule.onNodeWithContentDescription("Next month").assertDoesNotExist() }

    /** Draws each widget as a home screen would, at sizes from tight to roomy. */
    private fun widget(name: String, d: Data, at: String, size: Widgets.Size, w: Int, h: Int): android.view.View {
        val c = ApplicationProvider.getApplicationContext<Application>()
        val px = c.resources.displayMetrics.density
        val v = Widgets.views(c, d, LocalDateTime.parse(at), size).apply(c, android.widget.FrameLayout(c))
        fun spec(n: Int) = android.view.View.MeasureSpec.makeMeasureSpec((n * px).toInt(), android.view.View.MeasureSpec.EXACTLY)
        v.measure(spec(w), spec(h)); v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        val b = Bitmap.createBitmap(v.measuredWidth, v.measuredHeight, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(b))
        val f = File("build/screens/widget-$name.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return v
    }
    private fun android.view.View.text(id: Int) = findViewById<android.widget.TextView>(id).text.toString()
    private val two get() = data.copy(dates = data.dates + (Bin.Brown to listOf(d("2026-12-28"))))

    @Test fun widgets() {
        val eve = "2026-12-27T19:00"
        widget("strip", data, eve, Widgets.Size.Strip, 160, 60)
        val small = widget("small", data, eve, Widgets.Size.Small, 170, 190)
        assertEquals("Black bin", small.text(R.id.name)); assertEquals("Tomorrow", small.text(R.id.`when`))
        widget("small-tight", two, eve, Widgets.Size.Small, 110, 130)
        val wide = widget("wide", data, eve, Widgets.Size.Wide, 350, 190)
        assertEquals("I’ve put it out", wide.text(R.id.button)); assertEquals("Tomorrow, Mon 28 Dec", wide.text(R.id.`when`))
        val both = widget("wide-tight", two, eve, Widgets.Size.Wide, 250, 130)
        assertEquals("Black and brown", both.text(R.id.name)); assertEquals("I’ve put them out", both.text(R.id.button))
        assertEquals("Undo", widget("wide-out", data.copy(out = setOf("black|2026-12-28")), eve, Widgets.Size.Wide, 350, 190).text(R.id.button))
        assertEquals("Yes, emptied", widget("wide-evening", data, "2026-12-28T17:30", Widgets.Size.Wide, 350, 190).text(R.id.button))
        val large = widget("large", data, eve, Widgets.Size.Taller, 350, 290)
        assertEquals(3, large.findViewById<android.view.ViewGroup>(R.id.rows).childCount); assertEquals("Mon 4 Jan", large.text(R.id.row_when))
        widget("large-tight", data, eve, Widgets.Size.Large, 250, 215)
        widget("tallest", data, eve, Widgets.Size.Tallest, 350, 390)
        assertEquals("Tap to set up", widget("empty", Data(), eve, Widgets.Size.Wide, 350, 190).text(R.id.`when`))
        assertEquals("Tap to update", widget("ran-out", data, "2027-06-01T09:00", Widgets.Size.Small, 170, 190).text(R.id.`when`))
        assertEquals(LocalDateTime.parse("2026-12-28T00:00"), Widgets.nextChange(LocalDateTime.parse(eve)))
        assertEquals(LocalDateTime.parse("2026-12-28T17:00"), Widgets.nextChange(LocalDateTime.parse("2026-12-28T00:00")))
    }

    @Test @Config(qualifiers = "w400dp-h860dp-night-xhdpi", fontScale = 1.5f) fun widgetsDarkBigText() {
        widget("dark-large", two, "2026-12-27T19:00", Widgets.Size.Taller, 350, 290)
        widget("dark-wide-tight", two, "2026-12-27T19:00", Widgets.Size.Wide, 250, 130)
        widget("dark-strip", two, "2026-12-27T19:00", Widgets.Size.Strip, 160, 60)
    }

    /** A placed widget: tap its real button, and check the saved data changes and the next redraw is booked. */
    @Test fun widgetButton() {
        val c = ApplicationProvider.getApplicationContext<Application>()
        Repo.start(c)
        shadowOf(android.appwidget.AppWidgetManager.getInstance(c)).createWidget(WideWidget::class.java, R.layout.widget_wide)
        val today = LocalDate.now(); val key = "green|${today.plusDays(2)}"
        Repo.update { Data().withHome(Address("1", "x"), mapOf(Bin.Green to listOf(today.plusDays(2), today.plusDays(9))), today) }
        fun press() {
            Widgets.views(c, Repo.data.value, LocalDateTime.now(), Widgets.Size.Wide).apply(c, android.widget.FrameLayout(c)).findViewById<android.view.View>(R.id.button).performClick()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            ReminderReceiver().onReceive(c, shadowOf(c).broadcastIntents.last { it.component?.className == ReminderReceiver::class.java.name })
        }
        press(); assertEquals(setOf(key), Repo.data.value.out)
        press(); assertTrue(Repo.data.value.out.isEmpty())
        assertEquals(2, shadowOf(c.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
    }

    @Test fun homeScreenButtons() {
        var icon = 0; val added = mutableListOf<Class<*>>()
        rule.setContent { BinTheme { BinApp(data, now, setup, false, true, null, null, Actions(addIcon = { icon++ }, addWidget = { added += it }), Tab.Settings) } }
        rule.onNodeWithText("Next bin and coming up").performScrollTo().performClick()
        rule.onNodeWithText("Add app icon").performScrollTo().performClick(); shot("home-screen")
        assertEquals(1, icon); assertEquals(listOf<Class<*>>(LargeWidget::class.java), added)
    }

    /** The real saved data, alarm and notification, not stand-ins. */
    @Test fun alarmAndNotification() {
        val c = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(c).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Repo.start(c)
        val today = LocalDate.now()
        Repo.update { it.withHome(Address("1", "x"), mapOf(Bin.Green to listOf(today.plusDays(3))), today) }
        val alarm = shadowOf(c.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        assertEquals(today.plusDays(2).atTime(19, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), alarm.triggerAtMs)
        // Tomorrow's bin, with the evening time already passed.
        Repo.update { it.copy(eveningTime = java.time.LocalTime.MIDNIGHT).withHome(Address("1", "x"), mapOf(Bin.Green to listOf(today.plusDays(1))), today) }
        ReminderReceiver().onReceive(c, android.content.Intent())
        val nm = shadowOf(c.getSystemService(NotificationManager::class.java))
        val n = nm.allNotifications.single()
        assertEquals("Green bin tomorrow", n.extras.getString("android.title"))
        ReminderReceiver().onReceive(c, shadowOf(n.actions[0].actionIntent).savedIntent)
        assertEquals(setOf("green|${today.plusDays(1)}"), Repo.data.value.out)
        assertEquals(0, nm.size())
        Repo.start(c); assertEquals(1, Repo.data.value.out.size) // survives a restart
    }
}
