package com.bitdroid.capsule

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Decorative playback indicator, not a measurement of audio amplitude. */
@Composable
internal fun NothingWave(playing: Boolean, modifier: Modifier = Modifier) {
    val phase = if (playing) {
        val t = rememberInfiniteTransition(label = "dot wave")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "phase")
        v
    } else 0f
    Canvas(modifier.semantics { contentDescription = if (playing) "Playing" else "Paused" }) {
        val step = minOf(size.width / 7f, size.height / 7f)
        for (i in 0 until 7) {
            val count = if (playing) 1 + (3f * (1f + kotlin.math.sin(phase * 6.283f + i * 1.15f))).toInt().coerceIn(0, 6) else 1
            for (j in 0 until count) drawCircle(Color.White, step * .32f,
                Offset(size.width / 2 + (i - 3) * step, size.height / 2 + (j - (count - 1) / 2f) * step))
        }
    }
}

private val digits = mapOf(
    '0' to "111 101 101 101 111", '1' to "010 110 010 010 111",
    '2' to "111 001 111 100 111", '3' to "111 001 111 001 111",
    '4' to "101 101 111 001 001", '5' to "111 100 111 001 111",
    '6' to "111 100 111 101 111", '7' to "111 001 010 010 010",
    '8' to "111 101 111 101 111", '9' to "111 101 111 001 111",
    ':' to "0 1 0 1 0"
)
@Composable
internal fun NothingDigits(value: String, modifier: Modifier = Modifier) {
    Canvas(modifier.semantics { contentDescription = value }) {
        val glyphs = value.mapNotNull { digits[it]?.split(' ') }
        val columns = glyphs.sumOf { it.first().length + 1 } - 1
        if (columns <= 0) return@Canvas
        val step = minOf(size.width / columns, size.height / 5)
        var x = (size.width - columns * step) / 2
        val y = (size.height - 5 * step) / 2
        glyphs.forEach { glyph ->
            glyph.forEachIndexed { row, bits ->
                bits.forEachIndexed { col, bit ->
                    if (bit == '1') drawCircle(Color.White, step * .37f,
                        Offset(x + (col + .5f) * step, y + (row + .5f) * step))
                }
            }
            x += (glyph.first().length + 1) * step
        }
    }
}

@Composable
private fun NothingButton(icon: ImageVector, label: String, filled: Boolean = false, enabled: Boolean = true,
    fill: Color = Color.White, background: Color = Color(0xFF212121), onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape)
        .background(if (filled) fill else background)
        .clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (filled) Color.Black else Color.White.copy(alpha = if (enabled) 1f else .35f),
            modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun NothingPlayer(
    art: ImageBitmap?, title: String, artist: String, playing: Boolean,
    positionMs: Long, durationMs: Long, deviceName: String, liked: Boolean, likeSupported: Boolean,
    onSeek: (Long) -> Unit, onPrev: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit,
    onLike: () -> Unit, onOutput: () -> Unit, onOpen: () -> Unit, onTouch: () -> Unit,
    style: PlayerStyle = PlayerStyle.NOTHING, accent: Color = Color.White
) {
    val pixel = style == PlayerStyle.PIXEL
    val glass = style == PlayerStyle.GLASS
    val primary = if (pixel) Color(0xFFC2D7FF) else Color.White
    val secondary = if (pixel) Color(0xFFB9C5D9) else Color(0xFFAAAAAA)
    val controlBg = if (pixel) Color(0xFF35445D) else if (glass) Color.White.copy(alpha = .17f) else Color(0xFF212121)
    val cardArt = if (glass) art else null
    val cardAccent = if (pixel) Color(0xFF4A6593) else accent
    SamsungCard(cardArt, cardAccent, nothing = style == PlayerStyle.NOTHING) {
        Column {
            Text(if (pixel) "Media controls" else if (glass) deviceName else "NOW PLAYING",
                color = secondary, fontSize = if (pixel) 13.sp else 10.sp, letterSpacing = if (pixel) 0.sp else 2.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onOpen)) {
                Box(Modifier.size(if (pixel || glass) 64.dp else 46.dp).clip(RoundedCornerShape(if (pixel) 18.dp else 9.dp)).background(Color(0xFF222222)),
                    contentAlignment = Alignment.Center) {
                    if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
                }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (pixel || glass) 18.sp else 16.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist, color = secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (style == PlayerStyle.NOTHING) NothingWave(playing, Modifier.size(30.dp, 24.dp))
            }
            val canSeek = durationMs > 0
            var drag by remember(title, durationMs) { mutableStateOf<Float?>(null) }
            val current = if (canSeek) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            Slider(value = drag ?: current, enabled = canSeek,
                onValueChange = { drag = it; onTouch() },
                onValueChangeFinished = { drag?.let { onSeek((it * durationMs).toLong()) }; drag = null },
                colors = SliderDefaults.colors(thumbColor = primary, activeTrackColor = primary,
                    inactiveTrackColor = Color(0xFF383838)), modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(samsungTime(drag?.let { (it * durationMs).toLong() } ?: positionMs), color = Color(0xFFAAAAAA), fontSize = 11.sp)
                if (canSeek) Text(samsungTime(durationMs), color = Color(0xFFAAAAAA), fontSize = 11.sp)
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                NothingButton(if (liked) Icons.Filled.Check else Icons.Filled.Add, if (liked) "Liked" else "Like", enabled = likeSupported, background = controlBg) { onTouch(); onLike() }
                NothingButton(Icons.Filled.SkipPrevious, "Previous", background = controlBg) { onTouch(); onPrev() }
                NothingButton(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", filled = true, fill = primary) { onTouch(); onToggle() }
                NothingButton(Icons.Filled.SkipNext, "Next", background = controlBg) { onTouch(); onNext() }
                NothingButton(Icons.Filled.SpeakerGroup, "Audio output", background = controlBg) { onTouch(); onOutput() }
            }
            Text(deviceName, color = Color(0xFFAAAAAA), fontSize = 11.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp).clickable { onOutput() })
        }
    }
}
