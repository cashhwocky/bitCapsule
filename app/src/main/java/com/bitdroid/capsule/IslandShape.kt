package com.bitdroid.capsule

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The shell is independent of the activity indicators and expanded player preset. */
internal fun islandShell(look: Prefs.Look, activityHeight: Dp): Shape = when (look.islandShape) {
    IslandShape.MATCH -> if (look.capsuleStyle == CapsuleStyle.PIXEL)
        RoundedCornerShape(activityHeight * 0.36f) else RoundedCornerShape(50)
    IslandShape.PILL, IslandShape.RING, IslandShape.SPLIT, IslandShape.OUTLINE, IslandShape.COMPACT -> RoundedCornerShape(50)
    IslandShape.ROUNDED -> RoundedCornerShape(activityHeight * 0.38f)
    IslandShape.SOFT -> RoundedCornerShape(activityHeight * 0.24f)
    IslandShape.BOXY -> RoundedCornerShape(activityHeight * 0.11f)
    IslandShape.NOTCH -> RoundedCornerShape(
        topStart = 0.dp, topEnd = 0.dp,
        bottomStart = activityHeight * 0.42f, bottomEnd = activityHeight * 0.42f,
    )
}

internal fun islandColor(look: Prefs.Look): Color =
    if (!look.isNotch && look.capsuleStyle == CapsuleStyle.PIXEL) Color(0xFF171B22) else Color.Black

/** Same fixed width for the idle and active notch; obeys the existing icon-avoidance budget. */
internal fun notchWidth(geo: Geo, look: Prefs.Look): Dp =
    (geo.sideMax * 2f + geo.gap + if (look.avoidStatusBar) 4f else 6f).dp
