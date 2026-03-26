package iam699030.gmail.modeltop.ui.screen.store

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import iam699030.gmail.modeltop.data.model.InstalledApp
import iam699030.gmail.modeltop.data.model.StorePatch
import iam699030.gmail.modeltop.data.repository.AppRepository
import iam699030.gmail.modeltop.data.repository.PatchRepository
import iam699030.gmail.modeltop.data.repository.StoreRepository
import iam699030.gmail.modeltop.root.RootManager
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class StoreFilter { ALL, INSTALLED_ONLY }

data class StoreUiState(
    val isLoading: Boolean = true,
    val patches: List<StorePatch> = emptyList(),
    val installedPackages: Set<String> = emptySet(),
    val filter: StoreFilter = StoreFilter.ALL,
    val searchQuery: String = "",
    val selectedPatch: StorePatch? = null,
    val isDownloading: Boolean = false,
    val snackMessage: String? = null,
    val errorMessage: String? = null
)

class StoreViewModel(
    private val storeRepository: StoreRepository,
    private val patchRepository: PatchRepository,
    private val appRepository: AppRepository,
    private val rootManager: RootManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(StoreUiState())
    val uiState = _uiState.asStateFlow()

    val visiblePatches: StateFlow<List<StorePatch>> = _uiState.map { state ->
        var list = state.patches
        val q = state.searchQuery.trim().lowercase()
        if (q.isNotBlank()) {
            list = list.filter {
                it.name.lowercase().contains(q) ||
                it.developer.lowercase().contains(q) ||
                it.targetPackage.lowercase().contains(q) ||
                it.description.lowercase().contains(q)
            }
        }
        if (state.filter == StoreFilter.INSTALLED_ONLY) {
            list = list.filter { state.installedPackages.contains(it.targetPackage) }
        }
        list
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init { load() }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            // Fetch installed packages for filtering
            val installed = appRepository.getInstalledApps()
                .map { it.packageName }.toSet()

            storeRepository.fetchIndex()
                .onSuccess { index ->
                    val allPatches = index.values.flatten()
                    _uiState.update {
                        it.copy(
                            isLoading        = false,
                            patches          = allPatches,
                            installedPackages = installed
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = "Failed to load store: ${e.message}")
                    }
                }
        }
    }

    fun setFilter(filter: StoreFilter)   = _uiState.update { it.copy(filter = filter) }
    fun setSearch(q: String)             = _uiState.update { it.copy(searchQuery = q) }
    fun selectPatch(patch: StorePatch?)  = _uiState.update { it.copy(selectedPatch = patch) }
    fun clearSnack()                     = _uiState.update { it.copy(snackMessage = null) }

    fun downloadAndInstall(patch: StorePatch) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDownloading = true) }
            storeRepository.downloadPatch(patch.downloadUrl)
                .onSuccess { json ->
                    val success = patchRepository.importFromJson(json)
                    if (success) {
                        // Sync to module dir if it's an LSPosed patch
                        rootManager.syncPatchToModule(patch.targetPackage, json)
                        _uiState.update { it.copy(isDownloading = false, snackMessage = "\"${patch.name}\" installed") }
                    } else {
                        _uiState.update { it.copy(isDownloading = false, snackMessage = "Failed to parse patch file") }
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isDownloading = false, snackMessage = "Download failed: ${e.message}") }
                }
        }
    }

    class Factory(
        private val storeRepository: StoreRepository,
        private val patchRepository: PatchRepository,
        private val appRepository: AppRepository,
        private val rootManager: RootManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>) =
            StoreViewModel(storeRepository, patchRepository, appRepository, rootManager) as T
    }
}
