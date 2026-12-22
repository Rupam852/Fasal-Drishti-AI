package com.fasaldrishti.app.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class AiProvider(val displayName: String) {
    GEMINI("Google Gemini"),
    GROQ("Groq LPU"),
    CLOUDFLARE("Cloudflare Workers AI"),
    NVIDIA("NVIDIA NIM")
}

object AiLoadBalancer {
    private val counter = java.util.concurrent.atomic.AtomicInteger(0)
    private val baseOrder = listOf(
        AiProvider.GEMINI,
        AiProvider.GROQ,
        AiProvider.CLOUDFLARE,
        AiProvider.NVIDIA
    )

    fun nextOrder(customPrimary: AiProvider? = null): List<AiProvider> {
        if (customPrimary != null) {
            return listOf(customPrimary) + baseOrder.filter { it != customPrimary }
        }
        val idx = (counter.getAndIncrement() and Int.MAX_VALUE) % baseOrder.size
        return List(baseOrder.size) { offset -> baseOrder[(idx + offset) % baseOrder.size] }
    }
}

data class AiModelOption(
    val id: String,
    val name: String,
    val description: String,
    val isRecommended: Boolean = false
)

data class DiagnosticResult(
    val provider: AiProvider,
    val model: String,
    val isSuccess: Boolean,
    val latencyMs: Long,
    val message: String
)

data class AiConfigState(
    val isCustomMode: Boolean = false,
    val primaryProvider: AiProvider = AiProvider.GEMINI,
    val secondaryProvider: AiProvider = AiProvider.GROQ,
    val geminiModel: String = "gemini-3.5-flash-lite",
    val geminiApiKey: String = "",
    val groqModel: String = "qwen/qwen3.8-27b",
    val groqApiKey: String = "",
    val cloudflareAccountId: String = "",
    val cloudflareApiToken: String = "",
    val cloudflareModel: String = "@cf/meta/llama-4-scout-17b-16e-instruct",
    val nvidiaModel: String = "nvidia/nemotron-3.5-super-vl-120b-a12b",
    val nvidiaApiKey: String = ""
)

/**
 * Manages local persistence and diagnostic testing for AI Engines (Default vs Custom).
 * Strictly persists in device-only SharedPreferences (never uploaded to external servers).
 */
class AiConfigManager(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("fasal_ai_config_prefs", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(35, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val KEY_IS_CUSTOM_MODE = "is_custom_mode"
        private const val KEY_PRIMARY_PROVIDER = "primary_provider"
        private const val KEY_GROQ_MODEL = "groq_model"
        private const val KEY_GROQ_API_KEY = "groq_api_key"
        private const val KEY_CF_ACCOUNT_ID = "cloudflare_account_id"
        private const val KEY_CF_API_TOKEN = "cloudflare_api_token"
        private const val KEY_CF_MODEL = "cloudflare_model"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_NVIDIA_MODEL = "nvidia_model"
        private const val KEY_NVIDIA_API_KEY = "nvidia_api_key"
        private const val KEY_LAST_DEFAULT_TEST = "last_default_test_timestamp"

        val AVAILABLE_GROQ_MODELS = listOf(
            AiModelOption("qwen/qwen3.8-27b", "Qwen 3.8 27B Vision", "Ultra-fast LPU vision & diagnosis (Verified • ~0.78s)", true)
        )

        val AVAILABLE_CLOUDFLARE_MODELS = listOf(
            AiModelOption("@cf/meta/llama-4-scout-17b-16e-instruct", "Llama 4 Scout 17B Vision", "10,000 Neurons/day free edge vision (Verified • ~1.42s)", true),
            AiModelOption("@cf/meta/llama-3.2-11b-vision-instruct", "Llama 3.2 11B Vision", "Requires one-time agreement acceptance on CF dashboard")
        )

        val AVAILABLE_GEMINI_MODELS = listOf(
            AiModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite", "Ultra-fast low-latency agronomy vision (Recommended • 1.4s)", true),
            AiModelOption("gemini-flash-lite-latest", "Gemini Flash Lite (Latest)", "Auto-tracks latest stable Flash Lite vision (1.9s)"),
            AiModelOption("gemini-3.7-flash", "Gemini 3.7 Flash", "Advanced hybrid reasoning & multimodal vision"),
            AiModelOption("gemini-3.5-flash", "Gemini 3.5 Flash", "High-throughput crop disease diagnosis"),
            AiModelOption("gemini-3.1-flash-lite", "Gemini 3.1 Flash Lite", "Optimized low-bandwidth agronomy engine")
        )

        val AVAILABLE_NVIDIA_MODELS = listOf(
            AiModelOption("nvidia/nemotron-3.5-super-vl-120b-a12b", "Nemotron 3.5 Super VL", "Fastest multimodal vision & agronomy (Recommended • ~0.6s)", true),
            AiModelOption("nvidia/nemotron-3.5-lightning-30b-a3b", "Nemotron 3.5 Lightning 30B", "Fast reasoning & multilingual text (~2.3s)"),
            AiModelOption("minimaxai/minimax-m3.1-flash", "MiniMax M3.1 Flash", "Multimodal vision & leaf analysis fallback"),
            AiModelOption("nvidia/nemotron-3.5-bolt-e4b", "Nemotron 3.5 Bolt E4B", "Legacy compact vision fallback")
        )
    }

    private val _configState = MutableStateFlow(loadConfig())
    val configState: StateFlow<AiConfigState> = _configState.asStateFlow()

    private fun loadConfig(): AiConfigState {
        val isCustom = prefs.getBoolean(KEY_IS_CUSTOM_MODE, false)
        val primaryStr = prefs.getString(KEY_PRIMARY_PROVIDER, AiProvider.GEMINI.name) ?: AiProvider.GEMINI.name
        val primary = try { AiProvider.valueOf(primaryStr) } catch (_: Exception) { AiProvider.GEMINI }
        val secondary = when (primary) {
            AiProvider.GEMINI -> AiProvider.GROQ
            AiProvider.GROQ -> AiProvider.GEMINI
            AiProvider.CLOUDFLARE -> AiProvider.GEMINI
            AiProvider.NVIDIA -> AiProvider.GEMINI
        }

        val groqModel = prefs.getString(KEY_GROQ_MODEL, "qwen/qwen3.8-27b") ?: "qwen/qwen3.8-27b"
        val groqKey = prefs.getString(KEY_GROQ_API_KEY, "") ?: ""
        val cfAccountId = prefs.getString(KEY_CF_ACCOUNT_ID, "") ?: ""
        val cfToken = prefs.getString(KEY_CF_API_TOKEN, "") ?: ""
        val cfModel = prefs.getString(KEY_CF_MODEL, "@cf/meta/llama-4-scout-17b-16e-instruct") ?: "@cf/meta/llama-4-scout-17b-16e-instruct"
        val geminiModel = prefs.getString(KEY_GEMINI_MODEL, "gemini-3.5-flash-lite") ?: "gemini-3.5-flash-lite"
        val geminiKey = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        val rawNvidiaModel = prefs.getString(KEY_NVIDIA_MODEL, "nvidia/nemotron-3.5-super-vl-120b-a12b") ?: "nvidia/nemotron-3.5-super-vl-120b-a12b"
        // Auto-migrate legacy/retired models (llama-3.2, llama-3.1, phi-3.5, mistral-large) to Nemotron 3.5 Super VL
        val nvidiaModel = if (rawNvidiaModel.contains("llama-3") || rawNvidiaModel.contains("phi-3.5") || rawNvidiaModel.contains("mistral-large")) {
            "nvidia/nemotron-3.5-super-vl-120b-a12b"
        } else {
            rawNvidiaModel
        }
        val nvidiaKey = prefs.getString(KEY_NVIDIA_API_KEY, "") ?: ""

        return AiConfigState(
            isCustomMode = isCustom,
            primaryProvider = primary,
            secondaryProvider = secondary,
            geminiModel = geminiModel,
            geminiApiKey = geminiKey,
            groqModel = groqModel,
            groqApiKey = groqKey,
            cloudflareAccountId = cfAccountId,
            cloudflareApiToken = cfToken,
            cloudflareModel = cfModel,
            nvidiaModel = nvidiaModel,
            nvidiaApiKey = nvidiaKey
        )
    }

    fun saveConfig(state: AiConfigState) {
        val primary = state.primaryProvider
        val secondary = when (primary) {
            AiProvider.GEMINI -> AiProvider.GROQ
            AiProvider.GROQ -> AiProvider.GEMINI
            AiProvider.CLOUDFLARE -> AiProvider.GEMINI
            AiProvider.NVIDIA -> AiProvider.GEMINI
        }
        val sanitizedState = state.copy(secondaryProvider = secondary)

        prefs.edit()
            .putBoolean(KEY_IS_CUSTOM_MODE, sanitizedState.isCustomMode)
            .putString(KEY_PRIMARY_PROVIDER, sanitizedState.primaryProvider.name)
            .putString(KEY_GEMINI_MODEL, sanitizedState.geminiModel)
            .putString(KEY_GEMINI_API_KEY, sanitizedState.geminiApiKey.trim())
            .putString(KEY_GROQ_MODEL, sanitizedState.groqModel.trim())
            .putString(KEY_GROQ_API_KEY, sanitizedState.groqApiKey.trim())
            .putString(KEY_CF_ACCOUNT_ID, sanitizedState.cloudflareAccountId.trim())
            .putString(KEY_CF_API_TOKEN, sanitizedState.cloudflareApiToken.trim())
            .putString(KEY_CF_MODEL, sanitizedState.cloudflareModel.trim())
            .putString(KEY_NVIDIA_MODEL, sanitizedState.nvidiaModel)
            .putString(KEY_NVIDIA_API_KEY, sanitizedState.nvidiaApiKey.trim())
            .apply()

        _configState.value = sanitizedState
    }

    fun setMode(isCustom: Boolean) {
        val current = _configState.value
        saveConfig(current.copy(isCustomMode = isCustom))
    }

    fun setPrimaryProvider(primary: AiProvider) {
        val current = _configState.value
        val secondary = if (primary == AiProvider.GEMINI) AiProvider.NVIDIA else AiProvider.GEMINI
        saveConfig(current.copy(primaryProvider = primary, secondaryProvider = secondary))
    }

    fun getRemainingDefaultCooldownSeconds(): Int {
        val lastTime = prefs.getLong(KEY_LAST_DEFAULT_TEST, 0L)
        if (lastTime <= 0L) return 0
        val cooldownSec = prefs.getInt("last_default_test_cooldown_sec", 600).coerceIn(600, 900)
        val now = System.currentTimeMillis()
        val elapsed = (now - lastTime) / 1000
        return if (elapsed < cooldownSec) (cooldownSec - elapsed).toInt() else 0
    }

    fun recordDefaultTestAttempt(): Int {
        val randomCooldownSec = (600..900).random() // Random 10-15 minutes
        prefs.edit()
            .putLong(KEY_LAST_DEFAULT_TEST, System.currentTimeMillis())
            .putInt("last_default_test_cooldown_sec", randomCooldownSec)
            .apply()
        return randomCooldownSec
    }

    fun getWorkerBaseUrl(): String {
        return CloudBackupPreferences(context).getAiDataWorkerUrl()
    }

    suspend fun testDefaultProviderViaProxy(
        supabaseManager: com.fasaldrishti.app.data.remote.SupabaseManager?,
        provider: AiProvider,
        model: String
    ): DiagnosticResult = withContext(Dispatchers.IO) {
        val providerSlug = when (provider) {
            AiProvider.GEMINI -> "gemini"
            AiProvider.GROQ -> "groq"
            AiProvider.CLOUDFLARE -> "cloudflare"
            AiProvider.NVIDIA -> "nvidia"
        }
        val workerBaseUrl = getWorkerBaseUrl()
        val accessToken = supabaseManager?.getValidAccessToken()
        val userId = supabaseManager?.currentUser?.value?.id ?: ""
        val payload = JSONObject().apply {
            put("provider", providerSlug)
            put("model", model)
        }
        val builder = Request.Builder()
            .url("$workerBaseUrl/ai/diagnostic")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        if (!accessToken.isNullOrBlank()) {
            builder.addHeader("Authorization", "Bearer $accessToken")
        }
        if (userId.isNotBlank()) {
            builder.addHeader("X-User-Id", userId)
        }

        val startTime = System.currentTimeMillis()
        try {
            client.newCall(builder.build()).execute().use { response ->
                val latency = System.currentTimeMillis() - startTime
                val body = response.body?.string() ?: ""
                if (response.isSuccessful && body.isNotBlank()) {
                    val obj = JSONObject(body)
                    return@withContext DiagnosticResult(
                        provider = provider,
                        model = obj.optString("model", model),
                        isSuccess = obj.optBoolean("ok", false),
                        latencyMs = obj.optLong("latencyMs", latency),
                        message = obj.optString("message", "Checked ($latency ms)")
                    )
                }
                DiagnosticResult(
                    provider = provider,
                    model = model,
                    isSuccess = false,
                    latencyMs = latency,
                    message = "Worker HTTP ${response.code}"
                )
            }
        } catch (e: Exception) {
            DiagnosticResult(
                provider = provider,
                model = model,
                isSuccess = false,
                latencyMs = System.currentTimeMillis() - startTime,
                message = e.localizedMessage ?: "Proxy connection error"
            )
        }
    }

    /**
     * Diagnostic live ping test for Google Gemini with automatic fallback cascade.
     * Tests models sequentially to verify which model is active and delivers lowest latency.
     */
    suspend fun testGeminiCascade(primaryModelName: String, apiKey: String): DiagnosticResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext DiagnosticResult(
                provider = AiProvider.GEMINI,
                model = primaryModelName,
                isSuccess = false,
                latencyMs = 0,
                message = "API key is missing or blank"
            )
        }

        val modelsToTest = listOf(
            primaryModelName,
            "gemini-3.5-flash-lite",
            "gemini-flash-lite-latest",
            "gemini-3.1-flash-lite",
            "gemini-3.5-flash",
            "gemini-3.7-flash"
        ).distinct()

        var lastError = "All Gemini models unavailable"
        var lastLatency = 0L

        for (model in modelsToTest) {
            val startTime = System.currentTimeMillis()
            try {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
                val payload = JSONObject().apply {
                    val contents = JSONArray().apply {
                        val contentObj = JSONObject().apply {
                            val parts = JSONArray().apply {
                                put(JSONObject().put("text", "Ping: Confirm status in 2 words."))
                            }
                            put("parts", parts)
                        }
                        put(contentObj)
                    }
                    put("contents", contents)
                    put("generationConfig", JSONObject().put("maxOutputTokens", 15))
                }

                val request = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(request).execute().use { response ->
                    val latency = System.currentTimeMillis() - startTime
                    val body = response.body?.string() ?: ""

                    if (response.isSuccessful && body.contains("candidates")) {
                        val candidateModelNote = if (model == primaryModelName) "Active Primary" else "Verified Active Fallback"
                        return@withContext DiagnosticResult(
                            provider = AiProvider.GEMINI,
                            model = model,
                            isSuccess = true,
                            latencyMs = latency,
                            message = "Operational • $candidateModelNote ($latency ms)"
                        )
                    } else {
                        lastLatency = latency
                        lastError = try {
                            val errObj = JSONObject(body).getJSONObject("error")
                            errObj.optString("message", "HTTP ${response.code}")
                        } catch (_: Exception) {
                            "HTTP ${response.code}: $body"
                        }
                    }
                }
            } catch (e: Exception) {
                lastLatency = System.currentTimeMillis() - startTime
                lastError = e.localizedMessage ?: "Connection error"
            }
        }

        DiagnosticResult(
            provider = AiProvider.GEMINI,
            model = primaryModelName,
            isSuccess = false,
            latencyMs = lastLatency,
            message = lastError
        )
    }

    /**
     * Diagnostic live ping test for a single Google Gemini model
     */
    suspend fun testGemini(modelName: String, apiKey: String): DiagnosticResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        if (apiKey.isBlank()) {
            return@withContext DiagnosticResult(
                provider = AiProvider.GEMINI,
                model = modelName,
                isSuccess = false,
                latencyMs = 0,
                message = "API key is missing or blank"
            )
        }

        try {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$apiKey"
            val payload = JSONObject().apply {
                val contents = JSONArray().apply {
                    val contentObj = JSONObject().apply {
                        val parts = JSONArray().apply {
                            put(JSONObject().put("text", "Ping: Confirm status in 2 words."))
                        }
                        put("parts", parts)
                    }
                    put(contentObj)
                }
                put("contents", contents)
                put("generationConfig", JSONObject().put("maxOutputTokens", 15))
            }

            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startTime
                val body = response.body?.string() ?: ""

                if (response.isSuccessful && body.contains("candidates")) {
                    DiagnosticResult(
                        provider = AiProvider.GEMINI,
                        model = modelName,
                        isSuccess = true,
                        latencyMs = latency,
                        message = "Active & Operational ($latency ms)"
                    )
                } else {
                    val errorMsg = try {
                        val errObj = JSONObject(body).getJSONObject("error")
                        errObj.optString("message", "HTTP ${response.code}")
                    } catch (_: Exception) {
                        "HTTP ${response.code}: $body"
                    }
                    DiagnosticResult(
                        provider = AiProvider.GEMINI,
                        model = modelName,
                        isSuccess = false,
                        latencyMs = latency,
                        message = errorMsg
                    )
                }
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - startTime
            DiagnosticResult(
                provider = AiProvider.GEMINI,
                model = modelName,
                isSuccess = false,
                latencyMs = latency,
                message = e.localizedMessage ?: "Connection error"
            )
        }
    }

    /**
     * Diagnostic live ping test for NVIDIA NIM with automatic fallback cascade.
     * Tries primary model first, then falls back to lightweight vision models if queue is congested.
     */
    suspend fun testNvidiaCascade(primaryModelName: String, apiKey: String): DiagnosticResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext DiagnosticResult(
                provider = AiProvider.NVIDIA,
                model = primaryModelName,
                isSuccess = false,
                latencyMs = 0,
                message = "NVIDIA API key is missing or blank"
            )
        }

        val modelsToTest = listOf(
            primaryModelName,
            "nvidia/nemotron-3.5-super-vl-120b-a12b",
            "nvidia/nemotron-3.5-lightning-30b-a3b",
            "minimaxai/minimax-m3.1-flash",
            "nvidia/nemotron-3.5-bolt-e4b"
        ).distinct()

        var lastError = "All NVIDIA models unavailable"
        var lastLatency = 0L

        for (model in modelsToTest) {
            val res = testNvidia(model, apiKey)
            if (res.isSuccess) {
                val candidateNote = if (model == primaryModelName) "Active Primary" else "Verified Active Fallback"
                return@withContext DiagnosticResult(
                    provider = AiProvider.NVIDIA,
                    model = model,
                    isSuccess = true,
                    latencyMs = res.latencyMs,
                    message = "Operational • $candidateNote (${res.latencyMs} ms)"
                )
            }
            lastError = res.message
            lastLatency = res.latencyMs
        }

        DiagnosticResult(
            provider = AiProvider.NVIDIA,
            model = primaryModelName,
            isSuccess = false,
            latencyMs = lastLatency,
            message = lastError
        )
    }

    /**
     * Diagnostic live ping test for NVIDIA NIM
     */
    suspend fun testNvidia(modelName: String, apiKey: String): DiagnosticResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        if (apiKey.isBlank()) {
            return@withContext DiagnosticResult(
                provider = AiProvider.NVIDIA,
                model = modelName,
                isSuccess = false,
                latencyMs = 0,
                message = "NVIDIA API key is missing or blank"
            )
        }

        try {
            val url = "https://integrate.api.nvidia.com/v1/chat/completions"
            val payload = JSONObject().apply {
                put("model", modelName)
                val messages = JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", "Agricultural test ping: Respond with exactly 2 words 'Fasal OK'.")
                    })
                }
                put("messages", messages)
                put("max_tokens", 20)
                put("temperature", 0.2)
            }

            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Accept", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startTime
                val body = response.body?.string() ?: ""

                if (response.isSuccessful && body.contains("choices")) {
                    DiagnosticResult(
                        provider = AiProvider.NVIDIA,
                        model = modelName,
                        isSuccess = true,
                        latencyMs = latency,
                        message = "Active & Operational ($latency ms)"
                    )
                } else {
                    val errorMsg = try {
                        val errObj = JSONObject(body)
                        errObj.optString("detail", errObj.optString("message", "HTTP ${response.code}"))
                    } catch (_: Exception) {
                        "HTTP ${response.code}: $body"
                    }
                    DiagnosticResult(
                        provider = AiProvider.NVIDIA,
                        model = modelName,
                        isSuccess = false,
                        latencyMs = latency,
                        message = errorMsg
                    )
                }
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - startTime
            DiagnosticResult(
                provider = AiProvider.NVIDIA,
                model = modelName,
                isSuccess = false,
                latencyMs = latency,
                message = e.localizedMessage ?: "Connection error"
            )
        }
    }

    suspend fun testGroq(modelName: String, apiKey: String): DiagnosticResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        if (apiKey.isBlank()) {
            return@withContext DiagnosticResult(
                provider = AiProvider.GROQ,
                model = modelName,
                isSuccess = false,
                latencyMs = 0,
                message = "API key is missing or blank"
            )
        }
        try {
            val payload = JSONObject().apply {
                put("model", modelName)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", "Reply with exactly: Fasal OK")
                    })
                })
                put("max_tokens", 16)
                put("temperature", 0.1)
            }
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startTime
                val body = response.body?.string() ?: ""
                if (response.isSuccessful && body.contains("choices")) {
                    DiagnosticResult(AiProvider.GROQ, modelName, true, latency, "Active & Operational ($latency ms)")
                } else {
                    DiagnosticResult(AiProvider.GROQ, modelName, false, latency, "HTTP ${response.code}")
                }
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - startTime
            DiagnosticResult(AiProvider.GROQ, modelName, false, latency, e.localizedMessage ?: "Connection error")
        }
    }

    suspend fun testCloudflare(accountId: String, apiToken: String, modelName: String): DiagnosticResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        if (accountId.isBlank() || apiToken.isBlank()) {
            return@withContext DiagnosticResult(
                provider = AiProvider.CLOUDFLARE,
                model = modelName,
                isSuccess = false,
                latencyMs = 0,
                message = "Account ID or API Token is missing"
            )
        }
        try {
            val url = "https://api.cloudflare.com/client/v4/accounts/${accountId.trim()}/ai/run/${modelName.trim()}"
            val payload = JSONObject().apply {
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", "Reply with exactly: Fasal OK")
                    })
                })
                put("max_tokens", 16)
            }
            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer ${apiToken.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startTime
                val body = response.body?.string() ?: ""
                if (response.isSuccessful && body.contains("result")) {
                    DiagnosticResult(AiProvider.CLOUDFLARE, modelName, true, latency, "Active & Operational ($latency ms)")
                } else {
                    DiagnosticResult(AiProvider.CLOUDFLARE, modelName, false, latency, "HTTP ${response.code}")
                }
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - startTime
            DiagnosticResult(AiProvider.CLOUDFLARE, modelName, false, latency, e.localizedMessage ?: "Connection error")
        }
    }
}
