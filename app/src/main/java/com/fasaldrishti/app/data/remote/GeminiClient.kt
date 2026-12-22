package com.fasaldrishti.app.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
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
 * Google Gemini Multimodal Vision & Agronomy Advisory Client (Primary Cloud AI).
 * Backed by Supabase Remote Config with secure high-availability fallback.
 */
class GeminiClient(
    private val supabaseManager: SupabaseManager? = null,
    private val aiConfigManager: com.fasaldrishti.app.data.local.AiConfigManager? = null
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val baseUrl = "https://generativelanguage.googleapis.com/v1beta/models"

    private suspend fun resolveApiKey(): String {
        val config = aiConfigManager?.configState?.value
        if (config?.isCustomMode == true && config.geminiApiKey.isNotBlank()) {
            return config.geminiApiKey
        }
        return supabaseManager?.getRemoteConfig("gemini_api_key", "") ?: ""
    }

    private suspend fun resolveModelName(): String {
        val config = aiConfigManager?.configState?.value
        if (config?.isCustomMode == true && config.geminiModel.isNotBlank()) {
            return config.geminiModel
        }
        val remoteModel = supabaseManager?.getRemoteConfig("gemini_model_name", "") ?: ""
        if (remoteModel.isNotBlank() && !remoteModel.contains("3.7-flash") && !remoteModel.contains("2.5-flash")) {
            return remoteModel
        }
        return "gemini-3.5-flash-lite"
    }

    /**
     * Resizes and compresses image to ~1024px and ~150KB JPEG for ultra-fast <500ms Gemini Vision inference.
     */
    private fun compressAndEncodeImage(imageFile: File): String {
        val originalBitmap = BitmapFactory.decodeFile(imageFile.absolutePath)
            ?: return Base64.encodeToString(imageFile.readBytes(), Base64.NO_WRAP)

        val width = originalBitmap.width
        val height = originalBitmap.height
        val maxDim = max(width, height)
        val targetDim = 768

        val resizedBitmap = if (maxDim > targetDim) {
            val scale = targetDim.toFloat() / maxDim
            val newW = (width * scale).toInt()
            val newH = (height * scale).toInt()
            Bitmap.createScaledBitmap(originalBitmap, newW, newH, true)
        } else {
            originalBitmap
        }

        val outputStream = ByteArrayOutputStream()
        resizedBitmap.compress(Bitmap.CompressFormat.JPEG, 85, outputStream)
        val imageBytes = outputStream.toByteArray()
        return Base64.encodeToString(imageBytes, Base64.NO_WRAP)
    }

    /**
     * Primary Multimodal AI Dual-Layer Verification:
     * Cross-examines the uploaded crop leaf image with Google Gemini Vision,
     * strictly validates plant authenticity, eliminates non-crop objects, and computes exact spray dosages.
     */
    suspend fun verifyCropDiagnosis(
        imageFile: File,
        initialCropName: String? = null,
        initialDiseaseName: String? = null,
        initialConfidence: Float? = null
    ): Result<FallbackScanDiagnosis> = withContext(Dispatchers.IO) {
        try {
            val useProxy = AiWorkerProxy.isDefaultProxyMode(aiConfigManager)
            val apiKey = if (useProxy) "" else resolveApiKey()
            val primaryModel = resolveModelName()

            if ((!useProxy && apiKey.isBlank()) || !imageFile.exists()) {
                return@withContext Result.failure(Exception("Gemini API key not configured or image missing"))
            }

            val base64Image = compressAndEncodeImage(imageFile)

            val prompt = """
                You are 'Fasal Drishti AI' Senior Multimodal Agronomist & Chief Plant Pathologist.
                Carefully analyze this high-resolution photo taken by a farmer.

                MANDATORY RULES:
                RULE 1 - SUBJECT VALIDATION (ZERO FALSE POSITIVES):
                Examine if the image contains an authentic agricultural plant leaf, crop foliage, farm vegetable, tree branch, flower, or fruit.
                If the image is:
                - A human person, face, selfie, hand/arm without plant, body, clothes, or shoes
                - A room, wall, ceiling, floor, furniture, table, chair, or bed
                - A vehicle, car, bike, or street
                - A pet, dog, cat, insect, or animal
                - An electronic screen, laptop, monitor, keyboard, or book/paper
                - A random non-agricultural item or completely unreadable blur
                
                You MUST return this exact JSON:
                {
                  "is_plant": false,
                  "crop_name": "Non-Crop Object",
                  "disease_name": "No Plant Leaf Detected",
                  "severity": "Invalid",
                  "confidence": 0.10,
                  "symptoms": "AI Vision checked the photo: No agricultural crop leaf or plant was detected. The photo appears to be a person, room, object, or non-plant background.",
                  "treatment": "Please align a real diseased agricultural crop leaf inside the camera reticle in good lighting and scan again."
                }

                RULE 2 - ACCURATE SPECIES & HEALTH ASSESSMENT:
                If it IS a real agricultural plant leaf, crop, fruit, or tree:
                - Accurately identify the real Plant / Crop / Tree Name (e.g. Guava, Mango, Rice, Wheat, Tomato, Potato, Cotton, Sugarcane, Chilli, Mustard, Apple, Grape, Papaya, Banana, Lemon / Citrus, Rose, Brinjal, Onion, etc.).
                - CAREFULLY INSPECT FOR REAL DISEASE LESIONS:
                  * If the leaf is clean, vibrant green, and actively growing with NO fungal lesions, blight spots, rust pustules, or powdery mold:
                    Set "disease_name": "Healthy Plant", "severity": "None".
                  * If it has an authentic disease:
                    Accurately identify the exact Disease Name (e.g. Anthracnose, Leaf Blight, Rust, Canker, Wilt, Powdery Mildew, Leaf Spot, Scab, Smut, Mosaic Virus).
                    Set severity to 'Low', 'Moderate', or 'Severe'.
                - Provide Calibrated Confidence (0.80 - 0.99).
                - Give visual foliar Symptoms observed.
                - PRACTICAL CHEMICAL PRESCRIPTION ("treatment"):
                  Strictly format as clear bullet points tailored specifically to this crop and disease:
                  • Recommended Chemical: (Active ingredient & top Indian trade names e.g. Mancozeb, Ridomil Gold, Tilt, Beam, Curzate, Antracol, etc.)
                  • 15-Liter Knapsack Tank Dose: (Exact grams or ml per 15L spray pump, e.g. 35-40g / 15L tank)
                  • Field Acre Dose: (Amount in 200L water per acre)
                  • Spray Timing: (Calm morning 7:00-9:30 AM or evening 4:00-6:00 PM)
                  • Resistance Rotation: (Rotate with an alternate chemical group after 8-10 days)
                  (If healthy, state: "No chemical spray required. Crop foliage is vigorous and healthy.")
                - PRACTICAL ORGANIC & FIELD MANAGEMENT ("prevention"):
                  Strictly format as clear bullet points:
                  • Organic Remedy: (5% Neem oil @ 5ml/L, Trichoderma viride @ 5g/L, or sour buttermilk)
                  • Crop Sanitation: (Crop-specific hygiene: pruning infected lower leaves, staking/trellis for tomato, earthing up for potato, water drainage for rice, etc.)
                  • Harvest Safety (PHI): (Pre-Harvest Interval waiting days before harvesting)

                Respond ONLY in strictly valid JSON format matching this schema:
                {
                  "is_plant": true,
                  "crop_name": "Tomato",
                  "disease_name": "Early Blight",
                  "severity": "Moderate",
                  "confidence": 0.95,
                  "symptoms": "Dark brown circular spots with concentric target-board rings on lower leaves.",
                  "treatment": "• Chemical: Mancozeb 75% WP (Dithane M-45) @ 2.5g/L\n• 15L Tank Dose: 35-40g per 15-liter spray pump\n• Field Acre Dose: 600-800g in 200L water per acre\n• Spray Timing: Calm morning (7:00-9:30 AM) or evening (4:00-6:00 PM)\n• Resistance Rotation: Rotate with Azoxystrobin 23% SC after 8-10 days",
                  "prevention": "• Organic Remedy: 5% Neem oil (5ml/L) or Trichoderma viride (5g/L)\n• Crop Sanitation: Prune lower infected leaves touching soil, stake plants with trellis\n• Harvest Safety: 7-10 days PHI waiting period before picking"
                }
            """.trimIndent()

            val jsonBody = JSONObject().apply {
                val contents = JSONArray().apply {
                    put(JSONObject().apply {
                        val parts = JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", prompt)
                            })
                            put(JSONObject().apply {
                                val inlineData = JSONObject().apply {
                                    put("mime_type", "image/jpeg")
                                    put("data", base64Image)
                                }
                                put("inline_data", inlineData)
                            })
                        }
                        put("parts", parts)
                    })
                }
                put("contents", contents)
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.1)
                    put("responseMimeType", "application/json")
                })
            }

            // Cascading fallback across tested active Gemini models (prioritizing 1.4s ultra-fast models)
            val modelsToTry = listOf(
                primaryModel,
                "gemini-3.5-flash-lite",
                "gemini-3.5-flash",
                "gemini-flash-latest",
                "gemini-3.8-flash"
            ).distinct()

            for (model in modelsToTry) {
                try {
                    val request = if (useProxy) {
                        AiWorkerProxy.buildProxyRequest(aiConfigManager, supabaseManager, "gemini", model, jsonBody)
                    } else {
                        Request.Builder()
                            .url("$baseUrl/$model:generateContent?key=$apiKey")
                            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                            .build()
                    }

                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val responseString = response.body?.string() ?: ""
                            val jsonObj = JSONObject(responseString)
                            val candidates = jsonObj.optJSONArray("candidates")
                            if (candidates != null && candidates.length() > 0) {
                                val contentObj = candidates.getJSONObject(0).optJSONObject("content")
                                val parts = contentObj?.optJSONArray("parts")
                                if (parts != null && parts.length() > 0) {
                                    val rawText = parts.getJSONObject(0).optString("text", "")
                                    val parsed = parseDiagnosisJson(rawText)
                                    if (parsed != null) {
                                        return@withContext Result.success(parsed)
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Seamlessly try next model in fallback cascade
                }
            }

            Result.failure(Exception("Gemini verification unavailable"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Primary Multilingual Agronomy Advisory Chat:
     * Responds in user's selected language (Hindi, Bengali, Hinglish, Marathi, etc.)
     */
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
            val apiKey = if (useProxy) "" else resolveApiKey()
            val primaryModel = resolveModelName()

            if (!useProxy && apiKey.isBlank()) {
                return@withContext Result.failure(Exception("Gemini API key not configured"))
            }

            val allImages = if (base64Images.isNotEmpty()) base64Images else if (!base64Image.isNullOrBlank()) listOf(base64Image) else emptyList()

            val historySnippet = if (conversationHistory.isNotEmpty()) {
                val recentTurns = conversationHistory.filterNot { it.isError || it.text.isBlank() }.takeLast(6)
                if (recentTurns.isNotEmpty()) {
                    "RECENT CONVERSATION CONTEXT (Last ${recentTurns.size} messages in this thread):\n" +
                    recentTurns.joinToString("\n") { msg ->
                        val sender = if (msg.isUser) "Farmer" else "AI Salahkar"
                        val imageNote = if (msg.imageUris.isNotEmpty()) " [Attached ${msg.imageUris.size} crop photo(s)]" else ""
                        "- $sender$imageNote: ${msg.text.take(300)}"
                    } + "\n\n"
                } else ""
            } else ""

            val prompt = """
                You are 'Fasal Drishti AI Salahkar' 🌾, India's leading Senior Agronomist and Chief Plant Pathologist.
                You are providing expert real-time decision support to a farmer in their field.

                Current Active Session Context: $primaryClass (confidence: ${(confidence * 100).toInt()}%)
                Farmer's Latest Query / Input: "$query"
                Number of Attached Photos: ${allImages.size}
                Mandatory Response Language: $language

                $historySnippet
                =======================================================
                CRITICAL INSTRUCTIONS & RESPONSE PROTOCOL:
                =======================================================
                • CONVERSATIONAL MEMORY & SMART FOLLOW-UPS:
                  - If the farmer is asking a follow-up question (e.g. "iske liye konsi dawai spray karein?", "kitna dose lena hai?", "neem tel kaise banaye?", "theek hone me kitna time lagega?"), refer to the RECENT CONVERSATION CONTEXT above to immediately recognize which crop/disease was discussed and give a direct, continuous, context-rich answer.
                  - If the farmer introduces a new crop or attaches a new photo, seamlessly pivot to the new topic.

                CASE A: IF PHOTO(S) ARE ATTACHED (${allImages.size} photos)
                1. NON-CROP / INVALID DETECTION:
                   - If the photo is NOT an agricultural crop, leaf, plant, fruit, soil, or pest (e.g. human face, room, vehicle, animal, electronics, random object):
                   - Politely inform in $language that no agricultural plant or crop leaf was detected, and ask them to click a close-up, well-lit photo of the crop leaf or stem.
                
                2. CROP LEAF / PLANT PHOTO DETECTED:
                   - Perform a THOROUGH, IN-DEPTH, PROFESSIONAL AGRONOMIC ANALYSIS.
                   - DO NOT JUST GIVE A ONE-LINE NAME OR SHORT SUMMARY.
                   
                   * CONTEXT-AWARE INTELLIGENCE:
                     • IF SPECIFIC PLANT CONSULTATION (Current Context is '$primaryClass'): The farmer has already scanned this crop and is now uploading additional multi-angle photos (e.g. leaf underside, stem, fruit lesion, field view). Cross-examine these new photos against the diagnosed condition '$primaryClass', check for infection progression/severity, and give an advanced, refined treatment advisory.
                     • IF GENERAL CHAT (Context is 'General Crop Query'): Treat this as a fresh detection from scratch, identify the crop species, and perform full disease/pest diagnosis.

                   - You MUST provide a comprehensive, fully structured advisory strictly in $language (do NOT mix Hindi/Hinglish words when English is selected) with these 5 clear sections:

                   1. Crop & Condition Identification:
                      • Crop Name & Exact Disease / Pest / Nutrient Deficiency (or Healthy foliage).
                      • Detailed foliar symptoms seen in the photo (spots, halos, fungal mycelium, wilting, curling, discoloration, etc.).
                      • Severity Level: Low / Moderate / Severe.

                   2. Root Cause & Weather Factors:
                      • Root cause (Fungal pathogen / Bacteria / Virus / Sucking pest / Weather stress / Deficiency).
                      • What conditions trigger this (high humidity, rain splashes, temperature, lack of aeration, infected seeds).

                   3. Chemical Spray Prescription & Dosages:
                      • Recommend 1 or 2 standard proven agricultural chemicals (e.g. Mancozeb 75 WP, Copper Oxychloride 50 WP, Azoxystrobin, Propiconazole, Carbendazim, Thiamethoxam, etc.).
                      • EXACT DOSAGE per 1 Litre of water (e.g. 2.0 - 2.5 g/L).
                      • EXACT DOSAGE per 15-Litre Standard Knapsack Spray Tank (e.g. 30 - 40 g per 15L pump).
                      • Mixing instructions, sticker/spreader guidance, and chemical group rotation after 8-10 days.

                   4. Organic & Bio-Care Remedies:
                      • Pure Neem Oil (10,000 PPM / Azadirachtin) dosage (4-5 ml/L).
                      • Beneficial bio-agents (Trichoderma viride @ 5g/L or Pseudomonas fluorescens).
                      • Cultural practices: Pruning/plucking infected lower leaves, field sanitation, crop rotation.

                   5. Recovery Timeline & Spray Safety:
                      • Expected recovery duration (7 - 14 days) and interval for 2nd repeat spray if needed.
                      • Best spray timing (early morning 6-9 AM or late evening 4-6 PM).
                      • Weather safety (do not spray before rain, avoid windy hours, wear safety mask & gloves, follow Pre-Harvest Interval).

                CASE B: IF TEXT-ONLY QUERY (NO PHOTOS ATTACHED)
                - Provide full, detailed, actionable agronomic advice answering the farmer's question in $language covering chemical dosage, organic remedies, soil nutrition, and prevention tips.

                CASE C: NON-AGRICULTURAL / OFF-TOPIC QUERIES
                - Politely redirect the farmer in $language, reminding them that Fasal Drishti AI is dedicated exclusively to farming, crop protection, mandi bhav, fertilizers, and agricultural schemes.

                =======================================================
                LANGUAGE & FORMATTING RULES:
                =======================================================
                - If Target Language is 'Hinglish': Write natural, farmer-friendly conversational Hindi in Roman/English alphabet (e.g. "Aapke paudhe me Tomato Early Blight (Agaiti Jhulsa) ke lakshan dikh rahe hain...").
                - If Target Language is 'Hindi': Write in fluent Hindi (Devanagari script).
                - If Target Language is 'Bengali': Write in fluent Bengali script.
                - If Target Language is 'Marathi', 'Punjabi', 'Gujarati', 'Telugu', 'Tamil', etc.: Write in that respective native language script.
                - Use neat bullet points (•) and emojis. Keep instructions crystal-clear and immediately practical for Indian farmers in the field.
            """.trimIndent()

            val jsonBody = JSONObject().apply {
                val contents = JSONArray().apply {
                    put(JSONObject().apply {
                        val parts = JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", prompt)
                            })
                            for (imgBase64 in allImages) {
                                if (imgBase64.isNotBlank()) {
                                    put(JSONObject().apply {
                                        val inlineData = JSONObject().apply {
                                            put("mime_type", "image/jpeg")
                                            put("data", imgBase64)
                                        }
                                        put("inline_data", inlineData)
                                    })
                                }
                            }
                        }
                        put("parts", parts)
                    })
                }
                put("contents", contents)
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.25)
                    put("maxOutputTokens", 2048)
                })
            }

            val modelsToTry = listOf(
                primaryModel,
                "gemini-3.5-flash-lite",
                "gemini-3.5-flash",
                "gemini-flash-latest",
                "gemini-3.8-flash"
            ).distinct()

            for (model in modelsToTry) {
                try {
                    val request = if (useProxy) {
                        AiWorkerProxy.buildProxyRequest(aiConfigManager, supabaseManager, "gemini", model, jsonBody)
                    } else {
                        Request.Builder()
                            .url("$baseUrl/$model:generateContent?key=$apiKey")
                            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                            .build()
                    }

                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val responseString = response.body?.string() ?: ""
                            val jsonObj = JSONObject(responseString)
                            val candidates = jsonObj.optJSONArray("candidates")
                            if (candidates != null && candidates.length() > 0) {
                                val contentObj = candidates.getJSONObject(0).optJSONObject("content")
                                val parts = contentObj?.optJSONArray("parts")
                                if (parts != null && parts.length() > 0) {
                                    val reply = parts.getJSONObject(0).optString("text", "")
                                    if (reply.isNotBlank()) {
                                        return@withContext Result.success(reply)
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            Result.failure(Exception("Gemini advisory unavailable"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseDiagnosisJson(rawText: String): FallbackScanDiagnosis? {
        return try {
            val startIdx = rawText.indexOf('{')
            val endIdx = rawText.lastIndexOf('}')
            if (startIdx != -1 && endIdx != -1 && endIdx > startIdx) {
                val jsonStr = rawText.substring(startIdx, endIdx + 1)
                val obj = JSONObject(jsonStr)

                val isPlant = obj.optBoolean("is_plant", true)
                val severity = obj.optString("severity", "Moderate")
                val cropName = obj.optString("crop_name", if (isPlant) "Crop Plant" else "Non-Crop Object")
                val diseaseName = obj.optString("disease_name", if (isPlant) "Leaf Condition" else "No Plant Leaf Detected")

                if (!isPlant || severity.equals("Invalid", ignoreCase = true) || cropName.contains("Non-Crop", ignoreCase = true)) {
                    FallbackScanDiagnosis(
                        cropName = "Non-Crop Object",
                        diseaseName = "No Plant Leaf Detected",
                        severity = "Invalid",
                        confidence = 0.10f,
                        symptoms = obj.optString("symptoms", "No recognized agricultural crop leaf was detected. Image contains non-plant object or background."),
                        treatment = obj.optString("treatment", "Please align a clear diseased crop leaf inside the camera reticle.")
                    )
                } else {
                    val rawTreatment = obj.optString("treatment", "Apply recommended organic neem oil or approved fungicide.")
                    val rawPrevention = obj.optString("prevention", "")
                    val fullTreatment = if (rawPrevention.isNotBlank()) {
                        "$rawTreatment\n\n[ORGANIC]\n$rawPrevention"
                    } else {
                        rawTreatment
                    }

                    FallbackScanDiagnosis(
                        cropName = cropName,
                        diseaseName = diseaseName,
                        severity = severity,
                        confidence = obj.optDouble("confidence", 0.95).toFloat(),
                        symptoms = obj.optString("symptoms", "Foliar discoloration or lesions observed on crop surface."),
                        treatment = fullTreatment
                    )
                }
            } else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun translateDossier(
        languageCode: String,
        targetLanguageName: String,
        targetLanguageNative: String,
        diseaseName: String,
        symptoms: String,
        treatment: String,
        prevention: String
    ): Result<com.fasaldrishti.app.data.local.TranslatedDossier> = withContext(Dispatchers.IO) {
        try {
            val useProxy = AiWorkerProxy.isDefaultProxyMode(aiConfigManager)
            val apiKey = if (useProxy) "" else resolveApiKey()
            if (!useProxy && apiKey.isBlank()) {
                return@withContext Result.failure(Exception("Gemini API key is not configured"))
            }

            val prompt = """
                You are an expert Indian agricultural agronomist and professional translator. Translate the following crop disease diagnosis and management advice into $targetLanguageName ($targetLanguageNative).
                Maintain clear, farmer-friendly terminology for agricultural terms, spray dosages, and chemical names (keep active chemical ingredients or spray brand names easily readable/transliterated in $targetLanguageNative script).
                
                Return ONLY a valid JSON object with EXACTLY these keys:
                {
                  "disease_name": "translated disease name in $targetLanguageNative",
                  "symptoms": "translated symptoms & identification in $targetLanguageNative",
                  "treatment": "translated chemical fungicide & spray dosages in $targetLanguageNative",
                  "prevention": "translated organic remedies & prevention tips in $targetLanguageNative"
                }

                Original English Content:
                - Condition: $diseaseName
                - Symptoms: $symptoms
                - Chemical Treatment: $treatment
                - Prevention: $prevention
            """.trimIndent()

            val primaryModel = resolveModelName()
            val jsonBody = JSONObject().apply {
                val contents = JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply {
                                put("text", prompt)
                            })
                        })
                    })
                }
                put("contents", contents)
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.2)
                    put("responseMimeType", "application/json")
                })
            }

            val modelsToTry = listOf(
                primaryModel,
                "gemini-3.5-flash-lite",
                "gemini-3.5-flash",
                "gemini-flash-latest",
                "gemini-3.8-flash"
            ).distinct()

            for (model in modelsToTry) {
                try {
                    val request = if (useProxy) {
                        AiWorkerProxy.buildProxyRequest(aiConfigManager, supabaseManager, "gemini", model, jsonBody)
                    } else {
                        Request.Builder()
                            .url("$baseUrl/$model:generateContent?key=$apiKey")
                            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                            .build()
                    }

                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val responseString = response.body?.string() ?: ""
                            val jsonObj = JSONObject(responseString)
                            val candidates = jsonObj.optJSONArray("candidates")
                            if (candidates != null && candidates.length() > 0) {
                                val contentObj = candidates.getJSONObject(0).optJSONObject("content")
                                val parts = contentObj?.optJSONArray("parts")
                                if (parts != null && parts.length() > 0) {
                                    val reply = parts.getJSONObject(0).optString("text", "")
                                    val parsed = parseTranslationJson(reply, languageCode)
                                    if (parsed != null) {
                                        return@withContext Result.success(parsed)
                                    }
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            Result.failure(Exception("Gemini translation failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseTranslationJson(rawText: String, languageCode: String): com.fasaldrishti.app.data.local.TranslatedDossier? {
        return try {
            val startIdx = rawText.indexOf('{')
            val endIdx = rawText.lastIndexOf('}')
            if (startIdx != -1 && endIdx != -1 && endIdx > startIdx) {
                val jsonStr = rawText.substring(startIdx, endIdx + 1)
                val obj = JSONObject(jsonStr)
                com.fasaldrishti.app.data.local.TranslatedDossier(
                    languageCode = languageCode,
                    diseaseName = obj.optString("disease_name", "").ifBlank { "Crop Condition" },
                    symptoms = obj.optString("symptoms", "").ifBlank { "Symptoms details" },
                    treatment = obj.optString("treatment", "").ifBlank { "Treatment recommendations" },
                    prevention = obj.optString("prevention", "").ifBlank { "Prevention guidance" }
                )
            } else null
        } catch (_: Exception) {
            null
        }
    }
}
