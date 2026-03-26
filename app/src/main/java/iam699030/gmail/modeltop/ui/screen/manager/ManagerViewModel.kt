package iam699030.gmail.modeltop.ui.screen.manager

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import iam699030.gmail.modeltop.data.model.Patch
import iam699030.gmail.modeltop.data.model.PatchStatus
import iam699030.gmail.modeltop.data.repository.AppRepository
import iam699030.gmail.modeltop.data.repository.PatchRepository
import iam699030.gmail.modeltop.root.RescueZipGenerator
import iam699030.gmail.modeltop.root.RootManager
import iam699030.gmail.modeltop.root.RroCompiler
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class ManagerUiState(
    val patches: List<Patch> = emptyList(),
    val isLoading: Boolean = true,
    val isGeneratingZip: Boolean = false,
    val rescueZipPath: String? = null,
    val snackMessage: String? = null,
    val versionMismatchCount: Int = 0
)

class ManagerViewModel(
    private val patchRepository: PatchRepository,
    private val appRepository: AppRepository,
    private val rootManager: RootManager,
    private val rroCompiler: RroCompiler,
    private val rescueZipGenerator: RescueZipGenerator
) : ViewModel() {

    private val _uiState = MutableStateFlow(ManagerUiState())
    val uiState = _uiState.asStateFlow()

    init {
        observePatches()
        runVersionGuard()
    }

    private fun observePatches() {
        viewModelScope.launch {
            patchRepository.patches.collect { patches ->
                _uiState.update {
                    it.copy(
                        patches = patches,
                        isLoading = false,
                        versionMismatchCount = patches.count { p -> p.status == PatchStatus.VERSION_MISMATCH }
                    )
                }
            }
        }
        viewModelScope.launch {
            patchRepository.loadAll()
        }
    }

    private fun runVersionGuard() {
        viewModelScope.launch {
            val versionMap = appRepository.getVersionMap()
            patchRepository.runVersionGuard(versionMap)
        }
    }

    fun togglePatch(patch: Patch) {
        viewModelScope.launch {
            val newStatus = when (patch.status) {
                PatchStatus.ACTIVE           -> PatchStatus.DISABLED
                PatchStatus.DISABLED         -> PatchStatus.ACTIVE
                PatchStatus.VERSION_MISMATCH -> PatchStatus.ACTIVE  // force-enable despite mismatch
            }
            val isNowActive = newStatus == PatchStatus.ACTIVE

            patchRepository.setStatus(patch.id, newStatus)

            when (patch.type) {
                iam699030.gmail.modeltop.data.model.PatchType.RRO -> {
                    // Toggle the OverlayManager entry directly via shell
                    val safeName   = patch.name.replace(Regex("[^A-Za-z0-9]"), "_").lowercase()
                    val overlayPkg = "iam699030.gmail.modeltop.overlay.$safeName"
                    if (isNowActive) {
                        // Re-enable: the overlay APK should still be installed; just re-enable it
                        iam699030.gmail.modeltop.root.RootShell.execSilent(
                            "cmd overlay enable --user current $overlayPkg"
                        )
                    } else {
                        rroCompiler.disable(overlayPkg)
                    }
                }
                iam699030.gmail.modeltop.data.model.PatchType.LSPOSED -> {
                    // Flip the 'active' flag in SharedPreferences so the module
                    // respects it on the next process start for the target package.
                    rootManager.setPatchActive(patch.targetPackage, isNowActive)
                }
            }

            _uiState.update {
                it.copy(snackMessage = if (isNowActive) "Patch enabled" else "Patch disabled")
            }
        }
    }

    fun deletePatch(patch: Patch) {
        viewModelScope.launch {
            // Disable overlay if RRO
            if (patch.type == iam699030.gmail.modeltop.data.model.PatchType.RRO) {
                val safeName = patch.name.replace(Regex("[^A-Za-z0-9]"), "_").lowercase()
                rroCompiler.uninstall("iam699030.gmail.modeltop.overlay.$safeName")
            }
            // Remove LSPosed patch from module dir
            rootManager.removePatchFromModule(patch.targetPackage)
            patchRepository.delete(patch.id)
            _uiState.update { it.copy(snackMessage = "\"${patch.name}\" deleted") }
        }
    }

    fun exportPatch(patch: Patch, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val json = patchRepository.exportAsJson(patch.id)
            if (json != null) onResult(json)
            else _uiState.update { it.copy(snackMessage = "Export failed") }
        }
    }

    fun generateRescueZip() {
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingZip = true) }
            val packages = _uiState.value.patches.map { it.targetPackage }.distinct()
            val result = rescueZipGenerator.generate(packages)
            _uiState.update {
                it.copy(
                    isGeneratingZip = false,
                    rescueZipPath   = result.zipPath,
                    snackMessage    = if (result.success)
                        "Rescue ZIP saved to ${result.zipPath}"
                    else
                        "Failed: ${result.error}"
                )
            }
        }
    }

    fun clearSnack() = _uiState.update { it.copy(snackMessage = null) }

    class Factory(
        private val patchRepository: PatchRepository,
        private val appRepository: AppRepository,
        private val rootManager: RootManager,
        private val rroCompiler: RroCompiler,
        private val rescueZipGenerator: RescueZipGenerator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>) =
            ManagerViewModel(patchRepository, appRepository, rootManager, rroCompiler, rescueZipGenerator) as T
    }
}
