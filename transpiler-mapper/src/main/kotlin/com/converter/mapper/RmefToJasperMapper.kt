package com.converter.mapper

import com.converter.model.*
import kotlin.math.roundToInt

class RmefToJasperMapper {

    fun twipsToPoints(twips: Int): Int = (twips / 20.0).roundToInt()
    
    fun normalizeIdentifier(raw: String): String = raw.replace(Regex("[^a-zA-Z0-9_]"), "_")

    fun mapFieldExpression(rawFormulaForm: String): String {
        val clean = rawFormulaForm.trim()
        if (clean.isBlank()) return ""
        if (clean.startsWith("\$F{") || clean.startsWith("\$V{")) return clean
        if (clean.startsWith("{") && clean.endsWith("}")) {
            val inner = clean.substring(1, clean.length - 1).removePrefix("@").removePrefix("?")
            return "\$F{${normalizeIdentifier(inner)}}"
        }
        return "\$F{${normalizeIdentifier(clean)}}"
    }

    fun parseEmbeddedTextExpression(rawText: String): String {
        if (rawText.contains("PageNumber", ignoreCase = true)) return "\"Page \" + \$V{PAGE_NUMBER} + \" of \" + \$V{PAGE_COUNT}"

        val fieldRegex = Regex("\\{([^}]+)\\}")
        val matches = fieldRegex.findAll(rawText).toList()

        if (matches.isEmpty()) return "\"$rawText\""

        val parts = mutableListOf<String>()
        var lastIndex = 0

        for (match in matches) {
            val staticPart = rawText.substring(lastIndex, match.range.first)
            if (staticPart.isNotEmpty()) parts.add("\"$staticPart\"")
            
            val rawFieldName = match.groupValues[1].removePrefix("@").removePrefix("?")
            parts.add("\$F{${normalizeIdentifier(rawFieldName)}}")
            lastIndex = match.range.last + 1
        }
        if (lastIndex < rawText.length) {
            val remaining = rawText.substring(lastIndex)
            if (remaining.isNotEmpty()) parts.add("\"$remaining\"")
        }
        return parts.joinToString(" + ")
    }

    fun mapReportLayout(report: RmefReport): RmefReport {
        val mappedSections = report.sections.map { section ->
            val mappedElements = section.elements.map { element ->
                val textVal = element.text
                val (finalType, finalExpr, finalText) = if (element.type == ElementType.STATIC_TEXT && textVal != null && (textVal.contains("{") || textVal.contains("PageNumber"))) {
                    Triple(ElementType.FIELD_EXPRESSION, parseEmbeddedTextExpression(textVal), null)
                } else {
                    Triple(element.type, element.expression?.let { mapFieldExpression(it) }, element.text)
                }

                // Recursively map the subreport so it gets scaled from Twips to Points!
                val mappedChild = element.childReport?.let { mapReportLayout(it) }

                element.copy(
                    type = finalType, 
                    text = finalText, 
                    expression = finalExpr, 
                    subreportName = element.subreportName?.replace(".rpt", "", ignoreCase = true),
                    bounds = Bounds(
                        leftTwips = twipsToPoints(element.bounds.leftTwips), 
                        topTwips = twipsToPoints(element.bounds.topTwips), 
                        widthTwips = twipsToPoints(element.bounds.widthTwips), 
                        heightTwips = twipsToPoints(element.bounds.heightTwips)
                    ),
                    childReport = mappedChild
                )
            }
            section.copy(heightInTwips = twipsToPoints(section.heightInTwips), elements = mappedElements)
        }
        return report.copy(
            reportName = report.reportName.replace(".rpt", "", ignoreCase = true),
            pageSetup = report.pageSetup.copy(
                widthInTwips = twipsToPoints(report.pageSetup.widthInTwips), 
                heightInTwips = twipsToPoints(report.pageSetup.heightInTwips), 
                margins = Margins(
                    topTwips = twipsToPoints(report.pageSetup.margins.topTwips), 
                    bottomTwips = twipsToPoints(report.pageSetup.margins.bottomTwips), 
                    leftTwips = twipsToPoints(report.pageSetup.margins.leftTwips), 
                    rightTwips = twipsToPoints(report.pageSetup.margins.rightTwips)
                )
            ),
            sections = mappedSections
        )
    }
}
