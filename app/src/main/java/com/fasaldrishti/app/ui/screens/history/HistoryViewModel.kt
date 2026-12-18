package com.fasaldrishti.app.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fasaldrishti.app.domain.model.ScanRecord
import com.fasaldrishti.app.domain.repository.ScanRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class HistoryViewModel(
    private val scanRepository: ScanRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow("All")
    val selectedFilter: StateFlow<String> = _selectedFilter.asStateFlow()

    private val _isGridView = MutableStateFlow(false)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _pendingDeleteIds = MutableStateFlow<Set<String>>(emptySet())
    private val inFlightDeleteIds = mutableSetOf<String>()

    val filteredScans: StateFlow<List<ScanRecord>> = combine(
        scanRepository.getAllScans(),
        _searchQuery,
        _selectedFilter,
        _pendingDeleteIds
    ) { scans, query, filter, pendingIds ->
        scans.filter { scan ->
            if (scan.id in pendingIds) return@filter false

            val matchesQuery = query.isBlank() ||
                    scan.diseaseName.contains(query, ignoreCase = true) ||
                    scan.cropName.contains(query, ignoreCase = true)

            val matchesFilter = when (filter) {
                "All" -> true
                "Healthy" -> scan.severity.equals("none", ignoreCase = true) || scan.diseaseName.contains("healthy", ignoreCase = true)
                "Diseased" -> !scan.severity.equals("none", ignoreCase = true) && !scan.diseaseName.contains("healthy", ignoreCase = true)
                else -> scan.cropName.equals(filter, ignoreCase = true)
            }

            matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onFilterSelected(filter: String) {
        _selectedFilter.value = filter
    }

    fun toggleViewMode() {
        _isGridView.value = !_isGridView.value
    }

    fun stageDelete(id: String) {
        _pendingDeleteIds.value = _pendingDeleteIds.value + id
    }

    fun undoDelete(id: String) {
        _pendingDeleteIds.value = _pendingDeleteIds.value - id
    }

    fun commitDelete(id: String) {
        if (id !in _pendingDeleteIds.value || !inFlightDeleteIds.add(id)) return
        viewModelScope.launch {
            try {
                scanRepository.deleteScan(id)
            } finally {
                inFlightDeleteIds.remove(id)
                _pendingDeleteIds.value = _pendingDeleteIds.value - id
            }
        }
    }

    fun deleteScan(id: String) {
        viewModelScope.launch {
            scanRepository.deleteScan(id)
        }
    }

    fun clearAllScans() {
        viewModelScope.launch {
            scanRepository.clearAllScans()
        }
    }
}
