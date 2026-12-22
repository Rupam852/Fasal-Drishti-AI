package com.fasaldrishti.app.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.fasaldrishti.app.data.local.AiConfigManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Cloudflare Workers AI Multimodal Vision Client (3rd-priority edge backup, 10,000 Neurons/day free).
 * Verified live: @cf/meta/llama-4-scout-17b-16e-instruct (~1.42s latency).
 */
class CloudflareAiClient(
    private val supabaseManager: SupabaseManager? = null,
    private val aiConfigManager: AiConfigManager? = null
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private suspend fun resolveAccountId(): String {
        val config = aiConfigManager?.configState?.value
        if (config?.isCustomMode == true && config.cloudflareAccountId.isNotBlank()) {
            return config.cloudflareAccountId.trim()
        }
        return supabaseManager?.getRemoteConfig("cloudflare_account_id", "") ?: ""
    }

    private suspend fun resolveApiToken(): String {
        val config = aiConfigManager?.configState?.value
        if (config?.isCustomMode == true && config.cloudflareApiToken.isNotBlank()) {
            return config.cloudflareApiToken.trim()
        }
        return supabaseManager?.getRemoteConfig("cloudflare_api_token", "") ?: ""
    }

    private suspend fun resolveModelName(): String {
        val config = aiConfigManager?.configState?.value
        if (config?.isCustomMode == true && config.cloudflareModel.isNotBlank()) {
            return config.cloudflareModel.trim()
        }
        val remote = supabaseManager?.getRemoteConfig("cloudflare_model_name", "") ?: ""
        return if (remote.isNotBlank()) remote.trim() else "@cf/meta/llama-4-scout-17b-16e-instruct"
    }

    private fun compressAndEncodeImage(imageFile: File): String {
        val originalBitmap = BitmapFactory.decodeFile(imageFile.absolutePath)
            ?: return Base64.encodeToString(imageFile.readBytes(), Base64.NO_WRAP)

        val width = originalBitmap.width
        val height = originalBitmap.height
        val maxDim = max(width, height)
        val targetDim = 768

        val resizedBitmap = if (maxDim > targetDim) {
            val scale = targetDim.toFloat() / maxDim
            Bitmap.createScaledBitmap(originalBitmap, (width * scale).toInt(), (height * scale).toInt(), true)
        } else {
            originalBitmap
        }

        val outputStream = ByteArrayOutputStream()
        resizedBitmap.compress(Bitmap.CompressFormat.JPEG, 82, outputStream)
        val bytes = outputStream.toByteArray()
        if (resizedBitmap !== originalBitmap) resizedBitmap.recycle()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    suspend fun verifyCropDiagnosis(
        imageFile: File,
        initialCropName: String? = null,
        initialDiseaseName: String? = null,
        initialConfidence: Float? = null
    ): Result<FallbackScanDiagnosis> = withContext(Dispatchers.IO) {
        try {
            val useProxy = AiWorkerProxy.isDefaultProxyMode(aiConfigManager)
            val accountId = if (useProxy) "" else resolveAccountId()
            val apiToken = if (useProxy) "" else resolveApiToken()
            if ((!useProxy && (accountId.isBlank() || apiToken.isBlank())) || !imageFile.exists()) {
                return@withContext Result.failure(Exception("Cloudflare Workers AI credentials not configured"))
            }

            val model = resolveModelName()
            val apiUrl = "https://api.cloudflare.com/client/v4/accounts/$accountId/ai/run/$model"
            val base64Image = compressAndEncodeImage(imageFile)
            val initialContext = if (!initialCropName.isNullOrBlank()) {
                "Preliminary on-device scan: $initialCropName - ${initialDiseaseName ?: "Unknown"} (${((initialConfidence ?: 0.5f) * 100).toInt()}%)"
            } else {
                "No preliminary scan available."
            }

            val prompt = """
                You are 'Fasal Drishti' Senior Multimodal Agronomist & Plant Pathologist.
                $initialContext
                Carefully examine the uploaded photo.
                - If it is NOT a real agricultural plant/crop leaf, fruit, or tree (e.g., person, room, wall, car, pet, screen, logo, blur):
                  Return ONLY valid JSON:
                  {"crop_name":"Non-Crop Object","disease_name":"No Plant Leaf Detected","severity":"Invalid","confidence":0.10,"symptoms":"No agricultural crop leaf was detected in this photo.","treatment":"Please capture a clear, well-lit photo of a crop leaf and scan again."}
                - If it IS a real agricultural plant/crop leaf:
                  Return ONLY valid JSON:
                  {"crop_name":"Tomato","disease_name":"Early Blight","severity":"Moderate","confidence":0.92,"symptoms":"Observed foliar lesions...","treatment":"• Chemical: ...\n• 15L Tank Dose: ...\n• Field Acre Dose: ...\n• Spray Timing: ...\n• Resistance Rotation: ...","prevention":"• Organic Remedy: ...\n• Crop Sanitation: ...\n• Harvest Safety (PHI): ..."}
                Use severity in: None, Low, Moderate, Severe, Invalid.
            """.trimIndent()

            val jsonBody = JSONObject().apply {
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", prompt)
                            })
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$base64Image")
                                })
                            })
                        })
                    })
                })
                put("max_tokens", 1024)
            }

            val request = if (useProxy) {
                AiWorkerProxy.buildProxyRequest(aiConfigManager, supabaseManager, "cloudflare", model, jsonBody)
            } else {
                Request.Builder()
                    .url(apiUrl)
                    .addHeader("Authorization", "Bearer $apiToken")
                    .addHeader("Content-Type", "application/json")
                    .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                    .build()
            }

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    val resultObj = JSONObject(bodyStr).optJSONObject("result")
                    val content = resultObj
                        ?.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content", "")
                        ?.ifBlank { resultObj.optString("response", "") }
                        ?: ""
                    val parsed = parseDiagnosisJson(content)
                    if (parsed != null) {
                        return@withContext Result.success(parsed)
                    }
                } else {
                    android.util.Log.w("CloudflareAiClient", "HTTP ${response.code}: $bodyStr")
                }
                Unit
            }

            Result.failure(Exception("Cloudflare Workers AI verification unavailable"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAgronomyAdvice(
        primaryClass: String,
        confidence: Float,
        query: String,
        language: String,
        base64Image: String? = null,
        base64Images: List<String> = emptyList(),
        conversationHistory: List<com.fasaldrishti.app.domain.model.ChatMessage> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val useProxy = AiWorkerProxy.isDefaultProxyMode(aiConfigManager)
            val accountId = if (useProxy) "" else resolveAccountId()
            val apiToken = if (useProxy) "" else resolveApiToken()
            if (!useProxy && (accountId.isBlank() || apiToken.isBlank())) {
                return@withContext Result.failure(Exception("Cloudflare Workers AI credentials not configured"))
            }

            val model = resolveModelName()
            val apiUrl = "https://api.cloudflare.com/client/v4/accounts/$accountId/ai/run/$model"
            val images = if (base64Images.isNotEmpty()) base64Images else if (!base64Image.isNullOrBlank()) listOf(base64Image) else emptyList()
            val systemPrompt = "You are 'Fasal Drishti' AI Salahkar, an expert Indian agronomist. Respond clearly in $language. Context: $primaryClass (${(confidence * 100).toInt()}%). Give concise, practical farming advice."

            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                conversationHistory.takeLast(6).forEach { msg ->
                    put(JSONObject().apply {
                        put("role", if (msg.isUser) "user" else "assistant")
                        put("content", msg.text)
                    })
                }
                put(JSONObject().apply {
                    put("role", "user")
                    if (images.isEmpty()) {
                        put("content", query)
                    } else {
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", query)
                            })
                            images.take(2).forEach { b64 ->
                                val dataUrl = if (b64.startsWith("data:")) b64 else "data:image/jpeg;base64,$b64"
                                put(JSONObject().apply {
                                    put("type", "image_url")
                                    put("image_url", JSONObject().apply { put("url", dataUrl) })
                                })
                            }
                        })
                    }
                })
            }

            val jsonBody = JSONObject().apply {
                put("messages", messages)
                put("max_tokens", 900)
            }

            val request = if (useProxy) {
                AiWorkerProxy.buildProxyRequest(aiConfigManager, supabaseManager, "cloudflare", model, jsonBody)
            } else {
                Request.Builder()
                    .url(apiUrl)
                    .addHeader("Authorization", "Bearer $apiToken")
                    .addHeader("Content-Type", "application/json")
                    .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                    .build()
            }

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    val resultObj = JSONObject(bodyStr).optJSONObject("result")
                    val content = resultObj
                        ?.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content", "")
                        ?.ifBlank { resultObj.optString("response", "") }
                        ?: ""
                    if (content.isNotBlank()) return@withContext Result.success(content.trim())
                }
                Unit
            }
            Result.failure(Exception("Cloudflare chat unavailable"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseDiagnosisJson(rawText: String): FallbackScanDiagnosis? {
        if (rawText.isBlank()) return null
        val start = rawText.indexOf('{')
        val end = rawText.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return try {
            val obj = JSONObject(rawText.substring(start, end + 1))
            val crop = obj.optString("crop_name", "Crop")
            val disease = obj.optString("disease_name", "Unknown")
            val severity = obj.optString("severity", "Moderate")
            val confidence = obj.optDouble("confidence", 0.90).toFloat().coerceIn(0f, 1f)
            val symptoms = obj.optString("symptoms", "")
            val treatment = obj.optString("treatment", "")
            val prevention = obj.optString("prevention", "")
            val combinedTreatment = if (prevention.isNotBlank() && !treatment.contains("[ORGANIC]")) {
                "$treatment\n\n[ORGANIC]\n$prevention".trim()
            } else {
                treatment
            }
            FallbackScanDiagnosis(
                cropName = crop,
                diseaseName = disease,
                severity = severity,
                confidence = confidence,
                symptoms = symptoms,
                treatment = combinedTreatment
            )
        } catch (_: Exception) {
            null
        }
    }
}
