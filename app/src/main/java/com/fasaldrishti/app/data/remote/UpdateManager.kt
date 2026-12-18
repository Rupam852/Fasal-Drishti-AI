package com.fasaldrishti.app.data.remote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fasaldrishti.app.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class AppUpdateInfo(
    val currentVersion: String = "1.4.0",
    val latestVersion: String = "1.4.0",
    val hasUpdate: Boolean = false,
    val downloadUrl: String? = null,
    val releaseNotes: String = "",
    val isChecking: Boolean = false,
    val checkMessage: String? = null
)

class UpdateManager(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("fasal_updater_prefs", Context.MODE_PRIVATE)
    private val channelId = "fasal_drishti_updates"

    private val _updateInfo = MutableStateFlow(
        AppUpdateInfo(
            currentVersion = "v1.4.0",
            latestVersion = "v1.4.0",
            hasUpdate = false,
            releaseNotes = """
1. 🎯 New Radar Sprout App Icon: Structural SVG adaptive icon with full Android 13+ Material You monochrome phone theme support.
2. 🌾 Instant Offline Crop Library: 100% fast native translation for 8 Indian languages (বাংলা, हिन्दी, मराठी, etc.) with zero AI loading delays.
2. ⏰ Precision Hardware Reminders: AlarmManager with WakeLock ensures spray and inspection alerts ring on time on Android 14 & 15 even when app is closed.
3. 🔄 Background Update Checker: WorkManager checks for new app releases every 1 hour in background and sends direct notification to the update screen.
4. ✨ Modern Floating Dropdowns: Redesigned dropdowns across all screens with smooth 180° animated chevrons, floating rounded corners, and emerald checkmarks.
5. 🔔 Smart Inactivity Re-Engagement: Automatically reminds farmers in their selected language if they haven't scanned crops in 5+ days, with auto-dismiss on scan.
6. 🔋 Battery Optimization Helper: One-click card to whitelist background activity and prevent OS power-saving from killing alarms.
            """.trimIndent()
        )
    )
    val updateInfo: StateFlow<AppUpdateInfo> = _updateInfo.asStateFlow()

    private val _autoCheckEnabled = MutableStateFlow(prefs.getBoolean("auto_check_update", true))
    val autoCheckEnabled: StateFlow<Boolean> = _autoCheckEnabled.asStateFlow()

    init {
        createNotificationChannel()
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        _autoCheckEnabled.value = enabled
        prefs.edit().putBoolean("auto_check_update", enabled).apply()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "App Updates"
            val descriptionText = "Notifications for new versions of Fasal Drishti"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(channelId, name, importance).apply {
                description = descriptionText
                enableVibration(true)
                setShowBadge(true)
            }
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * Check for updates from the Neo Files Transfer live API endpoint.
     */
    suspend fun checkForUpdates(isAutoCheck: Boolean = false): AppUpdateInfo = withContext(Dispatchers.IO) {
        _updateInfo.value = _updateInfo.value.copy(isChecking = true, checkMessage = "Checking for new version...")

        val currentVer = try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }

        val apiUrl = "https://neo-files-transfer-p3ot.onrender.com/api/version/apk_2c91d932cde44375"

        try {
            val client = okhttp3.OkHttpClient.Builder()
                .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .build()

            val request = okhttp3.Request.Builder()
                .url(apiUrl)
                .get()
                .build()

            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val bodyStr = response.body?.string() ?: ""
                val json = org.json.JSONObject(bodyStr)
                if (json.optString("status") == "success") {
                    val rawServerVer = json.optString("version", "1.0.0")
                    val serverVer = rawServerVer.removePrefix("v").removePrefix("V").trim()
                    val normCurrentVer = currentVer.removePrefix("v").removePrefix("V").trim()
                    
                    val downloadUrl = json.optString("download_url").ifBlank {
                        json.optString("web_url", "https://neo-files-transfer.pages.dev/download/mtre516vdmlr4152f2ab")
                    }
                    val fileName = json.optString("file_name", "Fasal Drishti.apk")
                    val fileSize = json.optLong("file_size", 0L)
                    val formattedSize = if (fileSize > 0) String.format("%.1f MB", fileSize / (1024.0 * 1024.0)) else ""

                    val isNewerAvailable = isVersionGreater(serverVer, normCurrentVer)

                    val customNotes = json.optString("release_notes").ifBlank { json.optString("changelog") }
                    val v130Highlights = """
1. 🌾 Instant Offline Crop Library: 100% fast native translation for 8 Indian languages (বাংলা, हिन्दी, मराठी, etc.) without AI delay.
2. ⏰ Precision Hardware Reminders: AlarmManager with WakeLock ensures spray and inspection alerts ring on time on Android 14 & 15.
3. 🔄 1-Hour Background Update Worker: Checks for new app releases every 1 hour in background and sends direct notification to the update screen.
4. ✨ Modern Floating Dropdowns: Redesigned dropdowns across all screens with smooth 180° animated chevrons and floating rounded corners.
5. 🔔 Smart Inactivity Re-Engagement: Automatically reminds farmers in their selected language if they haven't scanned crops in 5+ days.
6. 🔋 Battery Optimization Guide: One-click card to prevent OS power-saving from killing background reminders.
                    """.trimIndent()
                    val activeReleaseNotes = if (customNotes.isNotBlank()) customNotes else v130Highlights

                    val result = if (isNewerAvailable) {
                        AppUpdateInfo(
                            currentVersion = "v$normCurrentVer",
                            latestVersion = "v$serverVer",
                            hasUpdate = true,
                            downloadUrl = downloadUrl,
                            releaseNotes = activeReleaseNotes,
                            isChecking = false,
                            checkMessage = "New update available: v$serverVer"
                        )
                    } else {
                        // App is already on latest version -> clear any old update notification from tray
                        dismissUpdateNotification()
                        AppUpdateInfo(
                            currentVersion = "v$normCurrentVer",
                            latestVersion = "v$serverVer",
                            hasUpdate = false,
                            downloadUrl = downloadUrl,
                            releaseNotes = activeReleaseNotes,
                            isChecking = false,
                            checkMessage = "Your app is up to date!"
                        )
                    }

                    _updateInfo.value = result

                    if (result.hasUpdate && isAutoCheck) {
                        sendUpdateNotification(result.latestVersion)
                    }

                    return@withContext result
                }
            }
        } catch (e: Exception) {
            // Fallback in case network or API is unreachable
        }

        val fallback = _updateInfo.value.copy(
            isChecking = false,
            checkMessage = "Checked just now. Running v$currentVer"
        )
        _updateInfo.value = fallback
        fallback
    }

    private fun isVersionGreater(v1: String, v2: String): Boolean {
        return try {
            val parts1 = v1.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
            val parts2 = v2.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
            val maxLen = maxOf(parts1.size, parts2.size)
            for (i in 0 until maxLen) {
                val num1 = parts1.getOrElse(i) { 0 }
                val num2 = parts2.getOrElse(i) { 0 }
                if (num1 > num2) return true
                if (num1 < num2) return false
            }
            false
        } catch (_: Exception) {
            v1 > v2
        }
    }

    fun sendUpdateNotification(newVersion: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("navigate_to", "updater")
            putExtra("destination", "updater")
        }
        val pendingIntent: PendingIntent = PendingIntent.getActivity(
            context, 1001, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val langPrefs = context.getSharedPreferences("language_prefs", Context.MODE_PRIVATE)
        val currentLang = langPrefs.getString("app_language", "en") ?: "en"

        val (title, text) = when (currentLang) {
            "hi" -> Pair(
                "🌾 फसल दृष्टि नया अपडेट उपलब्ध!",
                "वर्ज़न $newVersion तैयार है! नए फीचर्स, दवा की खुराक और AI मॉडल के लिए टैप करके अपडेट करें।"
            )
            "bn" -> Pair(
                "🌾 ফসল দৃষ্টি নতুন আপডেট উপলব্ধ!",
                "ভার্সন $newVersion প্রস্তুত! নতুন বৈশিষ্ট্য এবং রোগ নির্ণয় এআই মডেলের জন্য ট্যাপ করে আপডেট করুন।"
            )
            "mr" -> Pair(
                "🌾 पीक दृष्टी नवीन अपडेट उपलब्ध!",
                "आवृत्ती $newVersion उपलब्ध आहे! नवीन वैशिष्ट्ये आणि एआय मॉडेल्ससाठी टॅप करून अपडेट करा."
            )
            "pa" -> Pair(
                "🌾 ਫਸਲ ਦ੍ਰਿਸ਼ਟੀ ਨਵਾਂ ਅੱਪਡੇਟ ਉਪਲਬਧ!",
                "ਵਰਜਨ $newVersion ਤਿਆਰ ਹੈ! ਨਵੇਂ ਫੀਚਰਾਂ ਲਈ ਟੈਪ ਕਰਕੇ ਅੱਪਡੇਟ ਕਰੋ।"
            )
            "te" -> Pair(
                "🌾 పంట దృష్టి కొత్త అప్‌డేట్ అందుబాటులో ఉంది!",
                "వెర్షన్ $newVersion సిద్ధంగా ఉంది! కొత్త ఫీచర్ల కోసం ఇక్కడ ట్యాప్ చేయండి."
            )
            "ta" -> Pair(
                "🌾 பயிர் பார்வை புதிய புதுப்பிப்பு கிடைக்கிறது!",
                "பதிப்பு $newVersion தயாராக உள்ளது! புதிய அம்சங்களுக்கு தட்டவும்."
            )
            "gu" -> Pair(
                "🌾 પાક દ્રષ્ટિ નવું અપડેટ ઉપલબ્ધ!",
                "આવૃત્તિ $newVersion તૈયાર છે! નવા ફીચર્સ માટે ટેપ કરો."
            )
            else -> Pair(
                "Fasal Drishti Update Available! 🌾",
                "Version $newVersion is ready. Tap to view update details and download latest AI features."
            )
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(com.fasaldrishti.app.R.drawable.app_logo)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        try {
            with(NotificationManagerCompat.from(context)) {
                notify(1001, builder.build())
            }
        } catch (_: SecurityException) {
            // Android 13+ POST_NOTIFICATIONS permission
        }
    }

    /**
     * Dismisses any active update notification from the Android status bar.
     */
    fun dismissUpdateNotification() {
        try {
            NotificationManagerCompat.from(context).cancel(1001)
        } catch (_: Exception) {
            // Safe fallback
        }
    }

    fun openDownloadUrl(url: String?) {
        val downloadUri = Uri.parse(url ?: "https://github.com/fasal-drishti/app/releases/latest")
        val intent = Intent(Intent.ACTION_VIEW, downloadUri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}
