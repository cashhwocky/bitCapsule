package com.bitdroid.capsule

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** iOS-inspired expanded island: black, artwork, scrubber and bare transport glyphs. */
@Composable
internal fun IosPlayer(
    art: ImageBitmap?, title: String, artist: String, playing: Boolean,
    positionMs: Long, durationMs: Long, deviceName: String,
    onSeek: (Long) -> Unit, onPrev: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit,
    onOutput: () -> Unit, onOpen: () -> Unit, onTouch: () -> Unit,
    liked: Boolean, likeSupported: Boolean, onLike: () -> Unit,
) {
    val muted = Color(0xFF8E8E93)
    SamsungCard(null, Color.White, ios = true) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(58.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF242426)),
                        contentAlignment = Alignment.Center) {
                        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(Icons.Filled.MusicNote, null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
                        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IosControl(Icons.Filled.SpeakerGroup, "Audio output: " + deviceName, 23) { onTouch(); onOutput() }
            }
            val seekable = durationMs > 0
            var drag by remember(title, durationMs) { mutableStateOf<Float?>(null) }
            val fraction = if (seekable) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            val elapsed = drag?.let { (it * durationMs).toLong() } ?: positionMs
            Slider(value = drag ?: fraction, enabled = seekable,
                onValueChange = { drag = it; onTouch() },
                onValueChangeFinished = { drag?.let { onSeek((it * durationMs).toLong()) }; drag = null },
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp).height(36.dp),
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFFD1D1D6), inactiveTrackColor = Color(0xFF353538)))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(samsungTime(elapsed), color = muted, fontSize = 11.sp)
                if (seekable) Text("-" + samsungTime(durationMs - elapsed), color = muted, fontSize = 11.sp)
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly) {
                IosControl(Icons.Filled.FastRewind, "Previous track", 32) { onTouch(); onPrev() }
                IosControl(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (playing) "Pause" else "Play", 42) { onTouch(); onToggle() }
                IosControl(Icons.Filled.FastForward, "Next track", 32) { onTouch(); onNext() }
            }
            if (likeSupported) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IosControl(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        if (liked) "Unlike" else "Like", 20) { onTouch(); onLike() }
                }
            }
        }
    }
}
@Composable
private fun IosControl(icon: ImageVector, description: String, glyph: Int, action: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = action), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(glyph.dp))
    }
}
