package com.converter.producer

import com.converter.model.*
import net.sf.jasperreports.engine.design.*
import net.sf.jasperreports.engine.type.OrientationEnum
import net.sf.jasperreports.engine.xml.JRXmlWriter
import java.io.File

class JasperProducer {

    fun produceWorkspace(mappedReport: RmefReport, outputDirectory: File): File {
        if (!outputDirectory.exists()) outputDirectory.mkdirs()
        val subreportDir = File(outputDirectory, "subreports")
        if (!subreportDir.exists()) subreportDir.mkdirs()

        val mainDesign = buildJasperDesign(mappedReport, outputDirectory, isSubreport = false)
        val mainOutputFile = File(outputDirectory, "${mappedReport.reportName}.jrxml")
        JRXmlWriter.writeReport(mainDesign, mainOutputFile.absolutePath, "UTF-8")
        return mainOutputFile
    }

    fun normalizeIdentifier(raw: String): String = raw.replace(Regex("[^a-zA-Z0-9_]"), "_")

    fun buildJasperDesign(report: RmefReport, outputDirectory: File, isSubreport: Boolean): JasperDesign {
        val cleanReportName = report.reportName.replace(".rpt", "", ignoreCase = true).replace(" ", "_")

        val design = JasperDesign().apply {
            setName(cleanReportName)
            setPageWidth(report.pageSetup.widthInTwips)
            setPageHeight(report.pageSetup.heightInTwips)
            setTopMargin(report.pageSetup.margins.topTwips)
            setBottomMargin(report.pageSetup.margins.bottomTwips)
            setLeftMargin(report.pageSetup.margins.leftTwips)
            setRightMargin(report.pageSetup.margins.rightTwips)
            setOrientation(if (report.pageSetup.orientation == Orientation.LANDSCAPE) OrientationEnum.LANDSCAPE else OrientationEnum.PORTRAIT)
        }

        val addedParams = mutableSetOf<String>()
        report.dataSource.parameters.forEach { param ->
            val paramName = normalizeIdentifier(param.name)
            if (paramName.isNotBlank() && !addedParams.contains(paramName)) {
                addedParams.add(paramName)
                design.addParameter(JRDesignParameter().apply { setName(paramName); setValueClassName("java.lang.String") })
            }
        }

        val addedFields = mutableSetOf<String>()
        report.dataSource.fields.forEach { field ->
            val fieldName = normalizeIdentifier(field.dbName.removePrefix("{").removeSuffix("}").removePrefix("@").removePrefix("?"))
            if (fieldName.isNotBlank() && !addedFields.contains(fieldName)) {
                addedFields.add(fieldName)
                design.addField(JRDesignField().apply { setName(fieldName); setValueClassName("java.lang.Object") })
            }
        }

        if (report.dataSource.rawQuery.isNotBlank()) design.setQuery(JRDesignQuery().apply { text = report.dataSource.rawQuery })

        var activeGroup: JRDesignGroup? = null
        if (report.sections.any { it.type == SectionType.GROUP_HEADER || it.type == SectionType.GROUP_FOOTER }) {
            activeGroup = JRDesignGroup().apply { name = "ReportGroup_Auto"; expression = JRDesignExpression().apply { text = "1" } }
            design.addGroup(activeGroup)
        }

        val detailSection = design.detailSection as JRDesignSection

        report.sections.forEach { section ->
            val band = JRDesignBand().apply { height = section.heightInTwips }

            section.elements.forEach { element ->
                when (element.type) {
                    ElementType.STATIC_TEXT -> {
                        band.addElement(JRDesignStaticText().apply {
                            setX(element.bounds.leftTwips)
                            setY(element.bounds.topTwips)
                            setWidth(element.bounds.widthTwips)
                            setHeight(element.bounds.heightTwips)
                            setText(element.text ?: "")
                            element.font?.let { font -> setFontName(font.name); setFontSize(font.sizePt); setBold(font.isBold); setItalic(font.isItalic) } ?: run { setFontSize(8.0f) }
                        })
                    }
                    ElementType.FIELD_EXPRESSION -> {
                        band.addElement(JRDesignTextField().apply {
                            setX(element.bounds.leftTwips)
                            setY(element.bounds.topTwips)
                            setWidth(element.bounds.widthTwips) // Restored strict layout grid boundaries
                            setHeight(element.bounds.heightTwips)
                            setBlankWhenNull(true)
                            try { javaClass.getMethod("setStretchWithOverflow", Boolean::class.javaPrimitiveType).invoke(this, true) } catch (e: Exception) {}
                            setExpression(JRDesignExpression().apply { text = element.expression ?: "" })
                            element.font?.let { font -> setFontName(font.name); setFontSize(font.sizePt); setBold(font.isBold); setItalic(font.isItalic) } ?: run { setFontSize(8.0f) }
                        })
                    }
                    ElementType.SUBREPORT -> {
                        val subName = element.subreportName?.replace(".rpt", "", ignoreCase = true)?.replace(" ", "_") ?: "subreport"
                        val jrSub = JRDesignSubreport(design).apply {
                            setX(element.bounds.leftTwips)
                            setY(element.bounds.topTwips)
                            setWidth(element.bounds.widthTwips)
                            setHeight(element.bounds.heightTwips)
                            setExpression(JRDesignExpression().apply { text = "\"subreports/${subName}.jasper\"" })
                            setConnectionExpression(JRDesignExpression().apply { text = "\$P{REPORT_CONNECTION}" })
                        }
                        element.parameterLinks.forEach { link ->
                            jrSub.addParameter(JRDesignSubreportParameter().apply { setName(normalizeIdentifier(link.childParameter)); setExpression(JRDesignExpression().apply { text = "\$F{${normalizeIdentifier(link.parentField)}}" }) })
                        }
                        band.addElement(jrSub)
                        element.childReport?.let { childRmef ->
                            JRXmlWriter.writeReport(buildJasperDesign(childRmef, outputDirectory, isSubreport = true), File(File(outputDirectory, "subreports"), "${subName}.jrxml").absolutePath, "UTF-8")
                        }
                    }
                    ElementType.LINE -> band.addElement(JRDesignLine().apply { setX(element.bounds.leftTwips); setY(element.bounds.topTwips); setWidth(element.bounds.widthTwips); setHeight(element.bounds.heightTwips) })
                    ElementType.BOX -> band.addElement(JRDesignRectangle().apply { setX(element.bounds.leftTwips); setY(element.bounds.topTwips); setWidth(element.bounds.widthTwips); setHeight(element.bounds.heightTwips) })
                    else -> {}
                }
            }

            when (section.type) {
                SectionType.REPORT_HEADER -> design.title = band
                SectionType.PAGE_HEADER -> design.pageHeader = band
                SectionType.GROUP_HEADER -> (activeGroup?.groupHeaderSection as? JRDesignSection)?.addBand(band)
                SectionType.GROUP_FOOTER -> (activeGroup?.groupFooterSection as? JRDesignSection)?.addBand(band)
                SectionType.DETAIL -> detailSection.addBand(band)
                SectionType.PAGE_FOOTER -> design.pageFooter = band
                SectionType.REPORT_FOOTER -> design.summary = band
            }
        }
        return design
    }
}
