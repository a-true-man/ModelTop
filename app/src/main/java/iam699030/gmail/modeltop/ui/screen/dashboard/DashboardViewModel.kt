package iam699030.gmail.modeltop.ui.screen.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import iam699030.gmail.modeltop.data.model.DependencyStatus
import iam699030.gmail.modeltop.data.model.DeviceInfo
import iam699030.gmail.modeltop.data.repository.AppRepository
import iam699030.gmail.modeltop.root.DependencyInstaller
import iam699030.gmail.modeltop.root.InstallPhase
import iam699030.gmail.modeltop.root.RootManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val isLoading: Boolean = true,
    val deviceInfo: DeviceInfo? = null,
    val depStatus: DependencyStatus? = null,
    val geminiApiKey: String = "",
    val apiKeySaved: Boolean = false,
    val errorMessage: String? = null
)

class DashboardViewModel(
    private val rootManager: RootManager,
    private val appRepository: AppRepository,
    private val dependencyInstaller: DependencyInstaller
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState = _uiState.asStateFlow()

    val geminiApiKeyFlow = rootManager.geminiApiKeyFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** Mirrors the installer's phase so the UI can react without holding a reference to it. */
    val installPhase: StateFlow<InstallPhase> = dependencyInstaller.phase

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val deps   = rootManager.checkDependencies()
                val device = appRepository.getDeviceInfo()
                val apiKey = rootManager.getGeminiApiKey()
                _uiState.value = DashboardUiState(
                    isLoading    = false,
                    deviceInfo   = device,
                    depStatus    = deps,
                    geminiApiKey = apiKey
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading    = false,
                    errorMessage = e.message
                )
            }
        }
    }

    /** Kicks off the background LSPosed download + flash pipeline. */
    fun installLSPosed() {
        val rootVariant = _uiState.value.depStatus?.rootVariant
        viewModelScope.launch { dependencyInstaller.install(rootVariant) }
    }

    /** Issues a root reboot after a successful flash. */
    fun rebootDevice() {
        viewModelScope.launch { dependencyInstaller.reboot() }
    }

    /** Resets installer state to Idle so the user can retry after a failure. */
    fun resetInstaller() { dependencyInstaller.reset() }

    fun saveGeminiApiKey(key: String) {
        viewModelScope.launch {
            rootManager.saveGeminiApiKey(key)
            _uiState.value = _uiState.value.copy(geminiApiKey = key, apiKeySaved = true)
        }
    }

    fun clearApiKeySavedFlag() {
        _uiState.value = _uiState.value.copy(apiKeySaved = false)
    }

    class Factory(
        private val rootManager: RootManager,
        private val appRepository: AppRepository,
        private val dependencyInstaller: DependencyInstaller
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>) =
            DashboardViewModel(rootManager, appRepository, dependencyInstaller) as T
    }
}
