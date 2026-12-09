@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.bitdroid.capsule

import android.app.ActivityOptions
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Your wallpaper's Material You colors (dark, it sits on the status bar). */
@Composable
private fun OverlayTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = remember(ctx) {
        if (android.os.Build.VERSION.SDK_INT >= 31) androidx.compose.material3.dynamicDarkColorScheme(ctx)
        else androidx.compose.material3.darkColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** The capsule's own window (fixed size, centered on the camera). */
@Composable
fun CapsuleOverlay(geo: Geo) = OverlayTheme {
    val items by CapsuleState.items.collectAsState()
    val look by Prefs.look.collectAsState()
    val shade by CapsuleService.shadeOpen.collectAsState()
    val land by CapsuleService.landscape.collectAsState()
    val restricted by CapsuleService.screenRestricted.collectAsState()
    val hidden = restricted || shade || (land && look.hideInLandscape)
    SideEffectShown(items.isNotEmpty() && !hidden)
    var lastItems by remember { mutableStateOf(items) }
    androidx.compose.runtime.SideEffect { if (items.isNotEmpty()) lastItems = items }
    val displayedItems = items.ifEmpty { lastItems }

    Box(Modifier.fillMaxSize(), contentAlignment = if (look.isRing) Alignment.Center else Alignment.TopCenter) {
        // Decorative idle shell is never interactive: shown still tracks active items only.
        if (look.isNotch && look.idleNotch && !hidden) {
            Box(Modifier.width(notchWidth(geo, look)).height((geo.top + geo.h).dp)
                .background(islandColor(look), islandShell(look, geo.h.dp)))
        }
        val origin = if (look.isNotch) androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
            else androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
        Box(Modifier.padding(top = if (look.isNotch || look.isRing) 0.dp else geo.top.dp)) {
            AnimatedVisibility(
                visible = items.isNotEmpty() && !hidden,
                enter = fadeIn(tween(140)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 320f), initialScale = 0.4f, transformOrigin = origin),
                exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.4f, transformOrigin = origin),
            ) {
                Capsule(displayedItems, geo, look)
            }
        }
    }
}

/** Tells the service whether anything's showing, so an empty window lets touches through. */
@Composable
private fun SideEffectShown(shown: Boolean) {
    LaunchedEffect(shown) {
        if (!shown) delay(220) // let the hide animation finish first
        CapsuleService.shown.value = shown
    }
}

/** The music card's own window, just under the capsule. */
@Composable
fun CardOverlay(state: androidx.compose.animation.core.MutableTransitionState<Boolean>) = OverlayTheme {
    val items by CapsuleState.items.collectAsState()
    val key by CapsuleService.cardKey.collectAsState()
    val look by Prefs.look.collectAsState()
    val selected = items.firstOrNull { it.key == key }
    var lastSelected by remember { mutableStateOf(selected) }
    androidx.compose.runtime.SideEffect { if (selected != null) lastSelected = selected }
    val e = selected ?: lastSelected
    LaunchedEffect(key, selected == null) {
        if (key != null && selected == null) {
            delay(600)
            if (CapsuleService.cardKey.value == key) CapsuleService.cardKey.value = null
        }
    }
    val accent = if (look.playerStyle == PlayerStyle.NOTHING) Color.White else e?.let { accentOf(it) } ?: Color(0xFF1A73E8)
    AnimatedVisibility(
        visibleState = state,
        enter = fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.7f, stiffness = 420f), initialScale = 0.6f,
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)),
        exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.6f,
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)),
    ) {
        if (e != null) { if (e.kind == Kind.MEDIA) MediaCard(e, accent, look.playerStyle) else InfoCard(e, accent, look.playerStyle == PlayerStyle.NOTHING, look.playerStyle == PlayerStyle.IOS) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Capsule(all: List<CapsuleItem>, geo: Geo, look: Prefs.Look, preview: Boolean = false) {
    val h = geo.h.dp
    if (all.isEmpty()) return
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val cardKey by CapsuleService.cardKey.collectAsState()
    val expanded = !preview && cardKey != null

    var idx by remember { mutableIntStateOf(0) }
    var dir by remember { mutableIntStateOf(1) }
    val n = all.size
    val e = all[idx.mod(n)]
    fun step(by: Int) {
        if (preview || n < 2) return
        dir = by
        idx = (idx + by).mod(n)
        CapsuleService.cardKey.value = null
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    // the newest/most important one comes to the front when it shows up
    LaunchedEffect(all.firstOrNull()?.key) { idx = 0 }
    LaunchedEffect(n, idx, look.autoFlip, expanded) {
        if (!preview && n > 1 && look.autoFlip && !expanded) { delay(6000); dir = 1; idx = (idx + 1).mod(n) }
    }

    val itemAccent = accentOf(e)
    val accent by animateColorAsState(when (look.outlineTone) {
        OutlineTone.APP -> itemAccent
        OutlineTone.WHITE -> Color.White
        OutlineTone.RED -> Color(0xFFE51C27)
    }, tween(380), label = "accent")
    if (look.isRing) {
        val ringColor = when (look.outlineTone) {
            OutlineTone.APP -> if (e.icon != null || e.tint != 0) itemAccent else Color(0xFFF284C6)
            OutlineTone.WHITE -> Color.White
            OutlineTone.RED -> Color(0xFFE51C27)
        }
        CameraRing(e, h, geo.winW.dp, look.ringStrokeDp.dp, ringColor, Modifier.capsuleGestures(
            onTap = {
                if (preview) return@capsuleGestures
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val justClosed = System.currentTimeMillis() - CapsuleService.cardClosedAt < 350
                if (CapsuleService.cardKey.value != null) CapsuleService.cardKey.value = null
                else if (!justClosed) CapsuleService.cardKey.value = e.key
            },
            onLong = {
                if (preview) return@capsuleGestures
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (e.kind == Kind.MEDIA) togglePlay(e) else open(ctx, e)
            },
            onSwipe = { dx -> if (dx < 0) step(1) else step(-1) },
        ))
        return
    }
    val style = look.capsuleStyle
    val shape = islandShell(look, h)
    val capsuleColor = islandColor(look)
    val gap = geo.gap.dp
    val notchInset = if (look.isNotch) geo.top.dp else 0.dp
    val side = if (look.isNotch) geo.sideMax.dp else minOf((if (style == CapsuleStyle.IOS && e.kind == Kind.MEDIA) 42f else wantedSide(e).value) * look.w / 100f, geo.sideMax).dp

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bracket(n > 1 && !look.avoidStatusBar && !look.isNotch, left = true, h = h) { step(-1) }
            Box(
                Modifier
                    .height(h + notchInset)
                    .then(if (look.isNotch) Modifier.width(notchWidth(geo, look)) else Modifier)
                    .clip(shape)
                    .background(if (look.islandShape == IslandShape.SPLIT) Color.Transparent else capsuleColor)
                    .then(if (look.islandShape == IslandShape.OUTLINE || (look.outline && look.islandShape != IslandShape.SPLIT)) Modifier.border(if (look.islandShape == IslandShape.OUTLINE) 1.5.dp else 1.dp, accent, shape) else Modifier)
                    .capsuleGestures(
                        onTap = {
                            if (preview) return@capsuleGestures
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            // one tap: the card drops out (music player, or the download/timer/call card)
                            // the card's "tap outside" may have just closed it: don't reopen
                            val justClosed = System.currentTimeMillis() - CapsuleService.cardClosedAt < 350
                            if (CapsuleService.cardKey.value != null) CapsuleService.cardKey.value = null
                            else if (!justClosed) CapsuleService.cardKey.value = e.key
                        },
                        onLong = {
                            if (preview) return@capsuleGestures
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (e.kind == Kind.MEDIA) togglePlay(e) else open(ctx, e)
                        },
                        onSwipe = { dx -> if (dx < 0) step(1) else step(-1) },
                    )
                    .animateContentSize(spring(dampingRatio = 0.7f, stiffness = 420f)),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    e,
                    modifier = Modifier.padding(top = notchInset),
                    contentKey = { it.key },
                    transitionSpec = {
                        (slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = 500f)) { it * dir / 3 } + fadeIn(tween(220)))
                            .togetherWith(slideOutHorizontally(tween(200)) { -it * dir / 3 } + fadeOut(tween(160)))
                    },
                    label = "capsule",
                ) { ev ->
                    Row(Modifier.padding(horizontal = if (look.avoidStatusBar) 2.dp else 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        val compact = look.avoidStatusBar || look.islandShape == IslandShape.COMPACT || look.islandShape == IslandShape.SPLIT
                        val split = look.islandShape == IslandShape.SPLIT
                        Box(Modifier.width(side).then(if (split) Modifier.height(h).background(capsuleColor, CircleShape) else Modifier), contentAlignment = if (compact) Alignment.Center else Alignment.CenterStart) {
                            Tile(ev, if (compact) { if (ev.kind == Kind.MEDIA) h - 4.dp else minOf(h - 6.dp, 20.dp) } else h - 6.dp, accentOf(ev), style == CapsuleStyle.NOTHING || style == CapsuleStyle.MINIMAL, compact, side, look.artShape, style)
                        }
                        Spacer(Modifier.width(gap))
                        Box(Modifier.width(side).then(if (split) Modifier.height(h).background(capsuleColor, CircleShape) else Modifier).padding(end = if (compact) 0.dp else 6.dp), contentAlignment = if (compact) Alignment.Center else Alignment.CenterEnd) {
                            if (ev.kind == Kind.MEDIA) MediaIndicatorView(ev, look, side)
                            else if (compact) CompactIndicator(ev, style == CapsuleStyle.NOTHING)
                            else RightSide(ev, accentOf(ev), style == CapsuleStyle.NOTHING)
                        }
                    }
                }
            }
            Bracket(n > 1 && !look.avoidStatusBar && !look.isNotch, left = false, h = h) { step(1) }
        }

    }
}

/** Preview draws the same capsule as the service with a sample camera and media. */
@Composable
internal fun LiveNotchPreview(look: Prefs.Look, sample: CapsuleItem) {
    val density = LocalDensity.current.density
    val cut = Rect((100 * density).toInt(), (8 * density).toInt(), (122 * density).toInt(), (30 * density).toInt())
    val geo = Geo.of(cut, density, (222 * density).toInt(), look)
    Box(Modifier.width(geo.winW.dp).height(geo.winH.dp), contentAlignment = if (look.isRing) Alignment.Center else Alignment.TopCenter) {
        Box(Modifier.padding(top = if (look.isRing || look.isNotch) 0.dp else geo.top.dp)) {
            Capsule(listOf(sample), geo, look, preview = true)
        }
        if (look.isRing || look.islandShape == IslandShape.SPLIT) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = if (look.isRing) ((geo.winH - 18f) / 2f).dp else (geo.top + (geo.h - 18f) / 2f).dp).size(18.dp).background(Color.Black, CircleShape))
        }
    }
}

/** Only the arc is painted. The actual camera and all surrounding pixels remain transparent. */
@Composable
private fun CameraRing(e: CapsuleItem, diameter: Dp, touchDiameter: Dp, thickness: Dp, accent: Color, gesture: Modifier) {
    var fraction by remember(e.key, e.media) { mutableStateOf(if (e.progress >= 0) e.progress / 100f else -1f) }
    LaunchedEffect(e.key, e.media, e.progress, e.playing) {
        while (true) {
            val controller = e.media
            val duration = controller?.metadata?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            val playback = controller?.playbackState
            fraction = if (e.kind == Kind.MEDIA && duration > 0 && playback != null && playback.position >= 0L) {
                val elapsed = if (playback.state == android.media.session.PlaybackState.STATE_PLAYING &&
                    playback.lastPositionUpdateTime > 0L)
                    (android.os.SystemClock.elapsedRealtime() - playback.lastPositionUpdateTime).coerceAtLeast(0L) * playback.playbackSpeed
                    else 0f
                ((playback.position + elapsed.toLong()).toFloat() / duration).coerceIn(0f, 1f)
            } else if (e.progress >= 0) e.progress / 100f else -1f
            delay(250)
        }
    }
    val target = if (fraction < 0f) 1f else fraction
    val progress by androidx.compose.animation.core.animateFloatAsState(target, tween(220), label = "ring progress")
    Canvas(Modifier.size(touchDiameter).then(gesture)) {
        val stroke = thickness.toPx()
        // Geo.h is the thickness-adjusted outer diameter. The inner edge remains fixed.
        val radius = (diameter.toPx().coerceAtMost(size.minDimension) - stroke) / 2f
        val top = Offset(center.x - radius, center.y - radius)
        val bounds = Size(radius * 2, radius * 2)
        drawCircle(accent.copy(alpha = 0.32f), radius, style = Stroke(stroke))
        if (progress > 0f) drawArc(accent, -90f, progress * 360f, false, topLeft = top,
            size = bounds, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

// compact, so the clock and status icons on either side stay visible
private fun wantedSide(e: CapsuleItem): Dp = when (e.kind) {
    Kind.MEDIA -> 68.dp   // Samsung's wide album-art tile
    Kind.NAV, Kind.OTHER -> 58.dp
    Kind.CALL, Kind.TIMER, Kind.STOPWATCH, Kind.RECORDING -> 56.dp
    else -> 46.dp
}

private fun open(ctx: android.content.Context, e: CapsuleItem) {
    val pi = e.intent ?: run {
        ctx.packageManager.getLaunchIntentForPackage(e.pkg)?.let {
            it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.startActivity(it) }
        }
        return
    }
    runCatching {
        val opts = ActivityOptions.makeBasic().apply {
            if (android.os.Build.VERSION.SDK_INT >= 34) setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }.toBundle()
        pi.send(ctx, 0, null, null, null, null, opts)
    }
}

private fun togglePlay(e: CapsuleItem) {
    val t = e.media?.transportControls ?: return
    if (e.playing) t.pause() else t.play()
}

/** The ")" that peeks out when there's another activity waiting. */
@Composable
private fun Bracket(visible: Boolean, left: Boolean, h: Dp, onTap: () -> Unit) {
    Box(
        Modifier.width(if (visible) 10.dp else 0.dp).height(h).combinedClickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap,
        ),
    ) {
        if (!visible) return@Box
        Canvas(Modifier.width(10.dp).fillMaxHeight()) {
            val w = 3.dp.toPx()
            val r = size.height * 0.46f
            val cx = if (left) size.width + r - w * 1.2f else -r + w * 1.2f
            drawArc(
                color = Color.Black.copy(alpha = 0.45f),
                startAngle = if (left) 150f else -30f,
                sweepAngle = 60f,
                useCenter = false,
                topLeft = Offset(cx - r, size.height / 2 - r),
                size = Size(r * 2, r * 2),
                style = Stroke(w, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun rememberBitmap(b: Bitmap?): ImageBitmap? = remember(b) { b?.asImageBitmap() }

@Composable
private fun Tile(e: CapsuleItem, size: Dp, accent: Color, nothing: Boolean = false, compact: Boolean = false, availableWidth: Dp = size, artShape: ArtShape = ArtShape.AUTO, style: CapsuleStyle = CapsuleStyle.ONE_UI) {
    val img = rememberBitmap(e.icon)
    when (e.kind) {
        // Samsung: music gets a wide rounded tile of the album art
        Kind.MEDIA -> {
            val square = artShape != ArtShape.AUTO || style != CapsuleStyle.ONE_UI
            val artWidth = if (compact || square || nothing) minOf(size, availableWidth) else size * 1.8f
            val artHeight = if (compact || square || nothing) minOf(size, artWidth) else size
            val round = artShape == ArtShape.ROUND || (artShape == ArtShape.AUTO && style == CapsuleStyle.MINIMAL)
            val artClip = if (round) CircleShape else RoundedCornerShape(if (artShape == ArtShape.SQUARE || style == CapsuleStyle.PIXEL || style == CapsuleStyle.IOS) 5.dp else if (compact) minOf(artWidth, size) * 0.32f else size * 0.42f)
            // Compact and square artwork must use the same dimension on both axes.
            val box = (if (compact || square || nothing) Modifier.size(artWidth) else Modifier.width(artWidth).height(artHeight)).clip(artClip)
            if (img != null) Image(img, null, box, contentScale = ContentScale.Crop)
            else Box(box.background(accent))
        }
        Kind.OTHER, Kind.PROGRESS -> {
            val box = Modifier.size(size).clip(RoundedCornerShape(size * 0.32f))
            if (img != null) Image(img, null, box, contentScale = ContentScale.Crop)
            else Box(box.background(accent))
        }
        // Samsung: a solid square in the app's color with a light glyph (stopwatch blue, recorder red)
        else -> Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(if (nothing) Color(0xFF242424) else accent),
            contentAlignment = Alignment.Center) {
            Icon(
                when (e.kind) {
                    Kind.CALL -> Icons.Filled.Call
                    Kind.TIMER, Kind.STOPWATCH -> Icons.Filled.Timer
                    Kind.ALARM -> Icons.Filled.Alarm
                    Kind.NAV -> Icons.Filled.Navigation
                    Kind.RECORDING -> Icons.Filled.FiberManualRecord
                    Kind.CHARGING -> Icons.Filled.BatteryChargingFull
                    else -> Icons.Filled.Download
                },
                null, tint = Color(0xFFF1ECFF), modifier = Modifier.size(size * 0.6f),
            )
        }
    }
}

/** Little bars that dance in the song's color while it plays. */
@Composable
private fun EqBars(playing: Boolean, color: Color, height: Dp) {
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "eq")
    Row(Modifier.height(height), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(430, 560, 370, 500).forEachIndexed { i, ms ->
            val f by tr.animateFloat(0.3f, 1f, androidx.compose.animation.core.infiniteRepeatable(
                tween(ms, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                androidx.compose.animation.core.RepeatMode.Reverse), label = "b$i")
            Box(Modifier.width(3.5.dp).height(height * (if (playing) f else 0.3f))
                .clip(RoundedCornerShape(50)).background(color))
        }
    }
}

/** The music indicator is independent of the capsule skin. */
@Composable
private fun MediaIndicatorView(e: CapsuleItem, look: Prefs.Look, side: Dp) {
    val accent = accentOf(e)
    val choice = if (look.mediaIndicator != MediaIndicator.AUTO) look.mediaIndicator else when (look.capsuleStyle) {
        CapsuleStyle.ONE_UI -> if (look.avoidStatusBar) MediaIndicator.BARS else MediaIndicator.TITLE
        CapsuleStyle.NOTHING -> MediaIndicator.DOTS
        CapsuleStyle.PIXEL -> MediaIndicator.BARS
        CapsuleStyle.MINIMAL -> MediaIndicator.PLAYBACK
        CapsuleStyle.IOS -> MediaIndicator.BARS
    }
    when (choice) {
        MediaIndicator.AUTO, MediaIndicator.TITLE -> if (look.avoidStatusBar || side < 35.dp)
            Icon(if (e.playing) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (e.playing) "Playing" else "Paused",
                tint = Color.White, modifier = Modifier.size(17.dp))
            else FadingText(e.title)
        MediaIndicator.BARS -> EqBars(e.playing, if (look.capsuleStyle == CapsuleStyle.NOTHING) Color.White else accent, 15.dp)
        MediaIndicator.DOTS -> NothingWave(e.playing, Modifier.width(if (look.avoidStatusBar) 18.dp else 29.dp).height(19.dp))
        MediaIndicator.PLAYBACK -> Icon(if (e.playing) Icons.Filled.PlayArrow else Icons.Filled.Pause,
            if (e.playing) "Playing" else "Paused", tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/** Compact mode uses glyphs instead of truncated text in the narrow camera area. */
@Composable
private fun CompactIndicator(e: CapsuleItem, nothing: Boolean) {
    if (e.kind == Kind.MEDIA) {
        if (nothing) NothingWave(e.playing, Modifier.width(18.dp).height(18.dp))
        else EqBars(e.playing, accentOf(e), 13.dp)
    } else {
        Icon(when (e.kind) {
            Kind.CALL -> Icons.Filled.Call
            Kind.TIMER, Kind.STOPWATCH -> Icons.Filled.Timer
            Kind.ALARM -> Icons.Filled.Alarm
            Kind.NAV -> Icons.Filled.Navigation
            Kind.RECORDING -> Icons.Filled.FiberManualRecord
            Kind.CHARGING -> Icons.Filled.BatteryChargingFull
            else -> Icons.Filled.Download
        }, e.appName, tint = Color.White, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun RightSide(e: CapsuleItem, accent: Color, nothing: Boolean = false) {
    when {
        e.kind == Kind.MEDIA && nothing -> NothingWave(e.playing, Modifier.width(29.dp).height(19.dp))
        e.kind == Kind.MEDIA -> FadingText(e.title)
        e.chronoBase > 0 -> {
            val now = ticking()
            val ms = if (e.countDown) e.chronoBase - now else now - e.chronoBase
            if (nothing) NothingDigits(fmtClock(ms), Modifier.width(54.dp).height(17.dp)) else Label(fmtClock(ms), Color.White)
        }
        e.kind == Kind.PROGRESS && e.progress >= 0 -> Label("${e.progress}%", Color.White)
        e.kind == Kind.CHARGING -> Label(e.title, Color.White)
        e.kind == Kind.NAV -> FadingText(e.title)
        else -> FadingText(e.appName)
    }
}

@Composable
private fun ticking(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    return now
}

private fun fmtClock(ms: Long): String = samsungTime(ms)

@Composable
private fun Label(text: String, color: Color) =
    Text(text, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))

/** Name or song, fading out at the right edge (no "…"). */
@Composable
private fun FadingText(text: String) {
    Text(
        text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
        modifier = Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.horizontalGradient(0.72f to Color.Black, 1f to Color.Transparent, endX = size.width),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}

/** Music card that drops out of the capsule: Samsung's One UI player. */
@Composable
private fun MediaCard(e: CapsuleItem, accent: Color, playerStyle: PlayerStyle = PlayerStyle.ONE_UI) {
    val img = rememberBitmap(e.icon)
    val ctx = LocalContext.current
    val c = e.media
    val t = c?.transportControls
    val dur = c?.metadata?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    var pos by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var device by remember { mutableStateOf(outputDeviceName(ctx)) }
    var like by remember(e.title) { mutableStateOf(likeState(c)) }
    LaunchedEffect(c, e.playing) {
        while (true) {
            val st = c?.playbackState
            if (st != null) {
                pos = if (st.state == android.media.session.PlaybackState.STATE_PLAYING)
                    st.position + ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
                else st.position
            }
            device = outputDeviceName(ctx)
            like = likeState(c)
            delay(500)
        }
    }
    Box(Modifier.padding(top = 8.dp)) {
        SamsungPlayer(
            art = img, title = e.title, artist = e.text, playing = e.playing,
            positionMs = pos, durationMs = dur, accent = accent, deviceName = device,
            liked = like.second, likeSupported = like.first,
            onSeek = { t?.seekTo(it); pos = it },
            onPrev = { t?.skipToPrevious() },
            onToggle = { togglePlay(e) },
            onNext = { t?.skipToNext() },
            onLike = {
                // flip it right away, then the app's own state takes over on the next update
                like = like.first to !like.second
                toggleLike(c)
            },
            onOutput = { CapsuleService.cardKey.value = null; openOutputSwitcher(ctx) },
            onOpen = { CapsuleService.cardKey.value = null; open(ctx, e) },
            style = playerStyle,
        )
    }
}

/**
 * The card for everything that isn't music: downloads, installs, timers, calls, navigation,
 * charging. Tap anywhere on it to open the app.
 */
@Composable
private fun InfoCard(e: CapsuleItem, accent: Color, nothing: Boolean = false, ios: Boolean = false) {
    val ctx = LocalContext.current
    val img = rememberBitmap(e.icon)
    SamsungCard(null, accent, Modifier.padding(top = 8.dp), nothing = nothing, ios = ios) { Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClick = { CapsuleService.cardKey.value = null; open(ctx, e) },
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp)) { Tile(e, 52.dp, accent, nothing) }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                val head = when (e.kind) {
                    Kind.PROGRESS, Kind.OTHER -> e.text.ifBlank { e.appName }
                    Kind.NAV -> e.title
                    else -> e.appName
                }
                val sub = when (e.kind) {
                    Kind.PROGRESS, Kind.OTHER -> e.appName
                    Kind.NAV -> e.text
                    else -> e.text.takeIf { it != e.appName }.orEmpty()
                }
                Text(head, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (sub.isNotBlank()) Text(sub, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.22f))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) { Text("Open", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
        when {
            e.chronoBase > 0 -> {
                val now = ticking()
                val ms = if (e.countDown) e.chronoBase - now else now - e.chronoBase
                if (nothing) NothingDigits(fmtClock(ms), Modifier.padding(top = 12.dp).fillMaxWidth().height(42.dp))
                else Text(fmtClock(ms), color = accent, fontSize = 40.sp, fontWeight = FontWeight.Bold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.padding(top = 12.dp))
            }
            e.progress >= 0 -> {
                val p by androidx.compose.animation.core.animateFloatAsState(e.progress / 100f, label = "p")
                Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(8.dp)
                    .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f))) {
                    Box(Modifier.fillMaxWidth(p).height(8.dp).clip(RoundedCornerShape(50)).background(accent))
                }
                Text("${e.progress}%", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp))
            }
        }
        Text("Tap to open", color = Color.White.copy(alpha = 0.4f), fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp))
    } }
}

@Composable
private fun PlainButton(icon: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
}

/** Thin white bar with a dot, and the times under it (updates twice a second). */
@Composable
private fun SongProgress(e: CapsuleItem) {
    val c = e.media ?: return
    val dur = c.metadata?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    if (dur <= 0) return
    var pos by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    LaunchedEffect(c, e.playing) {
        while (true) {
            val st = c.playbackState
            if (st != null) {
                pos = if (st.state == android.media.session.PlaybackState.STATE_PLAYING)
                    st.position + ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
                else st.position
            }
            delay(500)
        }
    }
    val frac = (pos.toFloat() / dur).coerceIn(0f, 1f)
    Column(Modifier.padding(top = 18.dp)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(14.dp)) {
            val w = maxWidth
            Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(5.dp)
                .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)))
            Box(Modifier.align(Alignment.CenterStart).width(w * frac).height(5.dp)
                .clip(RoundedCornerShape(50)).background(Color.White))
            Box(Modifier.align(Alignment.CenterStart).offset(x = (w - 12.dp) * frac).size(12.dp)
                .clip(CircleShape).background(Color.White))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(fmtClock(pos), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("-" + fmtClock(dur - pos), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
        }
    }
}

/**
 * One handler for everything, so a single tap always lands: tap, long-press (play/pause or
 * open), and a sideways swipe to flip.
 */
private fun Modifier.capsuleGestures(onTap: () -> Unit, onLong: () -> Unit, onSwipe: (Float) -> Unit): Modifier =
    composed {
        val tap = androidx.compose.runtime.rememberUpdatedState(onTap)
        val long = androidx.compose.runtime.rememberUpdatedState(onLong)
        val swipe = androidx.compose.runtime.rememberUpdatedState(onSwipe)
        pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var dx = 0f
                var moved = false
                val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    var last: androidx.compose.ui.input.pointer.PointerInputChange? = null
                    while (last == null) {
                        val ch = awaitPointerEvent().changes.first()
                        dx += ch.positionChange().x
                        if (kotlin.math.abs(dx) > viewConfiguration.touchSlop) moved = true
                        if (!ch.pressed) last = ch
                    }
                    last
                }
                if (up != null) {
                    if (moved) { if (kotlin.math.abs(dx) > 40f) swipe.value(dx) } else tap.value()
                } else {
                    if (!moved) long.value()
                    // wait for the finger to lift (a held swipe still counts as a swipe)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.first()
                        dx += ch.positionChange().x
                        if (!ch.pressed) break
                    }
                    if (moved && kotlin.math.abs(dx) > 40f) swipe.value(dx)
                }
            }
        }
    }

/** The capsule's color: the app icon's strongest color, the song's art, or a fixed color per kind. */
@Composable
internal fun accentOf(e: CapsuleItem): Color {
    val fromIcon = remember(e.icon) { e.icon?.let { strongest(it) } }
    return when (e.kind) {
        Kind.CALL, Kind.CHARGING -> Color(0xFF34A853)
        Kind.TIMER, Kind.ALARM -> Color(0xFFF29900)
        Kind.STOPWATCH -> Color(0xFF4285F4)
        Kind.RECORDING -> Color(0xFFD93025)
        else -> fromIcon ?: if (e.tint != 0) Color(e.tint) else Color(0xFF1A73E8)
    }
}

private fun strongest(b: Bitmap): Color? = runCatching {
    val s = Bitmap.createScaledBitmap(b, 24, 24, true)
    var best = 0; var bestScore = -1f
    val hsv = FloatArray(3)
    for (y in 0 until 24) for (x in 0 until 24) {
        val p = s.getPixel(x, y)
        if (android.graphics.Color.alpha(p) < 200) continue
        android.graphics.Color.colorToHSV(p, hsv)
        val score = hsv[1] * hsv[2]
        if (score > bestScore) { bestScore = score; best = p }
    }
    if (bestScore < 0.15f) null else {
        android.graphics.Color.colorToHSV(best, hsv)
        hsv[2] = hsv[2].coerceAtLeast(0.8f)
        Color(android.graphics.Color.HSVToColor(hsv))
    }
}.getOrNull()
