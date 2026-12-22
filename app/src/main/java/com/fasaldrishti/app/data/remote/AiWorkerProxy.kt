package com.fasaldrishti.app.data.remote

import com.fasaldrishti.app.data.local.AiConfigManager
import com.fasaldrishti.app.data.local.CloudBackupPreferences
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Routes Default Mode AI requests through the authenticated Cloudflare Worker (`/ai/proxy`)
 * so provider API keys stay strictly on the server as Cloudflare Secrets and never ship to clients.
 * Custom BYOK Mode bypasses this proxy and uses the user's local keys directly.
 */
object AiWorkerProxy {

    fun isDefaultProxyMode(aiConfigManager: AiConfigManager?): Boolean {
        return aiConfigManager?.configState?.value?.isCustomMode != true
    }

    suspend fun buildProxyRequest(
        aiConfigManager: AiConfigManager?,
        supabaseManager: SupabaseManager?,
        provider: String,
        model: String,
        payload: JSONObject
    ): Request {
        val workerBaseUrl = aiConfigManager?.getWorkerBaseUrl()
            ?: CloudBackupPreferences.DEFAULT_AI_DATA_WORKER_URL
        val accessToken = supabaseManager?.getValidAccessToken()
        val userId = supabaseManager?.currentUser?.value?.id ?: ""

        val envelope = JSONObject().apply {
            put("provider", provider)
            put("model", model)
            put("payload", payload)
        }

        val builder = Request.Builder()
            .url("$workerBaseUrl/ai/proxy")
            .addHeader("Content-Type", "application/json")
            .post(envelope.toString().toRequestBody("application/json".toMediaType()))

        if (!accessToken.isNullOrBlank()) {
            builder.addHeader("Authorization", "Bearer $accessToken")
        }
        if (userId.isNotBlank()) {
            builder.addHeader("X-User-Id", userId)
        }
        return builder.build()
    }
}
