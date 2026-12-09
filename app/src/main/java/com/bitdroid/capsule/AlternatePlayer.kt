package com.bitdroid.capsule

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun AlternatePlayer(style: PlayerStyle, art: ImageBitmap?, title: String, artist: String,
    playing: Boolean, position: Long, duration: Long, accent: Color, device: String,
    liked: Boolean, likeSupported: Boolean, seek: (Long) -> Unit,
    prev: () -> Unit, toggle: () -> Unit, next: () -> Unit, like: () -> Unit,
    output: () -> Unit, open: () -> Unit, touch: () -> Unit) {
    val pink = if (accent == Color.Black) Color(0xFFF284C6) else accent
    val frac = if (duration > 0) (position.toFloat()/duration).coerceIn(0f,1f) else 0f
    val play = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow
    val surface = RoundedCornerShape(if (style == PlayerStyle.STRIP) 20.dp else 28.dp)
    Column(Modifier.width(samsungCardWidth()).clip(surface).background(Color(0xFF13141A))
        .border(1.dp, Color.White.copy(alpha = .10f), surface).padding(if (style == PlayerStyle.STRIP) 12.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (style) {
            PlayerStyle.VINYL -> {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(142.dp).background(Color(0xFF08090B), CircleShape).border(1.dp, Color(0xFF34343A), CircleShape), contentAlignment = Alignment.Center) {
                        listOf(126,112,98,84).forEach { groove -> Box(Modifier.size(groove.dp).border(1.dp, Color(0xFF25262B), CircleShape)) }
                        AlternateArt(art, Modifier.size(77.dp), CircleShape, pink, open)
                        Box(Modifier.size(10.dp).background(Color(0xFF111116), CircleShape))
                    }
                }
                Column(Modifier.fillMaxWidth().clickable(onClick = open), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist, color = Color(0xFFB3B4C0), fontSize = 13.sp, maxLines = 1)
                }
                AlternateSeek(frac, duration, pink, seek, touch)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    AlternateButton(Icons.Filled.SkipPrevious, "Previous", 44.dp, Color.Transparent, Color.White) { touch(); prev() }
                    AlternateButton(play, "Play or pause", 64.dp, pink, Color.Black) { touch(); toggle() }
                    AlternateButton(Icons.Filled.SkipNext, "Next", 44.dp, Color.Transparent, Color.White) { touch(); next() }
                }
            }
            PlayerStyle.POSTER -> {
                Box(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(18.dp))) {
                    AlternateArt(art, Modifier.matchParentSize(), RoundedCornerShape(18.dp), pink, open)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .88f)))))
                    Column(Modifier.align(Alignment.BottomStart).padding(14.dp).clickable(onClick = open)) {
                        Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = Color.White.copy(alpha = .76f), fontSize = 13.sp, maxLines = 1)
                    }
                    AlternateButton(play, "Play or pause", 48.dp, Color.White, Color.Black, Modifier.align(Alignment.TopEnd).padding(8.dp)) { touch(); toggle() }
                }
                AlternateSeek(frac, duration, pink, seek, touch)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    AlternateButton(Icons.Filled.SkipPrevious, "Previous", 40.dp, Color(0xFF282A35), Color.White) { touch(); prev() }
                    Text(samsungTime(position.coerceAtLeast(0L)) + " / " + samsungTime(duration.coerceAtLeast(0L)), color = Color(0xFFB3B4C0), fontSize = 12.sp)
                    AlternateButton(Icons.Filled.SkipNext, "Next", 40.dp, Color(0xFF282A35), Color.White) { touch(); next() }
                }
            }
            PlayerStyle.DECK -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AlternateArt(art, Modifier.size(62.dp), RoundedCornerShape(6.dp), pink, open)
                    Column(Modifier.weight(1f).clickable(onClick = open)) {
                        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = Color(0xFFB3B4C0), fontSize = 12.sp, maxLines = 1)
                    }
                }
                Column(Modifier.fillMaxWidth().background(Color(0xFF080F13), RoundedCornerShape(8.dp)).padding(12.dp)) {
                    Text(samsungTime(position.coerceAtLeast(0L)), color = Color(0xFF91E7C6), fontSize = 27.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    AlternateSeek(frac, duration, Color(0xFF91E7C6), seek, touch)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Triple(Icons.Filled.SkipPrevious,"Previous",prev), Triple(play,"Play or pause",toggle), Triple(Icons.Filled.SkipNext,"Next",next)).forEach { (icon,label,action) ->
                        Box(Modifier.weight(1f).height(47.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF30333B)).clickable { touch(); action() }, contentAlignment = Alignment.Center) { Icon(icon,label,tint=Color.White) }
                    }
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlternateArt(art, Modifier.size(44.dp), RoundedCornerShape(10.dp), pink, open)
                    Column(Modifier.weight(1f).clickable(onClick = open)) {
                        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = Color(0xFFB3B4C0), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    AlternateButton(Icons.Filled.SkipPrevious, "Previous", 32.dp, Color.Transparent, Color.White) { touch(); prev() }
                    AlternateButton(play, "Play or pause", 42.dp, pink, Color.Black) { touch(); toggle() }
                    AlternateButton(Icons.Filled.SkipNext, "Next", 32.dp, Color.Transparent, Color.White) { touch(); next() }
                }
                AlternateSeek(frac, duration, pink, seek, touch)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(device, color = Color(0xFFB3B4C0), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).clickable { touch(); output() })
            if (likeSupported) AlternateButton(if (liked) Icons.Filled.Check else Icons.Filled.Add, "Like", 36.dp, Color.Transparent, Color.White) { touch(); like() }
            AlternateButton(Icons.Filled.SpeakerGroup, "Audio output", 36.dp, Color.Transparent, Color.White) { touch(); output() }
        }
    }
}

@Composable
private fun AlternateArt(art: ImageBitmap?, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape, accent: Color, open: () -> Unit) {
    Box(modifier.clip(shape).background(accent.copy(alpha = .35f)).clickable(onClick = open), contentAlignment = Alignment.Center) {
        if (art != null) Image(art, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Filled.MusicNote, null, tint = Color.White)
    }
}
@Composable
private fun AlternateButton(icon: ImageVector, description: String, size: Dp, bg: Color, fg: Color, modifier: Modifier = Modifier, click: () -> Unit) {
    Box(modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = click), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = fg, modifier = Modifier.size(if (size > 48.dp) 32.dp else 22.dp))
    }
}
@Composable
private fun AlternateSeek(fraction: Float, duration: Long, accent: Color, seek: (Long) -> Unit, touch: () -> Unit) {
    Slider(value = fraction, onValueChange = { touch(); seek((it * duration).toLong()) }, enabled = duration > 0,
        modifier = Modifier.fillMaxWidth().height(32.dp),
        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color.White.copy(alpha = .15f)))
}
