package com.fasaldrishti.app.data.remote

import android.content.Context
import android.net.Uri
import com.fasaldrishti.app.BuildConfig
import com.fasaldrishti.app.data.local.ScanDao
import com.fasaldrishti.app.data.local.ScanEntity
import com.fasaldrishti.app.domain.model.ScanRecord
import com.fasaldrishti.app.domain.model.SyncStatus
import com.fasaldrishti.app.domain.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class UploadedImageInfo(
    val url: String,
    val fileId: String,
    val fileName: String,
    val sizeBytes: Long
)

data class CloudScanItem(
    val id: String,
    val imageUrl: String,
    val cropName: String,
    val diseaseName: String,
    val confidence: Float,
    val severity: String,
    val timestamp: Long,
    val imageSizeBytes: Long,
    val b2FileId: String,
    val b2FileName: String
)

/**
 * Manages Supabase Auth (Google & GitHub OAuth + Deep Linking), Persistent Session, Remote Configs & Storage.
 */
class SupabaseManager(private val context: Context) {

    private val client = OkHttpClient()
    private val supabaseUrl = BuildConfig.SUPABASE_URL
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY

    private val prefs = context.getSharedPreferences("fasal_auth_prefs", Context.MODE_PRIVATE)

    // Local in-memory config cache
    private val configCache = mutableMapOf<String, String>()

    private val _currentUser = MutableStateFlow<UserProfile?>(loadSavedUser())
    val currentUser: StateFlow<UserProfile?> = _currentUser.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus.IDLE)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    init {
        // Automatically sync existing logged-in user profile to Supabase on app startup
        val savedUser = _currentUser.value
        if (savedUser != null) {
            CoroutineScope(Dispatchers.IO).launch {
                syncUserProfileToCloud(savedUser)
            }
        }
    }

    private fun loadSavedUser(): UserProfile? {
        val id = prefs.getString("user_id", null) ?: return null
        val name = prefs.getString("user_name", "Farmer") ?: "Farmer"
        val email = prefs.getString("user_email", "") ?: ""
        var avatarUrl = prefs.getString("user_avatar", null)

        if (avatarUrl.isNullOrBlank()) {
            try {
                val googleAccount = com.google.android.gms.auth.api.signin.GoogleSignIn.getLastSignedInAccount(context)
                if (googleAccount?.photoUrl != null) {
                    avatarUrl = googleAccount.photoUrl.toString()
                    prefs.edit().putString("user_avatar", avatarUrl).apply()
                }
            } catch (_: Exception) {}
        }

        val totalScans = prefs.getInt("total_scans", 0)
        val healthyCount = prefs.getInt("healthy_count", 0)
        val diseasedCount = prefs.getInt("diseased_count", 0)

        return UserProfile(
            id = id,
            name = name,
            email = email,
            avatarUrl = avatarUrl,
            totalScans = totalScans,
            healthyCount = healthyCount,
            diseasedCount = diseasedCount
        )
    }

    private fun saveUserToPrefs(user: UserProfile) {
        prefs.edit()
            .putString("user_id", user.id)
            .putString("user_name", user.name)
            .putString("user_email", user.email)
            .putString("user_avatar", user.avatarUrl)
            .apply()
    }

    fun setAuthenticatedUser(user: UserProfile) {
        var finalUser = user
        if (finalUser.avatarUrl.isNullOrBlank()) {
            try {
                val googleAccount = com.google.android.gms.auth.api.signin.GoogleSignIn.getLastSignedInAccount(context)
                if (googleAccount?.photoUrl != null) {
                    finalUser = finalUser.copy(avatarUrl = googleAccount.photoUrl.toString())
                }
            } catch (_: Exception) {}
        }
        saveUserToPrefs(finalUser)
        _currentUser.value = finalUser

        // Background automatic sync to Supabase Cloud
        CoroutineScope(Dispatchers.IO).launch {
            syncUserProfileToCloud(finalUser)
        }
    }

    fun getOAuthUrl(provider: String): String {
        return "$supabaseUrl/auth/v1/authorize?provider=$provider&redirect_to=fasaldrishti://auth"
    }

    suspend fun signInWithGoogle(): Result<UserProfile> {
        // Return active user if already logged in, otherwise indicate OAuth pending
        val current = _currentUser.value
        return if (current != null) {
            Result.success(current)
        } else {
            Result.failure(Exception("Please complete Google sign-in"))
        }
    }

    /**
     * Intercepts and parses deep links from Supabase OAuth redirects (fasaldrishti://auth#access_token=...)
     * Fetches real user profile from Supabase API and saves session persistently.
     */
    suspend fun handleAuthCallback(uri: Uri): Result<UserProfile> = withContext(Dispatchers.IO) {
        try {
            var token: String? = null
            var refreshToken: String? = null
            val fragment = uri.fragment
            if (!fragment.isNullOrBlank()) {
                val params = fragment.split("&").associate {
                    val parts = it.split("=")
                    if (parts.size >= 2) parts[0] to parts[1] else "" to ""
                }
                token = params["access_token"]
                refreshToken = params["refresh_token"]
            }
            if (token.isNullOrBlank()) {
                token = uri.getQueryParameter("access_token") ?: uri.getQueryParameter("token")
            }
            if (refreshToken.isNullOrBlank()) {
                refreshToken = uri.getQueryParameter("refresh_token")
            }

            if (!token.isNullOrBlank()) {
                val userRequest = Request.Builder()
                    .url("$supabaseUrl/auth/v1/user")
                    .addHeader("apikey", anonKey)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()

                val userResponse = client.newCall(userRequest).execute()
                if (userResponse.isSuccessful) {
                    val userBody = userResponse.body?.string() ?: "{}"
                    val jsonObj = JSONObject(userBody)
                    val id = jsonObj.optString("id", "")
                    val email = jsonObj.optString("email", "")
                    val metadata = jsonObj.optJSONObject("user_metadata")
                    val name = metadata?.optString("full_name")
                        ?: metadata?.optString("name")
                        ?: metadata?.optString("user_name")
                        ?: email.substringBefore("@").ifBlank { "Farmer" }
                    val avatarUrl = metadata?.optString("avatar_url")

                    if (id.isNotBlank()) {
                        val user = UserProfile(
                            id = id,
                            name = name,
                            email = email,
                            avatarUrl = avatarUrl,
                            totalScans = prefs.getInt("total_scans", 0),
                            healthyCount = prefs.getInt("healthy_count", 0),
                            diseasedCount = prefs.getInt("diseased_count", 0)
                        )
                        saveUserToPrefs(user)
                        prefs.edit().apply {
                            putString("access_token", token)
                            if (!refreshToken.isNullOrBlank()) {
                                putString("refresh_token", refreshToken)
                            }
                        }.apply()
                        _currentUser.value = user
                        return@withContext Result.success(user)
                    }
                }
            }

            Result.failure(Exception("Could not verify Supabase user session"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getSavedAccessToken(): String? {
        return prefs.getString("access_token", null)?.takeIf { it.isNotBlank() }
    }

    /**
     * Returns a valid Supabase JWT access token, automatically refreshing it using the saved
     * refresh_token if the access token is expired or within 2 minutes of expiry.
     */
    suspend fun getValidAccessToken(): String? = withContext(Dispatchers.IO) {
        val current = getSavedAccessToken()
        if (!current.isNullOrBlank() && !isJwtExpiredSoon(current)) {
            return@withContext current
        }
        val refreshToken = prefs.getString("refresh_token", null)?.takeIf { it.isNotBlank() }
            ?: return@withContext current
        return@withContext runCatching {
            val bodyJson = JSONObject().put("refresh_token", refreshToken).toString()
            val req = Request.Builder()
                .url("$supabaseUrl/auth/v1/token?grant_type=refresh_token")
                .addHeader("apikey", anonKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching current
                val obj = JSONObject(res.body?.string().orEmpty())
                val newAccess = obj.optString("access_token").takeIf { it.isNotBlank() }
                val newRefresh = obj.optString("refresh_token").takeIf { it.isNotBlank() }
                if (newAccess != null) {
                    prefs.edit().apply {
                        putString("access_token", newAccess)
                        if (newRefresh != null) putString("refresh_token", newRefresh)
                    }.apply()
                    newAccess
                } else {
                    current
                }
            }
        }.getOrDefault(current)
    }

    private fun isJwtExpiredSoon(jwt: String): Boolean {
        return runCatching {
            val parts = jwt.split(".")
            if (parts.size < 2) return@runCatching false
            val payloadBytes = android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
            )
            val expSec = JSONObject(String(payloadBytes, Charsets.UTF_8)).optLong("exp", 0L)
            if (expSec <= 0L) return@runCatching false
            val nowSec = System.currentTimeMillis() / 1000L
            expSec <= (nowSec + 120L)
        }.getOrDefault(false)
    }

    fun getAppContext(): Context = context.applicationContext

    suspend fun signOut() = withContext(Dispatchers.IO) {
        prefs.edit().clear().apply()
        _currentUser.value = null
        try {
            val googleSignInOptions = com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(
                com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
            ).build()
            val googleSignInClient = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(context, googleSignInOptions)
            googleSignInClient.signOut()
            googleSignInClient.revokeAccess()
        } catch (_: Exception) {}
    }

    suspend fun syncUserProfileToCloud(user: UserProfile) = withContext(Dispatchers.IO) {
        try {
            val dateStr = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).format(java.util.Date())
            val json = JSONObject().apply {
                put("id", user.id)
                put("name", user.name)
                put("email", user.email)
                put("avatar_url", user.avatarUrl ?: "")
                put("total_scans", user.totalScans)
                put("healthy_count", user.healthyCount)
                put("diseased_count", user.diseasedCount)
                put("updated_at", dateStr)
            }
            val requestBody = json.toString().toRequestBody("application/json".toMediaType())

            // 1. Sync to public.users
            val requestUsers = Request.Builder()
                .url("$supabaseUrl/rest/v1/users")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .addHeader("Content-Type", "application/json")
                .post(requestBody)
                .build()

            try {
                client.newCall(requestUsers).execute().close()
            } catch (_: Exception) {}

            // 2. Sync to public.profiles (for backward compatibility)
            val requestProfiles = Request.Builder()
                .url("$supabaseUrl/rest/v1/profiles")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .addHeader("Content-Type", "application/json")
                .post(requestBody)
                .build()

            try {
                client.newCall(requestProfiles).execute().close()
            } catch (_: Exception) {}
        } catch (_: Exception) {}
    }

    suspend fun syncScanRecordToCloud(scan: com.fasaldrishti.app.domain.model.ScanRecord): Boolean = withContext(Dispatchers.IO) {
        try {
            _syncStatus.value = SyncStatus.UPLOADING
            val userId = _currentUser.value?.id ?: prefs.getString("user_id", null) ?: return@withContext false
            if (userId.isBlank() || userId == "guest") return@withContext false
            val json = JSONObject().apply {
                put("id", scan.id)
                put("user_id", userId)
                put("image_url", scan.imageUrl)
                put("image_size_bytes", scan.imageSizeBytes)
                put("b2_file_id", scan.b2FileId)
                put("b2_file_name", scan.b2FileName)
                put("crop_name", scan.cropName)
                put("disease_name", scan.diseaseName)
                put("predicted_class", scan.predictedClass)
                put("confidence", scan.confidence.toDouble())
                put("severity", scan.severity)
                put("symptoms", scan.symptoms)
                put("treatment", scan.treatment)
                put("is_verified", scan.isVerified)
                put("created_at", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).format(java.util.Date(scan.timestamp)))
            }
            val request = Request.Builder()
                .url("$supabaseUrl/rest/v1/scans")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .addHeader("Content-Type", "application/json")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    android.util.Log.e("SupabaseManager", "syncScanRecordToCloud failed (${resp.code}): ${resp.body?.string()}")
                    return@withContext false
                }
                true
            }
        } catch (_: Exception) {
            false
        } finally {
            delay(800)
            _syncStatus.value = SyncStatus.IDLE
        }
    }

    /**
     * Downloads and restores past crop scans from Supabase into local Room DB seamlessly on sign-in / reinstall.
     * Returns the count of restored scans (0 if user is new or has no cloud data).
     */
    suspend fun fetchAndRestoreScansFromCloud(scanDao: ScanDao): Int = withContext(Dispatchers.IO) {
        val userId = _currentUser.value?.id ?: prefs.getString("user_id", null) ?: return@withContext 0
        if (userId.isBlank() || userId == "guest") return@withContext 0
        var restoredCount = 0
        try {
            _syncStatus.value = SyncStatus.DOWNLOADING
            val url = "$supabaseUrl/rest/v1/scans?user_id=eq.$userId&order=created_at.desc"
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: "[]"
                    val jsonArray = JSONArray(body)
                    for (i in 0 until jsonArray.length()) {
                        val item = jsonArray.getJSONObject(i)
                        val id = item.optString("id", UUID.randomUUID().toString())
                        val existing = scanDao.getScanById(id)
                        if (existing?.cloudDeleted == true) continue

                        val imageUrl = item.optString("image_url", "")
                        val imageSizeBytes = item.optLong("image_size_bytes", 0L)
                        val b2FileId = item.optString("b2_file_id", "")
                        val b2FileName = item.optString("b2_file_name", "")
                        val cropName = item.optString("crop_name", "Crop")
                        val diseaseName = item.optString("disease_name", "Disease")
                        val predictedClass = item.optString("predicted_class", "Class")
                        val confidence = item.optDouble("confidence", 0.95).toFloat()
                        val severity = item.optString("severity", "Moderate")
                        val symptoms = item.optString("symptoms", "")
                        val treatment = item.optString("treatment", "")
                        val isVerified = item.optBoolean("is_verified", false)
                        val createdAtStr = item.optString("created_at", "")

                        var timestamp = System.currentTimeMillis()
                        if (createdAtStr.isNotBlank()) {
                            try {
                                val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
                                val date = sdf.parse(createdAtStr.substringBefore("."))
                                if (date != null) timestamp = date.time
                            } catch (_: Exception) {}
                        }

                        val entity = ScanEntity(
                            id = id,
                            imageUrl = imageUrl,
                            predictedClass = predictedClass,
                            confidence = confidence,
                            cropName = cropName,
                            diseaseName = diseaseName,
                            severity = severity,
                            symptoms = symptoms,
                            treatment = treatment,
                            timestamp = timestamp,
                            // Never downgrade an already locally-verified scan back to offline
                            isVerified = isVerified || (existing?.isVerified == true),
                            isSynced = true,
                            cloudDeleted = false,
                            imageSizeBytes = imageSizeBytes,
                            b2FileId = b2FileId,
                            b2FileName = b2FileName
                        )
                        scanDao.insertScan(entity)
                        if (existing == null) restoredCount++
                        delay(30)
                    }
                }
                Unit
            }
        } catch (_: Exception) {
            // Safe execution
        } finally {
            delay(800)
            _syncStatus.value = SyncStatus.IDLE
        }
        restoredCount
    }

    suspend fun getCloudUsedBytes(): Long = withContext(Dispatchers.IO) {
        val userId = _currentUser.value?.id ?: prefs.getString("user_id", null) ?: return@withContext 0L
        if (userId.isBlank() || userId == "guest") return@withContext 0L
        try {
            val url = "$supabaseUrl/rest/v1/scans?user_id=eq.$userId&select=image_size_bytes"
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext 0L
                val arr = JSONArray(response.body?.string() ?: "[]")
                var total = 0L
                for (i in 0 until arr.length()) {
                    total += arr.getJSONObject(i).optLong("image_size_bytes", 0L)
                }
                total
            }
        } catch (_: Exception) {
            0L
        }
    }

    suspend fun fetchCloudScansList(): List<CloudScanItem> = withContext(Dispatchers.IO) {
        val userId = _currentUser.value?.id ?: prefs.getString("user_id", null) ?: return@withContext emptyList()
        if (userId.isBlank() || userId == "guest") return@withContext emptyList()
        try {
            val url = "$supabaseUrl/rest/v1/scans?user_id=eq.$userId&order=created_at.desc"
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val arr = JSONArray(response.body?.string() ?: "[]")
                val list = mutableListOf<CloudScanItem>()
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val createdAtStr = item.optString("created_at", "")
                    var timestamp = System.currentTimeMillis()
                    if (createdAtStr.isNotBlank()) {
                        try {
                            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
                            val date = sdf.parse(createdAtStr.substringBefore("."))
                            if (date != null) timestamp = date.time
                        } catch (_: Exception) {}
                    }
                    list.add(
                        CloudScanItem(
                            id = item.optString("id", ""),
                            imageUrl = item.optString("image_url", ""),
                            cropName = item.optString("crop_name", "Crop"),
                            diseaseName = item.optString("disease_name", "Disease"),
                            confidence = item.optDouble("confidence", 0.95).toFloat(),
                            severity = item.optString("severity", "Moderate"),
                            timestamp = timestamp,
                            imageSizeBytes = item.optLong("image_size_bytes", 0L),
                            b2FileId = item.optString("b2_file_id", ""),
                            b2FileName = item.optString("b2_file_name", "")
                        )
                    )
                }
                list
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun deleteImageFromB2(fileId: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        if (fileId.isBlank() || fileName.isBlank()) return@withContext true
        try {
            val payload = JSONObject().apply {
                put("fileId", fileId)
                put("fileName", fileName)
            }
            val request = Request.Builder()
                .url("https://fasaldrishti-ai.vercel.app/api/delete-image")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteCloudScanOnly(scanId: String, fileId: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        try {
            if (fileId.isNotBlank() && fileName.isNotBlank()) {
                deleteImageFromB2(fileId, fileName)
            }
            val request = Request.Builder()
                .url("$supabaseUrl/rest/v1/scans?id=eq.$scanId")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .delete()
                .build()
            client.newCall(request).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteScanFromCloud(scanId: String) = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$supabaseUrl/rest/v1/scans?id=eq.$scanId")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .delete()
                .build()
            client.newCall(request).execute().close()
        } catch (_: Exception) {}
    }

    suspend fun clearAllScansFromCloud() = withContext(Dispatchers.IO) {
        try {
            val userId = _currentUser.value?.id ?: prefs.getString("user_id", null)
            val url = if (userId != null) "$supabaseUrl/rest/v1/scans?user_id=eq.$userId" else "$supabaseUrl/rest/v1/scans?id=neq.0"
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .delete()
                .build()
            client.newCall(request).execute().close()
        } catch (_: Exception) {}
    }

    suspend fun uploadCropImage(imageFile: File): Result<String> {
        return uploadCropImageDetailed(imageFile).map { it.url }
    }

    suspend fun uploadCropImageDetailed(imageFile: File): Result<UploadedImageInfo> = withContext(Dispatchers.IO) {
        try {
            if (!imageFile.exists()) {
                return@withContext Result.failure(Exception("Image file does not exist"))
            }

            // Compress image cleanly (max 1024px, JPEG 80%) to keep Backblaze B2 fast and lightweight
            val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(imageFile.absolutePath, options)
            var inSampleSize = 1
            while (options.outWidth / inSampleSize > 1024 || options.outHeight / inSampleSize > 1024) {
                inSampleSize *= 2
            }
            val decodeOpts = android.graphics.BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
            val bitmap = android.graphics.BitmapFactory.decodeFile(imageFile.absolutePath, decodeOpts)
            val jpegBytes = if (bitmap != null) {
                val baos = java.io.ByteArrayOutputStream()
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, baos)
                bitmap.recycle()
                baos.toByteArray()
            } else {
                imageFile.readBytes()
            }

            val userId = (_currentUser.value?.id ?: prefs.getString("user_id", "guest") ?: "guest")
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val fileName = "scans/${userId}_${System.currentTimeMillis()}.jpg"

            val request = Request.Builder()
                .url("https://fasaldrishti-ai.vercel.app/api/upload-image")
                .addHeader("X-File-Name", fileName)
                .post(jpegBytes.toRequestBody("image/jpeg".toMediaType()))
                .build()

            var uploadedInfo: UploadedImageInfo? = null
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    val obj = JSONObject(bodyStr)
                    val url = obj.optString("url", "")
                    if (url.isNotBlank()) {
                        uploadedInfo = UploadedImageInfo(
                            url = url,
                            fileId = obj.optString("fileId", ""),
                            fileName = obj.optString("fileName", fileName),
                            sizeBytes = obj.optLong("sizeBytes", jpegBytes.size.toLong())
                        )
                    }
                } else {
                    android.util.Log.w("SupabaseManager", "B2 upload failed (${response.code}): $bodyStr")
                }
                Unit
            }
            if (uploadedInfo != null) {
                Result.success(uploadedInfo!!)
            } else {
                Result.failure(Exception("Cloud image upload failed"))
            }
        } catch (e: Exception) {
            android.util.Log.w("SupabaseManager", "B2 upload error", e)
            Result.failure(e)
        }
    }

    /**
     * Fetch dynamic remote configuration from Supabase 'app_config' table.
     * Allows updating API keys (e.g. NVIDIA NIM key) anytime from Supabase dashboard!
     */
    suspend fun getRemoteConfig(key: String, defaultValue: String = ""): String = withContext(Dispatchers.IO) {
        if (configCache.containsKey(key)) {
            return@withContext configCache[key] ?: defaultValue
        }

        try {
            val url = "$supabaseUrl/rest/v1/app_config?key=eq.$key&select=value"
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .get()
                .build()

            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val body = response.body?.string() ?: "[]"
                val jsonArray = JSONArray(body)
                if (jsonArray.length() > 0) {
                    val value = jsonArray.getJSONObject(0).getString("value")
                    configCache[key] = value
                    return@withContext value
                }
            }
        } catch (_: Exception) {}

        defaultValue
    }

    fun invalidateConfigCache() {
        configCache.clear()
    }
}
