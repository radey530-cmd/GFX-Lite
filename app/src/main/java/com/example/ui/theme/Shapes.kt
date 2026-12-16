package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object GfxRadii {
    val OuterContainer = 28.dp
    val Card = 20.dp
    val HeroCard = 24.dp
    val StatsPill = 24.dp
    val Segmented = 20.dp
    val SegmentedChip = 16.dp
    val Button = 20.dp
    val Pill = 999.dp
}

val GfxShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(GfxRadii.SegmentedChip),
    medium = RoundedCornerShape(GfxRadii.Card),
    large = RoundedCornerShape(GfxRadii.HeroCard),
    extraLarge = RoundedCornerShape(GfxRadii.OuterContainer)
)
