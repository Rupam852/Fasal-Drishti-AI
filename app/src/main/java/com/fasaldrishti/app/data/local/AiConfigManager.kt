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
    OPENROUTER("OpenRouter"),
    GEMINI("Google Gemini"),
    NVIDIA("NVIDIA NIM")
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
    val primaryProvider: AiProvider = AiProvider.OPENROUTER,
    val secondaryProvider: AiProvider = AiProvider.GEMINI,
    val openRouterModel: String = "google/gemma-4-26b-a4b-it:free",
    val openRouterApiKey: String = "",
    val geminiModel: String = "gemini-3.5-flash-lite",
    val geminiApiKey: String = "",
    val nvidiaModel: String = "nvidia/nemotron-3.5-bolt-e4b",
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
        private const val KEY_OPENROUTER_MODEL = "openrouter_model"
        private const val KEY_OPENROUTER_API_KEY = "openrouter_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_NVIDIA_MODEL = "nvidia_model"
        private const val KEY_NVIDIA_API_KEY = "nvidia_api_key"
        private const val KEY_LAST_DEFAULT_TEST = "last_default_test_timestamp"

        val AVAILABLE_OPENROUTER_MODELS = listOf(
            AiModelOption("google/gemma-4-26b-a4b-it:free", "Gemma 4 26B A4B (Free)", "Free Google multimodal vision model (Recommended)", true),
            AiModelOption("nvidia/nemotron-3.5-super-vl:free", "Nemotron 3.5 Super VL (Free)", "Free NVIDIA multimodal vision model (1M ctx)"),
            AiModelOption("nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free", "Nemotron 3 Nano Omni (Free)", "Free omni-modal reasoning model"),
            AiModelOption("openrouter/free", "OpenRouter Free Router", "Auto-routes to an available free vision model")
        )

        val AVAILABLE_GEMINI_MODELS = listOf(
            AiModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite", "Ultra-fast low-latency agronomy vision (Recommended • 1.4s)", true),
            AiModelOption("gemini-flash-lite-latest", "Gemini Flash Lite (Latest)", "Auto-tracks latest stable Flash Lite vision (1.9s)"),
            AiModelOption("gemini-3.7-flash", "Gemini 3.7 Flash", "Advanced hybrid reasoning & multimodal vision"),
            AiModelOption("gemini-3.5-flash", "Gemini 3.5 Flash", "High-throughput crop disease diagnosis"),
            AiModelOption("gemini-3.1-flash-lite", "Gemini 3.1 Flash Lite", "Optimized low-bandwidth agronomy engine")
        )

        val AVAILABLE_NVIDIA_MODELS = listOf(
            AiModelOption("nvidia/nemotron-3.5-bolt-e4b", "Nemotron 3.5 Bolt E4B", "Ultra-fast multimodal vision & agronomy (Recommended • ~1.4s)", true),
            AiModelOption("minimaxai/minimax-m3.1-flash", "MiniMax M3.1 Flash", "Low-latency multimodal vision & leaf analysis (~1.8s)"),
            AiModelOption("nvidia/nemotron-3.5-lightning-30b-a3b", "Nemotron 3.5 Lightning 30B", "Fast reasoning & multilingual translation (~0.8s)"),
            AiModelOption("nvidia/nemotron-3.5-super-vl-120b-a12b", "Nemotron 3.5 Super VL", "Heavy MoE 120B multimodal fallback (Deep analysis • ~15s)")
        )
    }

    private val _configState = MutableStateFlow(loadConfig())
    val configState: StateFlow<AiConfigState> = _configState.asStateFlow()

    private fun loadConfig(): AiConfigState {
        val isCustom = prefs.getBoolean(KEY_IS_CUSTOM_MODE, false)
        val primaryStr = prefs.getString(KEY_PRIMARY_PROVIDER, AiProvider.OPENROUTER.name) ?: AiProvider.OPENROUTER.name
        val primary = try { AiProvider.valueOf(primaryStr) } catch (_: Exception) { AiProvider.OPENROUTER }
        val secondary = when (primary) {
            AiProvider.OPENROUTER -> AiProvider.GEMINI
            AiProvider.GEMINI -> AiProvider.NVIDIA
            AiProvider.NVIDIA -> AiProvider.GEMINI
        }

        val openRouterModel = prefs.getString(KEY_OPENROUTER_MODEL, "google/gemma-4-26b-a4b-it:free") ?: "google/gemma-4-26b-a4b-it:free"
        val openRouterKey = prefs.getString(KEY_OPENROUTER_API_KEY, "") ?: ""
        val geminiModel = prefs.getString(KEY_GEMINI_MODEL, "gemini-3.5-flash-lite") ?: "gemini-3.5-flash-lite"
        val geminiKey = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        val rawNvidiaModel = prefs.getString(KEY_NVIDIA_MODEL, "nvidia/nemotron-3.5-bolt-e4b") ?: "nvidia/nemotron-3.5-bolt-e4b"
        // Auto-migrate legacy/retired models (llama-3.2, llama-3.1, phi-3.5, mistral-large) to Nemotron 3.5 Bolt
        val nvidiaModel = if (rawNvidiaModel.contains("llama-3") || rawNvidiaModel.contains("phi-3.5") || rawNvidiaModel.contains("mistral-large")) {
            "nvidia/nemotron-3.5-bolt-e4b"
        } else {
            rawNvidiaModel
        }
        val nvidiaKey = prefs.getString(KEY_NVIDIA_API_KEY, "") ?: ""

        return AiConfigState(
            isCustomMode = isCustom,
            primaryProvider = primary,
            secondaryProvider = secondary,
            openRouterModel = openRouterModel,
            openRouterApiKey = openRouterKey,
            geminiModel = geminiModel,
            geminiApiKey = geminiKey,
            nvidiaModel = nvidiaModel,
            nvidiaApiKey = nvidiaKey
        )
    }

    fun saveConfig(state: AiConfigState) {
        val primary = state.primaryProvider
        val secondary = when (primary) {
            AiProvider.OPENROUTER -> AiProvider.GEMINI
            AiProvider.GEMINI -> AiProvider.NVIDIA
            AiProvider.NVIDIA -> AiProvider.GEMINI
        }
        val sanitizedState = state.copy(secondaryProvider = secondary)

        prefs.edit()
            .putBoolean(KEY_IS_CUSTOM_MODE, sanitizedState.isCustomMode)
            .putString(KEY_PRIMARY_PROVIDER, sanitizedState.primaryProvider.name)
            .putString(KEY_OPENROUTER_MODEL, sanitizedState.openRouterModel.trim())
            .putString(KEY_OPENROUTER_API_KEY, sanitizedState.openRouterApiKey.trim())
            .putString(KEY_GEMINI_MODEL, sanitizedState.geminiModel)
            .putString(KEY_GEMINI_API_KEY, sanitizedState.geminiApiKey.trim())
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
        val now = System.currentTimeMillis()
        val elapsed = (now - lastTime) / 1000
        return if (elapsed < 30) (30 - elapsed).toInt() else 0
    }

    fun recordDefaultTestAttempt() {
        prefs.edit().putLong(KEY_LAST_DEFAULT_TEST, System.currentTimeMillis()).apply()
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

                val response = client.newCall(request).execute()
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

            val response = client.newCall(request).execute()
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
            "nvidia/nemotron-3.5-bolt-e4b",
            "minimaxai/minimax-m3.1-flash",
            "nvidia/nemotron-3.5-lightning-30b-a3b",
            "nvidia/nemotron-3.5-super-vl-120b-a12b"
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

            val response = client.newCall(request).execute()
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
}
