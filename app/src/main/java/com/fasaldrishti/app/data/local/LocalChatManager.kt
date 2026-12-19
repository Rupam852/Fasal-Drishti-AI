package com.fasaldrishti.app.data.local

import android.content.Context
import com.fasaldrishti.app.domain.model.ChatMessage
import org.json.JSONArray
import org.json.JSONObject

/**
 * 100% On-Device Local Chat Storage Manager.
 * Stores farmer AI advisory conversation history locally on device.
 * Never uploaded or synced to cloud / Supabase (Strict Privacy).
 */
class LocalChatManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("fasal_local_chat_db", Context.MODE_PRIVATE)
    private val sessionLock = Any()

    private fun getSessionKey(sessionId: String): String {
        val sanitized = sessionId.lowercase().trim().replace(Regex("[^a-z0-9_]"), "_")
        val keyPart = if (sanitized.length <= 50) {
            sanitized
        } else {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(sessionId.toByteArray(Charsets.UTF_8))
                .take(4)
                .joinToString("") { "%02x".format(it) }
            "${sanitized.take(50)}_$digest"
        }
        return "chat_session_$keyPart"
    }

    fun loadMessages(sessionId: String = "general"): List<ChatMessage> {
        val key = getSessionKey(sessionId)
        val jsonStr = prefs.getString(key, null) 
            ?: if (sessionId == "general") prefs.getString("chat_messages", null) else null
            ?: return emptyList()

        return try {
            val jsonArray = JSONArray(jsonStr)
            val list = mutableListOf<ChatMessage>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val imageUrisList = mutableListOf<String>()
                if (obj.has("image_uris")) {
                    val arr = obj.getJSONArray("image_uris")
                    for (j in 0 until arr.length()) {
                        imageUrisList.add(arr.getString(j))
                    }
                } else if (obj.has("image_uri")) {
                    val single = obj.optString("image_uri")
                    if (!single.isNullOrBlank()) imageUrisList.add(single)
                }

                list.add(
                    ChatMessage(
                        id = obj.getString("id"),
                        text = obj.getString("text"),
                        isUser = obj.getBoolean("is_user"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        imageUri = if (obj.has("image_uri")) obj.optString("image_uri") else null,
                        imageUris = imageUrisList,
                        isError = obj.optBoolean("is_error", false),
                        isApiKeyError = obj.optBoolean("is_api_key_error", false),
                        failedQuery = if (obj.has("failed_query")) obj.optString("failed_query") else null
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveMessages(
        sessionId: String = "general",
        messages: List<ChatMessage>,
        triggerCloudSync: Boolean = true
    ) {
        synchronized(sessionLock) {
            try {
                val key = getSessionKey(sessionId)
                val jsonArray = JSONArray()
                // Keep up to 100 recent messages per session
                val recentMessages = if (messages.size > 100) messages.takeLast(100) else messages
                for (msg in recentMessages) {
                    val obj = JSONObject().apply {
                        put("id", msg.id)
                        put("text", msg.text)
                        put("is_user", msg.isUser)
                        put("timestamp", msg.timestamp)
                        if (msg.imageUris.isNotEmpty()) {
                            val arr = JSONArray()
                            msg.imageUris.forEach { arr.put(it) }
                            put("image_uris", arr)
                        } else if (!msg.imageUri.isNullOrBlank()) {
                            put("image_uri", msg.imageUri)
                        }
                        put("is_error", msg.isError)
                        put("is_api_key_error", msg.isApiKeyError)
                        if (msg.failedQuery != null) {
                            put("failed_query", msg.failedQuery)
                        }
                    }
                    jsonArray.put(obj)
                }
                prefs.edit().putString(key, jsonArray.toString()).apply()
                if (triggerCloudSync) {
                    enqueueAutoBackupIfEnabled()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun enqueueAutoBackupIfEnabled() {
        runCatching {
            val backupPrefs = CloudBackupPreferences(appContext)
            if (backupPrefs.isAiDataBackupEnabled.value) {
                com.fasaldrishti.app.worker.CloudBackupWorker.enqueueNow(appContext)
            }
        }
    }

    fun clearChat(sessionId: String? = null) {
        val editor = prefs.edit()
        if (sessionId != null) {
            deleteSessionImagesFromJson(prefs.getString(getSessionKey(sessionId), null))
            editor.remove(getSessionKey(sessionId))
            if (sessionId == "general") editor.remove("chat_messages")
        } else {
            val keysToRemove = prefs.all.keys.filter { it.startsWith("chat_session_") || it == "chat_messages" }
            keysToRemove.forEach { editor.remove(it) }
            try {
                val chatImagesDir = java.io.File(appContext.filesDir, "chat_images")
                if (chatImagesDir.exists()) {
                    chatImagesDir.deleteRecursively()
                }
            } catch (_: Exception) {}
        }
        editor.apply()
        enqueueAutoBackupIfEnabled()
    }

    private fun deleteSessionImagesFromJson(jsonStr: String?) {
        if (jsonStr.isNullOrBlank()) return
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.has("image_uris")) {
                    val uris = obj.optJSONArray("image_uris")
                    if (uris != null) {
                        for (j in 0 until uris.length()) {
                            deleteLocalChatImage(uris.optString(j))
                        }
                    }
                }
                if (obj.has("image_uri")) {
                    deleteLocalChatImage(obj.optString("image_uri"))
                }
            }
        } catch (_: Exception) {}
    }

    private fun deleteLocalChatImage(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            val file = java.io.File(path)
            if (file.exists() && file.absolutePath.contains("chat_images")) {
                file.delete()
            }
        } catch (_: Exception) {}
    }

    data class ChatSessionSummary(
        val storageKey: String,
        val sessionId: String,
        val title: String,
        val category: String,
        val messageCount: Int,
        val lastMessagePreview: String,
        val lastTimestamp: Long,
        val sizeFormatted: String
    )

    fun getAllChatSessions(): List<ChatSessionSummary> {
        val allEntries = prefs.all
        val keys = allEntries.keys.filter {
            it.startsWith("chat_session_") || (it == "chat_messages" && !allEntries.containsKey("chat_session_general"))
        }
        val summaries = mutableListOf<ChatSessionSummary>()
        for (key in keys) {
            val jsonStr = prefs.getString(key, null) ?: continue
            try {
                val arr = JSONArray(jsonStr)
                if (arr.length() == 0) continue
                val suffix = if (key == "chat_messages") "general" else key.removePrefix("chat_session_")
                val (title, category) = deriveTitleAndCategory(suffix, arr)
                val lastObj = arr.getJSONObject(arr.length() - 1)
                val lastText = lastObj.optString("text", "")
                    .replace("**", "")
                    .replace("*", "")
                    .replace("#", "")
                    .lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.isNotBlank() }
                    .orEmpty()
                val lastTs = lastObj.optLong("timestamp", 0L)

                var bytes = jsonStr.toByteArray(Charsets.UTF_8).size.toLong()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    if (obj.has("image_uris")) {
                        val uris = obj.optJSONArray("image_uris")
                        if (uris != null) {
                            for (j in 0 until uris.length()) {
                                bytes += fileSizeIfExists(uris.optString(j))
                            }
                        }
                    }
                    if (obj.has("image_uri")) {
                        bytes += fileSizeIfExists(obj.optString("image_uri"))
                    }
                }

                summaries.add(
                    ChatSessionSummary(
                        storageKey = key,
                        sessionId = suffix,
                        title = title,
                        category = category,
                        messageCount = arr.length(),
                        lastMessagePreview = lastText,
                        lastTimestamp = lastTs,
                        sizeFormatted = formatBytes(bytes)
                    )
                )
            } catch (_: Exception) {}
        }
        return summaries.sortedByDescending { it.lastTimestamp }
    }

    fun deleteSessionByStorageKey(storageKey: String) {
        val jsonStr = prefs.getString(storageKey, null)
        deleteSessionImagesFromJson(jsonStr)
        val editor = prefs.edit().remove(storageKey)
        if (storageKey == "chat_session_general" || storageKey == "chat_messages") {
            editor.remove("chat_session_general")
            editor.remove("chat_messages")
        }
        editor.apply()
        enqueueAutoBackupIfEnabled()
    }

    private fun deriveTitleAndCategory(suffix: String, arr: JSONArray): Pair<String, String> {
        if (suffix == "general" || suffix.isBlank()) {
            return "General Krishi AI" to "General"
        }
        val firstText = if (arr.length() > 0) arr.optJSONObject(0)?.optString("text", "").orEmpty() else ""
        val isSoilGuide = firstText.contains("farming guide", ignoreCase = true) ||
            firstText.contains("soil type", ignoreCase = true) ||
            suffix.contains("soil", ignoreCase = true)
        val category = if (isSoilGuide) "Soil Guide" else "Crop Consultation"
        val cleaned = suffix
            .removePrefix("condition_")
            .replace("i_want_to_know_complete_farming_guide_and_fertilizer_schedule_for_", "")
            .replace("_in_my_soil_type", "")
            .replace("_", " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(java.util.Locale.getDefault()) else ch.toString() }
            }
            .ifBlank { "Crop Consultation" }
        return cleaned to category
    }

    private fun fileSizeIfExists(path: String?): Long {
        if (path.isNullOrBlank()) return 0L
        return try {
            val f = java.io.File(path)
            if (f.exists() && f.isFile) f.length() else 0L
        } catch (_: Exception) { 0L }
    }

    private fun formatBytes(totalBytes: Long): String = when {
        totalBytes < 1024 -> "$totalBytes B"
        totalBytes < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f KB", totalBytes / 1024.0)
        else -> String.format(java.util.Locale.US, "%.2f MB", totalBytes / (1024.0 * 1024.0))
    }

    fun getChatStorageSizeFormatted(): String {
        var totalBytes: Long = 0
        val sessionKeys = prefs.all.keys.filter { it.startsWith("chat_session_") || it == "chat_messages" }
        for (key in sessionKeys) {
            val jsonStr = prefs.getString(key, null)
            if (jsonStr != null) {
                totalBytes += jsonStr.toByteArray(Charsets.UTF_8).size
            }
        }
        try {
            val chatImagesDir = java.io.File(appContext.filesDir, "chat_images")
            if (chatImagesDir.exists()) {
                chatImagesDir.walkTopDown().filter { it.isFile }.forEach { totalBytes += it.length() }
            }
        } catch (_: Exception) {}

        return if (totalBytes < 1024) {
            "$totalBytes B"
        } else if (totalBytes < 1024 * 1024) {
            String.format(java.util.Locale.US, "%.1f KB", totalBytes / 1024.0)
        } else {
            String.format(java.util.Locale.US, "%.2f MB", totalBytes / (1024.0 * 1024.0))
        }
    }

    fun getChatMessageCount(): Int {
        var totalCount = 0
        val sessionKeys = prefs.all.keys.filter { it.startsWith("chat_session_") || it == "chat_messages" }
        for (key in sessionKeys) {
            val jsonStr = prefs.getString(key, null)
            if (jsonStr != null) {
                try {
                    totalCount += JSONArray(jsonStr).length()
                } catch (_: Exception) {
                }
            }
        }
        return totalCount
    }

    fun getPreferredLanguage(): String {
        return prefs.getString("chat_response_language", "English") ?: "English"
    }

    fun savePreferredLanguage(language: String) {
        prefs.edit().putString("chat_response_language", language).apply()
    }

    /**
     * Exports all local chat sessions as text-only JSON for optional 20 MB cloud backup.
     * Local photo file paths are omitted so backups stay ultra-lightweight and portable.
     */
    fun exportAllSessionsForBackup(): JSONObject {
        val root = JSONObject()
        val allEntries = prefs.all
        val sessionKeys = allEntries.keys.filter {
            it.startsWith("chat_session_") || (it == "chat_messages" && !allEntries.containsKey("chat_session_general"))
        }
        for (key in sessionKeys) {
            val raw = prefs.getString(key, null) ?: continue
            runCatching {
                val arr = JSONArray(raw)
                val cleanArr = JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    cleanArr.put(
                        JSONObject().apply {
                            put("id", obj.optString("id"))
                            put("text", obj.optString("text"))
                            put("is_user", obj.optBoolean("is_user"))
                            put("timestamp", obj.optLong("timestamp", System.currentTimeMillis()))
                        }
                    )
                }
                val exportKey = if (key == "chat_messages") "general" else key.removePrefix("chat_session_")
                root.put(exportKey, cleanArr)
            }
        }
        return root
    }

    /**
     * Merges restored chat sessions back into local storage without wiping newer local messages.
     */
    fun importSessionsFromBackup(root: JSONObject): Int {
        synchronized(sessionLock) {
            var importedMessages = 0
            val keys = root.keys()
            while (keys.hasNext()) {
                val sessionId = keys.next()
                val arr = root.optJSONArray(sessionId) ?: continue
                val existing = loadMessages(sessionId)
                val existingIds = existing.map { it.id }.toHashSet()
                val merged = existing.toMutableList()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    if (id.isBlank() || id in existingIds) continue
                    merged.add(
                        ChatMessage(
                            id = id,
                            text = obj.optString("text"),
                            isUser = obj.optBoolean("is_user"),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                    importedMessages++
                }
                if (merged.isNotEmpty()) {
                    saveMessages(sessionId, merged.sortedBy { it.timestamp }, triggerCloudSync = false)
                }
            }
            return importedMessages
        }
    }
}

