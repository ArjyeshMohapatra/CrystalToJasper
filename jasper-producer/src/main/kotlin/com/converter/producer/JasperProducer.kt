package com.converter.producer

import com.converter.model.*
import net.sf.jasperreports.engine.design.*
import net.sf.jasperreports.engine.type.OrientationEnum
import net.sf.jasperreports.engine.xml.JRXmlWriter
import java.io.File

class JasperProducer {

    fun produceWorkspace(mappedReport: RmefReport, outputDirectory: File): File {
        if (!outputDirectory.exists()) {
            outputDirectory.mkdirs()
        }

        val subreportDir = File(outputDirectory, "subreports")
        if (!subreportDir.exists()) {
            subreportDir.mkdirs()
        }

        val mainDesign = buildJasperDesign(mappedReport, outputDirectory, isSubreport = false)
        val mainOutputFile = File(outputDirectory, "${mappedReport.reportName}.jrxml")
        
        JRXmlWriter.writeReport(mainDesign, mainOutputFile.absolutePath, "UTF-8")
        return mainOutputFile
    }

    fun buildJasperDesign(report: RmefReport, outputDirectory: File, isSubreport: Boolean): JasperDesign {
        val design = JasperDesign().apply {
            setName(report.reportName.replace(" ", "_"))
            setPageWidth(report.pageSetup.widthInTwips)
            setPageHeight(report.pageSetup.heightInTwips)
            setTopMargin(report.pageSetup.margins.topTwips)
            setBottomMargin(report.pageSetup.margins.bottomTwips)
            setLeftMargin(report.pageSetup.margins.leftTwips)
            setRightMargin(report.pageSetup.margins.rightTwips)
            setOrientation(
                if (report.pageSetup.orientation == Orientation.LANDSCAPE) 
                    OrientationEnum.LANDSCAPE else OrientationEnum.PORTRAIT
            )
        }

        // 1. Add Parameters (Deduplicated)
        val addedParams = mutableSetOf<String>()
        report.dataSource.parameters.forEach { param ->
            val paramName = param.name.replace(".", "_")
            if (paramName.isNotBlank() && !addedParams.contains(paramName)) {
                addedParams.add(paramName)
                val jrParam = JRDesignParameter().apply {
                    setName(paramName)
                    setValueClassName("java.lang.String")
                }
                design.addParameter(jrParam)
            }
        }

        // 2. Add Fields (Deduplicated)
        val addedFields = mutableSetOf<String>()
        report.dataSource.fields.forEach { field ->
            val fieldName = field.dbName.replace(".", "_")
            if (fieldName.isNotBlank() && !addedFields.contains(fieldName)) {
                addedFields.add(fieldName)
                val jrField = JRDesignField().apply {
                    setName(fieldName)
                    setValueClassName("java.lang.Object")
                }
                design.addField(jrField)
            }
        }

        // 3. Add Query String
        if (report.dataSource.rawQuery.isNotBlank()) {
            design.setQuery(JRDesignQuery().apply {
                text = report.dataSource.rawQuery
            })
        }

        // 4. Map Sections to Bands
        val detailSection = design.detailSection as JRDesignSection

        report.sections.forEach { section ->
            val band = JRDesignBand().apply {
                height = section.heightInTwips
            }

            section.elements.forEach { element ->
                when (element.type) {
                    ElementType.STATIC_TEXT -> {
                        val staticText = JRDesignStaticText().apply {
                            setX(element.bounds.leftTwips)
                            setY(element.bounds.topTwips)
                            setWidth(element.bounds.widthTwips)
                            setHeight(element.bounds.heightTwips)
                            setText(element.text ?: "")
                            
                            element.font?.let { font ->
                                setFontName(font.name)
                                setFontSize(font.sizePt)
                                setBold(font.isBold)
                                setItalic(font.isItalic)
                            }
                        }
                        band.addElement(staticText)
                    }

                    ElementType.FIELD_EXPRESSION -> {
                        val textField = JRDesignTextField().apply {
                            setX(element.bounds.leftTwips)
                            setY(element.bounds.topTwips)
                            setWidth(element.bounds.widthTwips)
                            setHeight(element.bounds.heightTwips)
                            
                            setExpression(JRDesignExpression().apply {
                                text = element.expression ?: ""
                            })

                            element.font?.let { font ->
                                setFontName(font.name)
                                setFontSize(font.sizePt)
                                setBold(font.isBold)
                                setItalic(font.isItalic)
                            }
                        }
                        band.addElement(textField)
                    }

                    ElementType.SUBREPORT -> {
                        val subName = element.subreportName?.replace(" ", "_") ?: "subreport"
                        val jrSub = JRDesignSubreport(design).apply {
                            setX(element.bounds.leftTwips)
                            setY(element.bounds.topTwips)
                            setWidth(element.bounds.widthTwips)
                            setHeight(element.bounds.heightTwips)

                            setExpression(JRDesignExpression().apply {
                                text = "\"subreports/${subName}.jasper\""
                            })

                            setConnectionExpression(JRDesignExpression().apply {
                                text = "\$P{REPORT_CONNECTION}"
                            })
                        }

                        element.parameterLinks.forEach { link ->
                            val subParam = JRDesignSubreportParameter().apply {
                                setName(link.childParameter)
                                setExpression(JRDesignExpression().apply {
                                    text = "\$F{${link.parentField.replace(".", "_")}}"
                                })
                            }
                            jrSub.addParameter(subParam)
                        }

                        band.addElement(jrSub)

                        element.childReport?.let { childRmef ->
                            val subDir = File(outputDirectory, "subreports")
                            val childDesign = buildJasperDesign(childRmef, outputDirectory, isSubreport = true)
                            val childOutputFile = File(subDir, "${subName}.jrxml")
                            JRXmlWriter.writeReport(childDesign, childOutputFile.absolutePath, "UTF-8")
                        }
                    }

                    ElementType.LINE -> {
                        val line = JRDesignLine().apply {
                            setX(element.bounds.leftTwips)
                            setY(element.bounds.topTwips)
                            setWidth(element.bounds.widthTwips)
                            setHeight(element.bounds.heightTwips)
                        }
                        band.addElement(line)
                    }

                    ElementType.BOX -> {
                        val rect = JRDesignRectangle().apply {
                            setX(element.bounds.leftTwips)
                            setY(element.bounds.topTwips)
                            setWidth(element.bounds.widthTwips)
                            setHeight(element.bounds.heightTwips)
                        }
                        band.addElement(rect)
                    }

                    else -> {}
                }
            }

            when (section.type) {
                SectionType.REPORT_HEADER -> design.title = band
                SectionType.PAGE_HEADER -> design.pageHeader = band
                SectionType.DETAIL -> detailSection.addBand(band)
                SectionType.PAGE_FOOTER -> design.pageFooter = band
                SectionType.REPORT_FOOTER -> design.summary = band
                else -> detailSection.addBand(band)
            }
        }

        return design
    }
}
