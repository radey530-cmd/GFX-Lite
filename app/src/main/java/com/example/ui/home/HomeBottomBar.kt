package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.InstalledGame
import com.example.domain.model.TextureLevel
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.gfxString
import java.util.Locale

@Composable
fun HomeBottomBar(
    telemetry: DeviceTelemetry,
    selectedGame: InstalledGame?,
    isWideLayout: Boolean,
    onPerformanceClick: () -> Unit,
    onOpenEditor: () -> Unit,
    onLaunchGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val language = LocalAppLanguage.current
    val levelLabel = textureLevelLabel(
        TextureLevel.fromLevel(selectedGame?.settings?.textureLevel ?: 1)
    )
    val textureButtonText = gfxString(R.string.home_texture_button, levelLabel)
    val playButtonText = selectedGame?.displayName ?: gfxString(R.string.home_no_game_selected)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(GfxRadii.StatsPill),
        color = GfxColors.SurfaceStatsPill,
        border = BorderStroke(1.dp, GfxColors.BorderSubtle)
    ) {
        if (isWideLayout) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (language == AppLanguage.ARABIC) {
                    // RTL screenshot order: Play + Texture on right (start), stats on left (end)
                    ActionButtonsRow(
                        textureButtonText = textureButtonText,
                        playButtonText = playButtonText,
                        hasGame = selectedGame != null,
                        onOpenEditor = onOpenEditor,
                        onLaunchGame = onLaunchGame
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    StatsCellsRow(
                        telemetry = telemetry,
                        onPerformanceClick = onPerformanceClick,
                        modifier = Modifier.weight(2.2f, fill = false)
                    )
                } else {
                    StatsCellsRow(
                        telemetry = telemetry,
                        onPerformanceClick = onPerformanceClick,
                        modifier = Modifier.weight(2.2f, fill = false)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    ActionButtonsRow(
                        textureButtonText = textureButtonText,
                        playButtonText = playButtonText,
                        hasGame = selectedGame != null,
                        onOpenEditor = onOpenEditor,
                        onLaunchGame = onLaunchGame
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatsCellsRow(
                    telemetry = telemetry,
                    onPerformanceClick = onPerformanceClick,
                    modifier = Modifier.fillMaxWidth()
                )
                ActionButtonsRow(
                    textureButtonText = textureButtonText,
                    playButtonText = playButtonText,
                    hasGame = selectedGame != null,
                    onOpenEditor = onOpenEditor,
                    onLaunchGame = onLaunchGame,
                    modifier = Modifier.fillMaxWidth(),
                    equalWidth = true
                )
            }
        }
    }
}

@Composable
private fun StatsCellsRow(
    telemetry: DeviceTelemetry,
    onPerformanceClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val batteryValue = telemetry.batteryPercent?.let { "$it%" } ?: "—"
    val perfValue = telemetry.performanceIndexPercent?.let { "$it%" } ?: "—"
    val pingValue = telemetry.dnsPingMs?.let {
        String.format(Locale.US, "%.1f ms", it)
    } ?: "—"
    val cpuValue = telemetry.cpuFreqGhz?.let {
        String.format(Locale.US, "%.2f GHz", it)
    } ?: "—"
    val tempValue = telemetry.batteryTempCelsius?.let {
        String.format(Locale.US, "%.1f°C", it)
    } ?: "—"

    // RTL order: البطارية | الأداء | PING DNS | CPU | الحرارة
    Row(
        modifier = modifier.height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatCell(
            label = gfxString(R.string.home_stat_battery),
            value = batteryValue,
            isLatinLabel = LocalAppLanguage.current == AppLanguage.ENGLISH,
            modifier = Modifier.weight(1f, fill = false)
        )
        StatDivider()
        StatCell(
            label = gfxString(R.string.home_stat_performance),
            value = perfValue,
            isLatinLabel = LocalAppLanguage.current == AppLanguage.ENGLISH,
            valueColor = GfxColors.AccentSky,
            onClick = onPerformanceClick,
            modifier = Modifier
                .weight(1f, fill = false)
                .testTag("stat_performance_cell")
        )
        StatDivider()
        StatCell(
            label = gfxString(R.string.home_stat_ping),
            value = pingValue,
            isLatinLabel = true,
            modifier = Modifier.weight(1f, fill = false)
        )
        StatDivider()
        StatCell(
            label = gfxString(R.string.home_stat_cpu),
            value = cpuValue,
            isLatinLabel = true,
            modifier = Modifier.weight(1f, fill = false)
        )
        StatDivider()
        StatCell(
            label = gfxString(R.string.home_stat_temp),
            value = tempValue,
            isLatinLabel = LocalAppLanguage.current == AppLanguage.ENGLISH,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    isLatinLabel: Boolean,
    modifier: Modifier = Modifier,
    valueColor: Color = GfxColors.TextPrimary,
    onClick: (() -> Unit)? = null
) {
    val clickableMod = if (onClick != null) {
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        modifier
    }

    Column(
        modifier = clickableMod
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = if (isLatinLabel) label.uppercase(Locale.US) else label,
            style = if (isLatinLabel) GfxTextStyles.StatsLabelLatin else GfxTextStyles.StatsLabelArabic,
            color = GfxColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = GfxTextStyles.StatsValue,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .padding(vertical = 8.dp)
            .background(GfxColors.BorderSubtle)
    )
}

@Composable
private fun ActionButtonsRow(
    textureButtonText: String,
    playButtonText: String,
    hasGame: Boolean,
    onOpenEditor: () -> Unit,
    onLaunchGame: () -> Unit,
    modifier: Modifier = Modifier,
    equalWidth: Boolean = false
) {
    val language = LocalAppLanguage.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (language == AppLanguage.ARABIC) {
            PlayButton(
                label = playButtonText,
                enabled = hasGame,
                onClick = onLaunchGame,
                modifier = if (equalWidth) Modifier.weight(1f) else Modifier
            )
            TextureEditorButton(
                label = textureButtonText,
                enabled = hasGame,
                onClick = onOpenEditor,
                modifier = if (equalWidth) Modifier.weight(1f) else Modifier
            )
        } else {
            TextureEditorButton(
                label = textureButtonText,
                enabled = hasGame,
                onClick = onOpenEditor,
                modifier = if (equalWidth) Modifier.weight(1f) else Modifier
            )
            PlayButton(
                label = playButtonText,
                enabled = hasGame,
                onClick = onLaunchGame,
                modifier = if (equalWidth) Modifier.weight(1f) else Modifier
            )
        }
    }
}

@Composable
private fun TextureEditorButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(56.dp)
            .testTag("home_open_editor_button"),
        shape = RoundedCornerShape(GfxRadii.Button),
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) GfxColors.AccentSky.copy(alpha = 0.7f) else GfxColors.BorderSubtle
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = GfxColors.SurfacePrimary,
            contentColor = GfxColors.AccentSky,
            disabledContentColor = GfxColors.TextDisabled
        )
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_pixel_cube),
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PlayButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(56.dp)
            .testTag("home_play_game_button"),
        shape = RoundedCornerShape(GfxRadii.Button),
        colors = ButtonDefaults.buttonColors(
            containerColor = GfxColors.AccentSky,
            contentColor = GfxColors.OnAccentDark,
            disabledContainerColor = GfxColors.SwitchOffTrack,
            disabledContentColor = GfxColors.TextDisabled
        )
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun textureLevelLabel(level: TextureLevel): String {
    return when (level) {
        TextureLevel.ORIGINAL -> gfxString(R.string.texture_level_original)
        TextureLevel.LIGHT -> gfxString(R.string.texture_level_light)
        TextureLevel.RETRO -> gfxString(R.string.texture_level_retro)
        TextureLevel.BLOCKS -> gfxString(R.string.texture_level_blocks)
        TextureLevel.MAX -> gfxString(R.string.texture_level_max)
    }
}
