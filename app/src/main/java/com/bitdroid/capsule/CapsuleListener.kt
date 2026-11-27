package com.bitdroid.capsule

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Turns notifications into capsule items. Only ongoing, "live" things count: music, calls,
 * timers/stopwatches/alarms, navigation, downloads with progress, screen recording.
 */
class CapsuleListener : NotificationListenerService() {

    private val main = Handler(Looper.getMainLooper())
    private var sessions: MediaSessionManager? = null
    private val controllers = mutableListOf<MediaController>()
    private val iconCache = HashMap<String, Bitmap?>()
    private val lastPlaying = HashMap<String, Long>()
    private val doRefreshRef = Runnable { refresh() }

    private val mediaCb = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        watch(list ?: emptyList()); refresh()
    }

    override fun onListenerConnected() {
        Prefs.load(this)
        val sm = getSystemService(MediaSessionManager::class.java)
        sessions = sm
        val me = ComponentName(this, CapsuleListener::class.java)
        runCatching {
            sm.addOnActiveSessionsChangedListener(sessionsListener, me, main)
            watch(sm.getActiveSessions(me))
        }
        refresh()
    }

    override fun onListenerDisconnected() {
        runCatching { sessions?.removeOnActiveSessionsChangedListener(sessionsListener) }
        watch(emptyList())
        CapsuleState.fromNotifications.value = emptyList()
    }

    private fun watch(list: List<MediaController>) {
        controllers.forEach { runCatching { it.unregisterCallback(mediaCb) } }
        controllers.clear()
        list.forEach { it.registerCallback(mediaCb, main); controllers += it }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        main.removeCallbacks(doRefresh)
        main.postDelayed(doRefresh, 120)
    }

    private val doRefresh = Runnable {
        val out = mutableListOf<CapsuleItem>()
        val all = runCatching { activeNotifications?.toList() }.getOrNull().orEmpty()

        // music: the session that's playing, or one paused under a minute ago (so the
        // play button in the card doesn't make the whole thing vanish)
        val now = System.currentTimeMillis()
        controllers.filter { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            .forEach { lastPlaying[it.packageName] = now }
        val c = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull { now - (lastPlaying[it.packageName] ?: 0L) < 60_000 }
        if (c != null && c.playbackState?.state != PlaybackState.STATE_PLAYING) {
            main.removeCallbacks(doRefreshRef); main.postDelayed(doRefreshRef, 61_000)
        }
        if (c != null) {
            val md = c.metadata
            val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            if (title.isNotBlank()) {
                val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                out += CapsuleItem(
                    key = "media", kind = Kind.MEDIA, pkg = c.packageName, appName = label(c.packageName),
                    icon = art?.let { Bitmap.createScaledBitmap(it, 128, 128, true) } ?: appIcon(c.packageName),
                    title = title,
                    text = md?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                    playing = c.playbackState?.state == PlaybackState.STATE_PLAYING, intent = c.sessionActivity, media = c, priority = 60,
                )
            }
        }

        for (sbn in all) item(sbn)?.let { out += it }
        CapsuleState.fromNotifications.value = out.distinctBy { it.key }
    }

    private fun item(sbn: StatusBarNotification): CapsuleItem? {
        val n = sbn.notification
        val ongoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (n.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
        if (!ongoing) return null
        // music players are handled from the media session above
        if (n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return null
        if (sbn.packageName == packageName) return null

        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val max = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val prog = ex.getInt(Notification.EXTRA_PROGRESS, 0)
        val indeterminate = ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val chrono = ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val countDown = ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)
        val cat = n.category
        val pkg = sbn.packageName
        val clock = pkg.contains("deskclock") || pkg.contains("clock")
        val lower = (title + " " + text).lowercase()

        val kind = when {
            cat == Notification.CATEGORY_CALL -> Kind.CALL
            cat == Notification.CATEGORY_NAVIGATION -> Kind.NAV
            cat == Notification.CATEGORY_STOPWATCH || (clock && lower.contains("stopwatch")) -> Kind.STOPWATCH
            cat == Notification.CATEGORY_ALARM || (clock && lower.contains("alarm")) -> Kind.ALARM
            clock && (chrono || lower.contains("timer")) -> Kind.TIMER
            lower.contains("screen record") || (pkg.contains("screenrecord")) -> Kind.RECORDING
            (max > 0 || indeterminate) && cat != Notification.CATEGORY_SERVICE -> Kind.PROGRESS
            cat == Notification.CATEGORY_PROGRESS -> Kind.PROGRESS
            chrono -> Kind.OTHER
            // Android 16 "live updates" (promoted ongoing)
            Build16.isPromoted(n) -> Kind.OTHER
            else -> return null
        }
        return CapsuleItem(
            key = sbn.key, kind = kind, pkg = pkg, appName = label(pkg),
            icon = appIcon(pkg),
            title = when (kind) {
                Kind.PROGRESS -> if (max > 0) "${prog * 100 / max}%" else title.ifBlank { label(pkg) }
                Kind.NAV -> title.ifBlank { text }
                else -> label(pkg)
            },
            text = if (kind == Kind.NAV) text else title,
            chronoBase = if (chrono || kind == Kind.CALL || kind == Kind.TIMER || kind == Kind.STOPWATCH) n.`when` else 0L,
            countDown = countDown || kind == Kind.TIMER,
            progress = if (max > 0) prog * 100 / max else -1,
            tint = n.color,
            intent = n.contentIntent,
            priority = when (kind) {
                Kind.CALL -> 100; Kind.RECORDING -> 90; Kind.NAV -> 85; Kind.TIMER, Kind.ALARM -> 80
                Kind.STOPWATCH -> 75; Kind.PROGRESS -> 55; else -> 40
            },
        )
    }

    private fun label(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg.substringAfterLast('.'))

    private fun appIcon(pkg: String): Bitmap? = iconCache.getOrPut(pkg) {
        runCatching { toBitmap(packageManager.getApplicationIcon(pkg)) }.getOrNull()
    }

    companion object {
        fun toBitmap(d: Drawable, size: Int = 128): Bitmap {
            val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            d.setBounds(0, 0, size, size)
            d.draw(c)
            return b
        }

        fun isEnabled(ctx: Context): Boolean =
            android.provider.Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
                ?.contains(ctx.packageName) == true
    }
}

/** Android 16 added promoted ongoing notifications; read the flag without needing the new SDK. */
object Build16 {
    private const val FLAG_PROMOTED_ONGOING = 0x00040000
    fun isPromoted(n: Notification) = android.os.Build.VERSION.SDK_INT >= 36 &&
        (n.flags and FLAG_PROMOTED_ONGOING) != 0
}
