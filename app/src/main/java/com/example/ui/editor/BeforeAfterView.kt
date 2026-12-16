package com.example.ui.editor

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.gfxString
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun BeforeAfterView(
    activeTab: EditorTab,
    textureLevel: Int,
    sharpPixels: Boolean,
    sharpDistance: Boolean,
    resolutionPercent: Int,
    modifier: Modifier = Modifier
) {
    val isLightMode = activeTab == EditorTab.LIGHT_MODE
    val safeZoneLabel = gfxString(R.string.editor_hud_safe_zone)

    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Generate procedural Canvas scene when tab or locale HUD text changes
    LaunchedEffect(isLightMode, safeZoneLabel) {
        val scene = if (isLightMode) {
            PreviewSceneGenerator.renderLightSceneBitmap(safeZoneLabel)
        } else {
            PreviewSceneGenerator.renderTextureSceneBitmap()
        }
        originalBitmap = scene
    }

    // Recompute processed Bitmap fallback (for API <33 or initial frame) off main thread, debounced < 50ms
    LaunchedEffect(
        originalBitmap,
        isLightMode,
        textureLevel,
        sharpPixels,
        sharpDistance,
        resolutionPercent
    ) {
        val src = originalBitmap ?: return@LaunchedEffect
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            delay(20L)
            processedBitmap = PreviewSceneGenerator.processBitmapFallback(
                source = src,
                isLightMode = isLightMode,
                textureLevel = textureLevel,
                sharpPixels = sharpPixels,
                sharpDistance = sharpDistance,
                resolutionPercent = resolutionPercent
            )
        } else {
            processedBitmap = src
        }
    }

    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var isHoldingOriginal by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val handleDesc = gfxString(R.string.editor_preview_handle_cd)
    val beforeLabel = gfxString(R.string.editor_preview_before)
    val afterLabel = gfxString(R.string.editor_preview_after)
    val holdLabel = gfxString(R.string.editor_preview_hold)
    val disclaimerLabel = gfxString(R.string.editor_preview_disclaimer)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Keep physical left=Before, right=After regardless of RTL/LTR
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true)
                    .clip(RoundedCornerShape(GfxRadii.Card))
                    .border(1.dp, GfxColors.BorderSubtle, RoundedCornerShape(GfxRadii.Card))
                    .background(GfxColors.SurfacePrimary)
                    .onSizeChanged { containerSize = it }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                isHoldingOriginal = true
                                tryAwaitRelease()
                                isHoldingOriginal = false
                            }
                        )
                    }
                    .semantics { contentDescription = handleDesc }
                    .testTag("before_after_preview")
            ) {
                val origImg = remember(originalBitmap) { originalBitmap?.asImageBitmap() }
                val procImg = remember(processedBitmap) { processedBitmap?.asImageBitmap() }

                // Base layer: BEFORE (100% original)
                if (origImg != null) {
                    Image(
                        bitmap = origImg,
                        contentDescription = beforeLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Right layer: AFTER (clipped to right of splitFraction; hidden while holding long-press)
                if (!isHoldingOriginal) {
                    val rightSource = procImg ?: origImg
                    if (rightSource != null) {
                        val rightClipShape = remember(splitFraction) {
                            GenericShape { size, _ ->
                                val x = size.width * splitFraction
                                moveTo(x, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width, size.height)
                                lineTo(x, size.height)
                                close()
                            }
                        }

                        val shaderModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            containerSize.width > 0 &&
                            containerSize.height > 0
                        ) {
                            val agsl = remember(
                                containerSize,
                                isLightMode,
                                textureLevel,
                                sharpPixels,
                                sharpDistance,
                                resolutionPercent
                            ) {
                                PreviewSceneGenerator.createAgslPreviewShader(
                                    width = containerSize.width.toFloat(),
                                    height = containerSize.height.toFloat(),
                                    isLightMode = isLightMode,
                                    textureLevel = textureLevel,
                                    sharpPixels = sharpPixels,
                                    sharpDistance = sharpDistance,
                                    resolutionPercent = resolutionPercent
                                )
                            }
                            Modifier.graphicsLayer {
                                renderEffect = RenderEffect
                                    .createRuntimeShaderEffect(agsl, "content")
                                    .asComposeRenderEffect()
                            }
                        } else {
                            Modifier
                        }

                        Image(
                            bitmap = rightSource,
                            contentDescription = afterLabel,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(rightClipShape)
                                .then(shaderModifier)
                        )
                    }
                }

                // Top-left "قبل" pill and Top-right "بعد" pill
                PreviewPill(
                    text = beforeLabel,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                )
                if (!isHoldingOriginal) {
                    PreviewPill(
                        text = afterLabel,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    )
                }

                // Bottom-end hold-to-preview hint pill
                Surface(
                    shape = RoundedCornerShape(GfxRadii.Pill),
                    color = GfxColors.SurfaceStatsPill.copy(alpha = 0.86f),
                    border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = holdLabel,
                            style = GfxTextStyles.Helper,
                            fontSize = 11.sp,
                            color = GfxColors.TextPrimary
                        )
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = GfxColors.TextPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Vertical 2dp white divider & draggable 56dp white circle handle
                if (!isHoldingOriginal && containerSize.width > 0) {
                    val density = LocalDensity.current
                    val dividerXPx = (containerSize.width * splitFraction).roundToInt()
                    val dividerWidthPx = with(density) { 2.dp.roundToPx() }
                    val handleSizePx = with(density) { 56.dp.roundToPx() }

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(dividerXPx - dividerWidthPx / 2, 0) }
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(Color.White)
                    )

                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset {
                                IntOffset(dividerXPx - handleSizePx / 2, 0)
                            }
                            .size(56.dp)
                            .pointerInput(containerSize.width) {
                                detectHorizontalDragGestures { change, dragAmount ->
                                    change.consume()
                                    val w = containerSize.width.toFloat().coerceAtLeast(1f)
                                    splitFraction = (splitFraction + dragAmount / w).coerceIn(0.08f, 0.92f)
                                }
                            }
                            .testTag("before_after_handle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CompareArrows,
                                contentDescription = handleDesc,
                                tint = GfxColors.OnAccentDark,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = disclaimerLabel,
            style = GfxTextStyles.Helper,
            fontSize = 10.sp,
            color = GfxColors.TextSecondary
        )
    }
}

@Composable
private fun PreviewPill(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GfxRadii.Pill),
        color = GfxColors.SurfaceStatsPill.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, GfxColors.BorderSubtle)
    ) {
        Text(
            text = text,
            style = GfxTextStyles.Helper,
            fontSize = 11.sp,
            color = GfxColors.TextPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
