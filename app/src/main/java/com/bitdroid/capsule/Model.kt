package com.bitdroid.capsule

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.media.session.MediaController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow

enum class Kind { MEDIA, CALL, TIMER, STOPWATCH, ALARM, NAV, PROGRESS, RECORDING, CHARGING, OTHER }

/** One live activity shown in the capsule. */
data class CapsuleItem(
    val key: String,
    val kind: Kind,
    val pkg: String,
    val appName: String,
    val icon: Bitmap?,          // app icon, or album art for music
    val title: String,          // what the right side shows when there's no clock
    val text: String = "",
    val chronoBase: Long = 0L,  // wall-clock ms; > 0 = show a ticking clock
    val countDown: Boolean = false,
    val progress: Int = -1,     // 0..100, -1 none
    val playing: Boolean = false,
    val tint: Int = 0,          // notification color, used when the icon has none
    val intent: PendingIntent? = null,
    val media: MediaController? = null,
    val priority: Int = 50,
)

/** Everything the capsule shows, merged from the notification listener and the charger. */
object CapsuleState {
    val fromNotifications = MutableStateFlow<List<CapsuleItem>>(emptyList())
    val charging = MutableStateFlow<CapsuleItem?>(null)
    val demo = MutableStateFlow<List<CapsuleItem>>(emptyList())

    /** app in front; its own music/activity stays out of the capsule while you're in it */
    val foreground = MutableStateFlow("")

    val items = combine(fromNotifications, charging, demo, foreground, Prefs.shows) { n, c, d, fg, shows ->
        (d + listOfNotNull(c) + n.filter { (it.pkg != fg || it.kind == Kind.CALL) && shows[it.kind] != false })
            .distinctBy { it.key }
            .sortedByDescending { it.priority }
    }
}

/** The settings page's choices, live. */
object Prefs {
    private const val FILE = "capsule"

    data class Look(
        val w: Int = 100, val h: Int = 100,   // %
        val x: Int = 0, val y: Int = 0,       // tenths of a dp
        val autoFlip: Boolean = true,
        val outline: Boolean = true,
        val hideInLandscape: Boolean = true,
    )

    val look = MutableStateFlow(Look())
    val shows = MutableStateFlow(Kind.entries.associateWith { true })

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        look.value = Look(
            p.getInt("w", 100), p.getInt("h", 100), p.getInt("x", 0), p.getInt("y", 0),
            p.getBoolean("autoFlip", true), p.getBoolean("outline", true), p.getBoolean("hideLand", true),
        )
        shows.value = Kind.entries.associateWith { p.getBoolean("show_" + it.name, true) }
    }

    fun setLook(ctx: Context, l: Look) {
        look.value = l
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt("w", l.w).putInt("h", l.h).putInt("x", l.x).putInt("y", l.y)
            .putBoolean("autoFlip", l.autoFlip).putBoolean("outline", l.outline)
            .putBoolean("hideLand", l.hideInLandscape).apply()
    }

    fun setShow(ctx: Context, k: Kind, on: Boolean) {
        shows.value = shows.value + (k to on)
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("show_" + k.name, on).apply()
    }
}
