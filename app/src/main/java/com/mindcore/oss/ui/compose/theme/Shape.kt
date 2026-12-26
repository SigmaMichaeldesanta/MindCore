package com.mindcore.oss.ui.compose.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object MindCoreShapeTokens {
    val ExtraSmall = RoundedCornerShape(4.dp)
    val Chip = RoundedCornerShape(8.dp)
    val Small = RoundedCornerShape(12.dp)
    val Box = RoundedCornerShape(16.dp)
    val Field = RoundedCornerShape(16.dp)
    val CarouselCard = RoundedCornerShape(16.dp)
    val Fab = RoundedCornerShape(16.dp)
    val Card = RoundedCornerShape(20.dp)
    val SectionContainer = RoundedCornerShape(28.dp)
    val Dialog = RoundedCornerShape(28.dp)
    val Pill = CircleShape
}

val MindCoreShapes = Shapes(
    extraSmall = MindCoreShapeTokens.Chip,
    small = MindCoreShapeTokens.Small,
    medium = MindCoreShapeTokens.Box,
    large = MindCoreShapeTokens.Card,
    extraLarge = MindCoreShapeTokens.SectionContainer
)
