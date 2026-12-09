package com.bitdroid.capsule

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Prefs.load(applicationContext)
        setContent { CapsuleTheme { Home() } }
    }
}

@Composable
fun CapsuleTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(ctx)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

private fun a11yOn(ctx: android.content.Context): Boolean {
    val me = ComponentName(ctx, CapsuleService::class.java).flattenToString()
    return Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?.split(':')?.any { it.equals(me, true) } == true
}

@Composable
private fun Home() {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    // re-check the two permissions every time you come back from Settings
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val overlayOn = remember(tick) { a11yOn(ctx) }
    val listenOn = remember(tick) { CapsuleListener.isEnabled(ctx) }
    val look by Prefs.look.collectAsState()
    val shows by Prefs.shows.collectAsState()
    var page by remember { mutableIntStateOf(0) }
    var advanced by remember { mutableStateOf(false) }
    val onboarding = remember { ctx.getSharedPreferences("onboarding", android.content.Context.MODE_PRIVATE) }
    var setupComplete by rememberSaveable {
        mutableStateOf(onboarding.getBoolean("complete", overlayOn && listenOn))
    }
    var showSetup by rememberSaveable { mutableStateOf(!setupComplete) }
    var showAppSettings by rememberSaveable { mutableStateOf(false) }
    if (showSetup) {
        BackHandler(enabled = setupComplete) { showSetup = false }
        SetupScreen(overlayOn, listenOn, setupComplete, onDone = {
            if (overlayOn && listenOn) {
                onboarding.edit().putBoolean("complete", true).apply()
                setupComplete = true
                showSetup = false
            }
        }, onBack = { showSetup = false })
        return
    }

    if (showAppSettings) {
        BackHandler { showAppSettings = false }
        AppSettingsScreen(overlayOn, listenOn) { showAppSettings = false }
        return
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(70.dp)) // room for the capsule itself up top
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("bitCapsule", fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                    Text("Customize your island", fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showAppSettings = true }) {
                    Icon(Icons.Filled.Settings, contentDescription = "App settings", modifier = Modifier.size(26.dp))
                }
            }

            Card {
                Text("Quick settings", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Toggle("Avoid status bar icons", look.avoidStatusBar) { Prefs.setLook(ctx, look.copy(avoidStatusBar = it)) }
                Text("On: compact indicators to reduce overlap. Off: full-size capsule (default). Crowded status bars may still overlap.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Style", "Layout", "Activities").forEachIndexed { i, label ->
                    FilterChip(selected = page == i, onClick = { page = i }, label = { Text(label) }, modifier = Modifier.weight(1f))
                }
            }

            if (page == 0) Card {
                Text("Try it", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text("Shows a sample timer and app for 20 seconds. Swipe the capsule or tap the bracket to flip.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { demo(ctx) }, enabled = overlayOn, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Show a demo")
                }
            }

            if (page == 0) Card {
                Text("Choose a theme", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text("Sets the island and expanded player together. Customize them separately below.", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf(CapsuleStyle.IOS to PlayerStyle.IOS, CapsuleStyle.NOTHING to PlayerStyle.NOTHING,
                    CapsuleStyle.ONE_UI to PlayerStyle.ONE_UI, CapsuleStyle.PIXEL to PlayerStyle.PIXEL).chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (capsule, player) ->
                            FilterChip(selected = look.capsuleStyle == capsule && look.playerStyle == player,
                                onClick = { Prefs.setLook(ctx, look.copy(capsuleStyle = capsule, playerStyle = player,
                                    islandShape = IslandShape.MATCH, mediaIndicator = MediaIndicator.AUTO, artShape = ArtShape.AUTO,
                                    outline = false)) }, label = { Text(capsule.label) }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            if (page == 0) Card {
                Text("Island appearance", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text("The small island around your camera.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                StylePicker("Minimized theme", look.capsuleStyle, CapsuleStyle.entries, { it.label }) {
                    Prefs.setLook(ctx, look.copy(capsuleStyle = it))
                }
                StylePicker("Island shape", look.islandShape, IslandShape.entries, { it.label }) {
                    Prefs.setLook(ctx, look.copy(islandShape = it))
                }
                Box(Modifier.fillMaxWidth().height(64.dp).background(
                    Color(0xFF596B80), RoundedCornerShape(12.dp)), contentAlignment =
                    if (look.isNotch) Alignment.TopCenter else Alignment.Center) {
                    Box(Modifier.width(132.dp).height(if (look.isNotch) 40.dp else 30.dp)
                        .background(islandColor(look), islandShell(look, 30.dp)))
                }
                if (look.isNotch) {
                    Toggle("Keep notch visible when idle", look.idleNotch) { Prefs.setLook(ctx, look.copy(idleNotch = it)) }
                    Text("Attached to the top edge. Swipe to switch activities. Vertical offset is ignored; icon avoidance still applies.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalButton(onClick = { advanced = !advanced }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(if (advanced) "Hide fine-tuning" else "Fine-tune island appearance")
                }
                if (advanced) {
                StylePicker("Music indicator", look.mediaIndicator, MediaIndicator.entries, { it.label }) {
                    Prefs.setLook(ctx, look.copy(mediaIndicator = it))
                }
                Text("Song title uses the compact playback indicator when there isn't enough space.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                StylePicker("Album artwork shape", look.artShape, ArtShape.entries, { it.label }) {
                    Prefs.setLook(ctx, look.copy(artShape = it))
                }
                Toggle("Colored outline (no glow)", look.outline) { Prefs.setLook(ctx, look.copy(outline = it)) }
                if (look.outline) StylePicker("Outline color", look.outlineTone, OutlineTone.entries, { it.label }) {
                    Prefs.setLook(ctx, look.copy(outlineTone = it))
                }
                }
            }
            if (page == 0) Card {
                Text("Expanded player", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text("The larger media card that opens when you tap the island.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                StylePicker("Player theme", look.playerStyle, PlayerStyle.entries, { it.label }) {
                    Prefs.setLook(ctx, look.copy(playerStyle = it))
                }
                FilledTonalButton(onClick = {
                    Prefs.setLook(ctx, look.copy(capsuleStyle = CapsuleStyle.ONE_UI, playerStyle = PlayerStyle.ONE_UI,
                        mediaIndicator = MediaIndicator.AUTO, artShape = ArtShape.AUTO, outlineTone = OutlineTone.APP, outline = false,
                        islandShape = IslandShape.MATCH, idleNotch = true))
                }, modifier = Modifier.padding(top = 10.dp)) { Text("Reset appearance") }
            }

            if (page == 1) Card {
                Text("Size & position", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Stepper("Width", look.w, 50, 160, 5, "%", 75) { Prefs.setLook(ctx, look.copy(w = it)) }
                Stepper("Height", look.h, 80, 140, 5, "%", 105) { Prefs.setLook(ctx, look.copy(h = it)) }
                Stepper("Horizontal offset", look.x, -400, 400, 5, "dp10", 0) { Prefs.setLook(ctx, look.copy(x = it)) }
                if (!look.isNotch) Stepper("Vertical offset", look.y, -300, 300, 5, "dp10", 0) { Prefs.setLook(ctx, look.copy(y = it)) }
            }
            if (page == 1) Card {
                Text("Behavior", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text("Always hidden on the lock screen.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Toggle("Flip between activities by itself", look.autoFlip) { Prefs.setLook(ctx, look.copy(autoFlip = it)) }
                Toggle("Hide in landscape", look.hideInLandscape) { Prefs.setLook(ctx, look.copy(hideInLandscape = it)) }
            }

            if (page == 2) Card {
                Text("Shows in the capsule", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                listOf(
                    Kind.MEDIA to "Music & videos", Kind.CALL to "Calls", Kind.TIMER to "Timers",
                    Kind.STOPWATCH to "Stopwatch", Kind.ALARM to "Alarms", Kind.NAV to "Navigation",
                    Kind.PROGRESS to "Downloads & uploads", Kind.RECORDING to "Screen recording",
                    Kind.CHARGING to "Charging", Kind.OTHER to "Other live activities",
                ).forEach { (k, name) -> Toggle(name, shows[k] != false) { Prefs.setShow(ctx, k, it) } }
            }

            Text("Made by Alex Desrosier", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 24.dp))
        }
    }
}

/** General app settings, kept separate from appearance and first-run onboarding. */
@Composable
private fun AppSettingsScreen(overlayOn: Boolean, listenOn: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(70.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("App settings", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
            Card {
                Text("Permissions", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("Manage the access bitCapsule uses to display live activities.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                PermissionSetting("Notification access", listenOn) {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                PermissionSetting("Accessibility", overlayOn) {
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                if (!overlayOn || !listenOn) {
                    Text("If a permission is restricted, open App info, tap ⋮, and choose Allow restricted settings.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
                }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Android app info") }
            }
            Card {
                Text("About", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("Made by Alex Desrosier", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                GithubSetting("GitHub repositories", "Browse all my projects", "https://github.com/cashhwocky?tab=repositories")
                GithubSetting("bitCapsule source code", "View this project's repository", "https://github.com/cashhwocky/bitCapsule")
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PermissionSetting(title: String, enabled: Boolean, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(if (enabled) "Enabled" else "Not enabled", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("Manage", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
    }
}

@Composable
private fun GithubSetting(title: String, subtitle: String, url: String) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().clickable {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(ctx, "No browser available", android.widget.Toast.LENGTH_SHORT).show()
        }
    }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open link",
            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

/** Standalone first-run onboarding; no customization controls here. */
@Composable
private fun SetupScreen(overlayOn: Boolean, listenOn: Boolean, alreadyComplete: Boolean,
                        onDone: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val look by Prefs.look.collectAsState()
    val ready = overlayOn && listenOn
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Spacer(Modifier.height(42.dp))
            Text(if (alreadyComplete) "Permissions" else "Welcome to bitCapsule", fontSize = 30.sp,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text("Your camera, now a live activity island.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            SetupPreview(look)
            Text(if (ready) "You're ready to go!" else "Set up your capsule", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text("${(if (overlayOn) 1 else 0) + (if (listenOn) 1 else 0)} of 2 permissions enabled",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Card {
                Step(1, "Notification access", "Show music, calls, timers and other live activities.", listenOn) {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                Spacer(Modifier.height(16.dp))
                Step(2, "Accessibility", "Enable bitCapsule to draw the island above your apps.", overlayOn) {
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
            if (!ready) {
                Text("Can't enable a permission? Open App info, tap ⋮ and choose Allow restricted settings.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilledTonalButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
                }, modifier = Modifier.fillMaxWidth()) { Text("Open App info") }
            }
            if (overlayOn) {
                FilledTonalButton(onClick = { demo(ctx) }, modifier = Modifier.fillMaxWidth()) { Text("Try the live capsule") }
            }
            Button(onClick = onDone, enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (alreadyComplete) "Done" else "Get started")
            }
            if (alreadyComplete) FilledTonalButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back to settings") }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Local preview works even before accessibility and notification access are granted. */
@Composable
private fun SetupPreview(look: Prefs.Look) {
    val shell = islandShell(look, 34.dp)
    Box(Modifier.fillMaxWidth().height(174.dp).background(Color(0xFF344253), RoundedCornerShape(28.dp))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("9:41", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text("▮▮▮  ▰", color = Color.White, fontSize = 12.sp)
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = if (look.isNotch) 0.dp else 8.dp)
            .width(126.dp).height(if (look.isNotch) 42.dp else 34.dp)
            .background(islandColor(look), shell), contentAlignment = Alignment.Center) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).background(Color(0xFFB98067), RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                    Text("♪", color = Color.White, fontSize = 14.sp)
                }
                Box(Modifier.size(15.dp).background(Color(0xFF171A21), CircleShape))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(7, 13, 18, 10).forEach { h ->
                        Box(Modifier.width(3.dp).height(h.dp).background(Color(0xFFDDB29F), CircleShape))
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.Center).padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Live at a glance", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
            Text("Music  ·  Calls  ·  Timers", color = Color(0xFFD4DCE7), fontSize = 12.sp)
        }
    }
}

private fun demo(ctx: android.content.Context) {
    val now = System.currentTimeMillis()
    val icon = runCatching { CapsuleListener.toBitmap(ctx.packageManager.getApplicationIcon(ctx.packageName)) }.getOrNull()
    CapsuleState.demo.value = listOf(
        CapsuleItem("demo_timer", Kind.TIMER, "", "Timer", null, "Timer",
            chronoBase = now + 5 * 60_000, countDown = true, priority = 80),
        CapsuleItem("demo_app", Kind.OTHER, ctx.packageName, "bitCapsule", icon, "bitCapsule",
            priority = 70),
    )
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ CapsuleState.demo.value = emptyList() }, 20_000)
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(28.dp))
            .padding(18.dp),
    ) { content() }
}

@Composable
private fun Step(n: Int, title: String, body: String, done: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).background(
                if (done) Color(0xFF34A853) else MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (done) "✓" else "$n", fontWeight = FontWeight.Bold,
                color = if (done) Color.White else MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(body, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!done) FilledTonalButton(onClick, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Open") }
    }
}

@Composable
private fun Stepper(name: String, value: Int, min: Int, max: Int, step: Int, unit: String, def: Int, set: (Int) -> Unit) {
    val label = if (unit == "dp10") "%.1f dp".format(value / 10f) else "$value$unit"
    Column(Modifier.padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f))
            Text(label, fontWeight = FontWeight.SemiBold)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { set((value - step).coerceIn(min, max)) }) { Text("−", fontSize = 20.sp) }
            Slider(
                value = value.toFloat(), onValueChange = { set((it / step).toInt() * step) },
                valueRange = min.toFloat()..max.toFloat(), modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            FilledTonalIconButton(onClick = { set((value + step).coerceIn(min, max)) }) { Text("+", fontSize = 20.sp) }
            FilledTonalIconButton(onClick = { set(def) }) { Text("↺", fontSize = 18.sp) }
        }
    }
}

@Composable
private fun Toggle(name: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f))
        Switch(on, set)
    }
}

@Composable
private fun <T> StylePicker(title: String, selected: T, options: List<T>, label: (T) -> String, set: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(title, fontWeight = FontWeight.Medium)
        Box {
            FilledTonalButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                Text(label(selected), Modifier.weight(1f))
                Text("▾")
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { option ->
                    DropdownMenuItem(text = { Text(label(option) + if (option == selected) "  ✓" else "") },
                        onClick = { open = false; set(option) })
                }
            }
        }
    }
}
