package com.converter.app

import com.converter.extractor.CrystalExtractor
import com.converter.mapper.RmefToJasperMapper
import com.converter.producer.JasperProducer
import java.io.File
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    println("==================================================")
    println("      CRYSTAL TO JASPER TRANSPILER ENGINE        ")
    println("==================================================")

    if (args.isEmpty()) {
        println("\nUsage: gradlew :transpiler-app:run --args=\"<path-to-rpt-file> [output-directory]\"")
        println("Example: gradlew :transpiler-app:run --args=\"C:/reports/Invoice.rpt C:/output/InvoiceProject\"")
        exitProcess(1)
    }

    val rptPath = args[0]
    val outputDir = if (args.size > 1) File(args[1]) else File("output_workspace")

    val rptFile = File(rptPath)
    if (!rptFile.exists()) {
        println("\n[ERROR] Source Crystal Report file not found: ${rptFile.absolutePath}")
        exitProcess(1)
    }

    try {
        // Stage 1: Extraction
        println("\n[1/3] Extracting metadata from Crystal Report...")
        val extractor = CrystalExtractor()
        val rawRmefReport = extractor.extractFromFile(rptFile.absolutePath)
        
        // Optional: Save raw RMEF JSON for auditing
        val stagingJsonFile = File(outputDir, "${rawRmefReport.reportName}_rmef_staging.json")
        outputDir.mkdirs()
        extractor.saveReportToJsonFile(rawRmefReport, stagingJsonFile)
        println("      -> Saved intermediate staging schema: ${stagingJsonFile.name}")

        // Stage 2: Mapping & Formula Translation
        println("\n[2/3] Mapping layout, scaling coordinates (Twips -> Points), and parsing formulas...")
        val mapper = RmefToJasperMapper()
        val mappedReport = mapper.mapReportLayout(rawRmefReport)

        // Stage 3: Producing JRXML Workspace
        println("\n[3/3] Generating JRXML project workspace...")
        val producer = JasperProducer()
        val mainJrxmlFile = producer.produceWorkspace(mappedReport, outputDir)

        println("\n==================================================")
        println("  CONVERSION SUCCESSFUL!                         ")
        println("  Output Directory : ${outputDir.absolutePath}")
        println("  Main Template    : ${mainJrxmlFile.name}")
        println("==================================================")

    } catch (e: Exception) {
        println("\n[ERROR] Conversion failed due to an unexpected error:")
        e.printStackTrace()
        exitProcess(1)
    }
}
