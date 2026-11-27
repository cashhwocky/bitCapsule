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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    val hidden = shade || (land && look.hideInLandscape)
    SideEffectShown(items.isNotEmpty() && !hidden)

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.padding(top = geo.top.dp)) {
            AnimatedVisibility(
                visible = items.isNotEmpty() && !hidden,
                enter = fadeIn(tween(140)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 320f), initialScale = 0.4f),
                exit = fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.4f),
            ) {
                Capsule(items, geo, look)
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
    val e = items.firstOrNull { it.key == key } ?: items.firstOrNull { it.kind == Kind.MEDIA }
    // the song really went away (not just a blip while the list updates): close the card
    LaunchedEffect(e == null) { if (e == null) { delay(600); CapsuleService.cardKey.value = null } }
    val accent = e?.let { accentOf(it) } ?: Color(0xFF1A73E8)
    AnimatedVisibility(
        visibleState = state,
        enter = fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.7f, stiffness = 420f), initialScale = 0.6f,
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)),
        exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.6f,
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)),
    ) {
        if (e != null) MediaCard(e, accent)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Capsule(all: List<CapsuleItem>, geo: Geo, look: Prefs.Look) {
    val h = geo.h.dp
    if (all.isEmpty()) return
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val cardKey by CapsuleService.cardKey.collectAsState()
    val expanded = cardKey != null

    var idx by remember { mutableIntStateOf(0) }
    var dir by remember { mutableIntStateOf(1) }
    val n = all.size
    val e = all[idx.mod(n)]
    fun step(by: Int) {
        if (n < 2) return
        dir = by
        idx = (idx + by).mod(n)
        CapsuleService.cardKey.value = null
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    // the newest/most important one comes to the front when it shows up
    LaunchedEffect(all.firstOrNull()?.key) { idx = 0 }
    LaunchedEffect(n, idx, look.autoFlip, expanded) {
        if (n > 1 && look.autoFlip && !expanded) { delay(6000); dir = 1; idx = (idx + 1).mod(n) }
    }

    val accent by animateColorAsState(accentOf(e), tween(380), label = "accent")
    val scheme = MaterialTheme.colorScheme
    val gap = geo.gap.dp
    val side = minOf(wantedSide(e).value * look.w / 100f, geo.sideMax).dp

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Bracket(n > 1, left = true, h = h) { step(-1) }
            Box(
                Modifier
                    .height(h)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surfaceContainerLowest)
                    .then(if (look.outline) Modifier.border(2.dp, accent, RoundedCornerShape(50)) else Modifier)
                    .capsuleGestures(
                        onTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (e.kind == Kind.MEDIA) {
                                // the card's "tap outside" may have just closed it: don't reopen
                                val justClosed = System.currentTimeMillis() - CapsuleService.cardClosedAt < 350
                                if (CapsuleService.cardKey.value != null) CapsuleService.cardKey.value = null
                                else if (!justClosed) CapsuleService.cardKey.value = e.key
                            } else open(ctx, e)
                        },
                        onLong = {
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
                    contentKey = { it.key },
                    transitionSpec = {
                        (slideInHorizontally(spring(dampingRatio = 0.8f, stiffness = 500f)) { it * dir / 3 } + fadeIn(tween(220)))
                            .togetherWith(slideOutHorizontally(tween(200)) { -it * dir / 3 } + fadeOut(tween(160)))
                    },
                    label = "capsule",
                ) { ev ->
                    Row(Modifier.padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(side), contentAlignment = Alignment.CenterStart) {
                            Tile(ev, h - 6.dp, accentOf(ev))
                        }
                        Spacer(Modifier.width(gap))
                        Box(Modifier.width(side).padding(end = 8.dp), contentAlignment = Alignment.CenterEnd) {
                            RightSide(ev, accentOf(ev))
                        }
                    }
                }
            }
            Bracket(n > 1, left = false, h = h) { step(1) }
        }

    }
}

private fun wantedSide(e: CapsuleItem): Dp = when (e.kind) {
    Kind.MEDIA, Kind.NAV, Kind.OTHER -> 58.dp
    Kind.CALL, Kind.TIMER, Kind.STOPWATCH, Kind.RECORDING -> 50.dp
    else -> 44.dp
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
            val r = size.height * 0.42f
            val cx = if (left) size.width + r - w * 1.2f else -r + w * 1.2f
            drawArc(
                color = Color(0xFF6F7378),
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
private fun Tile(e: CapsuleItem, size: Dp, accent: Color) {
    val box = Modifier.height(size).width(size * 1.25f).clip(RoundedCornerShape(50))
    val img = rememberBitmap(e.icon)
    when (e.kind) {
        Kind.MEDIA ->
            if (img != null) Image(img, null, box, contentScale = ContentScale.Crop) else Box(box.background(accent))
        Kind.OTHER, Kind.PROGRESS ->
            Box(box.background(accent), contentAlignment = Alignment.Center) {
                if (img != null) Image(img, null, Modifier.size(size * 0.86f).clip(RoundedCornerShape(30)),
                    contentScale = ContentScale.Crop)
            }
        else -> Box(box.background(accent), contentAlignment = Alignment.Center) {
            TileGlyph(when (e.kind) {
                Kind.CALL -> Icons.Filled.Call
                Kind.TIMER, Kind.STOPWATCH -> Icons.Filled.Timer
                Kind.ALARM -> Icons.Filled.Alarm
                Kind.NAV -> Icons.Filled.Navigation
                Kind.RECORDING -> Icons.Filled.FiberManualRecord
                Kind.CHARGING -> Icons.Filled.BatteryChargingFull
                else -> Icons.Filled.Download
            })
        }
    }
}

@Composable
private fun TileGlyph(icon: ImageVector) = Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))

@Composable
private fun RightSide(e: CapsuleItem, accent: Color) {
    when {
        e.chronoBase > 0 -> {
            val now = ticking()
            val ms = if (e.countDown) e.chronoBase - now else now - e.chronoBase
            Label(fmtClock(ms), if (e.kind == Kind.CALL) Color(0xFF6DD58C) else Color.White)
        }
        e.kind == Kind.PROGRESS && e.progress >= 0 -> Label("${e.progress}%", Color.White)
        e.kind == Kind.CHARGING -> Label(e.title, Color(0xFF6DD58C))
        e.kind == Kind.MEDIA -> FadingText(e.title)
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

private fun fmtClock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@Composable
private fun Label(text: String, color: Color) =
    Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)

/** Name or song, fading out at the right edge (no "…"). */
@Composable
private fun FadingText(text: String) {
    Text(
        text, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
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

/** Music card that drops out of the capsule. */
@Composable
private fun MediaCard(e: CapsuleItem, accent: Color) {
    val img = rememberBitmap(e.icon)
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val t = e.media?.transportControls
    val shape = RoundedCornerShape(32.dp)
    Column(
        Modifier
            .padding(top = 8.dp)
            .width(340.dp)
            .clip(shape)
            .background(cs.surfaceContainerHigh)
            // a soft wash of the song's color across the top, like the Material You media player
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.30f), Color.Transparent)))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(cs.secondaryContainer)) {
                if (img != null) Image(img, null, Modifier.size(64.dp), contentScale = ContentScale.Crop)
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(e.title, color = cs.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(e.text.ifBlank { e.appName }, color = cs.onSurfaceVariant, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            // app chip: tap to open the app
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(cs.secondaryContainer)
                    .combinedClickable(onClick = { CapsuleService.cardKey.value = null; open(ctx, e) })
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) { Text("Open", color = cs.onSecondaryContainer, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
        SongProgress(e, accent)
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardButton(Icons.Filled.SkipPrevious, 52.dp, CircleShape, cs.secondaryContainer, cs.onSecondaryContainer) { t?.skipToPrevious() }
            // play/pause morphs between a circle (paused) and a rounded square (playing)
            val corner by androidx.compose.animation.core.animateDpAsState(
                if (e.playing) 22.dp else 36.dp, spring(dampingRatio = 0.6f, stiffness = 400f), label = "playShape")
            CardButton(if (e.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, 72.dp,
                RoundedCornerShape(corner), cs.primary, cs.onPrimary) { togglePlay(e) }
            CardButton(Icons.Filled.SkipNext, 52.dp, CircleShape, cs.secondaryContainer, cs.onSecondaryContainer) { t?.skipToNext() }
        }
    }
}

/** Where the song is, as a thick rounded Material bar (updates twice a second). */
@Composable
private fun SongProgress(e: CapsuleItem, accent: Color) {
    val c = e.media ?: return
    val dur = c.metadata?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
    if (dur <= 0) return
    var frac by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(c, e.playing) {
        while (true) {
            val st = c.playbackState
            if (st != null) {
                val pos = if (st.state == android.media.session.PlaybackState.STATE_PLAYING)
                    st.position + ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
                else st.position
                frac = (pos.toFloat() / dur).coerceIn(0f, 1f)
            }
            delay(500)
        }
    }
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp).height(8.dp)
        .clip(RoundedCornerShape(50)).background(cs.surfaceContainerHighest)) {
        Box(Modifier.fillMaxWidth(frac).height(8.dp).clip(RoundedCornerShape(50)).background(cs.primary))
    }
}

@Composable
private fun CardButton(icon: ImageVector, size: Dp, shape: androidx.compose.ui.graphics.Shape, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(shape).background(bg)
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.45f)) }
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
