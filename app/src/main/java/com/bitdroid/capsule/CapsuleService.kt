package com.bitdroid.capsule

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.os.PowerManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

/**
 * Puts The Capsule Island over the camera hole. It's an accessibility overlay, so it sits above
 * every app and the status bar on any ROM, with no root. Only the capsule itself takes touches;
 * the rest of the screen is untouched.
 */
class CapsuleService : AccessibilityService(), LifecycleOwner, SavedStateRegistryOwner {

    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    private var view: ComposeView? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        saved.performAttach()
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
        val screenEvents = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, screenEvents, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(screenReceiver, screenEvents)
    }

    override fun onServiceConnected() {
        Prefs.load(this)
        running.value = true
        registry.currentState = Lifecycle.State.RESUMED
        refreshScreenVisibility()
        addOverlay()
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(power, f, Context.RECEIVER_EXPORTED)
        else registerReceiver(power, f)
    }

    private fun cutout(): Rect? {
        val wm = getSystemService(WindowManager::class.java)
        return wm.currentWindowMetrics.windowInsets.displayCutout?.boundingRects
            ?.firstOrNull { it.top <= 0 || it.top < 40 }
    }

    private fun geo(): Geo {
        val wm = getSystemService(WindowManager::class.java)
        return Geo.of(cutout(), resources.displayMetrics.density, wm.currentWindowMetrics.bounds.width(), Prefs.look.value)
    }

    private fun baseParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
    }

    /**
     * The capsule's window: a fixed box around the camera, the size of the widest capsule your
     * settings allow. It only changes size when you change the settings, never while animating,
     * so the capsule can't jump or get clipped. With nothing showing it lets every touch through.
     */
    private fun addOverlay() {
        if (view != null) return
        val wm = getSystemService(WindowManager::class.java)
        geoState.value = geo()
        val v = ComposeView(this).apply {
            visibility = if (screenRestricted.value) View.INVISIBLE else View.VISIBLE
            setViewTreeLifecycleOwner(this@CapsuleService)
            setViewTreeSavedStateRegistryOwner(this@CapsuleService)
            setContent {
                val g by geoState.collectAsState()
                CapsuleOverlay(g)
            }
        }
        val lp = baseParams().apply { title = "TheCapsuleIsland" }
        runCatching { wm.addView(v, lp) }.onSuccess { view = v }
        place()
        lifecycleScope.launch {
            var previousLook = Prefs.look.value
            Prefs.look.collect { currentLook ->
            if (previousLook.islandShape != currentLook.islandShape) cardKey.value = null
            previousLook = currentLook
            val next = geo()
            if (geoState.value != next) {
                geoState.value = next
                cardKey.value = null
            }
            place()
        } }
        lifecycleScope.launch { shown.collect { place() } }
        lifecycleScope.launch { cardKey.collect { if (it != null) openCard() else closeCard() } }
        lifecycleScope.launch {
            CapsuleState.items.collect { items ->
                val key = cardKey.value
                if (key != null && items.none { it.key == key }) cardKey.value = null
            }
        }
    }

    fun place() {
        val v = view ?: return
        main.post {
            val wm = getSystemService(WindowManager::class.java)
            val lp = v.layoutParams as? WindowManager.LayoutParams ?: return@post
            val g = geoState.value
            val d = resources.displayMetrics.density
            val look = Prefs.look.value
            val screenWdp = wm.currentWindowMetrics.bounds.width() / d
            val nx = ((g.camX - screenWdp / 2f + look.x / 10f) * d).toInt()
            val ny = if (look.isRing) ((g.top + look.y / 10f) * d).toInt() else if (look.isNotch) 0 else (look.y / 10f * d).toInt()
            val nw = (g.winW * d).toInt()
            val nh = ((if (look.isRing) g.h else g.winH) * d).toInt()
            val passThrough = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            val nf = if (shown.value && !screenRestricted.value) lp.flags and passThrough.inv() else lp.flags or passThrough
            if (lp.x != nx || lp.y != ny || lp.width != nw || lp.height != nh || lp.flags != nf) {
                lp.x = nx; lp.y = ny; lp.width = nw; lp.height = nh; lp.flags = nf
                runCatching { wm.updateViewLayout(v, lp) }
            }
        }
    }

    // the music card: its own window under the capsule, added when it opens, removed after it closes
    private var card: ComposeView? = null
    private var cardState = androidx.compose.animation.core.MutableTransitionState(false)

    private fun canOpenCard(): Boolean =
        getSystemService(PowerManager::class.java).isInteractive &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    main.removeCallbacks(recheckKeyguard)
                    refreshScreenVisibility(forceHidden = true)
                }
                Intent.ACTION_SCREEN_ON -> {
                    dismissCardImmediately()
                    refreshScreenVisibility()
                    // Some ROMs publish keyguard state just after the screen-on broadcast.
                    main.removeCallbacks(recheckKeyguard)
                    main.postDelayed(recheckKeyguard, 250)
                }
                Intent.ACTION_USER_PRESENT -> refreshScreenVisibility()
            }
        }
    }

    private val recheckKeyguard = Runnable { refreshScreenVisibility() }

    /** Keyguard is authoritative; do not rely on SystemUI accessibility window names. */
    private fun refreshScreenVisibility(forceHidden: Boolean = false) {
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        val restricted = forceHidden || !interactive || getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val changed = screenRestricted.value != restricted
        screenRestricted.value = restricted
        // Hide the actual window immediately, including any exit animation or idle notch.
        view?.let { v ->
            val desired = if (restricted) View.INVISIBLE else View.VISIBLE
            if (v.visibility != desired) v.visibility = desired
        }
        if (restricted && (changed || cardKey.value != null || card != null)) dismissCardImmediately()
        if (changed && !restricted) shadeOpen.value = false
        if (changed) place()

        // Fallback for ROMs that omit USER_PRESENT or unlock accessibility events.
        // Only check while awake and locked; never keep polling in sleep.
        if (!forceHidden && interactive && restricted) {
            if (!main.hasCallbacks(recheckKeyguard)) main.postDelayed(recheckKeyguard, 350)
        } else {
            main.removeCallbacks(recheckKeyguard)
        }
    }

    // No exit animation on sleep: remove the old window and reset its transition before wake.
    private fun dismissCardImmediately() {
        cardKey.value = null
        main.removeCallbacks(removeCard)
        cardState.targetState = false
        removeCard.run()
        cardState = androidx.compose.animation.core.MutableTransitionState(false)
        cardClosedAt = 0L
    }

    private fun openCard() {
        if (screenRestricted.value || !canOpenCard()) {
            dismissCardImmediately()
            return
        }
        main.removeCallbacks(removeCard)
        cardState.targetState = true
        if (card != null) return
        val wm = getSystemService(WindowManager::class.java)
        val g = geoState.value
        val d = resources.displayMetrics.density
        val look = Prefs.look.value
        val c = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@CapsuleService)
            setViewTreeSavedStateRegistryOwner(this@CapsuleService)
            val transition = cardState
            setContent { CardOverlay(transition) }
            // a tap anywhere outside the card closes it
            setOnTouchListener { _, e ->
                if (e.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE && cardKey.value != null) {
                    cardClosedAt = System.currentTimeMillis()
                    cardKey.value = null
                }
                false
            }
        }
        val lp = baseParams().apply {
            title = "TheCapsuleIslandCard"
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            val screenWdp = wm.currentWindowMetrics.bounds.width() / d
            x = ((g.camX - screenWdp / 2f + look.x / 10f) * d).toInt()
            y = ((g.top + g.h + (if (look.isNotch) 0f else look.y / 10f)) * d).toInt()
        }
        runCatching { wm.addView(c, lp) }.onSuccess { card = c }
    }

    private fun closeCard() {
        cardState.targetState = false
        main.removeCallbacks(removeCard)
        main.postDelayed(removeCard, 250)
    }

    private val removeCard = Runnable {
        card?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        card = null
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        landscape.value = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        geoState.value = geo()
        cardKey.value = null
        place()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        refreshScreenVisibility()
        if (screenRestricted.value) return
        // shade pulled down or lock screen up: the focused window is a system one, so hide
        val active = runCatching { windows.firstOrNull { it.isActive } }.getOrNull()
        if (active != null) {
            shadeOpen.value = active.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: return
            val cls = event.className?.toString().orEmpty()
            // Window enumeration may be unavailable without screen-content access.
            // Activity transition events still carry the package/class; no node content needed.
            val activity = if (cls.isNotBlank()) runCatching {
                packageManager.getActivityInfo(android.content.ComponentName(pkg, cls), 0)
            }.isSuccess else false
            val appWindow = active?.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
            val home = runCatching {
                packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            }.getOrNull()
            if (pkg == "com.android.systemui") {
                if (cls.contains("Recents", true) || cls.contains("Overview", true)) {
                    CapsuleState.foreground.value = ""
                    cardKey.value = null
                }
                return
            }
            if (activity || (home != null && pkg == home) || (appWindow && event.isFullScreen)) {
                CapsuleState.foreground.value = pkg
                shadeOpen.value = false
                val media = CapsuleState.fromNotifications.value.firstOrNull { it.kind == Kind.MEDIA }
                if (media?.pkg == pkg && cardKey.value == media.key) cardKey.value = null
            }
        }
    }

    override fun onInterrupt() { }

    private val power = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action != Intent.ACTION_POWER_CONNECTED || Prefs.shows.value[Kind.CHARGING] == false) {
                CapsuleState.charging.value = null; return
            }
            val bm = getSystemService(BatteryManager::class.java)
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            CapsuleState.charging.value = CapsuleItem(
                key = "charging", kind = Kind.CHARGING, pkg = "", appName = "Charging",
                icon = null, title = "$level%", progress = level, priority = 95,
            )
            main.removeCallbacks(clearCharging)
            main.postDelayed(clearCharging, 5000)
        }
    }
    private val clearCharging = Runnable { CapsuleState.charging.value = null }

    override fun onDestroy() {
        running.value = false
        runCatching { unregisterReceiver(power) }
        runCatching { unregisterReceiver(screenReceiver) }
        main.removeCallbacks(recheckKeyguard)
        screenRestricted.value = true
        dismissCardImmediately()
        view?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        view = null
        registry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    companion object {
        val running = MutableStateFlow(false)
        val shadeOpen = MutableStateFlow(false)
        val screenRestricted = MutableStateFlow(true)
        val landscape = MutableStateFlow(false)
        /** key of the item whose card is open, or null */
        val cardKey = MutableStateFlow<String?>(null)
        /** anything visible in the capsule (if not, its window lets touches through) */
        val shown = MutableStateFlow(false)
        @Volatile var cardClosedAt = 0L
        val geoState = MutableStateFlow(Geo(26f, 32f, 0f, 30f, 58f, 160f, 40f, 0f))
    }
}
