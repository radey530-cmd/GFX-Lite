package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.domain.logic.EditorCalculator
import com.example.domain.logic.RecommendedResolution
import com.example.domain.model.AutoProfile
import com.example.domain.model.GameSettings
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.gfxString

@Composable
fun LightModeTabContent(
    settings: GameSettings,
    recommended: RecommendedResolution,
    supportedFpsOptions: List<Int?>,
    showRecommendedTooltip: Boolean,
    onToggleRecommendedTooltip: () -> Unit,
    onResolutionStepSelected: (Int) -> Unit,
    onFpsSelected: (Int?) -> Unit,
    onAutoProfileSelected: (AutoProfile) -> Unit,
    onResetDefault: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val language = LocalAppLanguage.current
    val stepIndex = EditorCalculator.resolutionToStepIndex(settings.resolutionPercent)
    val recommendedIndex = EditorCalculator.resolutionToStepIndex(recommended.percent)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Auto-profile quick switcher (Battery / Balanced / Performance / Custom)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = gfxString(R.string.editor_profile_label),
                    style = GfxTextStyles.Helper,
                    color = GfxColors.TextSecondary
                )
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val profiles = listOf(
                        AutoProfile.BATTERY to R.string.editor_profile_battery,
                        AutoProfile.BALANCED to R.string.editor_profile_balanced,
                        AutoProfile.PERFORMANCE to R.string.editor_profile_performance,
                        AutoProfile.CUSTOM to R.string.editor_profile_custom
                    )
                    profiles.forEach { (profile, labelRes) ->
                        val selected = settings.autoProfile == profile.name
                        Surface(
                            onClick = { onAutoProfileSelected(profile) },
                            shape = RoundedCornerShape(GfxRadii.Pill),
                            color = if (selected) GfxColors.AccentSky.copy(alpha = 0.16f) else GfxColors.SurfacePrimary,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) GfxColors.AccentSky else GfxColors.BorderSubtle
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("auto_profile_${profile.name.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = gfxString(labelRes),
                                    style = GfxTextStyles.Helper,
                                    color = if (selected) GfxColors.AccentSky else GfxColors.TextSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Title: "دقة اللعبة" + value in accent
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = gfxString(R.string.light_resolution_title),
                    style = GfxTextStyles.SectionTitle,
                    color = GfxColors.TextPrimary
                )
                Text(
                    text = "${settings.resolutionPercent}%",
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = GfxColors.AccentSky
                )
            }

            // 9-stop LTR resolution slider (50%..90% step 5) + "50%"/"90%" + "موصى به" tick
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GfxSteppedSlider(
                    selectedIndex = stepIndex,
                    stepCount = EditorCalculator.RESOLUTION_STEPS.size,
                    onStepSelected = onResolutionStepSelected,
                    testTag = "light_resolution_slider"
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val fraction = recommendedIndex.toFloat() /
                            (EditorCalculator.RESOLUTION_STEPS.size - 1).toFloat()
                        val usable = (maxWidth - 32.dp).coerceAtLeast(1.dp)
                        val tickOffsetX = 16.dp + usable * fraction - 28.dp

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "50%",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 12.sp,
                                color = GfxColors.TextSecondary
                            )
                            Text(
                                text = "90%",
                                fontFamily = SpaceGroteskFamily,
                                fontSize = 12.sp,
                                color = GfxColors.TextSecondary
                            )
                        }

                        Column(
                            modifier = Modifier
                                .offset(x = tickOffsetX)
                                .width(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClick = onToggleRecommendedTooltip)
                                .padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(1.5.dp)
                                    .height(6.dp)
                                    .background(GfxColors.AccentSky)
                            )
                            Text(
                                text = gfxString(R.string.light_recommended),
                                style = GfxTextStyles.Helper,
                                fontSize = 11.sp,
                                color = GfxColors.AccentSky,
                                maxLines = 1
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showRecommendedTooltip) {
                    Surface(
                        shape = RoundedCornerShape(GfxRadii.SegmentedChip),
                        color = GfxColors.SurfaceSecondary,
                        border = BorderStroke(1.dp, GfxColors.AccentSky.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        val reasonDetails = "${recommended.percent}% • RAM ${recommended.ramGb}GB • ${recommended.maxRefreshHz}Hz • Thermal ${recommended.thermalLabel}"
                        Text(
                            text = gfxString(R.string.light_recommended_reason, reasonDetails),
                            style = GfxTextStyles.Helper,
                            color = GfxColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // "حد FPS" segmented control
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = gfxString(R.string.light_fps_limit_title),
                    style = GfxTextStyles.Helper,
                    color = GfxColors.TextSecondary
                )

                Surface(
                    modifier = Modifier
                        .weight(1f)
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
                        supportedFpsOptions.forEach { fpsOption ->
                            val isSelected = settings.fpsLimit == fpsOption
                            val bg = if (isSelected) GfxColors.AccentSky else Color.Transparent
                            val fg = if (isSelected) GfxColors.OnAccentDark else GfxColors.TextPrimary
                            val label = fpsOption?.toString() ?: gfxString(R.string.light_fps_max)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(GfxRadii.SegmentedChip))
                                    .background(bg)
                                    .clickable(role = Role.Tab) { onFpsSelected(fpsOption) }
                                    .testTag("fps_option_${fpsOption ?: "max"}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = if (fpsOption != null) SpaceGroteskFamily else GfxTextStyles.CardTitle.fontFamily,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 14.sp,
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Info lines
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        text = gfxString(R.string.light_info_blur),
                        style = GfxTextStyles.Helper,
                        color = GfxColors.TextSecondary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = GfxColors.AccentSky,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = gfxString(R.string.light_info_restart),
                        style = GfxTextStyles.Helper,
                        color = GfxColors.TextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        EditorBottomButtonsRow(
            primaryLabel = gfxString(R.string.light_btn_save),
            secondaryLabel = gfxString(R.string.light_btn_reset),
            isArabic = language == AppLanguage.ARABIC,
            onPrimaryClick = onSave,
            onSecondaryClick = onResetDefault,
            primaryTestTag = "light_save_button",
            secondaryTestTag = "light_reset_button"
        )
    }
}
