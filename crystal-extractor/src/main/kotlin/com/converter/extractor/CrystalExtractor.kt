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

    /**
     * Entry point: Extracts a Crystal Report (.rpt) file from disk into an RmefReport object.
     */
    fun extractFromFile(rptFilePath: String): RmefReport {
        val clientDoc = ReportClientDocument()
        clientDoc.open(rptFilePath, 0)
        
        try {
            return parseMainDocument(clientDoc, File(rptFilePath).nameWithoutExtension)
        } finally {
            clientDoc.close()
        }
    }

    /**
     * Parses the primary parent ReportClientDocument.
     */
    fun parseMainDocument(clientDoc: ReportClientDocument, reportName: String): RmefReport {
        val printOptions = clientDoc.printOutputController.printOptions
        val pageMargins = printOptions.pageMargins

        val pageSetup = PageSetup(
            widthInTwips = printOptions.contentWidth,
            heightInTwips = printOptions.contentHeight,
            margins = Margins(
                topTwips = pageMargins.top,
                bottomTwips = pageMargins.bottom,
                leftTwips = pageMargins.left,
                rightTwips = pageMargins.right
            ),
            orientation = if (printOptions.paperOrientation == PaperOrientation.landscape) 
                Orientation.LANDSCAPE else Orientation.PORTRAIT
        )

        return parseReportContent(
            reportDefController = clientDoc.reportDefController,
            dataDefController = clientDoc.dataDefController,
            mainClientDoc = clientDoc,
            reportName = reportName,
            pageSetup = pageSetup
        )
    }

    /**
     * Parses a child subreport ISubreportClientDocument.
     */
    fun parseSubreportDocument(
        subDoc: ISubreportClientDocument, 
        mainClientDoc: ReportClientDocument, 
        reportName: String
    ): RmefReport {
        return parseReportContent(
            reportDefController = subDoc.reportDefController,
            dataDefController = subDoc.dataDefController,
            mainClientDoc = mainClientDoc,
            reportName = reportName,
            pageSetup = PageSetup() // Subreports inherit page layout from parent
        )
    }

    /**
     * Shared parser using ReportDefController and DataDefController interfaces.
     */
    private fun parseReportContent(
        reportDefController: ReportDefController,
        dataDefController: DataDefController,
        mainClientDoc: ReportClientDocument,
        reportName: String,
        pageSetup: PageSetup
    ): RmefReport {
        val reportDef = reportDefController.reportDefinition

        // 1. Extract Data Source & Parameters
        val dataSourceDef = extractDataSource(dataDefController)

        // 2. Extract Formulas
        val formulas = extractFormulas(dataDefController)

        // 3. Extract Layout Sections & Elements
        val sections = mutableListOf<RmefSection>()
        val areas = reportDef.areas

        for (i in 0 until areas.size) {
            val area = areas[i] as IArea
            val areaSections = area.sections

            for (j in 0 until areaSections.size) {
                val sec = areaSections[j] as ISection
                sections.add(parseSection(reportDefController, sec, area.kind, mainClientDoc))
            }
        }

        return RmefReport(
            reportName = reportName,
            pageSetup = pageSetup,
            dataSource = dataSourceDef,
            formulas = formulas,
            sections = sections
        )
    }

    private fun extractDataSource(dataDefController: DataDefController): DataSourceDefinition {
        val parameters = mutableListOf<DatabaseParameter>()
        val fields = mutableListOf<ReportField>()
        
        // Extract Parameters
        val paramFields = dataDefController.dataDefinition.parameterFields
        for (i in 0 until paramFields.size) {
            val param = paramFields[i] as IParameterField
            val defaultVal = try {
                if (param.defaultValues != null && param.defaultValues.size > 0) {
                    param.defaultValues[0].toString()
                } else null
            } catch (e: Exception) {
                null
            }

            val isRange = try {
                param.valueRangeKind != ParameterValueRangeKind.discrete
            } catch (e: Exception) {
                false
            }

            parameters.add(
                DatabaseParameter(
                    name = param.name,
                    dataType = param.type.toString(),
                    defaultValue = defaultVal,
                    isMultiValue = try { param.allowMultiValue } catch (e: Exception) { false },
                    isRange = isRange
                )
            )
        }

        // Extract Database Fields
        val dbFields = dataDefController.dataDefinition.resultFields
        for (i in 0 until dbFields.size) {
            val field = dbFields[i] as IField
            fields.add(
                ReportField(
                    formulaName = field.formulaForm,
                    dbName = field.name,
                    dataType = field.type.toString()
                )
            )
        }

        return DataSourceDefinition(
            rawQuery = "",
            parameters = parameters,
            fields = fields
        )
    }

    private fun extractFormulas(dataDefController: DataDefController): List<FormulaDefinition> {
        val formulaList = mutableListOf<FormulaDefinition>()
        val formulaFields = dataDefController.dataDefinition.formulaFields

        for (i in 0 until formulaFields.size) {
            val formula = formulaFields[i] as IFormulaField
            formulaList.add(
                FormulaDefinition(
                    name = formula.name,
                    syntax = "CRYSTAL",
                    rawText = formula.text ?: ""
                )
            )
        }
        return formulaList
    }

    private fun parseSection(
        reportDefController: ReportDefController, 
        section: ISection, 
        areaKind: AreaSectionKind,
        mainClientDoc: ReportClientDocument
    ): RmefSection {
        val elements = mutableListOf<RmefElement>()
        val reportObjects = section.reportObjects

        for (k in 0 until reportObjects.size) {
            val obj = reportObjects[k] as IReportObject
            val parsedElement = parseReportObject(obj, mainClientDoc)
            if (parsedElement != null) {
                elements.add(parsedElement)
            }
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

        val isSuppressed = try {
            section.format.enableSuppress
        } catch (e: Exception) {
            false
        }

        return RmefSection(
            name = section.name,
            type = mappedSectionType,
            heightInTwips = section.height,
            isSuppressed = isSuppressed,
            elements = elements
        )
    }

    private fun parseReportObject(obj: IReportObject, mainClientDoc: ReportClientDocument): RmefElement? {
        val bounds = Bounds(
            leftTwips = obj.left,
            topTwips = obj.top,
            widthTwips = obj.width,
            heightTwips = obj.height
        )

        return when (obj) {
            is ITextObject -> {
                val font = try { obj.fontColor?.font } catch (e: Exception) { null }
                RmefElement(
                    id = obj.name,
                    type = ElementType.STATIC_TEXT,
                    bounds = bounds,
                    text = obj.text,
                    font = FontSettings(
                        name = font?.name ?: "Arial",
                        sizePt = font?.size?.toFloat() ?: 10.0f,
                        isBold = font?.isBold ?: false,
                        isItalic = font?.isItalic ?: false
                    )
                )
            }
            is IFieldObject -> {
                val formulaForm = try {
                    (obj.dataSource as? IField)?.formulaForm ?: obj.name
                } catch (e: Exception) {
                    obj.name
                }
                RmefElement(
                    id = obj.name,
                    type = ElementType.FIELD_EXPRESSION,
                    bounds = bounds,
                    expression = formulaForm
                )
            }
            is ISubreportObject -> {
                val subreportName = obj.subreportName
                
                // Fetch child document recursively from main report's SubreportController
                val childDoc = mainClientDoc.subreportController.getSubreport(subreportName)
                val childRmef = parseSubreportDocument(childDoc, mainClientDoc, subreportName)

                // Fetch Parameter Links
                val links = mutableListOf<ParameterLink>()
                val subLinks = mainClientDoc.subreportController.getSubreportLinks(subreportName)
                for (l in 0 until subLinks.size) {
                    val link = subLinks[l] as ISubreportLink
                    links.add(
                        ParameterLink(
                            parentField = try { link.mainReportFieldName ?: "" } catch (e: Exception) { "" },
                            childParameter = try { link.subreportFieldName ?: "" } catch (e: Exception) { "" }
                        )
                    )
                }

                RmefElement(
                    id = obj.name,
                    type = ElementType.SUBREPORT,
                    bounds = bounds,
                    subreportName = subreportName,
                    parameterLinks = links,
                    childReport = childRmef
                )
            }
            is ILineObject -> {
                RmefElement(
                    id = obj.name,
                    type = ElementType.LINE,
                    bounds = bounds
                )
            }
            is IBoxObject -> {
                RmefElement(
                    id = obj.name,
                    type = ElementType.BOX,
                    bounds = bounds
                )
            }
            else -> null
        }
    }

    fun saveReportToJsonFile(report: RmefReport, outputFile: File) {
        val jsonString = jsonFormatter.encodeToString(report)
        outputFile.writeText(jsonString)
    }
}
