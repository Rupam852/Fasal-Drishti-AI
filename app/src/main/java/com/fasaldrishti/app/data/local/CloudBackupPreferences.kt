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

    fun hasSeenBackupPrompt(): Boolean {
        return prefs.getBoolean(KEY_BACKUP_PROMPT_SHOWN, false)
    }

    fun markBackupPromptSeen() {
        prefs.edit().putBoolean(KEY_BACKUP_PROMPT_SHOWN, true).apply()
    }

    companion object {
        private const val KEY_BACKUP_ENABLED = "cloud_backup_enabled"
        private const val KEY_BACKUP_PROMPT_SHOWN = "cloud_backup_prompt_shown"
        const val MAX_QUOTA_BYTES = 100L * 1024L * 1024L // 100 MB per user
    }
}
