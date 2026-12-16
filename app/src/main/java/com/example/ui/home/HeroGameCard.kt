package com.example.ui.home

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import com.example.R
import com.example.core.NumberFormatter
import com.example.domain.model.InstalledGame
import com.example.domain.model.TexturePreset
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.gfxString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PaletteGradientColors(
    val primary: Color,
    val secondary: Color,
    val darkBase: Color
)

@Composable
fun HeroGameCard(
    game: InstalledGame,
    selected: Boolean,
    onSelect: () -> Unit,
    onRemoveCustom: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val language = LocalAppLanguage.current
    val paletteColors by produceState(
        initialValue = PaletteGradientColors(
            primary = Color(0xFF1D4E78),
            secondary = Color(0xFF0E2944),
            darkBase = GfxColors.SurfacePrimary
        ),
        key1 = game.packageName,
        key2 = game.iconBitmap
    ) {
        value = extractPaletteColors(game.iconBitmap)
    }

    val borderColor by animateColorAsState(
        targetValue = if (selected) GfxColors.AccentSky else GfxColors.BorderSubtle,
        animationSpec = tween(200),
        label = "hero_card_border"
    )

    val presetLabel = when (game.settings.resolveTexturePreset()) {
        TexturePreset.SOFT -> gfxString(R.string.texture_preset_soft)
        TexturePreset.RETRO -> gfxString(R.string.texture_preset_retro)
        TexturePreset.FULL_BLOCKS -> gfxString(R.string.texture_preset_full_blocks)
        TexturePreset.CUSTOM -> gfxString(R.string.texture_preset_custom)
    }

    val modeChipText = "${gfxString(R.string.home_mode_prefix)} | $presetLabel"
    val playTimeText = NumberFormatter.formatPlayTime(game.playTimeMs, language)
    val iconImage = remember(game.iconBitmap) { game.iconBitmap?.asImageBitmap() }

    Box(
        modifier = modifier
            .size(width = 245.dp, height = 155.dp)
            .drawBehind {
                if (selected) {
                    drawRoundRect(
                        color = GfxColors.AccentGlow,
                        cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx()),
                        style = Stroke(width = 6.dp.toPx())
                    )
                }
            }
            .clip(RoundedCornerShape(GfxRadii.HeroCard))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(GfxRadii.HeroCard)
            )
            .clickable(role = Role.Button, onClick = onSelect)
            .semantics {
                contentDescription = "${game.displayName}, $modeChipText, $playTimeText"
            }
            .testTag("hero_game_card_${game.packageName}")
    ) {
        // Blurred-look Palette gradient background derived from the app's icon
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        paletteColors.primary.copy(alpha = 0.72f),
                        paletteColors.secondary.copy(alpha = 0.85f),
                        paletteColors.darkBase
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        paletteColors.primary.copy(alpha = 0.55f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.42f),
                    radius = size.width * 0.65f
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.5f, size.height * 0.42f)
            )
            // Bottom legibility gradient scrim
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xB8070B12)
                    ),
                    startY = size.height * 0.35f,
                    endY = size.height
                )
            )
        }

        // Centered large game icon from PackageManager
        if (iconImage != null) {
            Image(
                bitmap = iconImage,
                contentDescription = game.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
        }

        // Top-start mode chip + optional remove icon for user-added games
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(GfxRadii.Pill),
                color = GfxColors.SurfaceStatsPill.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, GfxColors.BorderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_four_squares),
                        contentDescription = null,
                        tint = GfxColors.AccentSky,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = modeChipText,
                        style = GfxTextStyles.Helper,
                        fontSize = 11.sp,
                        color = GfxColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (onRemoveCustom != null) {
                Surface(
                    onClick = onRemoveCustom,
                    shape = CircleShape,
                    color = GfxColors.SurfaceStatsPill.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = gfxString(R.string.home_remove_game_cd, game.displayName),
                            tint = GfxColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Bottom row: game name + play time at start, check badge at end when selected
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = game.displayName,
                    style = GfxTextStyles.HeroGameTitle,
                    color = GfxColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = playTimeText,
                    style = GfxTextStyles.Helper,
                    color = GfxColors.TextPrimary.copy(alpha = 0.82f),
                    maxLines = 1
                )
            }

            if (selected) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(GfxColors.AccentSky),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = gfxString(R.string.home_selected_game_cd),
                        tint = GfxColors.OnAccentDark,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AddGameHeroCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .size(width = 140.dp, height = 155.dp)
            .testTag("home_add_game_card"),
        shape = RoundedCornerShape(GfxRadii.HeroCard),
        color = GfxColors.SurfacePrimary.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, GfxColors.BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(GfxColors.SurfaceSecondary)
                    .border(1.dp, GfxColors.BorderSubtle, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = GfxColors.AccentSky,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = gfxString(R.string.home_add_game),
                style = GfxTextStyles.CardTitle,
                color = GfxColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = gfxString(R.string.home_add_game_sub),
                style = GfxTextStyles.Helper,
                fontSize = 11.sp,
                color = GfxColors.TextSecondary,
                maxLines = 1
            )
        }
    }
}

private suspend fun extractPaletteColors(bitmap: Bitmap?): PaletteGradientColors =
    withContext(Dispatchers.Default) {
        if (bitmap == null) {
            return@withContext PaletteGradientColors(
                primary = Color(0xFF1D4E78),
                secondary = Color(0xFF0E2944),
                darkBase = GfxColors.SurfacePrimary
            )
        }
        val palette = runCatching { Palette.from(bitmap).generate() }.getOrNull()
        val primaryInt = palette?.vibrantSwatch?.rgb
            ?: palette?.dominantSwatch?.rgb
            ?: 0xFF1D4E78.toInt()
        val secondaryInt = palette?.darkVibrantSwatch?.rgb
            ?: palette?.darkMutedSwatch?.rgb
            ?: 0xFF0E2944.toInt()
        PaletteGradientColors(
            primary = Color(primaryInt),
            secondary = Color(secondaryInt),
            darkBase = GfxColors.BgPrimary
        )
    }
