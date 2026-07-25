package com.converter.mapper

import com.converter.model.*
import com.converter.mapper.antlr.*
import org.antlr.v4.runtime.*
import kotlin.math.roundToInt

class RmefToJasperMapper {

    fun twipsToPoints(twips: Int): Int {
        return (twips / 20.0).roundToInt()
    }

    fun mapFieldExpression(rawFormulaForm: String): String {
        val clean = rawFormulaForm.trim()
        if (clean.isBlank()) return ""
        if (clean.startsWith("\$F{")) return clean
        if (clean.startsWith("{") && clean.endsWith("}")) {
            val inner = clean.substring(1, clean.length - 1).replace(".", "_")
            return "\$F{$inner}"
        }
        val normalized = clean.replace(".", "_")
        return "\$F{$normalized}"
    }

    fun translateFormula(crystalFormula: String): String {
        val trimmed = crystalFormula.trim()
        if (trimmed.isBlank()) return ""

        // If it's a simple field reference like {orders.total}, map directly without ANTLR
        if (trimmed.startsWith("{") && trimmed.endsWith("}") && trimmed.count { it == '{' } == 1) {
            return mapFieldExpression(trimmed)
        }

        // Only invoke ANTLR if the expression contains logic keywords or operators
        if (trimmed.contains("if", ignoreCase = true) || 
            trimmed.contains("then", ignoreCase = true) || 
            trimmed.contains(">") || trimmed.contains("<") || trimmed.contains("=")) {
            return try {
                val lexer = CrystalFormulaLexer(CharStreams.fromString(trimmed))
                lexer.removeErrorListeners() // Suppress stderr noise on non-formula tokens
                val tokens = CommonTokenStream(lexer)
                val parser = CrystalFormulaParser(tokens)
                parser.removeErrorListeners()
                val tree = parser.formula()
                
                val visitor = FormulaTranslationVisitor()
                visitor.visit(tree) ?: mapFieldExpression(trimmed)
            } catch (e: Exception) {
                mapFieldExpression(trimmed)
            }
        }

        return mapFieldExpression(trimmed)
    }

    fun mapReportLayout(report: RmefReport): RmefReport {
        val mappedSections = report.sections.map { section ->
            val mappedElements = section.elements.map { element ->
                element.copy(
                    bounds = Bounds(
                        leftTwips = twipsToPoints(element.bounds.leftTwips),
                        topTwips = twipsToPoints(element.bounds.topTwips),
                        widthTwips = twipsToPoints(element.bounds.widthTwips),
                        heightTwips = twipsToPoints(element.bounds.heightTwips)
                    ),
                    expression = element.expression?.let { translateFormula(it) }
                )
            }
            section.copy(
                heightInTwips = twipsToPoints(section.heightInTwips),
                elements = mappedElements
            )
        }

        return report.copy(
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

class FormulaTranslationVisitor : CrystalFormulaBaseVisitor<String>() {

    override fun visitFormula(ctx: CrystalFormulaParser.FormulaContext): String {
        return visit(ctx.expr()) ?: ""
    }

    override fun visitIfElseExpr(ctx: CrystalFormulaParser.IfElseExprContext): String {
        val cond = visit(ctx.condition) ?: ""
        val trueB = visit(ctx.trueBranch) ?: ""
        val falseB = visit(ctx.falseBranch) ?: ""
        return "($cond ? $trueB : $falseB)"
    }

    override fun visitBinaryExpr(ctx: CrystalFormulaParser.BinaryExprContext): String {
        val left = visit(ctx.left) ?: ""
        val right = visit(ctx.right) ?: ""
        val op = when (ctx.op.text) {
            "=" -> "=="
            "<>" -> "!="
            else -> ctx.op.text
        }
        return "$left $op $right"
    }

    override fun visitFieldRef(ctx: CrystalFormulaParser.FieldRefContext): String {
        val rawName = ctx.text.removeSurrounding("{", "}")
        val normalized = rawName.replace(".", "_")
        return "\$F{$normalized}"
    }

    override fun visitStringLiteral(ctx: CrystalFormulaParser.StringLiteralContext): String {
        return ctx.text
    }

    override fun visitNumberLiteral(ctx: CrystalFormulaParser.NumberLiteralContext): String {
        return ctx.text
    }

    override fun visitParenExpr(ctx: CrystalFormulaParser.ParenExprContext): String {
        return "(" + (visit(ctx.expr()) ?: "") + ")"
    }
}
