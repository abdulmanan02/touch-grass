package dev.touchgrass.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.touchgrass.*
import dev.touchgrass.logic.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val Colors = darkColorScheme(
    primary = Color(0xFF9BE564), onPrimary = Color(0xFF10260A),
    primaryContainer = Color(0xFF2C5A24), onPrimaryContainer = Color(0xFFD9FFC0),
    secondaryContainer = Color(0xFF33472C), onSecondaryContainer = Color(0xFFDDF0D2),
    background = Color(0xFF10170F), onBackground = Color(0xFFE6EFE0),
    surface = Color(0xFF10170F), onSurface = Color(0xFFE6EFE0),
    surfaceVariant = Color(0xFF37452F), onSurfaceVariant = Color(0xFFBCCBB3),
    surfaceContainerHighest = Color(0xFF1E2A1B), surfaceContainer = Color(0xFF1A2418),
    error = Color(0xFFFF9C8A), outline = Color(0xFF7F9075),
)

private enum class Screen { HOME, SETUP, APPS }

@Composable
fun AppUi(resumes: Int, askNotifications: () -> Unit) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(if (Permissions.canWatch(context)) Screen.HOME else Screen.SETUP) }
    BackHandler(screen != Screen.HOME) { screen = Screen.HOME }
    MaterialTheme(Colors) {
        Surface(Modifier.fillMaxSize()) {
            when (screen) {
                Screen.SETUP -> Setup(resumes, askNotifications) { screen = Screen.HOME }
                Screen.APPS -> AppPicker { screen = Screen.HOME }
                Screen.HOME -> Home(resumes, { screen = Screen.SETUP }, { screen = Screen.APPS })
            }
        }
    }
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
)

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun Note(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color)

@Composable
private fun Toggle(label: String, on: Boolean, detail: String? = null, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(label); detail?.let { Note(it) } }
    Switch(on, null)
}

@Composable
private fun Number(label: String, value: Int, range: IntRange, unit: String = "min", change: (Int) -> Unit) = Column {
    // Local while dragging; saved once on release.
    var dragging by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${dragging.roundToInt()} $unit", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    }
    Slider(dragging, { dragging = it }, valueRange = range.first.toFloat()..range.last.toFloat(),
        onValueChangeFinished = { change(dragging.roundToInt()) })
}

// ---------------------------------------------------------------- setup

@Composable
private fun Setup(resumes: Int, askNotifications: () -> Unit, done: () -> Unit) {
    val c = LocalContext.current
    val settings by Store.settings.collectAsState()
    // Some system pages report the new state slightly after returning, so keep looking.
    var poll by remember { mutableIntStateOf(0) }
    LaunchedEffect(resumes) { while (true) { delay(1500); poll++ } }
    val status = remember(resumes, poll) {
        listOf(Permissions.usage(c), Permissions.overlay(c), Permissions.notifications(c), Permissions.battery(c))
    }
    val autostart = remember(resumes, poll) { Permissions.autostart(c) }

    Page {
        Text("Set up", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Note("Turn these on, top to bottom. Each button opens the right page.")
        Permission("Usage access", "Lets the app see which app is open.", status[0], "Open") { Permissions.openUsage(c) }
        Permission("Display over other apps", "Lets it draw on top of them.", status[1], "Open") { Permissions.openOverlay(c) }
        Permission("Notifications", "Holds the Snooze and Stop buttons. No effects are shown without it.", status[2], "Allow", open = askNotifications)
        Permission("Battery: No restrictions", "Stops the phone from closing the app in the background.", status[3], "Allow",
            extra = if (Permissions.isXiaomi) ("Xiaomi battery page" to { Permissions.openMiuiBattery(c) }) else null) { Permissions.openBattery(c) }
        if (Permissions.isXiaomi) Permission(
            "Autostart",
            if (autostart == null) "Starts the app after a reboot. This phone doesn't reveal the setting, so tick it yourself once it's on."
            else "Starts the app after a reboot.",
            autostart ?: settings.autostartConfirmed, "Open",
            extra = if (autostart == null && !settings.autostartConfirmed)
                ("I've turned it on" to { Store.update { it.copy(autostartConfirmed = true) } }) else null,
        ) { Permissions.openAutostart(c) }
        Section("A switch is greyed out?") {
            Note("Android may block it for apps installed from a file. Open App info, tap the ⋮ menu, choose \"Allow restricted settings\", then try again.")
            OutlinedButton({ Permissions.openAppInfo(c) }) { Text("App info") }
        }
        Button({ WatchService.startIfEnabled(c); done() }, Modifier.fillMaxWidth()) {
            Text(if (status.take(3).all { it }) "Done" else "Skip for now")
        }
    }
}

@Composable
private fun Permission(
    title: String, why: String, granted: Boolean, button: String,
    extra: Pair<String, () -> Unit>? = null, open: () -> Unit,
) = Section(title) {
    Text(if (granted) "✓ On" else "✗ Off", fontWeight = FontWeight.Bold,
        color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
    Note(why)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (granted) OutlinedButton(open) { Text(button) } else Button(open) { Text(button) }
        extra?.let { (label, action) -> OutlinedButton(action) { Text(label) } }
    }
}

// ---------------------------------------------------------------- home

@Composable
private fun Home(resumes: Int, openSetup: () -> Unit, openApps: () -> Unit) {
    val c = LocalContext.current
    val s by Store.settings.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val ready = remember(resumes) { Permissions.canWatch(c) }

    Page {
        Text("Touch Grass", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (!ready) Section("Not working yet") {
            Note("Some permissions are missing.", MaterialTheme.colorScheme.error)
            Button(openSetup) { Text("Finish setup") }
        }
        Section("Watching") {
            Toggle(if (s.enabled) "On" else "Off", s.enabled, when {
                !s.enabled -> "Nothing is being watched"
                s.isSnoozed(now) -> "Snoozed for ${(s.snoozedUntil - now) / 60_000 + 1} more min"
                else -> null
            }) { on ->
                Store.update { it.copy(enabled = on, snoozedUntil = 0) }
                WatchService.startIfEnabled(c) // when off, the service notices and stops itself
            }
            if (s.isSnoozed(now)) TextButton({ Store.update { it.copy(snoozedUntil = 0) } }) { Text("End snooze") }
            if (s.enabled && ready) {
                val checked by WatchService.lastCheck.collectAsState()
                val seen by WatchService.lastSeen.collectAsState()
                if (now - checked < 5000) Note("✓ Watcher is running", MaterialTheme.colorScheme.primary)
                else {
                    Note("✗ Watcher isn't running", MaterialTheme.colorScheme.error)
                    OutlinedButton({ WatchService.startIfEnabled(c) }) { Text("Start it") }
                }
                Note(seen.ifEmpty { "Open one of your apps, then come back here to see what was noticed." })
            }
            val left = (s.testModeUntil - now) / 1000
            Toggle("Test mode", left > 0,
                if (left > 0) "10-second limit. Turns itself off in ${left / 60 + 1} min" else "10-second limit, ruined within a minute") { on ->
                Store.update { it.copy(testModeUntil = if (on) System.currentTimeMillis() + Settings.TEST_MODE_MS else 0) }
            }
        }

        Section("Apps and limits") {
            if (s.limits.isEmpty()) Note("No apps chosen yet.")
            for ((pkg, limit) in s.limits.toSortedMap()) {
                val label = remember(pkg) { Apps.label(c, pkg) }
                Number(label, limit, 1..120) { v -> Store.update { it.copy(limits = it.limits + (pkg to v)) } }
            }
            OutlinedButton(openApps) { Text("Choose apps") }
        }

        Section("Effects") {
            for (type in EffectType.entries) {
                val cfg = s.effect(type)
                fun set(new: EffectConfig) = Store.update { it.copy(effects = it.effects + (type to new)) }
                Toggle(type.title, cfg.on, type.blurb) { set(cfg.copy(on = it)) }
                if (cfg.on) Number("Intensity", (cfg.intensity * 100).roundToInt(), 10..100, "%") { set(cfg.copy(intensity = it / 100f)) }
                OutlinedButton({ preview(c, listOf(type), openSetup) }) { Text("Preview") }
                HorizontalDivider()
            }
            Button({ preview(c, EffectType.entries.filter { s.effect(it).on }, openSetup) }) { Text("Preview everything") }
        }

        Section("How bad, how fast") {
            Number("Limit to total ruin", s.minutesToFullDamage, 1..30) { v -> Store.update { it.copy(minutesToFullDamage = v) } }
            Number("Break that heals the damage", s.breakMinutes, 1..60) { v -> Store.update { it.copy(breakMinutes = v) } }
            Number("Snooze length", s.snoozeMinutes, 1..60) { v -> Store.update { it.copy(snoozeMinutes = v) } }
            Toggle("Sound", s.sound, "Follows the phone's silent mode") { v -> Store.update { it.copy(sound = v) } }
            Toggle("Vibration", s.vibration) { v -> Store.update { it.copy(vibration = v) } }
        }

        Section("Your own roasts") {
            var text by rememberSaveable { mutableStateOf(s.customRoasts.joinToString("\n")) }
            OutlinedTextField(text, { new ->
                text = new
                Store.update { it.copy(customRoasts = new.lines().filter(String::isNotBlank)) }
            }, Modifier.fillMaxWidth(), label = { Text("One per line") }, minLines = 3,
                supportingText = { Text("{app} and {min} are filled in for you") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            Toggle("Only use mine", s.onlyCustomRoasts) { v -> Store.update { it.copy(onlyCustomRoasts = v) } }
        }
        OutlinedButton(openSetup, Modifier.fillMaxWidth()) { Text("Permissions") }
    }
}

private fun preview(c: Context, types: List<EffectType>, openSetup: () -> Unit) {
    if (Permissions.overlay(c)) Overlay.startPreview(c, types, Store.settings.value) else openSetup()
}

// ---------------------------------------------------------------- app picker

@Composable
private fun AppPicker(done: () -> Unit) {
    val c = LocalContext.current
    val s by Store.settings.collectAsState()
    val apps by produceState<List<InstalledApp>?>(null) { value = withContext(Dispatchers.IO) { Apps.choosable(c) } }
    val chosenAtOpen = remember { s.limits.keys }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Choose apps", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Note("Phone, contacts and settings can't be chosen.")
            }
            Button(done) { Text("Done") }
        }
        val list = apps
        if (list == null) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(32.dp))
        else LazyColumn {
            items(list.sortedBy { it.pkg !in chosenAtOpen }, key = { it.pkg }) { app ->
                val on = app.pkg in s.limits
                fun set(v: Boolean) = Store.update {
                    it.copy(limits = if (v) it.limits + (app.pkg to Store.DEFAULT_LIMIT) else it.limits - app.pkg)
                }
                Row(Modifier.fillMaxWidth().clickable { set(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(on, { set(it) })
                    Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
