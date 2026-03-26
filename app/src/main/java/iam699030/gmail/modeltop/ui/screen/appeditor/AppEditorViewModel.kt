package iam699030.gmail.modeltop.ui.screen.appeditor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import iam699030.gmail.modeltop.data.model.ApkResourceRef
import iam699030.gmail.modeltop.data.model.*
import iam699030.gmail.modeltop.data.repository.AppListFilter
import iam699030.gmail.modeltop.data.repository.AppRepository
import iam699030.gmail.modeltop.data.repository.PatchRepository
import iam699030.gmail.modeltop.data.repository.StoreRepository
import iam699030.gmail.modeltop.root.RootManager
import iam699030.gmail.modeltop.root.RroCompiler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Types shown as main tabs (order must match [RroEditorSheet] tab row). */
val RroEditorMainTabTypes: List<String> = listOf("string", "color", "bool", "integer", "dimen", "visibility")

private val RRO_SUPPORTED_IN_EDITOR = RroEditorMainTabTypes.toSet()

private fun placeholderOriginalForType(type: String): String = when (type.lowercase()) {
    "bool" -> "false"
    "string" -> ""
    "integer" -> "0"
    "color" -> "#FFFFFFFF"
    "dimen" -> "0dp"
    "visibility" -> "visible"
    else -> ""
}

/**
 * Builds [RroResourceItem] rows from aapt2 dump data, saved patch overrides, and in-session edits.
 *
 * For **string** resources, items are created per locale using [localeStrings].
 * Every locale in [localeStrings] becomes a separate set of rows (identified by
 * `localeQualifier`). The "default" locale always has `localeQualifier = null`.
 *
 * For all other resource types only the default configuration is used.
 */
private fun computeRroResourceItems(
    grouped: Map<String, List<ApkResourceRef>>,
    patchEntries: List<RroEntry>,
    currentItems: List<RroResourceItem>,
    localeStrings: Map<String, Map<String, String>>   // locale → (name → value)
): List<RroResourceItem> {
    val userOverride = currentItems.filter { it.isModified }.associate { it.id to it.modifiedValue!! }
    val patchByKey  = patchEntries.associate { "${it.resourceType.lowercase()}/${it.resourceName}" to it.value }
    val result      = mutableListOf<RroResourceItem>()
    val seen        = HashSet<String>()   // dedup by id

    fun add(item: RroResourceItem) {
        if (seen.add(item.id)) result.add(item)
    }

    // ── 1. Non-string types (default config only) ─────────────────────────────
    for ((typeKey, refs) in grouped.toSortedMap()) {
        val t = typeKey.lowercase()
        if (t !in RRO_SUPPORTED_IN_EDITOR || t == "string") continue
        for (ref in refs) {
            val id   = "$t/${ref.name}#default"
            val orig = ref.defaultValue?.takeIf { it.isNotBlank() } ?: placeholderOriginalForType(t)
            val pKey = "$t/${ref.name}"
            add(RroResourceItem(
                id = id, type = t, resourceName = ref.name, localeQualifier = null,
                originalValue  = orig,
                modifiedValue  = userOverride[id] ?: patchByKey[pKey]?.takeIf { it != orig }
            ))
        }
    }

    // ── 2. String resources – one item per (name × locale) ────────────────────
    // Collect all string names from: APK dump, locale strings, and patch entries
    val defaultRefMap = grouped["string"].orEmpty().associate { it.name to (it.defaultValue ?: "") }
    val allStringNames = (
        defaultRefMap.keys +
        localeStrings.values.flatMap { it.keys } +
        patchEntries.filter { it.resourceType.lowercase() == "string" }.map { it.resourceName }
    ).toSortedSet()

    // Determine which locales to populate: always include "default", then sorted others
    val allLocales = (localeStrings.keys + setOf("default"))
        .let { s -> listOf("default") + (s - "default").sorted() }

    for (locale in allLocales) {
        val localeValues = localeStrings[locale] ?: emptyMap()
        val locQ = if (locale == "default") null else locale

        for (name in allStringNames) {
            val id   = if (locQ == null) "string/$name#default" else "string/$name#$locale"
            // originalValue: locale-specific value → default APK value → empty
            val orig = localeValues[name]
                ?: if (locQ == null) defaultRefMap[name] ?: patchByKey["string/$name"] ?: ""
                   else defaultRefMap[name] ?: ""
            val patchMod = if (locQ == null) patchByKey["string/$name"] else null
            add(RroResourceItem(
                id = id, type = "string", resourceName = name, localeQualifier = locQ,
                originalValue  = orig,
                modifiedValue  = userOverride[id] ?: patchMod?.takeIf { it != orig }
            ))
        }
    }

    // ── 3. Patch entries for non-string types not found in dump ──────────────
    for (e in patchEntries) {
        val t = e.resourceType.lowercase()
        if (t !in RRO_SUPPORTED_IN_EDITOR || t == "string") continue
        val id = "$t/${e.resourceName}#default"
        add(RroResourceItem(id = id, type = t, resourceName = e.resourceName, localeQualifier = null,
            originalValue = e.value, modifiedValue = userOverride[id]))
    }

    // ── 4. Any remaining items from the current session (manually added etc.) ─
    for (item in currentItems) add(item)

    return result
}

/** Derives the sorted locale list from a [stringLocales] map, always placing "default" first. */
private fun derivedLocales(stringLocales: Map<String, Map<String, String>>): List<String> =
    listOf("default") + (stringLocales.keys - "default").sorted()

data class AppEditorUiState(
    val isLoadingApps: Boolean = true,
    val apps: List<InstalledApp> = emptyList(),
    val appListFilter: AppListFilter = AppListFilter.USER_ONLY,
    val searchQuery: String = "",
    val selectedApp: InstalledApp? = null,
    val showActionSheet: Boolean = false,
    val currentAction: AppAction? = null,
    // RRO (MT-style resource list; built from APK dump + patch baseline + user edits)
    val rroResourceItems: List<RroResourceItem> = emptyList(),
    /** RRO entries loaded from the last patch for this package (merged on APK scan). */
    val rroPatchBaselineEntries: List<RroEntry> = emptyList(),
    val rroEditorMainTab: Int = 0,
    val rroStringLocales: List<String> = listOf("default"),
    val rroSelectedStringLocale: String = "default",
    val rroEditorSearch: String = "",
    val rroShowModifiedOnly: Boolean = false,
    /** All string locale values discovered in the last APK scan (locale → name → value). */
    val rroStringLocaleValues: Map<String, Map<String, String>> = mapOf("default" to emptyMap()),
    /** Last Gemini translation result for the RRO bottom sheet (consumed by UI). */
    val rroGeminiTranslation: String? = null,
    /** AI translate failure for RRO sheet (codes like GEMINI_NO_KEY; not cleared by global snack). */
    val rroTranslateError: String? = null,
    /** Resources discovered in the target APK (by type), for RRO reference UI (aapt2 + root). */
    val rroAppResourcesByType: Map<String, List<ApkResourceRef>> = emptyMap(),
    val rroAppResourcesLoading: Boolean = false,
    val rroAppResourcesError: String? = null,
    // LSPosed
    val hooks: List<LsposedHook> = emptyList(),
    // Compilation
    val isCompiling: Boolean = false,
    val compileSuccess: Boolean? = null,
    val compilError: String? = null,
    // Gemini
    val geminiLoading: Boolean = false,
    val geminiResult: String? = null,
    val snackMessage: String? = null
)

enum class AppAction { EDIT_RRO, EDIT_LSPOSED_SIMPLE, EDIT_LSPOSED_ADVANCED, SEARCH_STORE }

class AppEditorViewModel(
    private val appRepository: AppRepository,
    private val patchRepository: PatchRepository,
    private val storeRepository: StoreRepository,
    private val rootManager: RootManager,
    private val rroCompiler: RroCompiler
) : ViewModel() {

    private val gson = Gson()
    private val _uiState = MutableStateFlow(AppEditorUiState())
    val uiState = _uiState.asStateFlow()

    /** Apps filtered by [AppListFilter] and the search query. */
    val filteredApps: StateFlow<List<InstalledApp>> = _uiState
        .map { state ->
            val q = state.searchQuery.trim().lowercase()
            if (q.isBlank()) state.apps
            else state.apps.filter {
                it.appName.lowercase().contains(q) ||
                    it.packageName.lowercase().contains(q)
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init { loadApps() }

    fun loadApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = appRepository.getInstalledApps(_uiState.value.appListFilter)
            _uiState.update { it.copy(isLoadingApps = false, apps = apps) }
        }
    }

    fun setAppListFilter(filter: AppListFilter) {
        _uiState.update { it.copy(appListFilter = filter) }
        loadApps()   // reload with the new filter
    }

    fun setSearch(q: String) = _uiState.update { it.copy(searchQuery = q) }

    fun selectApp(app: InstalledApp) {
        _uiState.update {
            it.copy(
                selectedApp = app,
                showActionSheet = true,
                rroResourceItems = emptyList(),
                rroPatchBaselineEntries = emptyList(),
                rroStringLocales = listOf("default"),
                rroSelectedStringLocale = "default",
                rroEditorMainTab = 0,
                rroAppResourcesByType = emptyMap(),
                rroAppResourcesLoading = false,
                rroAppResourcesError = null,
                rroStringLocaleValues = mapOf("default" to emptyMap()),
                hooks = emptyList()
            )
        }
        loadExistingPatches(app.packageName)
    }

    fun dismissActionSheet() = _uiState.update {
        it.copy(
            showActionSheet = false,
            currentAction = null,
            rroAppResourcesByType = emptyMap(),
            rroAppResourcesLoading = false,
            rroAppResourcesError = null,
            rroPatchBaselineEntries = emptyList(),
            rroResourceItems = emptyList(),
            rroStringLocaleValues = mapOf("default" to emptyMap()),
            rroStringLocales = listOf("default"),
            rroSelectedStringLocale = "default"
        )
    }

    fun setAction(action: AppAction) = _uiState.update { it.copy(currentAction = action, showActionSheet = false) }

    // ── RRO ────────────────────────────────────────────────────────────────────

    fun setRroEditorMainTab(index: Int) =
        _uiState.update {
            it.copy(rroEditorMainTab = index.coerceIn(0, RroEditorMainTabTypes.lastIndex))
        }

    fun setRroSelectedStringLocale(locale: String) =
        _uiState.update { it.copy(rroSelectedStringLocale = locale) }

    fun setRroEditorSearch(q: String) = _uiState.update { it.copy(rroEditorSearch = q) }

    fun setRroShowModifiedOnly(show: Boolean) = _uiState.update { it.copy(rroShowModifiedOnly = show) }

    fun addStringLocale(rawCode: String) {
        val code = rawCode.trim().lowercase().replace('_', '-')
        if (code.isBlank() || code == "default") return
        _uiState.update { s ->
            if (code in s.rroStringLocales) return@update s.copy(rroSelectedStringLocale = code)
            // Inject the new locale into the locale-value map (empty strings, default fallback)
            val newLocaleStrings = s.rroStringLocaleValues.toMutableMap()
            if (!newLocaleStrings.containsKey(code)) newLocaleStrings[code] = emptyMap()
            val newLocales = derivedLocales(newLocaleStrings)
            val s2 = s.copy(
                rroStringLocaleValues   = newLocaleStrings,
                rroStringLocales        = newLocales,
                rroSelectedStringLocale = code
            )
            s2.copy(rroResourceItems = computeRroResourceItems(
                grouped       = s2.rroAppResourcesByType,
                patchEntries  = s2.rroPatchBaselineEntries,
                currentItems  = s.rroResourceItems,
                localeStrings = newLocaleStrings
            ))
        }
    }

    fun addRroResourceItem(item: RroResourceItem) =
        _uiState.update { s -> s.copy(rroResourceItems = s.rroResourceItems + item) }

    fun updateRroResourceItem(id: String, newText: String) {
        _uiState.update { s ->
            val list = s.rroResourceItems.map { item ->
                if (item.id != id) item
                else {
                    val mod = if (newText == item.originalValue) null else newText
                    item.copy(modifiedValue = mod)
                }
            }
            s.copy(rroResourceItems = list)
        }
    }

    fun revertRroResourceItem(id: String) {
        _uiState.update { s ->
            s.copy(rroResourceItems = s.rroResourceItems.map { if (it.id == id) it.copy(modifiedValue = null) else it })
        }
    }

    fun clearRroGeminiTranslation() = _uiState.update { it.copy(rroGeminiTranslation = null) }

    fun clearRroTranslateError() = _uiState.update { it.copy(rroTranslateError = null) }

    fun requestRroAiTranslation(sourceText: String, targetLocaleDescription: String) {
        val prompt =
            "Translate the following Android string resource VALUE for locale \"$targetLocaleDescription\". " +
                "Reply with ONLY the translated text, no quotes or explanation:\n\n$sourceText"
        viewModelScope.launch {
            _uiState.update {
                it.copy(geminiLoading = true, rroGeminiTranslation = null, rroTranslateError = null)
            }
            runCatching { generateGeminiText(prompt) }.fold(
                onSuccess = { text ->
                    _uiState.update { it.copy(geminiLoading = false, rroGeminiTranslation = text) }
                },
                onFailure = { e ->
                    val msg = when {
                        e.message == "GEMINI_NO_KEY" -> "GEMINI_NO_KEY"
                        e.message?.startsWith("GEMINI_HTTP") == true -> e.message
                        else -> "GEMINI_FAIL:${e.message}"
                    }
                    _uiState.update { it.copy(geminiLoading = false, rroTranslateError = msg) }
                }
            )
        }
    }

    /** Loads public resources from the selected app APK (default + locale strings). */
    fun loadRroAppResources(packageName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(rroAppResourcesLoading = true, rroAppResourcesError = null) }
            appRepository.dumpApkResources(packageName).fold(
                onSuccess = { dump ->
                    val locales = derivedLocales(dump.stringLocales)
                    _uiState.update { s ->
                        val selectedLocale = if (s.rroSelectedStringLocale in locales)
                            s.rroSelectedStringLocale else "default"
                        val s2 = s.copy(
                            rroAppResourcesByType  = dump.grouped,
                            rroAppResourcesLoading = false,
                            rroAppResourcesError   = null,
                            rroStringLocaleValues  = dump.stringLocales,
                            rroStringLocales       = locales,
                            rroSelectedStringLocale = selectedLocale
                        )
                        s2.copy(rroResourceItems = computeRroResourceItems(
                            grouped       = dump.grouped,
                            patchEntries  = s2.rroPatchBaselineEntries,
                            currentItems  = s.rroResourceItems,
                            localeStrings = dump.stringLocales
                        ))
                    }
                },
                onFailure = { e ->
                    _uiState.update { s ->
                        val s2 = s.copy(
                            rroAppResourcesByType  = emptyMap(),
                            rroAppResourcesLoading = false,
                            rroAppResourcesError   = e.message ?: "DUMP_FAIL"
                        )
                        s2.copy(rroResourceItems = computeRroResourceItems(
                            grouped       = emptyMap(),
                            patchEntries  = s2.rroPatchBaselineEntries,
                            currentItems  = s.rroResourceItems,
                            localeStrings = s2.rroStringLocaleValues
                        ))
                    }
                }
            )
        }
    }

    // ── LSPosed ────────────────────────────────────────────────────────────────

    fun addHook(hook: LsposedHook) =
        _uiState.update { it.copy(hooks = it.hooks + hook) }

    fun removeHook(index: Int) =
        _uiState.update { it.copy(hooks = it.hooks.toMutableList().also { l -> l.removeAt(index) }) }

    // ── Gemini AI Translation ──────────────────────────────────────────────────

    fun askGemini(prompt: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(geminiLoading = true, geminiResult = null) }
            runCatching { generateGeminiText(prompt) }.fold(
                onSuccess = { text -> _uiState.update { it.copy(geminiLoading = false, geminiResult = text) } },
                onFailure = { e ->
                    val msg = when {
                        e.message == "GEMINI_NO_KEY" -> "GEMINI_NO_KEY"
                        e.message?.startsWith("GEMINI_HTTP") == true -> e.message
                        else -> "GEMINI_FAIL:${e.message}"
                    }
                    _uiState.update { it.copy(geminiLoading = false, snackMessage = msg) }
                }
            )
        }
    }

    fun clearGeminiResult() = _uiState.update { it.copy(geminiResult = null) }

    // ── Save / Apply ───────────────────────────────────────────────────────────

    fun saveDraft(name: String, description: String, authorName: String) {
        val app = _uiState.value.selectedApp ?: return
        val state = _uiState.value
        val (type, contentJson) = buildPatchContent(state) ?: return
        viewModelScope.launch {
            patchRepository.save(Patch(
                name              = name,
                targetPackage     = app.packageName,
                targetVersionCode = app.versionCode,
                targetVersionName = app.versionName,
                type              = type,
                contentJson       = contentJson,
                authorName        = authorName,
                description       = description,
                isDraft           = true
            ))
            _uiState.update { it.copy(snackMessage = "DRAFT_SAVED") }
        }
    }

    fun applyPatch(name: String, description: String, authorName: String) {
        val app = _uiState.value.selectedApp ?: return
        val state = _uiState.value
        val (type, contentJson) = buildPatchContent(state) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isCompiling = true) }
            val patch = Patch(
                name              = name,
                targetPackage     = app.packageName,
                targetVersionCode = app.versionCode,
                targetVersionName = app.versionName,
                type              = type,
                contentJson       = contentJson,
                authorName        = authorName,
                description       = description,
                isDraft           = false
            )
            patchRepository.save(patch)
            when (type) {
                PatchType.RRO -> {
                    val entries: List<RroEntry> = gson.fromJson(
                        contentJson, object : TypeToken<List<RroEntry>>() {}.type
                    )
                    val result = rroCompiler.compile(app.packageName, name, entries)
                    _uiState.update {
                        if (result.success)
                            it.copy(isCompiling = false, compileSuccess = true, snackMessage = "RRO_APPLIED")
                        else
                            it.copy(isCompiling = false, compileSuccess = false, compilError = result.error)
                    }
                }
                PatchType.LSPOSED -> {
                    rootManager.syncPatchToModule(app.packageName, contentJson)
                    _uiState.update { it.copy(isCompiling = false, compileSuccess = true, snackMessage = "LSPOSED_SYNCED") }
                }
            }
        }
    }

    fun clearSnack() = _uiState.update { it.copy(snackMessage = null, compileSuccess = null, compilError = null) }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private fun loadExistingPatches(packageName: String) {
        viewModelScope.launch {
            val patches = patchRepository.getPatchesForPackage(packageName)
            if (patches.isNotEmpty()) {
                val latest = patches.first()
                when (latest.type) {
                    PatchType.RRO -> {
                        val entries: List<RroEntry> = runCatching<List<RroEntry>> {
                            gson.fromJson(latest.contentJson, object : TypeToken<List<RroEntry>>() {}.type)
                        }.getOrDefault(emptyList())
                        _uiState.update { s ->
                            val s2 = s.copy(rroPatchBaselineEntries = entries)
                            s2.copy(rroResourceItems = computeRroResourceItems(
                                grouped       = s2.rroAppResourcesByType,
                                patchEntries  = entries,
                                currentItems  = s.rroResourceItems,
                                localeStrings = s2.rroStringLocaleValues
                            ))
                        }
                    }
                    PatchType.LSPOSED -> {
                        val hooks: List<LsposedHook> = runCatching<List<LsposedHook>> {
                            gson.fromJson(latest.contentJson, object : TypeToken<List<LsposedHook>>() {}.type)
                        }.getOrDefault(emptyList())
                        _uiState.update { it.copy(hooks = hooks) }
                    }
                }
            }
        }
    }

    private fun buildPatchContent(state: AppEditorUiState): Pair<PatchType, String>? = when (state.currentAction) {
        AppAction.EDIT_RRO -> {
            val entries = state.rroResourceItems.mapNotNull { it.toRroEntryOrNull() }
            Pair(PatchType.RRO, gson.toJson(entries))
        }
        AppAction.EDIT_LSPOSED_SIMPLE,
        AppAction.EDIT_LSPOSED_ADVANCED -> Pair(PatchType.LSPOSED, gson.toJson(state.hooks))
        else -> null
    }

    private suspend fun generateGeminiText(prompt: String): String = withContext(Dispatchers.IO) {
        val apiKey = rootManager.getGeminiApiKey()
        if (apiKey.isBlank()) error("GEMINI_NO_KEY")
        val client = OkHttpClient()
        val body = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply { put("text", prompt) })
                    })
                })
            })
        }.toString()
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-pro:generateContent?key=$apiKey")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) error("GEMINI_HTTP:${response.code}")
        val json = JSONObject(response.body?.string() ?: "{}")
        json
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            .takeUnless { it.isNullOrBlank() }
            ?: "No response"
    }

    class Factory(
        private val appRepository: AppRepository,
        private val patchRepository: PatchRepository,
        private val storeRepository: StoreRepository,
        private val rootManager: RootManager,
        private val rroCompiler: RroCompiler
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>) =
            AppEditorViewModel(appRepository, patchRepository, storeRepository, rootManager, rroCompiler) as T
    }
}
