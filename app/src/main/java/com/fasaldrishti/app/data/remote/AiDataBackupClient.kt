package com.fasaldrishti.app.data.remote

import android.content.Context
import com.fasaldrishti.app.data.local.CloudBackupPreferences
import com.fasaldrishti.app.data.local.LocalChatManager
import com.fasaldrishti.app.data.local.LocalToolHistoryManager
import com.fasaldrishti.app.data.local.ToolReportRecord
import com.fasaldrishti.app.data.local.ToolReportType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AiDataBackupQuota(
    val usedBytes: Long = 0L,
    val maxBytes: Long = CloudBackupPreferences.MAX_AI_DATA_QUOTA_BYTES,
    val updatedAt: Long = 0L,
    val toolReportsCount: Int = 0,
    val chatMessagesCount: Int = 0,
    val remindersCount: Int = 0
)

data class AiDataBackupSyncResult(
    val success: Boolean,
    val quotaExceeded: Boolean = false,
    val usedBytes: Long = 0L,
    val restoredReportsCount: Int = 0,
    val restoredChatsCount: Int = 0,
    val message: String
)

/**
 * Client for the separate 20 MB per-user AI Data & History Backup (Cloudflare Worker -> Document DB).
 * Handles structured JSON text backups only: AI Tool Reports, Chat History text, and Reminders.
 */
class AiDataBackupClient(private val context: Context) {

    private val prefs = CloudBackupPreferences(context)
    private val toolHistory = LocalToolHistoryManager(context)
    private val chatManager = LocalChatManager(context)

    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    fun isConfigured(): Boolean = prefs.getAiDataWorkerUrl().startsWith("https://")

    private fun Request.Builder.withBackupAuth(accessToken: String?, userId: String): Request.Builder {
        if (!accessToken.isNullOrBlank()) {
            addHeader("Authorization", "Bearer $accessToken")
        }
        if (userId.isNotBlank()) {
            addHeader("X-User-Id", userId)
        }
        return this
    }

    suspend fun fetchQuota(accessToken: String?, userId: String): Result<AiDataBackupQuota> = withContext(Dispatchers.IO) {
        val baseUrl = prefs.getAiDataWorkerUrl()
        if (!baseUrl.startsWith("https://")) {
            return@withContext Result.failure(Exception("AI backup endpoint not configured yet"))
        }
        if (accessToken.isNullOrBlank() && userId.isBlank()) {
            return@withContext Result.failure(Exception("User not signed in"))
        }
        runCatching {
            val req = Request.Builder()
                .url("$baseUrl/ai-backup/quota")
                .withBackupAuth(accessToken, userId)
                .get()
                .build()
            http.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throw Exception("Quota check failed (${res.code})")
                val obj = JSONObject(body)
                val counts = obj.optJSONObject("counts")
                val used = obj.optLong("usedBytes", 0L)
                prefs.setCachedAiDataUsedBytes(used)
                AiDataBackupQuota(
                    usedBytes = used,
                    maxBytes = obj.optLong("maxBytes", CloudBackupPreferences.MAX_AI_DATA_QUOTA_BYTES),
                    updatedAt = obj.optLong("updatedAt", 0L),
                    toolReportsCount = counts?.optInt("toolReports", 0) ?: 0,
                    chatMessagesCount = counts?.optInt("chatMessages", 0) ?: 0,
                    remindersCount = counts?.optInt("reminders", 0) ?: 0
                )
            }
        }
    }

    suspend fun syncBackup(accessToken: String?, userId: String): AiDataBackupSyncResult = withContext(Dispatchers.IO) {
        val baseUrl = prefs.getAiDataWorkerUrl()
        if (!baseUrl.startsWith("https://")) {
            return@withContext AiDataBackupSyncResult(
                success = false,
                message = "Backup server endpoint is not set yet. Add Worker URL in Cloud Backup Settings."
            )
        }
        if (accessToken.isNullOrBlank() && userId.isBlank()) {
            return@withContext AiDataBackupSyncResult(
                success = false,
                message = "Please sign in to back up AI data."
            )
        }
        try {
            val toolArr = JSONArray()
            toolHistory.getAllReports().forEach { rec ->
                toolArr.put(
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

            val payload = JSONObject().apply {
                put("toolReports", toolArr)
                put("chatSessions", chatManager.exportAllSessionsForBackup())
                put("reminders", JSONArray())
            }
            val rawJson = payload.toString()
            val bytes = rawJson.toByteArray(Charsets.UTF_8).size.toLong()
            if (bytes > CloudBackupPreferences.MAX_AI_DATA_QUOTA_BYTES) {
                return@withContext AiDataBackupSyncResult(
                    success = false,
                    quotaExceeded = true,
                    usedBytes = bytes,
                    message = "20 MB limit reached. Clear old tool reports or chats to free space."
                )
            }

            val req = Request.Builder()
                .url("$baseUrl/ai-backup/sync")
                .withBackupAuth(accessToken, userId)
                .post(rawJson.toRequestBody("application/json".toMediaType()))
                .build()

            http.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (res.code == 413) {
                    return@withContext AiDataBackupSyncResult(
                        success = false,
                        quotaExceeded = true,
                        usedBytes = bytes,
                        message = "20 MB limit reached. Clear old AI data to free space."
                    )
                }
                if (!res.isSuccessful) {
                    return@withContext AiDataBackupSyncResult(
                        success = false,
                        message = "Backup failed (${res.code}). Please try again."
                    )
                }
                val obj = runCatching { JSONObject(body) }.getOrNull()
                val used = obj?.optLong("usedBytes", bytes) ?: bytes
                val updatedAt = obj?.optLong("updatedAt", System.currentTimeMillis()) ?: System.currentTimeMillis()
                prefs.setCachedAiDataUsedBytes(used)
                prefs.setLastAiDataSyncTime(updatedAt)
                AiDataBackupSyncResult(
                    success = true,
                    usedBytes = used,
                    message = "AI data backed up successfully."
                )
            }
        } catch (e: Exception) {
            AiDataBackupSyncResult(
                success = false,
                message = e.localizedMessage ?: "Network error during backup."
            )
        }
    }

    suspend fun restoreBackup(accessToken: String?, userId: String): AiDataBackupSyncResult = withContext(Dispatchers.IO) {
        val baseUrl = prefs.getAiDataWorkerUrl()
        if (!baseUrl.startsWith("https://")) {
            return@withContext AiDataBackupSyncResult(
                success = false,
                message = "Backup server endpoint is not set yet."
            )
        }
        if (accessToken.isNullOrBlank() && userId.isBlank()) {
            return@withContext AiDataBackupSyncResult(
                success = false,
                message = "Please sign in to restore AI data."
            )
        }
        try {
            val req = Request.Builder()
                .url("$baseUrl/ai-backup/restore")
                .withBackupAuth(accessToken, userId)
                .get()
                .build()

            http.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext AiDataBackupSyncResult(
                        success = false,
                        message = "Restore failed (${res.code})."
                    )
                }
                val obj = JSONObject(body)
                if (!obj.optBoolean("found", false)) {
                    return@withContext AiDataBackupSyncResult(
                        success = true,
                        message = "No cloud AI backup found yet for this account."
                    )
                }
                val existingReportIds = toolHistory.getAllReports().map { it.id }.toHashSet()
                var restoredReports = 0
                val toolArr = obj.optJSONArray("toolReports")
                if (toolArr != null) {
                    for (i in 0 until toolArr.length()) {
                        val r = toolArr.optJSONObject(i) ?: continue
                        val content = r.optString("fullContent")
                        val id = r.optString("id")
                        if (content.isBlank() || id in existingReportIds) continue
                        toolHistory.restoreReport(
                            record = ToolReportRecord(
                                id = id,
                                toolType = ToolReportType.fromName(r.optString("toolType")),
                                title = r.optString("title"),
                                subtitle = r.optString("subtitle"),
                                fullContent = content,
                                language = r.optString("language", "English"),
                                extraJson = r.optString("extraJson", ""),
                                timestamp = r.optLong("timestamp", System.currentTimeMillis())
                            ),
                            triggerCloudSync = false
                        )
                        restoredReports++
                    }
                }
                val restoredMsgs = obj.optJSONObject("chatSessions")?.let {
                    chatManager.importSessionsFromBackup(it)
                } ?: 0
                val used = obj.optLong("usedBytes", 0L)
                prefs.setCachedAiDataUsedBytes(used)
                if (restoredReports > 0 || restoredMsgs > 0) {
                    _lastRestoredAiCounts.value = restoredReports to restoredMsgs
                }
                AiDataBackupSyncResult(
                    success = true,
                    usedBytes = used,
                    restoredReportsCount = restoredReports,
                    restoredChatsCount = restoredMsgs,
                    message = if (restoredReports == 0 && restoredMsgs == 0) {
                        "AI data is already up to date."
                    } else {
                        "Restored $restoredReports tool report(s) & $restoredMsgs chat message(s)."
                    }
                )
            }
        } catch (e: Exception) {
            AiDataBackupSyncResult(
                success = false,
                message = e.localizedMessage ?: "Network error during restore."
            )
        }
    }

    suspend fun clearCloudBackup(accessToken: String?, userId: String): AiDataBackupSyncResult = withContext(Dispatchers.IO) {
        val baseUrl = prefs.getAiDataWorkerUrl()
        if (!baseUrl.startsWith("https://")) {
            return@withContext AiDataBackupSyncResult(
                success = false,
                message = "Backup server endpoint is not set yet."
            )
        }
        if (accessToken.isNullOrBlank() && userId.isBlank()) {
            return@withContext AiDataBackupSyncResult(
                success = false,
                message = "Please sign in to clear cloud AI data."
            )
        }
        try {
            val req = Request.Builder()
                .url("$baseUrl/ai-backup/clear")
                .withBackupAuth(accessToken, userId)
                .delete()
                .build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext AiDataBackupSyncResult(
                        success = false,
                        message = "Failed to clear cloud AI data (${res.code})."
                    )
                }
                prefs.setCachedAiDataUsedBytes(0L)
                prefs.setLastAiDataSyncTime(0L)
                AiDataBackupSyncResult(
                    success = true,
                    usedBytes = 0L,
                    message = "Cloud AI backup cleared. Data on your phone is safe."
                )
            }
        } catch (e: Exception) {
            AiDataBackupSyncResult(
                success = false,
                message = e.localizedMessage ?: "Network error while clearing backup."
            )
        }
    }

    companion object {
        private val _lastRestoredAiCounts = kotlinx.coroutines.flow.MutableStateFlow(0 to 0)
        val lastRestoredAiCounts: kotlinx.coroutines.flow.StateFlow<Pair<Int, Int>> = _lastRestoredAiCounts

        fun clearRestoredAiCounts() {
            _lastRestoredAiCounts.value = 0 to 0
        }
    }
}
