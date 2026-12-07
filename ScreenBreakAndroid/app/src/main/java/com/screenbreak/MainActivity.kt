@file:OptIn(ExperimentalMaterial3Api::class)

package com.screenbreak

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private val notifOk = mutableStateOf(true)
    private val overlayOk = mutableStateOf(true)
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifOk.value = Notifier.canNotify(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Core.init(this)
        Notifier.createChannels(this)
        BreakService.start(this)
        if (Prefs.bool(this, "windDown") && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            AppTheme {
                App(!Prefs.bool(this, "windDown") || notifOk.value, overlayOk.value,
                    requestNotif = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    requestOverlay = {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        notifOk.value = Notifier.canNotify(this)
        overlayOk.value = Settings.canDrawOverlays(this)
        Core.publish()
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val c = LocalContext.current
    val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(c) else dynamicLightColorScheme(c)
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun App(notifOk: Boolean, overlayOk: Boolean, requestNotif: () -> Unit, requestOverlay: () -> Unit) {
    var screen by remember { mutableStateOf("home") }
    BackHandler(screen != "home") { screen = "home" }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (screen == "home") "ScreenBreak" else "Settings") },
                navigationIcon = {
                    if (screen != "home") TextButton(onClick = { screen = "home" }) { Text("Back") }
                },
                actions = {
                    if (screen == "home") TextButton(onClick = { screen = "settings" }) { Text("Settings") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (screen == "home") HomeScreen(notifOk, overlayOk, requestNotif, requestOverlay) else SettingsScreen(overlayOk, requestNotif, requestOverlay)
        }
    }
}

@Composable
fun HomeScreen(notifOk: Boolean, overlayOk: Boolean, requestNotif: () -> Unit, requestOverlay: () -> Unit) {
    val ctx = LocalContext.current
    val ui by Core.ui.collectAsState()
    Column(
        Modifier.fillMaxSize()
            .clickable(enabled = ui.breakLeftSec == 0, indication = null,
                interactionSource = remember { MutableInteractionSource() }) { Core.endBreak() }
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!notifOk) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Notifications are off", fontWeight = FontWeight.SemiBold)
                    Text("The bedtime reminder is a notification, so it cannot reach you without permission.")
                    Button(onClick = requestNotif) { Text("Allow notifications") }
                }
            }
        }
        if (!overlayOk) {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Allow on-screen breaks and Smart mode", fontWeight = FontWeight.SemiBold)
                    Text("Allow ScreenBreak to display over other apps to show breaks on screen and, in Smart mode, to notice when you are touching the screen. It never sees what you touch. Until then breaks only show inside this app.")
                    Button(onClick = requestOverlay) { Text("Open permission settings") }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val status = when {
                    ui.paused -> "Paused"
                    !ui.screenOn -> "Screen off"
                    ui.held -> "Break waits until your call ends"
                    ui.idle -> "Idle, timer paused"
                    ui.smart -> "Smart: counting while you use the phone"
                    else -> "Counting screen-on time"
                }
                Text(status, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                val left = ui.breakLeftSec
                if (left != null) {
                    Text(Tips.headline(ui.nextKind), style = MaterialTheme.typography.titleLarge)
                    Text(breakClock(left), fontSize = 56.sp, fontWeight = FontWeight.Light)
                    Text(if (left <= 0) Tips.finished(ui.nextKind) else Tips.progress(ui.today.taken))
                    if (left > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (ui.canSnooze) OutlinedButton(onClick = { Core.snooze() }, Modifier.weight(1f)) {
                            Text(Snooze.label(Prefs.int(ctx, "snoozeMinutes")))
                        }
                        OutlinedButton(onClick = { Core.skip() }, Modifier.weight(1f)) { Text("Skip") }
                    }
                } else {
                    Text(ui.nextKind.title, style = MaterialTheme.typography.titleMedium)
                    val snooze = ui.snoozeLeftSec
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(if (snooze != null) breakClock(snooze) else "${ui.minutes}", fontSize = 56.sp, fontWeight = FontWeight.Light)
                        Text(if (snooze != null) " snoozed" else " min", Modifier.padding(bottom = 10.dp),
                            style = MaterialTheme.typography.bodyLarge)
                    }
                    Text(Tips.progress(ui.today.taken), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Today", style = MaterialTheme.typography.titleMedium)
                val t = ui.today
                Text("Eye breaks: ${t.eyeTaken} taken, ${t.eyeSkipped} skipped")
                Text("Mindfulness: ${t.mindfulTaken} taken, ${t.mindfulSkipped} skipped")
                val mins = Math.round(t.stretchSeconds / 60.0).toInt()
                Text("Stretch and water: ${t.stretchTaken} taken, ${t.stretchSkipped} skipped" + if (mins > 0) ", $mins min" else "")
            }
        }
        Text("Take a break now", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((kind, label) in listOf(Kind.EYE to "Eyes", Kind.MINDFUL to "Mindful", Kind.STRETCH to "Stretch")) {
                FilledTonalButton(onClick = { Core.breakNow(kind) }, Modifier.weight(1f), enabled = ui.breakLeftSec == null) { Text(label) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Core.resetSession() }, Modifier.weight(1f)) { Text("Restart session") }
            OutlinedButton(onClick = { Core.togglePause() }, Modifier.weight(1f)) {
                Text(if (ui.paused) "Resume" else "Pause")
            }
        }
        Text(
            if (ui.smart)
                "Smart mode counts while you touch the screen or a video is playing. After 2 minutes of neither the timer pauses. Everything is adjustable in Settings."
            else
                "The timer runs while your screen is on. Everything is adjustable in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// MARK: Settings

@Composable
fun SettingsScreen(overlayOk: Boolean, requestNotif: () -> Unit, requestOverlay: () -> Unit) {
    val c = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE") val subscribe = version // re-read settings after any change
    fun int(k: String) = Prefs.int(c, k)
    fun bool(k: String) = Prefs.bool(c, k)
    fun setInt(k: String, v: Int) { Prefs.setInt(c, k, v); version++ }
    fun setBool(k: String, v: Boolean) { Prefs.setBool(c, k, v); version++ }

    var showTimePicker by remember { mutableStateOf(false) }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Section("Breaks")
        if (!overlayOk) {
            OutlinedButton(onClick = requestOverlay, Modifier.fillMaxWidth()) { Text("Allow display over other apps") }
        }
        Note("Breaks take over the screen, count down to zero, then wait for a tap anywhere. During a call they wait until it ends. There are no sounds or notifications.")

        Section("Count time")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = Prefs.str(c, "countMode") == "smart",
                onClick = { Prefs.setStr(c, "countMode", "smart"); version++ }, label = { Text("Smart") })
            FilterChip(selected = Prefs.str(c, "countMode") == "screen",
                onClick = { Prefs.setStr(c, "countMode", "screen"); version++ }, label = { Text("Screen on") })
        }
        if (Prefs.str(c, "countMode") == "smart") {
            StepperRow("Idle after", "${int("smartIdleSeconds")} s with no touch or video",
                { setInt("smartIdleSeconds", (int("smartIdleSeconds") - 15).coerceAtLeast(30)) },
                { setInt("smartIdleSeconds", (int("smartIdleSeconds") + 15).coerceAtMost(600)) })
            if (!overlayOk) {
                OutlinedButton(onClick = requestOverlay, Modifier.fillMaxWidth()) { Text("Allow display over other apps") }
            }
            Note("The timer runs while you touch the screen or a video is playing. With neither it pauses. Smart mode notices touches through the overlay permission and never sees what you touch. It sees video with sound; muted video and silent animations look idle.")
        } else {
            Note("The timer runs whenever the screen is on, even if you are not touching it.")
        }

        Section("Snooze")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in listOf(1, 2, 5, 10, 15)) {
                FilterChip(selected = int("snoozeMinutes") == m, onClick = { setInt("snoozeMinutes", m) }, label = { Text("$m min") })
            }
        }
        Note("Each break can be snoozed once. The home screen counts the snooze down, and skipped breaks show on the break screens for the rest of the day.")

        Section("Your session")
        StepperRow("A break every", "${int("breakEveryMinutes")} min",
            { setInt("breakEveryMinutes", (int("breakEveryMinutes") - 5).coerceAtLeast(5)) },
            { setInt("breakEveryMinutes", (int("breakEveryMinutes") + 5).coerceAtMost(60)) })
        for ((label, key, options) in listOf(
            Triple("1. Eye break", "eyeSeconds", listOf(20, 30, 60)),
            Triple("2. Mindfulness break", "mindfulSeconds", listOf(30, 60, 120, 180, 300)),
            Triple("3. Stretch and water", "stretchSeconds", listOf(60, 120, 180, 300, 600)),
        )) {
            Text(label, Modifier.padding(top = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in options) {
                    FilterChip(selected = int(key) == s, onClick = { setInt(key, s) },
                        label = { Text(if (s >= 60 && s % 60 == 0) "${s / 60} min" else "$s s") })
                }
            }
        }
        Note("The three breaks take turns. Each waits for your tap, and then the next stretch of screen time begins.")

        Section("Time away")
        StepperRow("Start a fresh session after", "${int("sessionResetMinutes")} min away",
            { setInt("sessionResetMinutes", (int("sessionResetMinutes") - 5).coerceAtLeast(10)) },
            { setInt("sessionResetMinutes", (int("sessionResetMinutes") + 5).coerceAtMost(120)) })
        Note("A short absence only pauses the timer. 5 minutes or more restarts the current stretch of screen time.")

        Section("Evening")
        SwitchRow("Remind me to wind down before bed", bool("windDown")) {
            setBool("windDown", it); WindDownScheduler.schedule(c)
            if (it && !Notifier.canNotify(c)) requestNotif()
        }
        if (bool("windDown")) {
            val bed = int("bedtimeMinutes")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Bedtime")
                TextButton(onClick = { showTimePicker = true }) { Text(formatTime(bed)) }
            }
            StepperRow("Remind me", "${int("windDownLead")} min before",
                { setInt("windDownLead", (int("windDownLead") - 15).coerceAtLeast(15)); WindDownScheduler.schedule(c) },
                { setInt("windDownLead", (int("windDownLead") + 15).coerceAtMost(180)); WindDownScheduler.schedule(c) })
        }
        Note("One notification a night. A consistent bedtime and a dim, cool room are the sleep habits with the best support.")

        Section("Status notification")
        val hidden = Notifier.statusHidden(c)
        Text(if (hidden) "Hidden. The timers keep running." else "Shown quietly in the notification list.",
            style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = { Notifier.openStatusChannelSettings(c) }, Modifier.fillMaxWidth()) {
            Text(if (hidden) "Show it again" else "Hide the status notification")
        }
        Note("Android requires an app that watches the screen in the background to keep a notification. It is silent and minimal, and you can turn off its channel here to hide it. The app keeps working, though Android may list ScreenBreak under active apps in the notification shade.")

        Section("General")
        SwitchRow("Start when the phone boots", bool("startOnBoot")) { setBool("startOnBoot", it) }
        OutlinedButton(onClick = { openBatterySettings(c) }, Modifier.fillMaxWidth()) { Text("Keep running in the background") }
        Note("If reminders stop after a while, set this app to Unrestricted battery use. Samsung may otherwise stop background apps.")
        OutlinedButton(onClick = { Prefs.resetToDefaults(c); WindDownScheduler.schedule(c); version++ },
            Modifier.fillMaxWidth()) { Text("Restore defaults") }
        Spacer(Modifier.height(24.dp))
    }

    if (showTimePicker) {
        val bed = int("bedtimeMinutes")
        val state = rememberTimePickerState(bed / 60, bed % 60, is24Hour = false)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    setInt("bedtimeMinutes", state.hour * 60 + state.minute)
                    WindDownScheduler.schedule(c)
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}

private fun formatTime(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "%d:%02d %s".format(h12, m, if (h < 12) "AM" else "PM")
}

private fun openBatterySettings(c: Context) {
    val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))
    c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun Section(title: String) {
    Text(title, Modifier.padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Note(text: String) {
    Text(text, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun StepperRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
        OutlinedButton(onClick = onMinus) { Text("-") }
        Spacer(Modifier.padding(horizontal = 4.dp))
        OutlinedButton(onClick = onPlus) { Text("+") }
    }
}
