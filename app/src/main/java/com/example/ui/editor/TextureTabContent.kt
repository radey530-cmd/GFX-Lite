package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AppConfig
import com.example.domain.model.GameSettings
import com.example.domain.model.TextureLevel
import com.example.domain.model.TexturePreset
import com.example.ui.home.textureLevelLabel
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.gfxString

@Composable
fun TextureTabContent(
    settings: GameSettings,
    onPresetSelected: (TexturePreset) -> Unit,
    onLevelSelected: (Int) -> Unit,
    onSharpDistanceChanged: (Boolean) -> Unit,
    onSharpPixelsChanged: (Boolean) -> Unit,
    onRestartGameClick: () -> Unit,
    onRestoreOriginal: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activePreset = settings.resolveTexturePreset()
    val currentLevel = TextureLevel.fromLevel(settings.textureLevel)
    val language = LocalAppLanguage.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Tiny label "إعداد سريع"
            Text(
                text = gfxString(R.string.texture_quick_preset),
                style = GfxTextStyles.Helper,
                fontSize = 11.sp,
                color = GfxColors.TextSecondary
            )

            // Segmented control: RTL order: مخصص | مكعبات كاملة | ريترو | ناعم
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(GfxRadii.Segmented),
                color = GfxColors.SurfacePrimary,
                border = BorderStroke(1.dp, GfxColors.BorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val orderedPresets = listOf(
                        TexturePreset.CUSTOM to R.string.texture_preset_custom,
                        TexturePreset.FULL_BLOCKS to R.string.texture_preset_full_blocks,
                        TexturePreset.RETRO to R.string.texture_preset_retro,
                        TexturePreset.SOFT to R.string.texture_preset_soft
                    )
                    orderedPresets.forEach { (preset, labelRes) ->
                        val isSelected = activePreset == preset
                        val bg = if (isSelected) GfxColors.AccentSky else Color.Transparent
                        val fg = if (isSelected) GfxColors.OnAccentDark else GfxColors.TextSecondary
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(GfxRadii.SegmentedChip))
                                .background(bg)
                                .clickable(role = Role.Tab) { onPresetSelected(preset) }
                                .testTag("preset_chip_${preset.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = gfxString(labelRes),
                                style = GfxTextStyles.CardTitle,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Title row: "تفاصيل الخامة" + current level name in accent
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = gfxString(R.string.texture_details_title),
                    style = GfxTextStyles.SectionTitle,
                    color = GfxColors.TextPrimary
                )
                Text(
                    text = textureLevelLabel(currentLevel),
                    style = GfxTextStyles.SectionTitle,
                    color = GfxColors.AccentSky
                )
            }

            // 5-stop LTR slider + 28dp Canvas swatches underneath
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                GfxSteppedSlider(
                    selectedIndex = settings.textureLevel,
                    stepCount = 5,
                    onStepSelected = onLevelSelected,
                    testTag = "texture_level_slider"
                )

                // Stops always aligned LTR under the LTR slider stops (0..4)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextureLevel.entries.forEach { entry ->
                            val isSelected = settings.textureLevel == entry.level
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) { onLevelSelected(entry.level) }
                                    .padding(vertical = 4.dp)
                                    .testTag("texture_stop_${entry.level}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (entry == TextureLevel.MAX && AppConfig.FEATURE_TOKENS) {
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = Color.Transparent,
                                        border = BorderStroke(1.dp, GfxColors.PremiumGold)
                                    ) {
                                        Text(
                                            text = gfxString(R.string.texture_badge_premium),
                                            style = GfxTextStyles.MicroBadge,
                                            color = GfxColors.PremiumGold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    TextureLevelSwatch(
                                        level = entry.level,
                                        selected = isSelected
                                    )
                                    Text(
                                        text = textureLevelLabel(entry),
                                        style = GfxTextStyles.Helper,
                                        fontSize = 11.sp,
                                        color = if (isSelected) GfxColors.TextPrimary else GfxColors.TextSecondary,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Two toggle cards side by side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GfxToggleCard(
                    title = gfxString(R.string.texture_sharp_distance_title),
                    description = gfxString(R.string.texture_sharp_distance_desc),
                    checked = settings.sharpDistance,
                    onCheckedChange = onSharpDistanceChanged,
                    modifier = Modifier.weight(1f),
                    testTag = "toggle_sharp_distance"
                )
                GfxToggleCard(
                    title = gfxString(R.string.texture_sharp_pixels_title),
                    description = gfxString(R.string.texture_sharp_pixels_desc),
                    checked = settings.sharpPixels,
                    onCheckedChange = onSharpPixelsChanged,
                    modifier = Modifier.weight(1f),
                    testTag = "toggle_sharp_pixels"
                )
            }

            // Info lines
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = GfxColors.AccentSky,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = gfxString(R.string.texture_info_restart),
                        style = GfxTextStyles.Helper,
                        color = GfxColors.TextSecondary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    TextButton(
                        onClick = onRestartGameClick,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("texture_restart_game_button")
                    ) {
                        Text(
                            text = gfxString(R.string.texture_action_restart_game),
                            style = GfxTextStyles.Helper,
                            color = GfxColors.AccentSky,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lightbulb,
                        contentDescription = null,
                        tint = GfxColors.AccentSky,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = gfxString(R.string.texture_info_lowest_gfx),
                        style = GfxTextStyles.Helper,
                        color = GfxColors.TextSecondary
                    )
                }

                if (AppConfig.FEATURE_TOKENS) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = GfxColors.PremiumGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = gfxString(R.string.texture_info_tokens),
                            style = GfxTextStyles.Helper,
                            color = GfxColors.TextSecondary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Bottom actions: Save + Restore Original
        EditorBottomButtonsRow(
            primaryLabel = gfxString(R.string.texture_btn_save),
            secondaryLabel = gfxString(R.string.texture_btn_restore),
            isArabic = language == AppLanguage.ARABIC,
            onPrimaryClick = onSave,
            onSecondaryClick = onRestoreOriginal,
            primaryTestTag = "texture_save_button",
            secondaryTestTag = "texture_restore_button"
        )
    }
}

@Composable
fun EditorBottomButtonsRow(
    primaryLabel: String,
    secondaryLabel: String,
    isArabic: Boolean,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    primaryTestTag: String,
    secondaryTestTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isArabic) {
            PrimarySaveButton(
                label = primaryLabel,
                onClick = onPrimaryClick,
                modifier = Modifier.weight(1f),
                testTag = primaryTestTag
            )
            SecondaryResetButton(
                label = secondaryLabel,
                onClick = onSecondaryClick,
                testTag = secondaryTestTag
            )
        } else {
            SecondaryResetButton(
                label = secondaryLabel,
                onClick = onSecondaryClick,
                testTag = secondaryTestTag
            )
            PrimarySaveButton(
                label = primaryLabel,
                onClick = onPrimaryClick,
                modifier = Modifier.weight(1f),
                testTag = primaryTestTag
            )
        }
    }
}

@Composable
private fun PrimarySaveButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .height(56.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(GfxRadii.Button),
        colors = ButtonDefaults.buttonColors(
            containerColor = GfxColors.AccentSky,
            contentColor = GfxColors.OnAccentDark
        )
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
    }
}

@Composable
private fun SecondaryResetButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .height(56.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(GfxRadii.Button),
        border = BorderStroke(1.dp, GfxColors.BorderSubtle),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = GfxColors.SurfacePrimary,
            contentColor = GfxColors.TextPrimary
        )
    ) {
        Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            maxLines = 1
        )
    }
}
