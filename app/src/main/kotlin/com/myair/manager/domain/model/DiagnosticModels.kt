package com.myair.manager.domain.model

enum class DiagnosticStatus {
    PASS,
    WARN,
    FAIL
}

data class DiagnosticCheckItem(
    val id: String,
    val title: String,
    val status: DiagnosticStatus,
    val measuredValue: String,
    val explanation: String
)

data class DiagnosticReport(
    val checks: List<DiagnosticCheckItem>,
    val overallStatus: DiagnosticStatus,
    val summaryMessage: String,
    val generatedAtMillis: Long
)
