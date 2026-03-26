package iam699030.gmail.modeltop

import android.app.Application
import iam699030.gmail.modeltop.data.repository.AppRepository
import iam699030.gmail.modeltop.data.repository.PatchRepository
import iam699030.gmail.modeltop.data.repository.StoreRepository
import iam699030.gmail.modeltop.root.AssetExtractor
import iam699030.gmail.modeltop.root.DependencyInstaller
import iam699030.gmail.modeltop.root.RescueZipGenerator
import iam699030.gmail.modeltop.root.RootManager
import iam699030.gmail.modeltop.root.RroCompiler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Application-scoped dependency container (manual DI, no Hilt).
 * All repositories and root-facing utilities are singletons here.
 */
class ModelTopApp : Application() {

    lateinit var rootManager:          RootManager           private set
    lateinit var appRepository:        AppRepository         private set
    lateinit var patchRepository:      PatchRepository       private set
    lateinit var storeRepository:      StoreRepository       private set
    lateinit var rroCompiler:          RroCompiler           private set
    lateinit var rescueZipGenerator:   RescueZipGenerator    private set
    lateinit var dependencyInstaller:  DependencyInstaller   private set

    private val _rootStatus = MutableStateFlow(false)
    val rootStatus: StateFlow<Boolean> = _rootStatus.asStateFlow()

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()

        rootManager           = RootManager(this).also { it.init() }
        appRepository         = AppRepository(this)
        patchRepository       = PatchRepository(this)
        storeRepository       = StoreRepository()
        rroCompiler           = RroCompiler(this)
        rescueZipGenerator    = RescueZipGenerator(this)
        dependencyInstaller   = DependencyInstaller(this)

        appScope.launch {
            _rootStatus.value = rootManager.checkDependencies().hasRoot
        }

        // Extract bundled aapt2 binary to filesDir so it is ready before any
        // compile or resource-dump operation is triggered by the user.
        appScope.launch {
            AssetExtractor.resolveAapt2(this@ModelTopApp)
        }
    }
}
