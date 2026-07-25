package com.converter.model

import kotlinx.serialization.Serializable

@Serializable
data class Bounds(
    val leftTwips: Int,
    val topTwips: Int,
    val widthTwips: Int,
    val heightTwips: Int
)

@Serializable
data class FontSettings(
    val name: String = "Arial",
    val sizePt: Float = 10.0f,
    val isBold: Boolean = false,
    val isItalic: Boolean = false
)

@Serializable
enum class ElementType {
    STATIC_TEXT,
    FIELD_EXPRESSION,
    SUBREPORT,
    LINE,
    BOX,
    IMAGE
}

@Serializable
data class ParameterLink(
    val parentField: String,
    val childParameter: String
)

@Serializable
data class RmefElement(
    val id: String,
    val type: ElementType,
    val bounds: Bounds,
    val text: String? = null,                // Used by STATIC_TEXT
    val expression: String? = null,          // Used by FIELD_EXPRESSION or FORMULA
    val font: FontSettings? = null,
    val alignment: String? = "LEFT",
    val printWhenExpression: String? = null, // Conditional visibility
    
    // Subreport-specific fields
    val subreportName: String? = null,
    val parameterLinks: List<ParameterLink> = emptyList(),
    val childReport: RmefReport? = null     // Recursive nested subreport schema
)
