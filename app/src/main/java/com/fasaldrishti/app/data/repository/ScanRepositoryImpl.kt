package com.fasaldrishti.app.data.repository

import com.fasaldrishti.app.data.local.CloudBackupPreferences
import com.fasaldrishti.app.data.local.ScanDao
import com.fasaldrishti.app.data.local.ScanEntity
import com.fasaldrishti.app.data.ml.TFLiteDiseaseClassifier
import com.fasaldrishti.app.data.remote.CloudScanItem
import com.fasaldrishti.app.data.remote.CloudflareAiClient
import com.fasaldrishti.app.data.remote.GeminiClient
import com.fasaldrishti.app.data.remote.GroqClient
import com.fasaldrishti.app.data.remote.NvidiaClient
import com.fasaldrishti.app.data.remote.PredictApi
import com.fasaldrishti.app.data.remote.SupabaseManager
import com.fasaldrishti.app.domain.model.DiseaseInfo
import com.fasaldrishti.app.domain.model.ScanRecord
import com.fasaldrishti.app.domain.model.SyncStatus
import com.fasaldrishti.app.domain.repository.DiseaseRepository
import com.fasaldrishti.app.domain.repository.ScanRepository
import com.fasaldrishti.app.domain.repository.SyncBatchResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ScanRepositoryImpl(
    private val scanDao: ScanDao,
    private val predictApi: PredictApi,
    private val supabaseManager: SupabaseManager,
    private val onDeviceClassifier: TFLiteDiseaseClassifier,
    private val diseaseRepository: DiseaseRepository,
    private val geminiClient: GeminiClient? = null,
    private val nvidiaClient: NvidiaClient? = null,
    private val groqClient: GroqClient? = null,
    private val cloudflareAiClient: CloudflareAiClient? = null,
    private val aiConfigManager: com.fasaldrishti.app.data.local.AiConfigManager? = null,
    private val scanSettingsManager: com.fasaldrishti.app.data.local.ScanSettingsManager? = null,
    private val cloudBackupPreferences: CloudBackupPreferences? = null,
    private val onQuotaExceeded: (() -> Unit)? = null
) : ScanRepository {

    override val syncStatus: Flow<SyncStatus> = supabaseManager.syncStatus

    private val _restoredCloudCount = MutableStateFlow(0)
    override val restoredCloudCount: StateFlow<Int> = _restoredCloudCount.asStateFlow()
    private val syncMutex = Mutex()

    override fun clearRestoredCloudCount() {
        _restoredCloudCount.value = 0
    }

    init {
        // Restore BOTH backups in parallel for signed-in users (100 MB Crop Scans + 20 MB AI Data & History)
        CoroutineScope(Dispatchers.IO).launch {
            supabaseManager.currentUser.collect { user ->
                if (user != null && !user.isGuest) {
                    val token = supabaseManager.getValidAccessToken()
                    val userId = user.id
                    val scansDeferred = async {
                        runCatching { supabaseManager.fetchAndRestoreScansFromCloud(scanDao) }.getOrDefault(0)
                    }
                    val aiDeferred = async {
                        runCatching {
                            com.fasaldrishti.app.data.remote.AiDataBackupClient(supabaseManager.getAppContext())
                                .restoreBackup(token, userId)
                        }.getOrNull()
                    }
                    val restoredScans = scansDeferred.await()
                    aiDeferred.await()
                    if (restoredScans > 0) {
                        _restoredCloudCount.value = restoredScans
                    }
                    if (cloudBackupPreferences?.isBackupEnabled?.value == true) {
                        syncPendingScansToCloud()
                    }
                    if (cloudBackupPreferences?.isAiDataBackupEnabled?.value == true) {
                        com.fasaldrishti.app.worker.CloudBackupWorker.enqueueNow(supabaseManager.getAppContext())
                    }
                }
            }
        }
    }

    override suspend fun restoreScansFromCloud() {
        val restored = supabaseManager.fetchAndRestoreScansFromCloud(scanDao)
        if (restored > 0) {
            _restoredCloudCount.value = restored
        }
    }

    override fun getAllScans(): Flow<List<ScanRecord>> {
        return scanDao.getAllScans().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getScanById(id: String): ScanRecord? {
        return scanDao.getScanById(id)?.toDomain()
    }

    override suspend fun performScan(imageFile: File): Result<ScanRecord> = withContext(Dispatchers.IO) {
        try {
            // 1. LAYER 1: Fast On-Device Neural Vision Model Inference (Crop & Disease preliminary classification)
            val onDeviceResult = onDeviceClassifier.classifyImage(imageFile)
            val preliminaryClass = onDeviceResult.predictedClass
            val preliminaryConfidence = onDeviceResult.confidence

            val diseaseInfoResult = diseaseRepository.getDiseaseInfo(preliminaryClass)
            val localDiseaseInfo = diseaseInfoResult.getOrNull()

            val preliminaryCrop = localDiseaseInfo?.cropName ?: preliminaryClass.substringBefore("___").replace("_", " ")
            val preliminaryDisease = localDiseaseInfo?.diseaseName ?: preliminaryClass.substringAfter("___").replace("_", " ")

            var cropName = preliminaryCrop
            var diseaseName = preliminaryDisease
            var severity = localDiseaseInfo?.severity ?: if (diseaseName.contains("healthy", ignoreCase = true)) "None" else "Moderate"
            var confidence = preliminaryConfidence
            var symptoms = localDiseaseInfo?.symptoms ?: "Visual foliar lesions or discoloration observed on crop leaf surface."
            var treatment = localDiseaseInfo?.treatment ?: "Apply recommended fungicide and maintain proper plant spacing."
            var finalPredictedClass = preliminaryClass

            // Tier 1 Guard: Non-Crop / Random objects in offline detection (< 0.35f or Invalid_Crop)
            if (preliminaryConfidence < 0.35f || preliminaryClass == "Invalid_Crop") {
                cropName = "Non-Crop Object"
                diseaseName = "No Plant Leaf Detected"
                severity = "Invalid"
                finalPredictedClass = "Invalid_Crop"
                symptoms = "No recognized agricultural crop leaf was detected. The photo may contain a non-plant object, person, animal, vehicle, or is blurry."
                treatment = "Please align a real diseased agricultural crop leaf inside the camera reticle in good lighting and scan again."
            } else if (preliminaryConfidence < 0.50f) {
                // Tier 2 Guard: Unrecognized Crop / Low Confidence Leaf (< 0.50f)
                cropName = "Uncataloged Crop"
                diseaseName = "Unrecognized Crop Condition"
                severity = "Undetermined"
                finalPredictedClass = "Unrecognized_Disease"
                symptoms = "This plant or crop variety is not in the 62 offline leaf categories. To prevent crop damage from improper chemical sprays, specific identification is required."
                treatment = "Please connect to internet and tap '2nd Online Verification' above to identify this condition using Multimodal AI, or consult Kisan Helpline (1800-180-1551)."
            }

            var verificationSuccess = false

            val primaryEngine = aiConfigManager?.configState?.value?.primaryProvider ?: com.fasaldrishti.app.data.local.AiProvider.GEMINI

            // Function to verify with Groq LPU (ultra-fast ~0.78s)
            val verifyWithGroq: suspend () -> Boolean = {
                if (groqClient != null) {
                    val res = groqClient.verifyCropDiagnosis(
                        imageFile = imageFile,
                        initialCropName = preliminaryCrop,
                        initialDiseaseName = preliminaryDisease,
                        initialConfidence = preliminaryConfidence
                    )
                    val verifiedData = res.getOrNull()
                    if (verifiedData != null) {
                        cropName = verifiedData.cropName
                        diseaseName = verifiedData.diseaseName
                        severity = verifiedData.severity
                        confidence = verifiedData.confidence
                        symptoms = verifiedData.symptoms
                        treatment = verifiedData.treatment
                        finalPredictedClass = if (severity.equals("Invalid", ignoreCase = true) || cropName.contains("Non-Crop", ignoreCase = true)) {
                            "Invalid_Crop"
                        } else {
                            "${cropName}___${diseaseName}".replace(" ", "_")
                        }
                        true
                    } else false
                } else false
            }

            // Function to verify with Cloudflare Workers AI (edge backup)
            val verifyWithCloudflare: suspend () -> Boolean = {
                if (cloudflareAiClient != null) {
                    val res = cloudflareAiClient.verifyCropDiagnosis(
                        imageFile = imageFile,
                        initialCropName = preliminaryCrop,
                        initialDiseaseName = preliminaryDisease,
                        initialConfidence = preliminaryConfidence
                    )
                    val verifiedData = res.getOrNull()
                    if (verifiedData != null) {
                        cropName = verifiedData.cropName
                        diseaseName = verifiedData.diseaseName
                        severity = verifiedData.severity
                        confidence = verifiedData.confidence
                        symptoms = verifiedData.symptoms
                        treatment = verifiedData.treatment
                        finalPredictedClass = if (severity.equals("Invalid", ignoreCase = true) || cropName.contains("Non-Crop", ignoreCase = true)) {
                            "Invalid_Crop"
                        } else {
                            "${cropName}___${diseaseName}".replace(" ", "_")
                        }
                        true
                    } else false
                } else false
            }

            // Function to verify with Gemini
            val verifyWithGemini: suspend () -> Boolean = {
                if (geminiClient != null) {
                    val geminiResult = geminiClient.verifyCropDiagnosis(
                        imageFile = imageFile,
                        initialCropName = preliminaryCrop,
                        initialDiseaseName = preliminaryDisease,
                        initialConfidence = preliminaryConfidence
                    )
                    val verifiedData = geminiResult.getOrNull()
                    if (verifiedData != null) {
                        cropName = verifiedData.cropName
                        diseaseName = verifiedData.diseaseName
                        severity = verifiedData.severity
                        confidence = verifiedData.confidence
                        symptoms = verifiedData.symptoms
                        treatment = verifiedData.treatment

                        if (severity.equals("Invalid", ignoreCase = true) || cropName.contains("Non-Crop", ignoreCase = true)) {
                            finalPredictedClass = "Invalid_Crop"
                        } else {
                            finalPredictedClass = "${cropName}___${diseaseName}".replace(" ", "_")
                        }
                        true
                    } else false
                } else false
            }

            // Function to verify with NVIDIA
            val verifyWithNvidia: suspend () -> Boolean = {
                if (nvidiaClient != null) {
                    val nvidiaResult = nvidiaClient.verifyCropDiagnosis(
                        imageFile = imageFile,
                        initialCropName = preliminaryCrop,
                        initialDiseaseName = preliminaryDisease,
                        initialConfidence = preliminaryConfidence
                    )
                    val verifiedData = nvidiaResult.getOrNull()
                    if (verifiedData != null) {
                        cropName = verifiedData.cropName
                        diseaseName = verifiedData.diseaseName
                        severity = verifiedData.severity
                        confidence = verifiedData.confidence
                        symptoms = verifiedData.symptoms
                        treatment = verifiedData.treatment

                        if (severity.equals("Invalid", ignoreCase = true) || cropName.contains("Non-Crop", ignoreCase = true)) {
                            finalPredictedClass = "Invalid_Crop"
                        } else {
                            finalPredictedClass = "${cropName}___${diseaseName}".replace(" ", "_")
                        }
                        true
                    } else false
                } else false
            }

            val isOfflineEnabled = scanSettingsManager?.isOfflineModelEnabled?.value ?: true
            val isOnlineEnabled = scanSettingsManager?.isOnlineVerificationEnabled?.value ?: true

            // Execute in Round-Robin balanced order (Default) or Custom primary order with automatic 4-provider fallback
            if (isOnlineEnabled) {
                val cfg = aiConfigManager?.configState?.value
                val customPrimary = if (cfg?.isCustomMode == true) cfg.primaryProvider else null
                val providerOrder = com.fasaldrishti.app.data.local.AiLoadBalancer.nextOrder(customPrimary)
                for (provider in providerOrder) {
                    val ok = when (provider) {
                        com.fasaldrishti.app.data.local.AiProvider.GEMINI -> verifyWithGemini()
                        com.fasaldrishti.app.data.local.AiProvider.GROQ -> verifyWithGroq()
                        com.fasaldrishti.app.data.local.AiProvider.CLOUDFLARE -> verifyWithCloudflare()
                        com.fasaldrishti.app.data.local.AiProvider.NVIDIA -> verifyWithNvidia()
                    }
                    if (ok) {
                        verificationSuccess = true
                        break
                    }
                }
            }

            // If online verification failed and offline model was disabled by user, fail
            if (!verificationSuccess && !isOfflineEnabled) {
                val isCustomKey = aiConfigManager?.configState?.value?.isCustomMode == true
                if (isCustomKey) {
                    return@withContext Result.failure(
                        com.fasaldrishti.app.domain.model.AiApiKeyException()
                    )
                } else {
                    return@withContext Result.failure(
                        com.fasaldrishti.app.domain.model.AiUnreachableException()
                    )
                }
            }

            // 4. Upload image & sync to cloud ONLY if Cloud Backup is ON and user is signed in (and within 100 MB quota)
            val user = supabaseManager.currentUser.value
            val backupAllowed = cloudBackupPreferences?.isBackupEnabled?.value == true &&
                user != null && !user.isGuest

            var storedImageUrl = imageFile.absolutePath
            var imageSizeBytes = 0L
            var b2FileId = ""
            var b2FileName = ""
            var syncedToCloud = false

            if (backupAllowed) {
                val usedBytes = supabaseManager.getCloudUsedBytes()
                if (usedBytes < CloudBackupPreferences.MAX_QUOTA_BYTES) {
                    val uploadResult = supabaseManager.uploadCropImageDetailed(imageFile)
                    val info = uploadResult.getOrNull()
                    if (info != null) {
                        if (usedBytes + info.sizeBytes <= CloudBackupPreferences.MAX_QUOTA_BYTES) {
                            storedImageUrl = info.url
                            imageSizeBytes = info.sizeBytes
                            b2FileId = info.fileId
                            b2FileName = info.fileName
                        } else {
                            // Exceeded 100 MB quota; clean up cloud upload, keep scan local & notify user
                            supabaseManager.deleteImageFromB2(info.fileId, info.fileName)
                            onQuotaExceeded?.invoke()
                        }
                    }
                } else {
                    onQuotaExceeded?.invoke()
                }
            }

            // 5. Save to Room database for instant offline history access
            val scanRecord = ScanRecord(
                id = UUID.randomUUID().toString(),
                imageUrl = storedImageUrl,
                predictedClass = finalPredictedClass,
                confidence = confidence,
                cropName = cropName,
                diseaseName = diseaseName,
                severity = severity,
                symptoms = symptoms,
                treatment = treatment,
                timestamp = System.currentTimeMillis(),
                isVerified = verificationSuccess,
                isSynced = syncedToCloud,
                cloudDeleted = false,
                imageSizeBytes = imageSizeBytes,
                b2FileId = b2FileId,
                b2FileName = b2FileName
            )

            scanDao.insertScan(ScanEntity.fromDomain(scanRecord))

            // 6. Sync metadata to Supabase only if backup is enabled and image was uploaded
            if (backupAllowed && b2FileName.isNotBlank()) {
                CoroutineScope(Dispatchers.IO).launch {
                    val ok = supabaseManager.syncScanRecordToCloud(scanRecord)
                    if (ok) {
                        scanDao.insertScan(ScanEntity.fromDomain(scanRecord.copy(isSynced = true)))
                    }
                }
            }

            Result.success(scanRecord)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun verifyExistingScan(scanId: String): Result<ScanRecord> = withContext(Dispatchers.IO) {
        try {
            val scan = scanDao.getScanById(scanId)?.toDomain() 
                ?: return@withContext Result.failure(Exception("Scan record not found"))

            val localCandidate = File(scan.imageUrl)
            val imageFile = if (localCandidate.exists()) {
                localCandidate
            } else if (scan.imageUrl.startsWith("http://") || scan.imageUrl.startsWith("https://")) {
                val tempFile = File.createTempFile("verify_scan_", ".jpg")
                val url = java.net.URL(scan.imageUrl)
                url.openStream().use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                tempFile
            } else {
                return@withContext Result.failure(Exception("Image file not found for verification"))
            }

            val primaryEngine = aiConfigManager?.configState?.value?.primaryProvider ?: com.fasaldrishti.app.data.local.AiProvider.GEMINI

            var verifiedCrop = scan.cropName
            var verifiedDisease = scan.diseaseName
            var verifiedSeverity = scan.severity
            var verifiedConfidence = scan.confidence
            var verifiedSymptoms = scan.symptoms
            var verifiedTreatment = scan.treatment
            var verifiedClass = scan.predictedClass

            var success = false

            val runGroq: suspend () -> Boolean = {
                if (groqClient != null) {
                    val res = groqClient.verifyCropDiagnosis(
                        imageFile = imageFile,
                        initialCropName = scan.cropName,
                        initialDiseaseName = scan.diseaseName,
                        initialConfidence = scan.confidence
                    )
                    val data = res.getOrNull()
                    if (data != null) {
                        verifiedCrop = data.cropName
                        verifiedDisease = data.diseaseName
                        verifiedSeverity = data.severity
                        verifiedConfidence = data.confidence
                        verifiedSymptoms = data.symptoms
                        verifiedTreatment = data.treatment
                        verifiedClass = "${data.cropName}___${data.diseaseName}".replace(" ", "_")
                        true
                    } else false
                } else false
            }

            val runCloudflare: suspend () -> Boolean = {
                if (cloudflareAiClient != null) {
                    val res = cloudflareAiClient.verifyCropDiagnosis(
                        imageFile = imageFile,
                        initialCropName = scan.cropName,
                        initialDiseaseName = scan.diseaseName,
                        initialConfidence = scan.confidence
                    )
                    val data = res.getOrNull()
                    if (data != null) {
                        verifiedCrop = data.cropName
                        verifiedDisease = data.diseaseName
                        verifiedSeverity = data.severity
                        verifiedConfidence = data.confidence
                        verifiedSymptoms = data.symptoms
                        verifiedTreatment = data.treatment
                        verifiedClass = "${data.cropName}___${data.diseaseName}".replace(" ", "_")
                        true
                    } else false
                } else false
            }

            val runGemini: suspend () -> Boolean = {
                if (geminiClient != null) {
                    val res = geminiClient.verifyCropDiagnosis(
                        imageFile = imageFile,
                        initialCropName = scan.cropName,
                        initialDiseaseName = scan.diseaseName,
                        initialConfidence = scan.confidence
                    )
                    val data = res.getOrNull()
                    if (data != null) {
                        verifiedCrop = data.cropName
                        verifiedDisease = data.diseaseName
                        verifiedSeverity = data.severity
                        verifiedConfidence = data.confidence
                        verifiedSymptoms = data.symptoms
                        verifiedTreatment = data.treatment
                        verifiedClass = "${data.cropName}___${data.diseaseName}".replace(" ", "_")
                        true
                    } else false
                } else false
            }

            val runNvidia: suspend () -> Boolean = {
                if (nvidiaClient != null) {
                    val res = nvidiaClient.verifyCropDiagnosis(
                        imageFile = imageFile,
                        initialCropName = scan.cropName,
                        initialDiseaseName = scan.diseaseName,
                        initialConfidence = scan.confidence
                    )
                    val data = res.getOrNull()
                    if (data != null) {
                        verifiedCrop = data.cropName
                        verifiedDisease = data.diseaseName
                        verifiedSeverity = data.severity
                        verifiedConfidence = data.confidence
                        verifiedSymptoms = data.symptoms
                        verifiedTreatment = data.treatment
                        verifiedClass = "${data.cropName}___${data.diseaseName}".replace(" ", "_")
                        true
                    } else false
                } else false
            }

            val cfg = aiConfigManager?.configState?.value
            val customPrimary = if (cfg?.isCustomMode == true) cfg.primaryProvider else null
            val providerOrder = com.fasaldrishti.app.data.local.AiLoadBalancer.nextOrder(customPrimary)
            for (provider in providerOrder) {
                val ok = when (provider) {
                    com.fasaldrishti.app.data.local.AiProvider.GEMINI -> runGemini()
                    com.fasaldrishti.app.data.local.AiProvider.GROQ -> runGroq()
                    com.fasaldrishti.app.data.local.AiProvider.CLOUDFLARE -> runCloudflare()
                    com.fasaldrishti.app.data.local.AiProvider.NVIDIA -> runNvidia()
                }
                if (ok) {
                    success = true
                    break
                }
            }

            if (!success) {
                return@withContext Result.failure(Exception("All online AI engines (Gemini, Groq, Cloudflare & NVIDIA) are currently unreachable. Please check your internet connection or API quota and try again."))
            }

            val verifiedScanRecord = scan.copy(
                cropName = verifiedCrop,
                diseaseName = verifiedDisease,
                severity = verifiedSeverity,
                confidence = verifiedConfidence,
                symptoms = verifiedSymptoms,
                treatment = verifiedTreatment,
                predictedClass = verifiedClass,
                isVerified = true
            )

            Result.success(verifiedScanRecord)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun saveScan(scan: ScanRecord) {
        val user = supabaseManager.currentUser.value
        val backupAllowed = cloudBackupPreferences?.isBackupEnabled?.value == true &&
            user != null && !user.isGuest
        val shouldSyncCloud = backupAllowed && (scan.isSynced || scan.imageUrl.startsWith("http"))
        scanDao.insertScan(ScanEntity.fromDomain(if (shouldSyncCloud) scan.copy(isSynced = false) else scan))
        if (shouldSyncCloud) {
            CoroutineScope(Dispatchers.IO).launch {
                syncMutex.withLock {
                    val synced = supabaseManager.syncScanRecordToCloud(scan)
                    if (synced) {
                        scanDao.insertScan(ScanEntity.fromDomain(scan.copy(isSynced = true)))
                    }
                }
            }
        }
    }

    override suspend fun deleteScan(scanId: String) {
        val existing = scanDao.getScanById(scanId)
        scanDao.deleteScan(scanId)
        if (existing?.isSynced == true || existing?.b2FileId?.isNotBlank() == true) {
            CoroutineScope(Dispatchers.IO).launch {
                supabaseManager.deleteCloudScanOnly(
                    scanId = scanId,
                    fileId = existing.b2FileId,
                    fileName = existing.b2FileName
                )
            }
        }
    }

    override suspend fun clearAllScans() {
        scanDao.clearAll()
        if (cloudBackupPreferences?.isBackupEnabled?.value == true) {
            CoroutineScope(Dispatchers.IO).launch {
                supabaseManager.clearAllScansFromCloud()
            }
        }
    }

    override suspend fun syncPendingScansToCloud(): SyncBatchResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val user = supabaseManager.currentUser.value
            if (cloudBackupPreferences?.isBackupEnabled?.value != true || user == null || user.isGuest) {
                return@withLock SyncBatchResult(0, 0, false)
            }
            val pending = scanDao.getPendingBackupScans()
            if (pending.isEmpty()) return@withLock SyncBatchResult(0, 0, false)

            var usedBytes = supabaseManager.getCloudUsedBytes()
            var uploadedCount = 0
            var failedCount = 0
            var quotaExceeded = false

            for (entity in pending) {
                if (usedBytes >= CloudBackupPreferences.MAX_QUOTA_BYTES) {
                    quotaExceeded = true
                    break
                }
                var updated = entity.toDomain()
                if (!updated.imageUrl.startsWith("http")) {
                    val file = File(updated.imageUrl)
                    if (!file.exists()) {
                        failedCount++
                        continue
                    }
                    val info = supabaseManager.uploadCropImageDetailed(file).getOrNull()
                    if (info == null) {
                        failedCount++
                        continue
                    }
                    if (usedBytes + info.sizeBytes > CloudBackupPreferences.MAX_QUOTA_BYTES) {
                        supabaseManager.deleteImageFromB2(info.fileId, info.fileName)
                        quotaExceeded = true
                        break
                    }
                    usedBytes += info.sizeBytes
                    updated = updated.copy(
                        imageUrl = info.url,
                        imageSizeBytes = info.sizeBytes,
                        b2FileId = info.fileId,
                        b2FileName = info.fileName,
                        isSynced = false
                    )
                    // Persist uploaded B2 metadata immediately so retries don't re-upload the image
                    scanDao.insertScan(ScanEntity.fromDomain(updated))
                }
                val synced = supabaseManager.syncScanRecordToCloud(updated)
                if (synced) {
                    scanDao.insertScan(ScanEntity.fromDomain(updated.copy(isSynced = true)))
                    uploadedCount++
                } else {
                    failedCount++
                }
            }
            SyncBatchResult(uploadedCount, failedCount, quotaExceeded)
        }
    }

    override suspend fun getCloudUsedBytes(): Long = supabaseManager.getCloudUsedBytes()

    override suspend fun fetchCloudScansList(): List<CloudScanItem> = supabaseManager.fetchCloudScansList()

    override suspend fun deleteFromCloudOnly(scanId: String, fileId: String, fileName: String): Boolean {
        val ok = supabaseManager.deleteCloudScanOnly(scanId, fileId, fileName)
        if (ok) {
            scanDao.markCloudDeleted(scanId)
        }
        return ok
    }

    override suspend fun deleteFromCloudAndLocal(scanId: String, fileId: String, fileName: String): Boolean {
        val ok = supabaseManager.deleteCloudScanOnly(scanId, fileId, fileName)
        if (ok) {
            scanDao.deleteScan(scanId)
        }
        return ok
    }
}
