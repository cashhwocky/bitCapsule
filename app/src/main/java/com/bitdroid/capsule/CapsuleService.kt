package com.bitdroid.capsule

import android.accessibilityservice.AccessibilityService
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
    }

    override fun onServiceConnected() {
        Prefs.load(this)
        running.value = true
        registry.currentState = Lifecycle.State.RESUMED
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

    private fun addOverlay() {
        if (view != null) return
        val wm = getSystemService(WindowManager::class.java)
        val v = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@CapsuleService)
            setViewTreeSavedStateRegistryOwner(this@CapsuleService)
            setContent { CapsuleOverlay(cutout = cutout()) }
            // a tap anywhere else closes the open card
            setOnTouchListener { _, e ->
                if (e.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE) expanded.value = false
                false
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // centered by the system: when the capsule grows or shrinks it stays put, no jumping
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            title = "TheCapsuleIsland"
        }
        runCatching { wm.addView(v, lp) }.onSuccess { view = v }
        place()
        // re-place when the offsets change; open the window up while the music card is out
        lifecycleScope.launch { Prefs.look.collect { place() } }
        lifecycleScope.launch {
            // closing: let the card's shrink animation finish before the window shrinks
            expanded.collect { if (!it) kotlinx.coroutines.delay(220); place() }
        }
    }

    /**
     * Keeps the window on the camera, plus your offsets. Collapsed it's exactly the capsule's size
     * (so the status bar around it still works); with the music card out it's full width and tall
     * enough for the card, set *before* the card animates so nothing gets cut off.
     */
    fun place() {
        val v = view ?: return
        main.post {
            val wm = getSystemService(WindowManager::class.java)
            val lp = v.layoutParams as? WindowManager.LayoutParams ?: return@post
            val screen = wm.currentWindowMetrics.bounds
            val cam = cutout()
            val d = resources.displayMetrics.density
            val look = Prefs.look.value
            val open = expanded.value
            val camX = cam?.exactCenterX() ?: (screen.width() / 2f)
            val nx = if (open) 0 else (camX - screen.width() / 2f + look.x / 10f * d).toInt()
            val ny = (look.y / 10f * d).toInt()
            val nw = if (open) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT
            val nh = if (open) (330 * d).toInt() else WindowManager.LayoutParams.WRAP_CONTENT
            if (lp.x != nx || lp.y != ny || lp.width != nw || lp.height != nh) {
                lp.x = nx; lp.y = ny; lp.width = nw; lp.height = nh
                runCatching { wm.updateViewLayout(v, lp) }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        landscape.value = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        place()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        // shade pulled down or lock screen up: the focused window is a system one, so hide
        val active = runCatching { windows.firstOrNull { it.isActive } }.getOrNull()
        if (active != null) {
            shadeOpen.value = active.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM
        }
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: return
            if (pkg != "com.android.systemui" && pkg != packageName &&
                active?.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) {
                CapsuleState.foreground.value = pkg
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
        view?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        view = null
        registry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    companion object {
        val running = MutableStateFlow(false)
        val shadeOpen = MutableStateFlow(false)
        val landscape = MutableStateFlow(false)
        val expanded = MutableStateFlow(false)
    }
}
