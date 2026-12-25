package app.binday

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

class Actions(
    val change: ((Data) -> Data) -> Unit = {},
    val type: (String) -> Unit = {},
    val find: () -> Unit = {},
    val choose: (Address) -> Unit = {},
    val back: () -> Unit = {},
    val mobile: (Boolean) -> Unit = {},
    val update: () -> Unit = {},
    val save: () -> Unit = {},
    val changeAddress: (Boolean) -> Unit = {},
    val allowNotify: () -> Unit = {},
    val open: (String) -> Unit = {},
    val addIcon: () -> Unit = {},
    val addWidget: (Class<out SmallWidget>) -> Unit = {},
    val darkStatusBar: (Boolean) -> Unit = {},
)

enum class Tab(val label: String, val icon: ImageVector) {
    Next("Next", Icons.Next), Calendar("Calendar", Icons.Calendar), Sort("Sort", Icons.Sort),
    Missed("Missed", Icons.Missed), Settings("Reminders", Icons.Bell)
}

const val CHECKER = "https://www.leeds.gov.uk/bins-and-recycling/check-your-bin-day"
const val MISSED = "https://services.leeds.gov.uk/MissedCollection"

@Composable
fun BinApp(data: Data, now: LocalDateTime, setup: Setup, settingUp: Boolean, canNotify: Boolean, updating: Float?, updateNote: String?, act: Actions, start: Tab = Tab.Next) {
    var tab by rememberSaveable { mutableStateOf(start) }
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val heroShown = !settingUp && tab == Tab.Next
    LaunchedEffect(heroShown, dark) { act.darkStatusBar(dark || heroShown) }
    if (setup.askMobile) AlertDialog(
        onDismissRequest = { act.mobile(false) },
        title = { Text("Use mobile data?") },
        text = { Text("The council’s list of bin dates is about 150MB. You may want to wait for Wi-Fi.") },
        confirmButton = { TextButton({ act.mobile(true) }) { Text("Use mobile data") } },
        dismissButton = { TextButton({ act.mobile(false) }) { Text("Wait for Wi-Fi") } },
    )
    if (settingUp) { Surface(Modifier.fillMaxSize()) { SetupScreen(setup, data.home, act) }; return }
    BackHandler(tab != Tab.Next) { tab = Tab.Next }
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            // Five names have to share the width, so they stop growing before they'd be cut off.
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.05f))) {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(tab == t, { tab = t }, { Icon(t.icon, null) }, label = { Text(t.label, maxLines = 1, softWrap = false, letterSpacing = 0.sp) })
                    }
                }
            }
        },
    ) { pad ->
        val m = Modifier.padding(pad).fillMaxSize()
        val page = m.statusBarsPadding().padding(horizontal = 20.dp)
        when (tab) {
            Tab.Next -> NextScreen(data, now, act, { tab = Tab.Missed }, m)
            Tab.Calendar -> CalendarScreen(data, now.toLocalDate(), page)
            Tab.Sort -> SortScreen(page)
            Tab.Missed -> MissedScreen(data, now, act, page)
            Tab.Settings -> SettingsScreen(data, canNotify, updating, updateNote, act, page)
        }
    }
}

// ---------- shared parts ----------

@Composable private fun Title(s: String) = Text(s, Modifier.padding(top = 20.dp, bottom = 12.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
@Composable private fun Soft(s: String, m: Modifier = Modifier) = Text(s, m, color = MaterialTheme.colorScheme.onSurfaceVariant)
@Composable private fun Note(s: String, m: Modifier = Modifier) = Text(s, m.fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp))

@Composable
private fun Big(text: String, colour: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 54.dp), enabled, RoundedCornerShape(14.dp), ButtonDefaults.buttonColors(colour, Color.White)) { Label(text, icon) }

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 54.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface)) { Label(text, icon) }

@Composable
private fun Label(text: String, icon: ImageVector?) {
    if (icon != null) { Icon(icon, null); Spacer(Modifier.width(8.dp)) }
    Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
}

@Composable
private fun BinRow(bin: Bin?, title: String, sub: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(44.dp)) { if (bin != null) BinPicture(bin, 30.dp) else Icon(Icons.Missed, null) }
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Soft(sub) }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

// ---------- setup ----------

@Composable
fun SetupScreen(s: Setup, current: Address?, act: Actions) {
    BackHandler(current != null || s.addresses.isNotEmpty() || s.busy != null) {
        if (s.addresses.isNotEmpty() || s.busy != null) act.back() else act.changeAddress(false)
    }
    if (s.busy != null) { val v = LocalView.current; DisposableEffect(v) { v.keepScreenOn = true; onDispose { v.keepScreenOn = false } } }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        when {
            s.dates != null && s.chosen != null -> Column(Modifier.verticalScroll(rememberScrollState())) {
                Title("Your bin days")
                Text(s.chosen.label); Spacer(Modifier.height(8.dp))
                val today = LocalDate.now()
                val next = s.dates.mapNotNull { (b, d) -> d.firstOrNull { it >= today }?.let { b to it } }.sortedBy { it.second }
                next.forEach { (b, d) -> BinRow(b, b.title, d.format(LONG)) }
                if (next.none { it.first == Bin.Brown }) Note("No brown bin dates are listed at the moment. They’ll appear here when the council adds them.")
                Spacer(Modifier.height(16.dp))
                Big("Save", Bin.Green.colours.field, Modifier.fillMaxWidth(), onClick = act.save)
                TextButton(act.back, Modifier.heightIn(min = 48.dp)) { Text("Choose a different address") }
            }
            s.busy != null -> {
                Title(s.busy)
                if (s.chosen != null) Text(s.chosen.label, Modifier.padding(bottom = 12.dp))
                LinearProgressIndicator({ s.progress }, Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics { contentDescription = s.busy }, color = Bin.Green.colours.light, trackColor = MaterialTheme.colorScheme.surfaceVariant)
                Soft(if (s.chosen != null) "This is a big file, so it can take a minute or two. Keep the app open." else "This takes a few seconds.")
                TextButton(act.back, Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
            s.addresses.isNotEmpty() -> {
                Title("Choose your address")
                if (s.problem != null) Problem(s.problem)
                LazyColumn(Modifier.weight(1f)) {
                    items(s.addresses, key = { it.id }) { a ->
                        Text(a.label, Modifier.fillMaxWidth().clickable(role = Role.Button) { act.choose(a) }.heightIn(min = 56.dp).padding(vertical = 16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                TextButton(act.back, Modifier.heightIn(min = 48.dp)) { Text("Change postcode") }
            }
            else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.padding(top = 24.dp), Arrangement.spacedBy(10.dp)) { Bin.entries.forEach { BinPicture(it, 56.dp) } }
                Title("When are your bins?")
                Text("Enter your postcode, then choose your address. Dates come from Leeds City Council’s open data, and your postcode stays on this phone.")
                OutlinedTextField(
                    s.postcode, act.type, Modifier.fillMaxWidth().padding(vertical = 16.dp), label = { Text("Postcode") }, singleLine = true, isError = s.problem != null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { act.find() }),
                )
                if (s.problem != null) Problem(s.problem)
                Big("Find address", Bin.Green.colours.field, Modifier.fillMaxWidth(), onClick = act.find)
                if (current != null) TextButton({ act.changeAddress(false) }, Modifier.heightIn(min = 48.dp)) { Text("Keep ${current.label.substringBefore(',')}") }
                TextButton({ act.open(CHECKER) }, Modifier.heightIn(min = 48.dp)) { Text("Open the council’s bin day checker") }
                Soft("This is an unofficial app. It isn’t made by the council.", Modifier.padding(vertical = 8.dp))
            }
        }
    }
}

@Composable private fun Problem(s: String) = Text(s, Modifier.padding(bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)

// ---------- next ----------

@Composable
fun NextScreen(data: Data, now: LocalDateTime, act: Actions, toMissed: () -> Unit, modifier: Modifier) {
    val today = now.toLocalDate()
    val day = data.nextDay(today)
    if (day.isEmpty()) {
        Column(modifier.statusBarsPadding().padding(horizontal = 20.dp)) {
            Title("No dates left"); Text("Your saved dates have run out. Connect to Wi-Fi and update them.")
            Spacer(Modifier.height(16.dp)); Big("Update dates", Bin.Green.colours.field, Modifier.fillMaxWidth(), onClick = act.update)
        }
        return
    }
    val c = day[0].bin.colours
    val out = data.isOut(day)
    val isToday = day[0].date == today
    val evening = isToday && now.toLocalTime() >= Data.REPORT_FROM
    val reported = day.all { it.id in data.reported }
    val them = if (day.size > 1) "them" else "it"
    Column(modifier.verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().background(c.field)) {
            Column(Modifier.statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp)) {
                Text(data.home?.label.orEmpty().substringBefore(','), color = Color.White)
                Text(names(day) + "\n" + whenText(day[0].date, today), Modifier.padding(top = 4.dp).semantics { heading() }, Color.White, style = MaterialTheme.typography.displayMedium)
                Text(
                    if (evening) if (reported) "Reported as missed" else "Has it been emptied?" else if (out) "Out on the kerb and ready" else "Out by 6:30am, " + day[0].date.format(SHORT),
                    Modifier.padding(top = 8.dp), Color.White, style = MaterialTheme.typography.titleMedium,
                )
            }
            val place by animateFloatAsState(if (out) -.55f else .8f, label = "bin")
            Box(Modifier.fillMaxWidth().height(224.dp)) {
                Terrace(c.deep, now.hour < 8 || now.hour >= 16, Modifier.fillMaxSize())
                Row(Modifier.align(BiasAlignment(place, 1f)).padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                    day.drop(1).forEach { BinPicture(it.bin, 92.dp) }
                    BinPicture(day[0].bin, if (day.size > 1) 110.dp else 132.dp)
                }
            }
        }
        Column(Modifier.padding(20.dp)) {
            if (evening) {
                if (reported) Note("Leave your bin out for the crew. The council usually aims to return within 48 hours, but it can take up to 6 days.")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Big("Yes, emptied", c.field, Modifier.weight(1f)) { act.change { d -> d.copy(done = d.done + day.map { it.id }) } }
                    if (!reported) Quiet("No, missed", Modifier.weight(1f), onClick = toMissed)
                }
            } else if (out) Quiet("It’s out. Undo", Modifier.fillMaxWidth(), Icons.Tick) { act.change { d -> d.copy(out = d.out - day.map { it.id }.toSet()) } }
            else Big("I’ve put $them out", c.field, Modifier.fillMaxWidth(), Icons.Tick) { act.change { d -> d.copy(out = d.out + day.map { it.id }) } }
            Spacer(Modifier.height(8.dp))
            data.upcoming(today).drop(day.size).take(4).forEach { BinRow(it.bin, it.bin.title, it.date.format(LONG)) }
        }
    }
}

// ---------- calendar ----------

@Composable
fun CalendarScreen(data: Data, today: LocalDate, modifier: Modifier) {
    var shift by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(today).plusMonths(shift.toLong())
    val byDay = data.all.filter { YearMonth.from(it.date) == month }.groupBy { it.date }
    Column(modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton({ shift-- }, Modifier.size(48.dp), enabled = shift > -2) { Icon(Icons.Left, "Previous month") }
            Text(month.atDay(1).format(MONTH), Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Polite }, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
            FilledTonalIconButton({ shift++ }, Modifier.size(48.dp), enabled = shift < 12) { Icon(Icons.Right, "Next month") }
        }
        Row(Modifier.clearAndSetSemantics {}) { listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { Text(it, Modifier.weight(1f), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) } }
        val lead = month.atDay(1).dayOfWeek.value - 1
        for (week in 0 until (lead + month.lengthOfMonth() + 6) / 7) Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(4.dp)) {
            for (i in 0..6) {
                val n = week * 7 + i - lead + 1
                if (n !in 1..month.lengthOfMonth()) { Spacer(Modifier.weight(1f)); continue }
                val d = month.atDay(n); val on = byDay[d].orEmpty().map { it.bin }
                val fill = when (on.size) {
                    0 -> SolidColor(Color.Transparent)
                    1 -> SolidColor(on[0].colours.field)
                    else -> Brush.horizontalGradient(0f to on[0].colours.field, .5f to on[0].colours.field, .5f to on[1].colours.field, 1f to on[1].colours.field)
                }
                Box(
                    Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(10.dp)).background(fill)
                        .then(if (d == today) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(10.dp)) else Modifier)
                        .clearAndSetSemantics { contentDescription = d.format(LONG) + (if (d == today) ", today" else "") + on.joinToString("") { ", " + it.title } },
                    Alignment.Center,
                ) { Text("$n", color = if (on.isEmpty()) MaterialTheme.colorScheme.onSurface else Color.White, fontWeight = if (on.isEmpty()) null else FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(12.dp))
        byDay.values.flatten().forEach { BinRow(it.bin, it.bin.title, it.date.format(LONG)) }
        val last = data.lastDate
        if (last != null && month >= YearMonth.from(last)) Note("The council’s data runs to ${last.format(LONG)} so far. Later dates are added as they’re published.")
    }
}

// ---------- sort ----------

private class Item(val name: String, val bin: Bin?, val note: String)
private val ITEMS = listOf(
    Item("Cardboard", Bin.Green, "Clean and dry."), Item("Paper", Bin.Green, "Not shredded paper."), Item("Glass bottles and jars", Bin.Green, "Not drinking glasses."),
    Item("Drinks cans and food tins", Bin.Green, "Clean and dry."), Item("Foil and foil trays", Bin.Green, "Clean and dry."), Item("Plastic bottles, pots and tubs", Bin.Green, "Not black plastic."),
    Item("Cling film and plastic bags", Bin.Green, "Clean and dry."), Item("Juice cartons", Bin.Green, "Clean and dry."), Item("Aerosols", Bin.Green, "Clean and dry."),
    Item("Grass cuttings", Bin.Brown, "Loose, not in plastic bags."), Item("Leaves and hedge clippings", Bin.Brown, "Loose, not in plastic bags."), Item("Twigs and small branches", Bin.Brown, "Up to 3cm thick."), Item("Windfall fruit", Bin.Brown, "Loose, not in plastic bags."),
    Item("Polystyrene", Bin.Black, "Keep it out of the green bin."), Item("Black plastic trays", Bin.Black, "Keep them out of the green bin."), Item("Food waste", Bin.Black, "Brown bin if you’re in the Wetherby area food trial."),
    Item("Batteries", null, "Not collected in the black bin."), Item("Paint", null, "Not collected in the black bin."), Item("Rubble and bricks", null, "Not collected in the black bin."),
    Item("Unused medicine", null, "Return it to a community pharmacy."), Item("Small electricals", null, "Not in the green bin."),
)

@Composable
fun SortScreen(modifier: Modifier) {
    var q by rememberSaveable { mutableStateOf("") }
    val hits = ITEMS.filter { it.name.contains(q.trim(), ignoreCase = true) }
    Column(modifier) {
        Title("Which bin?")
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(bottom = 8.dp), label = { Text("Search for an item") }, singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search))
        LazyColumn(Modifier.weight(1f).imePadding()) {
            items(hits, key = { it.name }) { BinRow(it.bin, it.name, (it.bin?.title ?: "No wheelie bin") + ". " + it.note) }
            if (hits.isEmpty()) item { Note("Nothing found for “${q.trim()}”. Try a simpler word, such as “glass”.") }
        }
    }
}

// ---------- missed ----------

@Composable
fun MissedScreen(data: Data, now: LocalDateTime, act: Actions, modifier: Modifier) {
    val past = data.missable(now)
    val today = now.toLocalDate()
    Column(modifier.verticalScroll(rememberScrollState())) {
        Title("Missed bin")
        if (past.isEmpty()) {
            val next = data.nextDay(today)
            next.forEach { BinRow(it.bin, it.bin.title, it.date.format(LONG)) }
            Note(if (next.firstOrNull()?.date == today) "Crews may still be on their way. You can report a missed bin after 5pm today." else "Nothing to report. You can report a missed bin after 5pm on collection day.")
            return@Column
        }
        past.forEach { BinRow(it.bin, it.bin.title, it.date.format(LONG)) }
        val ids = past.map { it.id }.toSet()
        if (data.reported.containsAll(ids)) {
            Note("Marked as reported. Leave your bin out. The council usually aims to return within 48 hours, but it can take up to 6 days.")
            Big("It’s been emptied", past[0].bin.colours.field, Modifier.fillMaxWidth()) { act.change { it.copy(done = it.done + ids) } }
            Spacer(Modifier.height(10.dp))
            Quiet("I haven’t reported it", Modifier.fillMaxWidth()) { act.change { it.copy(reported = it.reported - ids) } }
        } else {
            Note("Look for a tag on the handle first. Crews leave one if the bin was too full, too heavy or had the wrong things in it.")
            Big("Report on leeds.gov.uk", past[0].bin.colours.field, Modifier.fillMaxWidth()) { act.open(MISSED); act.change { it.copy(reported = it.reported + ids) } }
            Spacer(Modifier.height(10.dp))
            Quiet("It was emptied", Modifier.fillMaxWidth()) { act.change { it.copy(done = it.done + ids) } }
        }
    }
}

// ---------- reminders and address ----------

@Composable
private fun Toggle(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = set).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Soft(sub) }
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Bin.Green.colours.field, checkedThumbColor = Color.White))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun SettingsScreen(data: Data, canNotify: Boolean, updating: Float?, updateNote: String?, act: Actions, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        Title("Reminders")
        if (!canNotify && (data.evening || data.morning)) {
            Note("Notifications are off for this app, so reminders can’t appear.")
            Big("Turn on notifications", Bin.Green.colours.field, Modifier.fillMaxWidth(), onClick = act.allowNotify)
        }
        Toggle("Night before", "Time to put the bin out", data.evening) { v -> act.change { it.copy(evening = v) } }
        if (data.evening) {
            Text("Evening reminder time", Modifier.padding(top = 12.dp, bottom = 6.dp), fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (17..21).forEach { h ->
                    val t = LocalTime.of(h, 0); val on = data.eveningTime == t
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp)).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            .selectable(on, role = Role.RadioButton) { act.change { it.copy(eveningTime = t) } }, Alignment.Center,
                    ) { Text("${h - 12}pm", color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
                }
            }
            Spacer(Modifier.height(12.dp)); HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Toggle("Collection morning", "At 6am, only if it isn’t out", data.morning) { v -> act.change { it.copy(morning = v) } }
        Title("Home screen")
        Text("Add a widget", Modifier.padding(bottom = 6.dp), fontWeight = FontWeight.SemiBold)
        listOf("Next bin" to SmallWidget::class.java, "Next bin with button" to WideWidget::class.java, "Next bin and coming up" to LargeWidget::class.java).forEach { (label, kind) ->
            Quiet(label, Modifier.fillMaxWidth().padding(bottom = 10.dp)) { act.addWidget(kind) }
        }
        Text("Add the app", Modifier.padding(top = 6.dp, bottom = 6.dp), fontWeight = FontWeight.SemiBold)
        Quiet("Add app icon", Modifier.fillMaxWidth(), onClick = act.addIcon)
        Title("Your address")
        Text(data.home?.label.orEmpty())
        Soft("Dates last updated ${data.fetched?.format(LONG) ?: "never"}. They update weekly on Wi-Fi.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        if (updating != null) LinearProgressIndicator({ updating }, Modifier.fillMaxWidth().padding(vertical = 22.dp).semantics { contentDescription = "Updating dates" }, color = Bin.Green.colours.light, trackColor = MaterialTheme.colorScheme.surfaceVariant)
        else Quiet("Update dates now", Modifier.fillMaxWidth(), onClick = act.update)
        if (updateNote != null) Text(updateNote, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
        Spacer(Modifier.height(10.dp))
        Quiet("Change address", Modifier.fillMaxWidth()) { act.changeAddress(true) }
        Soft("Contains public sector information licensed under the Open Government Licence v3.0. This is an unofficial app.", Modifier.padding(vertical = 16.dp))
    }
}
