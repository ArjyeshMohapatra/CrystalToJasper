package com.converter.model

import kotlinx.serialization.Serializable

@Serializable
enum class Orientation { PORTRAIT, LANDSCAPE }

@Serializable
data class Margins(
    val topTwips: Int = 720,
    val bottomTwips: Int = 720,
    val leftTwips: Int = 720,
    val rightTwips: Int = 720
)

@Serializable
data class PageSetup(
    val widthInTwips: Int = 12240,
    val heightInTwips: Int = 15840,
    val margins: Margins = Margins(),
    val orientation: Orientation = Orientation.PORTRAIT
)
