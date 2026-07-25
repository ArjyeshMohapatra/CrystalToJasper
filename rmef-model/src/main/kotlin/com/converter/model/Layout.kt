package com.converter.model

import kotlinx.serialization.Serializable

@Serializable
enum class SectionType {
    REPORT_HEADER,
    PAGE_HEADER,
    GROUP_HEADER,
    DETAIL,
    GROUP_FOOTER,
    PAGE_FOOTER,
    REPORT_FOOTER
}

@Serializable
data class RmefSection(
    val name: String,
    val type: SectionType,
    val heightInTwips: Int,
    val isSuppressed: Boolean = false,
    val suppressExpression: String? = null,
    val elements: List<RmefElement> = emptyList()
)

@Serializable
data class RmefGroup(
    val name: String,
    val groupHeader: RmefSection,
    val groupFooter: RmefSection,
    val groupByField: String
)
