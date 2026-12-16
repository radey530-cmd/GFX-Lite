package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val IbmPlexSansArabicFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Bold)
)

val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

object GfxTextStyles {
    val HeroGameTitle = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        color = GfxColors.TextPrimary
    )

    val SectionTitle = TextStyle(
        fontFamily = IbmPlexSansArabicFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = GfxColors.TextPrimary
    )

    val CardTitle = TextStyle(
        fontFamily = IbmPlexSansArabicFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = GfxColors.TextPrimary
    )

    val Helper = TextStyle(
        fontFamily = IbmPlexSansArabicFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = GfxColors.TextSecondary
    )

    val StatsValue = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        color = GfxColors.TextPrimary
    )

    val StatsLabelArabic = TextStyle(
        fontFamily = IbmPlexSansArabicFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        color = GfxColors.TextSecondary
    )

    val StatsLabelLatin = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.5.sp,
        color = GfxColors.TextSecondary
    )

    val MicroBadge = TextStyle(
        fontFamily = SpaceGroteskFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.8.sp
    )
}

val GfxTypography = Typography(
    titleLarge = GfxTextStyles.HeroGameTitle,
    titleMedium = GfxTextStyles.SectionTitle,
    titleSmall = GfxTextStyles.CardTitle,
    bodyLarge = TextStyle(
        fontFamily = IbmPlexSansArabicFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = GfxColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = IbmPlexSansArabicFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = GfxColors.TextPrimary
    ),
    bodySmall = GfxTextStyles.Helper,
    labelLarge = TextStyle(
        fontFamily = IbmPlexSansArabicFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = IbmPlexSansArabicFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = GfxTextStyles.StatsLabelArabic
)
