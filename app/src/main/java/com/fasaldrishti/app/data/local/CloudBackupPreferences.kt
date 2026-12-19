package com.fasaldrishti.app.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists user preference for optional Cloud Backup (default OFF) and one-time prompt state.
 */
class CloudBackupPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("fasal_cloud_backup_prefs", Context.MODE_PRIVATE)

    private val _isBackupEnabled = MutableStateFlow(prefs.getBoolean(KEY_BACKUP_ENABLED, false))
    val isBackupEnabled: StateFlow<Boolean> = _isBackupEnabled.asStateFlow()

    fun setBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BACKUP_ENABLED, enabled).apply()
        _isBackupEnabled.value = enabled
    }

    private val _isAiDataBackupEnabled = MutableStateFlow(prefs.getBoolean(KEY_AI_DATA_BACKUP_ENABLED, false))
    val isAiDataBackupEnabled: StateFlow<Boolean> = _isAiDataBackupEnabled.asStateFlow()

    fun setAiDataBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_DATA_BACKUP_ENABLED, enabled).apply()
        _isAiDataBackupEnabled.value = enabled
    }

    fun getAiDataWorkerUrl(): String {
        return prefs.getString(KEY_AI_DATA_WORKER_URL, null)
            ?.trim()
            ?.trimEnd('/')
            ?.takeIf { it.startsWith("https://") }
            ?: DEFAULT_AI_DATA_WORKER_URL
    }

    fun setAiDataWorkerUrl(url: String) {
        prefs.edit().putString(KEY_AI_DATA_WORKER_URL, url.trim().trimEnd('/')).apply()
    }

    fun getLastAiDataSyncTime(): Long {
        return prefs.getLong(KEY_AI_DATA_LAST_SYNC, 0L)
    }

    fun setLastAiDataSyncTime(timestamp: Long) {
        prefs.edit().putLong(KEY_AI_DATA_LAST_SYNC, timestamp).apply()
    }

    fun getCachedAiDataUsedBytes(): Long {
        return prefs.getLong(KEY_AI_DATA_USED_BYTES, 0L)
    }

    fun setCachedAiDataUsedBytes(bytes: Long) {
        prefs.edit().putLong(KEY_AI_DATA_USED_BYTES, bytes.coerceAtLeast(0L)).apply()
    }

    fun hasSeenBackupPrompt(): Boolean {
        return prefs.getBoolean(KEY_BACKUP_PROMPT_SHOWN, false)
    }

    fun markBackupPromptSeen() {
        prefs.edit().putBoolean(KEY_BACKUP_PROMPT_SHOWN, true).apply()
    }

    companion object {
        private const val KEY_BACKUP_ENABLED = "cloud_backup_enabled"
        private const val KEY_BACKUP_PROMPT_SHOWN = "cloud_backup_prompt_shown"
        private const val KEY_AI_DATA_BACKUP_ENABLED = "ai_data_backup_enabled"
        private const val KEY_AI_DATA_WORKER_URL = "ai_data_worker_url"
        private const val KEY_AI_DATA_LAST_SYNC = "ai_data_last_sync"
        private const val KEY_AI_DATA_USED_BYTES = "ai_data_used_bytes"
        const val MAX_QUOTA_BYTES = 100L * 1024L * 1024L // 100 MB per user (Crop Scans)
        const val MAX_AI_DATA_QUOTA_BYTES = 20L * 1024L * 1024L // 20 MB per user (AI Data & History)
        const val DEFAULT_AI_DATA_WORKER_URL = "https://asal-drishti-ai-backup.rupambairagya07.workers.dev"
    }
}
