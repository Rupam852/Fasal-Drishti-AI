package com.fasaldrishti.app.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ToolReportType(val displayLabel: String, val chipLabel: String) {
    MANDI("Mandi Profit Advisor", "Mandi"),
    GOVT_SCHEMES("Govt Scheme Matcher", "Schemes"),
    SOIL_HEALTH("Soil & Crop Advisor", "Soil"),
    MEDICINE_SCANNER("Medicine Scanner", "Medicine");

    companion object {
        fun fromName(raw: String): ToolReportType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANDI
        }
    }
}

data class ToolReportRecord(
    val id: String = UUID.randomUUID().toString(),
    val toolType: ToolReportType,
    val title: String,
    val subtitle: String,
    val fullContent: String,
    val language: String = "English",
    val extraJson: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Local-only persistence for AI Tool Reports (Mandi, Govt Schemes, Soil Health, Medicine Scanner).
 * Stored strictly on-device in SharedPreferences JSON — never touches cloud backup quota.
 */
class LocalToolHistoryManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        synchronized(LOCK) {
            if (!_initialized) {
                _reportsFlow.value = readFromPrefs(prefs.getString(KEY_REPORTS, null))
                _initialized = true
            }
        }
    }

    val reports: StateFlow<List<ToolReportRecord>> = _reportsFlow.asStateFlow()

    fun getAllReports(): List<ToolReportRecord> = _reportsFlow.value

    fun getLatestForTool(type: ToolReportType): ToolReportRecord? {
        return _reportsFlow.value.firstOrNull { it.toolType == type }
    }

    fun saveReport(
        toolType: ToolReportType,
        title: String,
        subtitle: String,
        fullContent: String,
        language: String = "English",
        extraJson: String = ""
    ): ToolReportRecord {
        val cleanContent = fullContent.trim()
        val record = ToolReportRecord(
            id = UUID.randomUUID().toString(),
            toolType = toolType,
            title = title.trim().ifBlank { toolType.displayLabel },
            subtitle = subtitle.trim(),
            fullContent = cleanContent,
            language = language.trim().ifBlank { "English" },
            extraJson = extraJson,
            timestamp = System.currentTimeMillis()
        )
        synchronized(LOCK) {
            val updated = (listOf(record) + _reportsFlow.value)
                .take(MAX_REPORTS)
            persist(updated)
        }
        enqueueAutoBackupIfEnabled()
        return record
    }

    fun restoreReport(record: ToolReportRecord, triggerCloudSync: Boolean = true) {
        synchronized(LOCK) {
            val updated = (_reportsFlow.value.filterNot { it.id == record.id } + record)
                .sortedByDescending { it.timestamp }
                .take(MAX_REPORTS)
            persist(updated)
        }
        if (triggerCloudSync) {
            enqueueAutoBackupIfEnabled()
        }
    }

    fun updateLatestContent(
        recordId: String,
        newContent: String,
        newLanguage: String,
        newExtraJson: String? = null
    ) {
        synchronized(LOCK) {
            val updated = _reportsFlow.value.map { rec ->
                if (rec.id == recordId) {
                    rec.copy(
                        fullContent = newContent.trim(),
                        language = newLanguage.trim().ifBlank { rec.language },
                        extraJson = newExtraJson ?: rec.extraJson
                    )
                } else {
                    rec
                }
            }
            persist(updated)
        }
        enqueueAutoBackupIfEnabled()
    }

    fun deleteReport(id: String) {
        synchronized(LOCK) {
            val updated = _reportsFlow.value.filterNot { it.id == id }
            persist(updated)
        }
        enqueueAutoBackupIfEnabled()
    }

    fun clearAllReports() {
        synchronized(LOCK) {
            persist(emptyList())
        }
        enqueueAutoBackupIfEnabled()
    }

    private fun enqueueAutoBackupIfEnabled() {
        runCatching {
            val backupPrefs = CloudBackupPreferences(appContext)
            if (backupPrefs.isAiDataBackupEnabled.value) {
                com.fasaldrishti.app.worker.CloudBackupWorker.enqueueNow(appContext)
            }
        }
    }

    fun getReportCount(): Int = _reportsFlow.value.size

    fun getStorageSizeFormatted(): String {
        val raw = prefs.getString(KEY_REPORTS, "").orEmpty()
        val bytes = raw.toByteArray(Charsets.UTF_8).size
        return when {
            bytes == 0 -> "0 KB"
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${(bytes / 1024.0).let { String.format("%.1f", it) }} KB"
            else -> "${(bytes / (1024.0 * 1024.0)).let { String.format("%.2f", it) }} MB"
        }
    }

    private fun persist(list: List<ToolReportRecord>) {
        val arr = JSONArray()
        list.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("toolType", rec.toolType.name)
                    put("title", rec.title)
                    put("subtitle", rec.subtitle)
                    put("fullContent", rec.fullContent)
                    put("language", rec.language)
                    put("extraJson", rec.extraJson)
                    put("timestamp", rec.timestamp)
                }
            )
        }
        prefs.edit().putString(KEY_REPORTS, arr.toString()).apply()
        _reportsFlow.value = list
    }

    private fun readFromPrefs(raw: String?): List<ToolReportRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val content = obj.optString("fullContent")
                    if (content.isBlank()) continue
                    add(
                        ToolReportRecord(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            toolType = ToolReportType.fromName(obj.optString("toolType")),
                            title = obj.optString("title"),
                            subtitle = obj.optString("subtitle"),
                            fullContent = content,
                            language = obj.optString("language", "English"),
                            extraJson = obj.optString("extraJson", ""),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }.sortedByDescending { it.timestamp }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "fasal_tool_history_prefs"
        private const val KEY_REPORTS = "tool_reports_json"
        private const val MAX_REPORTS = 50
        private val LOCK = Any()

        @Volatile
        private var _initialized = false
        private val _reportsFlow = MutableStateFlow<List<ToolReportRecord>>(emptyList())
    }
}
