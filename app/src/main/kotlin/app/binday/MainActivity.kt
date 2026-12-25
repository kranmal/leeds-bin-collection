package app.binday

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the postcode lookup has got to. */
data class Setup(
    val postcode: String = "",
    val addresses: List<Address> = emptyList(),
    val chosen: Address? = null,
    val dates: Map<Bin, List<LocalDate>>? = null,
    val busy: String? = null,
    val progress: Float = 0f,
    val problem: String? = null,
    val askMobile: Boolean = false,
)

class SetupModel(private val app: Application) : AndroidViewModel(app) {
    var ui by mutableStateOf(Setup()); private set
    /** Showing the address screen over the app, to change address. */
    var changing by mutableStateOf(false)
    var updating by mutableStateOf<Float?>(null); private set
    var updateNote by mutableStateOf<String?>(null); private set
    private var job: Job? = null
    private var mobileOk = false
    private var pending: (() -> Unit)? = null

    fun type(s: String) { ui = ui.copy(postcode = s.uppercase().take(10), problem = null) }

    /** Mobile data can cost money, so ask once before a big download. */
    private fun whenAllowed(go: () -> Unit) {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        if (cm.activeNetwork != null && cm.isActiveNetworkMetered && !mobileOk) { pending = go; ui = ui.copy(askMobile = true) } else go()
    }

    fun answerMobile(yes: Boolean) {
        ui = ui.copy(askMobile = false)
        val go = pending; pending = null
        if (yes) { mobileOk = true; go?.invoke() }
    }

    private fun <T> work(label: String, block: (progress: (Float) -> Unit, check: () -> Unit) -> T, done: (T) -> Unit) {
        job?.cancel()
        ui = ui.copy(busy = label, progress = 0f, problem = null)
        job = viewModelScope.launch {
            try {
                val r = withContext(Dispatchers.IO) {
                    val scope = this
                    block({ p -> scope.launch(Dispatchers.Main) { ui = ui.copy(progress = p) } }, { scope.ensureActive() })
                }
                ui = ui.copy(busy = null)
                done(r)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { ui = ui.copy(busy = null, problem = explain(e)) }
        }
    }

    private fun explain(e: Exception) =
        if (e is IOException) "Couldn’t get the council’s bin data. Check your connection and try again." else "Something went wrong: ${e.message}"

    fun find() {
        val pc = Lookup.postcode(ui.postcode)
        if (pc == null) { ui = ui.copy(problem = "Enter a full postcode, such as LS1 1UR."); return }
        whenAllowed {
            ui = Setup(postcode = pc)
            work("Finding addresses in $pc", { p, c -> Lookup.find(pc, p, c) }) { list ->
                ui = if (list.isEmpty()) ui.copy(problem = "No addresses found for $pc. Check the postcode and try again.") else ui.copy(addresses = list)
            }
        }
    }

    fun choose(a: Address) = whenAllowed {
        ui = ui.copy(chosen = a, dates = null)
        work("Getting your bin dates", { p, c -> Lookup.dates(a.id, p, c) }) { d ->
            ui = if (d.values.any { l -> l.any { it >= LocalDate.now() } }) ui.copy(dates = d)
            else ui.copy(chosen = null, problem = "The council’s data has no coming dates for that address.")
        }
    }

    fun back() { job?.cancel(); ui = if (ui.chosen != null) ui.copy(chosen = null, dates = null, busy = null, problem = null) else Setup(postcode = ui.postcode) }

    fun save() {
        val a = ui.chosen ?: return; val d = ui.dates ?: return
        Repo.update { it.withHome(a, d, LocalDate.now()) }
        Repo.scheduleUpdates()
        changing = false; updateNote = null; ui = Setup()
    }

    fun update() {
        val home = Repo.data.value.home ?: return
        if (updating != null) return
        whenAllowed {
            updating = 0f; updateNote = null
            viewModelScope.launch {
                updateNote = try {
                    val d = withContext(Dispatchers.IO) { val s = this; Lookup.dates(home.id, { p -> s.launch(Dispatchers.Main) { updating = p } }, { s.ensureActive() }) }
                    if (d.values.any { l -> l.any { it >= LocalDate.now() } }) { Repo.update { it.withHome(home, d, LocalDate.now()) }; "Your dates are up to date." }
                    else "The council has no coming dates for your address, so the old ones were kept."
                } catch (e: CancellationException) { throw e } catch (e: Exception) { explain(e) }
                updating = null
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val model by viewModels<SetupModel>()
    private var now by mutableStateOf(LocalDateTime.now())
    private var canNotify by mutableStateOf(true)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = Reminders.allowed(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val data by Repo.data.collectAsState()
            LaunchedEffect(Unit) { while (true) { delay(15_000); now = LocalDateTime.now() } }
            BinTheme {
                BinApp(
                    data, now, model.ui, model.changing || data.home == null, canNotify, model.updating, model.updateNote,
                    Actions(
                        change = { f -> Repo.update(f) },
                        type = model::type, find = model::find, choose = model::choose, back = model::back,
                        mobile = model::answerMobile, update = model::update,
                        save = { model.save(); askToNotify() },
                        changeAddress = { model.changing = it; if (!it) model.back() },
                        allowNotify = ::notifySettings, open = ::open,
                        addIcon = { placed(Pin.icon(this)) }, addWidget = { placed(Pin.widget(this, it)) },
                        darkStatusBar = { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !it },
                    ),
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        now = LocalDateTime.now(); canNotify = Reminders.allowed(this)
        if (Repo.data.value.home != null) Reminders.schedule(this)
        Widgets.refresh(this)
        // An app can't run until it's opened, so the first opening is the earliest it can offer its icon.
        if (!Repo.data.value.iconAsked && Pin.icon(this)) Repo.update { it.copy(iconAsked = true) }
    }

    private fun placed(asked: Boolean) {
        if (!asked) Toast.makeText(this, "Your home screen app doesn’t allow this. Touch and hold the home screen to add it yourself.", Toast.LENGTH_LONG).show()
    }

    private fun askToNotify() { if (Build.VERSION.SDK_INT >= 33 && !Reminders.allowed(this)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }

    private fun notifySettings() {
        // Android stops showing its own question after two refusals, so go to the settings page.
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    private fun open(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
        catch (e: android.content.ActivityNotFoundException) { Toast.makeText(this, "No web browser found.", Toast.LENGTH_LONG).show() }
    }
}
