package com.fasaldrishti.app.domain.repository
 
import com.fasaldrishti.app.data.remote.CloudScanItem
import com.fasaldrishti.app.domain.model.ScanRecord
import com.fasaldrishti.app.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
 
data class SyncBatchResult(
    val uploaded: Int,
    val failed: Int,
    val quotaExceeded: Boolean
)

interface ScanRepository {
    val syncStatus: Flow<SyncStatus>
    val restoredCloudCount: StateFlow<Int>
    fun clearRestoredCloudCount()
    fun getAllScans(): Flow<List<ScanRecord>>
    suspend fun getScanById(id: String): ScanRecord?
    suspend fun performScan(imageFile: File): Result<ScanRecord>
    suspend fun verifyExistingScan(scanId: String): Result<ScanRecord>
    suspend fun saveScan(scan: ScanRecord)
    suspend fun deleteScan(id: String)
    suspend fun clearAllScans()
    suspend fun restoreScansFromCloud()
    suspend fun syncPendingScansToCloud(): SyncBatchResult
    suspend fun getCloudUsedBytes(): Long
    suspend fun fetchCloudScansList(): List<CloudScanItem>
    suspend fun deleteFromCloudOnly(scanId: String, fileId: String, fileName: String): Boolean
    suspend fun deleteFromCloudAndLocal(scanId: String, fileId: String, fileName: String): Boolean
}
