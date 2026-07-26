package com.converter.extractor

import com.converter.model.*
import com.crystaldecisions.sdk.occa.report.application.ReportClientDocument
import com.crystaldecisions.sdk.occa.report.application.ISubreportClientDocument
import com.crystaldecisions.sdk.occa.report.application.ReportDefController
import com.crystaldecisions.sdk.occa.report.application.DataDefController
import com.crystaldecisions.sdk.occa.report.definition.*
import com.crystaldecisions.sdk.occa.report.data.*
import com.crystaldecisions.sdk.occa.report.document.PaperOrientation
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import java.io.File

class CrystalExtractor {

    private val jsonFormatter = Json { prettyPrint = true }

    fun extractFromFile(rptFilePath: String): RmefReport {
        val clientDoc = ReportClientDocument()
        clientDoc.open(rptFilePath, 0)
        try {
            return parseMainDocument(clientDoc, File(rptFilePath).nameWithoutExtension)
        } finally {
            clientDoc.close()
        }
    }

    fun parseMainDocument(clientDoc: ReportClientDocument, reportName: String): RmefReport {
        val printOptions = clientDoc.printOutputController.printOptions
        val pageMargins = printOptions.pageMargins
        val pageSetup = PageSetup(
            widthInTwips = printOptions.contentWidth,
            heightInTwips = printOptions.contentHeight,
            margins = Margins(topTwips = pageMargins.top, bottomTwips = pageMargins.bottom, leftTwips = pageMargins.left, rightTwips = pageMargins.right),
            orientation = if (printOptions.paperOrientation == PaperOrientation.landscape) Orientation.LANDSCAPE else Orientation.PORTRAIT
        )
        return parseReportContent(clientDoc.reportDefController, clientDoc.dataDefController, clientDoc, reportName, pageSetup)
    }

    fun parseSubreportDocument(subDoc: ISubreportClientDocument, mainClientDoc: ReportClientDocument, reportName: String): RmefReport {
        return parseReportContent(subDoc.reportDefController, subDoc.dataDefController, mainClientDoc, reportName, PageSetup())
    }

    private fun parseReportContent(reportDefController: ReportDefController, dataDefController: DataDefController, mainClientDoc: ReportClientDocument, reportName: String, pageSetup: PageSetup): RmefReport {
        val dataSourceDef = extractDataSource(dataDefController)
        val formulas = extractFormulas(dataDefController)
        val sections = mutableListOf<RmefSection>()
        val areas = reportDefController.reportDefinition.areas

        for (i in 0 until areas.size) {
            val area = areas[i] as IArea
            val areaSections = area.sections
            for (j in 0 until areaSections.size) {
                sections.add(parseSection(reportDefController, areaSections[j] as ISection, area.kind, mainClientDoc))
            }
        }
        return RmefReport(reportName = reportName, pageSetup = pageSetup, dataSource = dataSourceDef, formulas = formulas, sections = sections)
    }

    private fun extractDataSource(dataDefController: DataDefController): DataSourceDefinition {
        val parameters = mutableListOf<DatabaseParameter>()
        val fields = mutableListOf<ReportField>()
        
        val paramFields = dataDefController.dataDefinition.parameterFields
        for (i in 0 until paramFields.size) {
            val param = paramFields[i] as IParameterField
            val defaultVal = try { if (param.defaultValues != null && param.defaultValues.size > 0) param.defaultValues[0].toString() else null } catch (e: Exception) { null }
            parameters.add(DatabaseParameter(name = param.name, dataType = param.type.toString(), defaultValue = defaultVal, isMultiValue = try { param.allowMultiValue } catch (e: Exception) { false }, isRange = try { param.valueRangeKind != ParameterValueRangeKind.discrete } catch(e:Exception){false}))
        }

        val dbFields = dataDefController.dataDefinition.resultFields
        for (i in 0 until dbFields.size) {
            val field = dbFields[i] as IField
            fields.add(ReportField(formulaName = field.formulaForm, dbName = field.name, dataType = field.type.toString()))
        }
        return DataSourceDefinition(rawQuery = "", parameters = parameters, fields = fields)
    }

    private fun extractFormulas(dataDefController: DataDefController): List<FormulaDefinition> {
        val formulaList = mutableListOf<FormulaDefinition>()
        val formulaFields = dataDefController.dataDefinition.formulaFields
        for (i in 0 until formulaFields.size) {
            val formula = formulaFields[i] as IFormulaField
            formulaList.add(FormulaDefinition(name = formula.name, syntax = "CRYSTAL", rawText = formula.text ?: ""))
        }
        return formulaList
    }

    private fun parseSection(reportDefController: ReportDefController, section: ISection, areaKind: AreaSectionKind, mainClientDoc: ReportClientDocument): RmefSection {
        val elements = mutableListOf<RmefElement>()
        val reportObjects = section.reportObjects
        for (k in 0 until reportObjects.size) {
            val parsedElement = parseReportObject(reportObjects[k] as IReportObject, mainClientDoc)
            if (parsedElement != null) elements.add(parsedElement)
        }

        val mappedSectionType = when (areaKind) {
            AreaSectionKind.reportHeader -> SectionType.REPORT_HEADER
            AreaSectionKind.pageHeader -> SectionType.PAGE_HEADER
            AreaSectionKind.groupHeader -> SectionType.GROUP_HEADER
            AreaSectionKind.detail -> SectionType.DETAIL
            AreaSectionKind.groupFooter -> SectionType.GROUP_FOOTER
            AreaSectionKind.pageFooter -> SectionType.PAGE_FOOTER
            AreaSectionKind.reportFooter -> SectionType.REPORT_FOOTER
            else -> SectionType.DETAIL
        }
        return RmefSection(name = section.name, type = mappedSectionType, heightInTwips = section.height, isSuppressed = try { section.format.enableSuppress } catch (e: Exception) { false }, elements = elements)
    }

    private fun parseReportObject(obj: IReportObject, mainClientDoc: ReportClientDocument): RmefElement? {
        val bounds = Bounds(leftTwips = obj.left, topTwips = obj.top, widthTwips = obj.width, heightTwips = obj.height)

        return when (obj) {
            is ITextObject -> {
                val font = try { obj.fontColor?.font } catch (e: Exception) { null }
                RmefElement(id = obj.name, type = ElementType.STATIC_TEXT, bounds = bounds, text = obj.text, font = FontSettings(name = font?.name ?: "Arial", sizePt = font?.size?.toFloat() ?: 8.0f, isBold = font?.isBold ?: false, isItalic = font?.isItalic ?: false))
            }
            is IFieldObject -> {
                val font = try { obj.fontColor?.font } catch (e: Exception) { null }
                var rawExpression = ""
                
                try {
                    // Extract ds.name (dbName) directly to match Producer's field declarations exactly
                    val ds = obj.dataSource as? com.crystaldecisions.sdk.occa.report.data.IField
                    rawExpression = ds?.name ?: ds?.formulaForm ?: ""
                } catch(e: Exception) {}

                if (rawExpression.isBlank()) rawExpression = try { obj.dataSourceName ?: "" } catch(e: Exception) { "" }
                if (rawExpression.isBlank()) rawExpression = obj.name ?: ""

                // Ensure it gets wrapped in braces so the Mapper recognizes it as a Field
                val finalExpr = if (rawExpression.startsWith("{")) rawExpression else "{$rawExpression}"

                RmefElement(id = obj.name, type = ElementType.FIELD_EXPRESSION, bounds = bounds, expression = finalExpr, font = FontSettings(name = font?.name ?: "Arial", sizePt = font?.size?.toFloat() ?: 8.0f, isBold = font?.isBold ?: false, isItalic = font?.isItalic ?: false))
            }
            is ISubreportObject -> {
                val subreportName = obj.subreportName
                val childDoc = mainClientDoc.subreportController.getSubreport(subreportName)
                val links = mutableListOf<ParameterLink>()
                val subLinks = mainClientDoc.subreportController.getSubreportLinks(subreportName)
                for (l in 0 until subLinks.size) {
                    val link = subLinks[l] as ISubreportLink
                    links.add(ParameterLink(parentField = try { link.mainReportFieldName ?: "" } catch (e: Exception) { "" }, childParameter = try { link.subreportFieldName ?: "" } catch (e: Exception) { "" }))
                }
                RmefElement(id = obj.name, type = ElementType.SUBREPORT, bounds = bounds, subreportName = subreportName, parameterLinks = links, childReport = parseSubreportDocument(childDoc, mainClientDoc, subreportName))
            }
            is ILineObject -> RmefElement(id = obj.name, type = ElementType.LINE, bounds = bounds)
            is IBoxObject -> RmefElement(id = obj.name, type = ElementType.BOX, bounds = bounds)
            else -> null
        }
    }

    fun saveReportToJsonFile(report: RmefReport, outputFile: File) {
        outputFile.writeText(jsonFormatter.encodeToString(report))
    }
}
