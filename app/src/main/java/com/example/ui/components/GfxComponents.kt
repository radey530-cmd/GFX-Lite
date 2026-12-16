package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AppConfig
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.gfxString

@Composable
fun GfxBorderedIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    content: @Composable () -> Unit
) {
    val taggedModifier = if (testTag != null) modifier.testTag(testTag) else modifier
    Surface(
        onClick = onClick,
        modifier = taggedModifier.size(48.dp),
        shape = RoundedCornerShape(GfxRadii.SegmentedChip),
        color = GfxColors.SurfacePrimary,
        border = BorderStroke(1.dp, GfxColors.BorderSubtle)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
fun GfxBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "nav_back_button"
) {
    GfxBorderedIconButton(
        onClick = onClick,
        contentDescription = gfxString(R.string.nav_back),
        modifier = modifier,
        testTag = testTag
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = gfxString(R.string.nav_back),
            tint = GfxColors.TextPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun GfxSurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GfxRadii.Card),
        color = GfxColors.SurfacePrimary,
        border = BorderStroke(1.dp, GfxColors.BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun GfxTopBar(
    onToggleLanguage: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenCapabilities: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentLanguage = LocalAppLanguage.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_gfx_logo),
                contentDescription = AppConfig.APP_NAME,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = AppConfig.APP_NAME,
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = GfxColors.TextPrimary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(GfxRadii.Pill),
                color = GfxColors.SurfacePrimary,
                border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(GfxRadii.Pill))
                    .clickable(role = Role.Button, onClick = onToggleLanguage)
                    .testTag("language_toggle_button")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (currentLanguage == AppLanguage.ARABIC) {
                            gfxString(R.string.lang_switch_en)
                        } else {
                            gfxString(R.string.lang_switch_ar)
                        },
                        style = GfxTextStyles.Helper,
                        color = GfxColors.AccentSky,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            IconButton(
                onClick = onOpenPermissions,
                modifier = Modifier.testTag("nav_permissions_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Security,
                    contentDescription = gfxString(R.string.nav_permissions),
                    tint = GfxColors.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onOpenCapabilities,
                modifier = Modifier.testTag("nav_capabilities_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Memory,
                    contentDescription = gfxString(R.string.nav_capabilities),
                    tint = GfxColors.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onOpenAbout,
                modifier = Modifier.testTag("nav_about_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = gfxString(R.string.nav_about),
                    tint = GfxColors.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
