package com.example.ui.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.rememberAnimationsEnabled
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import kotlin.math.roundToInt

@Composable
fun GfxSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null
) {
    val animEnabled = rememberAnimationsEnabled()
    val duration = if (animEnabled) 200 else 0

    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> GfxColors.SwitchOffTrack.copy(alpha = 0.5f)
            checked -> GfxColors.AccentSky
            else -> GfxColors.SwitchOffTrack
        },
        animationSpec = tween(durationMillis = duration),
        label = "switch_track"
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled -> GfxColors.TextDisabled
            checked -> GfxColors.SwitchOnThumb
            else -> GfxColors.TextSecondary
        },
        animationSpec = tween(durationMillis = duration),
        label = "switch_thumb"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 4.dp,
        animationSpec = tween(durationMillis = duration),
        label = "switch_offset"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(width = 52.dp, height = 32.dp)
            .clip(RoundedCornerShape(GfxRadii.Pill))
            .background(trackColor)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .semantics {
                if (contentDescription != null) {
                    stateDescription = contentDescription
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                .size(24.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

@Composable
fun GfxSteppedSlider(
    selectedIndex: Int,
    stepCount: Int,
    onStepSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    require(stepCount >= 2) { "stepCount must be at least 2" }
    val clampedIndex = selectedIndex.coerceIn(0, stepCount - 1)
    val animEnabled = rememberAnimationsEnabled()

    val targetFraction = clampedIndex.toFloat() / (stepCount - 1).toFloat()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (animEnabled) {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        } else {
            snap()
        },
        label = "slider_thumb_fraction"
    )

    var widthPx by remember { mutableFloatStateOf(0f) }

    // Sliders are ALWAYS LTR (value grows left to right) even in RTL UI
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val baseModifier = if (testTag != null) modifier.testTag(testTag) else modifier
        Box(
            modifier = baseModifier
                .fillMaxWidth()
                .height(48.dp)
                .onSizeChanged { widthPx = it.width.toFloat() }
                .pointerInput(stepCount) {
                    detectTapGestures { offset ->
                        val w = widthPx
                        if (w > 0f) {
                            val pad = 16.dp.toPx()
                            val usable = (w - pad * 2f).coerceAtLeast(1f)
                            val f = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                            val idx = (f * (stepCount - 1)).roundToInt().coerceIn(0, stepCount - 1)
                            onStepSelected(idx)
                        }
                    }
                }
                .pointerInput(stepCount) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val w = widthPx
                        if (w > 0f) {
                            val pad = 16.dp.toPx()
                            val usable = (w - pad * 2f).coerceAtLeast(1f)
                            val f = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                            val idx = (f * (stepCount - 1)).roundToInt().coerceIn(0, stepCount - 1)
                            onStepSelected(idx)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                val pad = 16.dp.toPx()
                val usableWidth = (size.width - pad * 2f).coerceAtLeast(1f)
                val centerY = size.height / 2f
                val trackHeight = 4.dp.toPx()
                val trackRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                // Base inactive track
                drawRoundRect(
                    color = GfxColors.SliderTrackOff,
                    topLeft = Offset(pad, centerY - trackHeight / 2f),
                    size = Size(usableWidth, trackHeight),
                    cornerRadius = trackRadius
                )

                // Filled accent track
                val thumbX = pad + usableWidth * animatedFraction
                if (thumbX > pad) {
                    drawRoundRect(
                        color = GfxColors.AccentSky,
                        topLeft = Offset(pad, centerY - trackHeight / 2f),
                        size = Size((thumbX - pad).coerceAtLeast(0f), trackHeight),
                        cornerRadius = trackRadius
                    )
                }

                // 8dp rounded-square stops along track
                val stopSize = 8.dp.toPx()
                val stopRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                for (i in 0 until stepCount) {
                    val stopFraction = i.toFloat() / (stepCount - 1).toFloat()
                    val stopX = pad + usableWidth * stopFraction
                    val stopColor = if (i <= clampedIndex) {
                        GfxColors.AccentSky
                    } else {
                        GfxColors.SliderStopUpcoming
                    }
                    drawRoundRect(
                        color = stopColor,
                        topLeft = Offset(stopX - stopSize / 2f, centerY - stopSize / 2f),
                        size = Size(stopSize, stopSize),
                        cornerRadius = stopRadius
                    )
                }

                // 28dp rounded-square thumb #E8F7FF with accent glow ring
                val thumbSize = 28.dp.toPx()
                val thumbCorner = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                val glowSize = 36.dp.toPx()
                val glowCorner = CornerRadius(11.dp.toPx(), 11.dp.toPx())

                drawRoundRect(
                    color = GfxColors.AccentGlow,
                    topLeft = Offset(thumbX - glowSize / 2f, centerY - glowSize / 2f),
                    size = Size(glowSize, glowSize),
                    cornerRadius = glowCorner
                )
                drawRoundRect(
                    color = GfxColors.SliderThumb,
                    topLeft = Offset(thumbX - thumbSize / 2f, centerY - thumbSize / 2f),
                    size = Size(thumbSize, thumbSize),
                    cornerRadius = thumbCorner
                )
                drawRoundRect(
                    color = GfxColors.AccentSky.copy(alpha = 0.65f),
                    topLeft = Offset(thumbX - thumbSize / 2f, centerY - thumbSize / 2f),
                    size = Size(thumbSize, thumbSize),
                    cornerRadius = thumbCorner,
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
        }
    }
}

@Composable
fun TextureLevelSwatch(
    level: Int,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    // Grid density reflects block size growth: 1px -> 2 -> 4 -> 8 -> 12
    val gridCells = when (level) {
        0 -> 7
        1 -> 5
        2 -> 4
        3 -> 3
        else -> 2
    }
    val borderColor = if (selected) GfxColors.AccentSky else GfxColors.BorderSubtle

    Canvas(
        modifier = modifier
            .size(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(7.dp)
            )
    ) {
        val cellW = size.width / gridCells
        val cellH = size.height / gridCells
        for (row in 0 until gridCells) {
            for (col in 0 until gridCells) {
                val pattern = (row * 3 + col * 5 + level) % 4
                val cellColor = if (selected) {
                    when (pattern) {
                        0 -> Color(0xFFE8F7FF)
                        1 -> Color(0xFF7DD3FC)
                        2 -> Color(0xFF38BDF8)
                        else -> Color(0xFF0EA5E9)
                    }
                } else {
                    when (pattern) {
                        0 -> Color(0xFF8593A6)
                        1 -> Color(0xFF4A5666)
                        2 -> Color(0xFF2A3441)
                        else -> Color(0xFF1B2635)
                    }
                }
                drawRect(
                    color = cellColor,
                    topLeft = Offset(col * cellW, row * cellH),
                    size = Size(cellW + 0.5f, cellH + 0.5f)
                )
            }
        }
    }
}

@Composable
fun GfxToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val borderColor = if (checked) {
        GfxColors.AccentSky.copy(alpha = 0.45f)
    } else {
        GfxColors.BorderSubtle
    }
    val taggedModifier = if (testTag != null) modifier.testTag(testTag) else modifier

    Surface(
        modifier = taggedModifier
            .clip(RoundedCornerShape(GfxRadii.Card))
            .clickable(role = Role.Switch, onClick = { onCheckedChange(!checked) }),
        shape = RoundedCornerShape(GfxRadii.Card),
        color = GfxColors.SurfacePrimary,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = GfxTextStyles.CardTitle,
                    color = GfxColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                GfxSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    contentDescription = title
                )
            }
            Text(
                text = description,
                style = GfxTextStyles.Helper,
                fontSize = 12.sp,
                color = GfxColors.TextSecondary
            )
        }
    }
}
