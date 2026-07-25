package com.converter.model

import kotlinx.serialization.Serializable

@Serializable
data class DatabaseParameter(
    val name: String,
    val dataType: String,
    val defaultValue: String? = null,
    val isMultiValue: Boolean = false,
    val isRange: Boolean = false
)

@Serializable
data class ReportField(
    val formulaName: String, // e.g., "{orders.order_id}"
    val dbName: String,      // e.g., "order_id"
    val dataType: String
)

@Serializable
data class DataSourceDefinition(
    val rawQuery: String = "",
    val parameters: List<DatabaseParameter> = emptyList(),
    val fields: List<ReportField> = emptyList()
)
