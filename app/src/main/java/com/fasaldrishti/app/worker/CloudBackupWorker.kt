package com.fasaldrishti.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fasaldrishti.app.FasalDrishtiApp
import com.fasaldrishti.app.MainActivity
import com.fasaldrishti.app.R
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Background worker that uploads pending local scans even if the user closes/kills the app,
 * and shows a localized notification when the 100 MB cloud backup quota is full.
 */
class CloudBackupWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = context.applicationContext as? FasalDrishtiApp ?: return Result.success()
        val user = app.supabaseManager.currentUser.value
        if (user == null || user.isGuest) {
            return Result.success()
        }

        val scanBackupOn = app.cloudBackupPreferences.isBackupEnabled.value
        val aiBackupOn = app.cloudBackupPreferences.isAiDataBackupEnabled.value
        if (!scanBackupOn && !aiBackupOn) {
            return Result.success()
        }

        var shouldRetry = false

        // 1. 100 MB Crop Scans Backup (existing)
        if (scanBackupOn) {
            try {
                val res = app.scanRepository.syncPendingScansToCloud()
                if (res.quotaExceeded) {
                    notifyQuotaFull(context)
                }
                if (res.failed > 0 && !res.quotaExceeded) {
                    Log.d(TAG, "Cloud backup had ${res.failed} failed scan(s); scheduling retry.")
                    shouldRetry = true
                }
            } catch (e: Exception) {
                Log.e(TAG, "Crop scan backup failed", e)
                shouldRetry = true
            }
        }

        // 2. 20 MB AI Data & History Backup (Tool Reports + Chat Text)
        if (aiBackupOn) {
            val token = app.supabaseManager.getValidAccessToken()
            val userId = user.id
            try {
                val toolMgr = com.fasaldrishti.app.data.local.LocalToolHistoryManager(app)
                val chatMgr = com.fasaldrishti.app.data.local.LocalChatManager(app)
                val aiClient = com.fasaldrishti.app.data.remote.AiDataBackupClient(app)
                val reminderCount = runCatching {
                    com.fasaldrishti.app.data.local.AppDatabase.getInstance(app).reminderDao().getReminders(userId).first().size
                }.getOrDefault(0)
                val hasAnyData = toolMgr.getReportCount() > 0 || chatMgr.getChatMessageCount() > 0 || reminderCount > 0
                if (hasAnyData) {
                    val aiRes = aiClient.syncBackup(token, userId)
                    if (aiRes.quotaExceeded) {
                        notifyAiQuotaFull(context)
                    } else if (!aiRes.success) {
                        Log.d(TAG, "AI data backup failed: ${aiRes.message}; scheduling retry.")
                        shouldRetry = true
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "AI data backup failed", e)
                shouldRetry = true
            }
        }

        return if (shouldRetry) Result.retry() else Result.success()
    }

    companion object {
        private const val TAG = "CloudBackupWorker"
        private const val UNIQUE_WORK_NAME = "fasal_cloud_backup_sync"
        private const val CHANNEL_ID = "fasal_cloud_backup_channel"
        private const val NOTIFICATION_ID = 4100
        private const val PREFS_NAME = "fasal_cloud_backup_notif_prefs"
        private const val KEY_LAST_QUOTA_NOTIF = "last_quota_full_notif_ms"
        private const val COOLDOWN_MS = 6L * 3600L * 1000L // 6 hours anti-spam cooldown

        fun enqueueNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<CloudBackupWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        fun notifyAiQuotaFull(context: Context, force: Boolean = false) {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastShown = prefs.getLong("last_ai_quota_full_notif_ms", 0L)
            if (!force && (now - lastShown) < COOLDOWN_MS) return

            if (ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            ensureChannel(appContext)

            val langCode = (appContext as? FasalDrishtiApp)
                ?.languageManager?.currentLanguage?.value?.code ?: "en"
            val (title, body) = localizedAiQuotaMessage(langCode)

            val openIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                NOTIFICATION_ID + 1,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            try {
                NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID + 1, notification)
                prefs.edit().putLong("last_ai_quota_full_notif_ms", now).apply()
            } catch (e: SecurityException) {
                Log.w(TAG, "Missing notification permission", e)
            }
        }

        private fun localizedAiQuotaMessage(code: String): Pair<String, String> = when (code.lowercase()) {
            "hi" -> "AI बैकअप स्टोरेज भर गया है (20 MB)" to
                "आपकी 20 MB AI डेटा व चैट बैकअप सीमा पूरी हो गई है। नए डेटा फोन में सुरक्षित हैं। जगह बनाने के लिए पुराने टूल रिपोर्ट या चैट हटाएँ।"
            "bn" -> "AI ব্যাকআপ স্টোরেজ পূর্ণ (20 MB)" to
                "আপনার 20 MB AI ডেটা ও চ্যাট ব্যাকআপ সীমা পূর্ণ হয়েছে। নতুন ডেটা ফোনে সুরক্ষিত আছে। জায়গা খালি করতে পুরনো রিপোর্ট মুছুন।"
            "pa" -> "AI ਬੈਕਅੱਪ ਸਟੋਰੇਜ ਭਰ ਗਈ ਹੈ (20 MB)" to
                "ਤੁਹਾਡੀ 20 MB AI ਟੂਲ ਰਿਪੋਰਟਾਂ ਅਤੇ ਚੈਟ ਬੈਕਅੱਪ ਸੀਮਾ ਪੂਰੀ ਹੋ ਗਈ ਹੈ। ਨਵਾਂ ਡੇਟਾ ਫ਼ੋਨ ਵਿੱਚ ਸੁਰੱਖਿਅਤ ਹੈ। ਜਗ੍ਹਾ ਬਣਾਉਣ ਲਈ ਪੁਰਾਣੀਆਂ ਰਿਪੋਰਟਾਂ ਹਟਾਓ।"
            "mr" -> "AI बॅकअप स्टोरेज भरले आहे (20 MB)" to
                "तुमची 20 MB AI टूल अहवाल आणि चॅट बॅकअप मर्यादा पूर्ण झाली आहे. नवीन डेटा फोनवर सुरक्षित आहे. जागा मोकळी करण्यासाठी जुने अहवाल हटवा."
            "te" -> "AI బ్యాకప్ స్టోరేజ్ నిండింది (20 MB)" to
                "మీ 20 MB AI టూల్ రిపోర్ట్‌లు & చాట్ బ్యాకప్ పరిమితి పూర్తయింది. కొత్త డేటా ఫోన్‌లో సురక్షితంగా ఉంది. స్థలం ఖాళీ చేయడానికి పాత రిపోర్ట్‌లను తొలగించండి."
            "ta" -> "AI காப்புப்பிரதி சேமிப்பகம் நிரம்பியது (20 MB)" to
                "உங்கள் 20 MB AI கருவி அறிக்கைகள் & அரட்டை காப்புப்பிரதி வரம்பு முடிந்துவிட்டது. புதிய தரவு போனில் பாதுகாப்பாக உள்ளது. இடத்தைக் காலி செய்ய பழைய அறிக்கைகளை நீக்கவும்."
            "gu" -> "AI બેકઅપ સ્ટોરેજ ભરાઈ ગયું છે (20 MB)" to
                "તમારી 20 MB AI ટૂલ રિપોર્ટ અને ચેટ બેકઅપ મર્યાદા પૂરી થઈ ગઈ છે. નવો ડેટા ફોનમાં સુરક્ષિત છે. જગ્યા ખાલી કરવા જૂના રિપોર્ટ કાઢી નાખો."
            "kn" -> "AI ಬ್ಯಾಕಪ್ ಸಂಗ್ರಹಣೆ ತುಂಬಿದೆ (20 MB)" to
                "ನಿಮ್ಮ 20 MB AI ಟೂಲ್ ವರದಿಗಳು & ಚಾಟ್ ಬ್ಯಾಕಪ್ ಮಿತಿ ಮುಗಿದಿದೆ. ಹೊಸ ಡೇಟಾ ಫೋನ್‌ನಲ್ಲಿ ಸುರಕ್ಷಿತವಾಗಿದೆ. ಸ್ಥಳ ತೆರವುಗೊಳಿಸಲು ಹಳೆಯ ವರದಿಗಳನ್ನು ಅಳಿಸಿ."
            "or" -> "AI ବ୍ୟାକଅପ୍ ଷ୍ଟୋରେଜ୍ ପୂର୍ଣ୍ଣ (20 MB)" to
                "ଆପଣଙ୍କ 20 MB AI ଟୁଲ୍ ରିପୋର୍ଟ ଓ ଚାଟ୍ ବ୍ୟାକଅପ୍ ସୀମା ସରିଯାଇଛି। ନୂଆ ଡାଟା ଫୋନ୍‌ରେ ସୁରକ୍ଷିତ ଅଛି। ସ୍ଥାନ ଖାଲି କରିବାକୁ ପୁରୁଣା ରିପୋର୍ଟ ହଟାନ୍ତୁ।"
            else -> "AI Data Backup Full (20 MB)" to
                "You have reached your 20 MB AI Tool Reports & Chat backup limit. New data stays safe on your phone. Clear older reports in Backup Settings to free space."
        }

        fun notifyQuotaFull(context: Context, force: Boolean = false) {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastShown = prefs.getLong(KEY_LAST_QUOTA_NOTIF, 0L)
            if (!force && (now - lastShown) < COOLDOWN_MS) return

            if (ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            ensureChannel(appContext)

            val langCode = (appContext as? FasalDrishtiApp)
                ?.languageManager?.currentLanguage?.value?.code ?: "en"
            val (title, body) = localizedQuotaMessage(langCode)

            val openIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            try {
                NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
                prefs.edit().putLong(KEY_LAST_QUOTA_NOTIF, now).apply()
            } catch (e: SecurityException) {
                Log.w(TAG, "Missing notification permission", e)
            }
        }

        private fun ensureChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Cloud Backup",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Background cloud backup status and 100 MB storage alerts"
            }
            manager.createNotificationChannel(channel)
        }

        private fun localizedQuotaMessage(code: String): Pair<String, String> = when (code.lowercase()) {
            "hi" -> "क्लाउड स्टोरेज भर गया है (100 MB)" to
                "आपका 100 MB क्लाउड बैकअप स्पेस पूरा हो गया है। नए स्कैन फोन में सुरक्षित हैं। बैकअप जारी रखने के लिए पुराने स्कैन हटाएँ।"
            "bn" -> "ক্লাউড স্টোরেজ পূর্ণ হয়েছে (100 MB)" to
                "আপনার 100 MB ক্লাউড ব্যাকআপ স্পেস শেষ হয়ে গেছে। নতুন স্ক্যান ফোনে সুরক্ষিত আছে। ব্যাকআপ চালু রাখতে পুরনো স্ক্যান মুছে ফেলুন।"
            "pa" -> "ਕਲਾਊਡ ਸਟੋਰੇਜ ਭਰ ਗਈ ਹੈ (100 MB)" to
                "ਤੁਹਾਡੀ 100 MB ਕਲਾਊਡ ਬੈਕਅੱਪ ਸਪੇਸ ਪੂਰੀ ਹੋ ਗਈ ਹੈ। ਨਵੇਂ ਸਕੈਨ ਫ਼ੋਨ ਵਿੱਚ ਸੁਰੱਖਿਅਤ ਹਨ। ਜਗ੍ਹਾ ਬਣਾਉਣ ਲਈ ਪੁਰਾਣੇ ਸਕੈਨ ਹਟਾਓ।"
            "mr" -> "क्लाउड स्टोरेज भरले आहे (100 MB)" to
                "तुमची 100 MB क्लाउड बॅकअप जागा पूर्ण झाली आहे. नवीन स्कॅन फोनवर सुरक्षित आहेत. जागा मोकळी करण्यासाठी जुने स्कॅन हटवा."
            "te" -> "క్లౌడ్ స్టోరేజ్ నిండింది (100 MB)" to
                "మీ 100 MB క్లౌడ్ బ్యాకప్ పరిమితి పూర్తయింది. కొత్త స్కాన్‌లు ఫోన్‌లో సురక్షితంగా ఉన్నాయి. స్థలం ఖాళీ చేయడానికి పాత స్కాన్‌లను తొలగించండి."
            "ta" -> "கிளவுட் சேமிப்பகம் நிரம்பியது (100 MB)" to
                "உங்கள் 100 MB கிளவுட் காப்புப்பிரதி இடம் முடிந்துவிட்டது. புதிய ஸ்கேன்கள் போனில் பாதுகாப்பாக உள்ளன. இடத்தைக் காலி செய்ய பழைய ஸ்கேன்களை நீக்கவும்."
            "gu" -> "ક્લાઉડ સ્ટોરેજ ભરાઈ ગયું છે (100 MB)" to
                "તમારી 100 MB ક્લાઉડ બેકઅપ જગ્યા પૂરી થઈ ગઈ છે. નવા સ્કેન ફોનમાં સુરક્ષિત છે. જગ્યા ખાલી કરવા જૂના સ્કેન કાઢી નાખો."
            "kn" -> "ಕ್ಲೌಡ್ ಸಂಗ್ರಹಣೆ ತುಂಬಿದೆ (100 MB)" to
                "ನಿಮ್ಮ 100 MB ಕ್ಲೌಡ್ ಬ್ಯಾಕಪ್ ಸ್ಥಳ ಮುಗಿದಿದೆ. ಹೊಸ ಸ್ಕ್ಯಾನ್‌ಗಳು ಫೋನ್‌ನಲ್ಲಿ ಸುರಕ್ಷಿತವಾಗಿವೆ. ಸ್ಥಳ ತೆರವುಗೊಳಿಸಲು ಹಳೆಯ ಸ್ಕ್ಯಾನ್‌ಗಳನ್ನು ಅಳಿಸಿ."
            "or" -> "କ୍ଲାଉଡ୍ ଷ୍ଟୋରେଜ୍ ପୂର୍ଣ୍ଣ ହୋଇଛି (100 MB)" to
                "ଆପଣଙ୍କ 100 MB କ୍ଲାଉଡ୍ ବ୍ୟାକଅପ୍ ସ୍ଥାନ ସରିଯାଇଛି। ନୂଆ ସ୍କାନ୍ ଫୋନ୍‌ରେ ସୁରକ୍ଷିତ ଅଛି। ସ୍ଥାନ ଖାଲି କରିବାକୁ ପୁରୁଣା ସ୍କାନ୍ ହଟାନ୍ତୁ।"
            else -> "Cloud Storage Full (100 MB)" to
                "You have reached your 100 MB cloud backup limit. New scans stay safe on your device. Delete older cloud scans in Backup Settings to free space."
        }
    }
}
