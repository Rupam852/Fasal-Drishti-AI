package com.fasaldrishti.app.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.fasaldrishti.app.FasalDrishtiApp
import com.fasaldrishti.app.data.local.AiLoadBalancer
import com.fasaldrishti.app.data.local.AiProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

/**
 * Shared 4-provider Round-Robin AI helper (Gemini / Groq / Cloudflare / NVIDIA)
 * used by Medicine Bottle Scanner, Spread Risk Predictor, Mandi Profit Advisor, and Scheme Matcher.
 */
object SmartAiHelper {

    suspend fun ask(
        app: FasalDrishtiApp,
        contextTitle: String,
        prompt: String,
        language: String = "English",
        imageFile: File? = null,
        useRawVisionPrompt: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        // Fail fast when offline so the user doesn't wait 15–30s across 4 provider timeouts.
        if (!app.networkMonitor.isConnected.value) {
            return@withContext Result.failure(Exception("No internet connection. Please connect and try again."))
        }
        val b64 = imageFile?.takeIf { it.exists() }?.let { encodeImage(it) }
        val baseOrder = AiLoadBalancer.nextOrder()
        // For image requests skip text-only NVIDIA; for raw non-crop vision prompts (e.g. medicine label)
        // skip Gemini's crop-only prompt wrapper so the label photo is never rejected as "non-crop".
        val order = baseOrder.filter { provider ->
            if (b64 != null && provider == AiProvider.NVIDIA) false
            else if (useRawVisionPrompt && provider == AiProvider.GEMINI) false
            else true
        }
        var lastError: Exception = Exception("All AI providers unavailable")

        for (provider in order) {
            val res = when (provider) {
                AiProvider.GEMINI -> app.geminiClient.getAgronomyAdvice(
                    primaryClass = contextTitle,
                    confidence = 0.95f,
                    query = prompt,
                    language = language,
                    base64Image = b64
                )
                AiProvider.GROQ -> app.groqClient.getAgronomyAdvice(
                    primaryClass = contextTitle,
                    confidence = 0.95f,
                    query = prompt,
                    language = language,
                    base64Image = b64
                )
                AiProvider.CLOUDFLARE -> app.cloudflareAiClient.getAgronomyAdvice(
                    primaryClass = contextTitle,
                    confidence = 0.95f,
                    query = prompt,
                    language = language,
                    base64Image = b64
                )
                AiProvider.NVIDIA -> {
                    val nvRes = app.nvidiaClient.getAgronomyAdvice(
                        primaryClass = contextTitle,
                        confidence = 0.95f,
                        query = prompt,
                        language = language
                    )
                    val txt = nvRes.getOrNull().orEmpty()
                    // Reject NvidiaClient's canned missing-key fallback so real providers still run
                    if (nvRes.isSuccess && (txt.contains("API key not configured", ignoreCase = true) || txt.contains("General Agronomic", ignoreCase = true))) {
                        Result.failure(Exception("NVIDIA key missing"))
                    } else {
                        nvRes
                    }
                }
            }
            if (res.isSuccess && !res.getOrNull().isNullOrBlank()) {
                return@withContext res
            }
            res.exceptionOrNull()?.let { lastError = Exception(it.message ?: "AI error") }
        }
        Result.failure(lastError)
    }

    private fun encodeImage(file: File): String {
        val bmp = BitmapFactory.decodeFile(file.absolutePath)
            ?: return Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        val maxDim = max(bmp.width, bmp.height)
        val target = 768
        val scaled = if (maxDim > target) {
            val s = target.toFloat() / maxDim
            Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
        } else bmp
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
