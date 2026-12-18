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
        imageFile: File? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val b64 = imageFile?.takeIf { it.exists() }?.let { encodeImage(it) }
        val order = AiLoadBalancer.nextOrder()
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
                AiProvider.NVIDIA -> app.nvidiaClient.getAgronomyAdvice(
                    primaryClass = contextTitle,
                    confidence = 0.95f,
                    query = prompt,
                    language = language
                )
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
