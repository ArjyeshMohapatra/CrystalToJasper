package com.converter.model

import kotlinx.serialization.Serializable

@Serializable
data class FormulaDefinition(
    val name: String,
    val syntax: String, // "CRYSTAL" or "BASIC"
    val rawText: String
)

@Serializable
data class RmefReport(
    val reportName: String,
    val version: String = "1.0",
    val pageSetup: PageSetup = PageSetup(),
    val dataSource: DataSourceDefinition = DataSourceDefinition(),
    val formulas: List<FormulaDefinition> = emptyList(),
    val sections: List<RmefSection> = emptyList(),
    val groups: List<RmefGroup> = emptyList()
)
