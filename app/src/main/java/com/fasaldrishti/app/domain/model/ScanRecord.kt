package com.fasaldrishti.app.domain.model

data class ScanRecord(
    val id: String,
    val imageUrl: String,
    val predictedClass: String,
    val confidence: Float,
    val cropName: String,
    val diseaseName: String,
    val severity: String,
    val symptoms: String,
    val treatment: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isVerified: Boolean = false,
    val isSynced: Boolean = false,
    val cloudDeleted: Boolean = false,
    val imageSizeBytes: Long = 0L,
    val b2FileId: String = "",
    val b2FileName: String = ""
)
