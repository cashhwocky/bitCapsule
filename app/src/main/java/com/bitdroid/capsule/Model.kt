package com.bitdroid.capsule

import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.media.session.MediaController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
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
    }.stateIn(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), SharingStarted.Eagerly, emptyList())
    // ^ a StateFlow, so a window that opens later sees what's showing *right away*
    //   (it used to start from an empty list, which closed the music card on the first tap)
}

/** Independent appearance presets; use names, not ordinal indexes, in storage. */
enum class CapsuleStyle(val label: String) {
    ONE_UI("One UI"), NOTHING("Nothing"), PIXEL("Pixel"), MINIMAL("Minimal"), IOS("iOS")
}
enum class IslandShape(val label: String) {
    MATCH("Match capsule style"), PILL("Classic pill"), ROUNDED("Rounded rectangle"),
    SOFT("Soft corners"), BOXY("Boxy"), NOTCH("iPhone 14"), RING("Ring"), SPLIT("Twin"), OUTLINE("Outline"), COMPACT("Compact")
}
enum class PlayerStyle(val label: String) {
    ONE_UI("One UI"), NOTHING("Nothing"), PIXEL("Pixel"), GLASS("Album glass"), IOS("iOS"), VINYL("Vinyl"), POSTER("Poster"), DECK("Deck"), STRIP("Strip")
}
enum class MediaIndicator(val label: String) {
    AUTO("Match capsule style"), TITLE("Song title"), BARS("Equalizer bars"), DOTS("Dot matrix"), PLAYBACK("Play / pause")
}
enum class ArtShape(val label: String) {
    AUTO("Match capsule style"), ROUND("Circle"), SQUARE("Rounded square")
}
enum class OutlineTone(val label: String) {
    APP("App / album color"), WHITE("White"), RED("Red")
}
private inline fun <reified T : Enum<T>> preferenceEnum(value: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == value } ?: fallback

/** The settings page's choices, live. */
object Prefs {
    private const val FILE = "capsule"

    data class Look(
        val w: Int = 75, val h: Int = 105,   // %
        val x: Int = 0, val y: Int = 0,       // tenths of a dp
        val autoFlip: Boolean = true,
        val outline: Boolean = false,
        val hideInLandscape: Boolean = true,
        val capsuleStyle: CapsuleStyle = CapsuleStyle.ONE_UI,
        val avoidStatusBar: Boolean = false,
        val playerStyle: PlayerStyle = PlayerStyle.ONE_UI,
        val mediaIndicator: MediaIndicator = MediaIndicator.AUTO,
        val artShape: ArtShape = ArtShape.AUTO,
        val outlineTone: OutlineTone = OutlineTone.APP,
        val islandShape: IslandShape = IslandShape.MATCH,
        val idleNotch: Boolean = true,
        val ringDiameter: Int = 35, // outer diameter at the default 1.7 dp stroke
        val ringThickness: Int = 17, // tenths of a dp
    ) {
        val isNotch: Boolean get() = islandShape == IslandShape.NOTCH
        val isRing: Boolean get() = islandShape == IslandShape.RING
        val ringStrokeDp: Float get() = ringThickness.coerceIn(10, 50) / 10f
        // Keep the original camera clearance, regardless of stroke thickness.
        val ringInnerDp: Float get() = ringDiameter.coerceIn(18, 36) - 2f * 1.7f
        val ringOuterDp: Float get() = ringInnerDp + 2f * ringStrokeDp
    }

    val look = MutableStateFlow(Look())
    val shows = MutableStateFlow(Kind.entries.associateWith { true })

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        look.value = Look(
            p.getInt("w", 75), p.getInt("h", 105), p.getInt("x", 0), p.getInt("y", 0),
            p.getBoolean("autoFlip", true), p.getBoolean("outline2", false), p.getBoolean("hideLand", true),
            preferenceEnum(p.getString("capsuleStyle", null), if (p.getBoolean("nothingStyle", false)) CapsuleStyle.NOTHING else CapsuleStyle.ONE_UI),
            p.getBoolean("avoidStatusBar", false),
            preferenceEnum(p.getString("playerStyle", null), if (p.getBoolean("nothingStyle", false)) PlayerStyle.NOTHING else PlayerStyle.ONE_UI),
            preferenceEnum(p.getString("mediaIndicator", null), MediaIndicator.AUTO),
            preferenceEnum(p.getString("artShape", null), ArtShape.AUTO),
            preferenceEnum(p.getString("outlineTone", null), OutlineTone.APP),
            preferenceEnum(p.getString("islandShape", null)?.let { if (it == "CUTE") "RING" else it }, IslandShape.MATCH),
            p.getBoolean("idleNotch", true),
            p.getInt("ringDiameter", 35).coerceIn(18, 36),
            p.getInt("ringThickness", 17).coerceIn(10, 50),
        )
        shows.value = Kind.entries.associateWith { p.getBoolean("show_" + it.name, true) }
    }

    fun setLook(ctx: Context, l: Look) {
        look.value = l
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt("w", l.w).putInt("h", l.h).putInt("x", l.x).putInt("y", l.y)
            .putBoolean("autoFlip", l.autoFlip).putBoolean("outline2", l.outline)
            .putBoolean("hideLand", l.hideInLandscape)
            .putString("capsuleStyle", l.capsuleStyle.name).putString("playerStyle", l.playerStyle.name)
            .putString("mediaIndicator", l.mediaIndicator.name).putString("artShape", l.artShape.name)
            .putString("outlineTone", l.outlineTone.name)
            .putString("islandShape", l.islandShape.name).putBoolean("idleNotch", l.idleNotch)
            .putBoolean("avoidStatusBar", l.avoidStatusBar).putInt("ringDiameter", l.ringDiameter).putInt("ringThickness", l.ringThickness).apply()
    }

    fun setShow(ctx: Context, k: Kind, on: Boolean) {
        shows.value = shows.value + (k to on)
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("show_" + k.name, on).apply()
    }
}

/**
 * Where everything goes, in dp, worked out once from the camera cutout and your size settings.
 * The capsule's window is always exactly [winW] x [winH], so it never resizes or moves while
 * things animate (that's what made it jump around).
 */
data class Geo(val camDp: Float, val h: Float, val top: Float, val gap: Float, val sideMax: Float,
               val winW: Float, val winH: Float, val camX: Float) {
    companion object {
        const val SIDE_MAX = 58f      // widest side of the capsule at 100% width
        const val BRACKET = 10f

        fun of(cut: android.graphics.Rect?, density: Float, screenW: Int, look: Prefs.Look): Geo {
            val camDp = (cut?.let { minOf(it.width(), it.height()) }?.div(density)) ?: 26f
            val camCenterY = cut?.exactCenterY()?.div(density) ?: (12f + camDp / 2)
            if (look.isRing) {
                // Android's DisplayCutout rectangle can include the entire reserved status-bar
                // region. Use its center, not its width/height, for the optical ring.
                val diameter = look.ringOuterDp
                // Include a small anti-aliasing margin and resize around the same center.
                val touchDiameter = maxOf(36f, diameter + 2f)
                val top = camCenterY - diameter / 2f
                val camX = cut?.exactCenterX()?.div(density) ?: (screenW / density / 2f)
                return Geo(camDp, diameter, top, camDp, 0f, touchDiameter, touchDiameter, camX)
            }
            val h = (camDp + 6f).coerceIn(28f, 36f) * look.h / 100f
            val top = (camCenterY - h / 2).coerceAtLeast(0f)
            val gap = camDp + (if (look.avoidStatusBar) 2f else 4f)
            val sideMax = if (look.islandShape == IslandShape.COMPACT) minOf(22f, SIDE_MAX * look.w / 100f) else if (look.islandShape == IslandShape.SPLIT) minOf(34f, SIDE_MAX * look.w / 100f) else if (look.avoidStatusBar) minOf(24f, SIDE_MAX * look.w / 100f) else SIDE_MAX * look.w / 100f
            val winW = sideMax * 2 + gap + (if (look.avoidStatusBar || look.isNotch) 0f else BRACKET * 2) + (if (look.avoidStatusBar) 4f else 6f) + 4f
            val winH = top + h + 4f
            val camX = cut?.exactCenterX()?.div(density) ?: (screenW / density / 2f)
            return Geo(camDp, h, top, gap, sideMax, winW, winH, camX)
        }
    }
}
