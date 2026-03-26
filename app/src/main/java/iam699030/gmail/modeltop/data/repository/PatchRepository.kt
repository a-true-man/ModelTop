package iam699030.gmail.modeltop.data.repository

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import iam699030.gmail.modeltop.data.model.Patch
import iam699030.gmail.modeltop.data.model.PatchStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Stores patches as JSON files under [context.filesDir]/patches/{packageName}/{id}.json.
 * Uses a MutableStateFlow so the UI reacts to changes without polling.
 */
class PatchRepository(private val context: Context) {

    private val gson = Gson()
    private val root get() = File(context.filesDir, "patches").also { it.mkdirs() }

    private val _patches = MutableStateFlow<List<Patch>>(emptyList())
    val patches: Flow<List<Patch>> = _patches.asStateFlow()

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        val result = mutableListOf<Patch>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "json" }
            .forEach { file ->
                runCatching {
                    gson.fromJson(file.readText(), Patch::class.java)
                }.onSuccess { result.add(it) }
            }
        _patches.value = result.sortedByDescending { it.createdAt }
    }

    suspend fun save(patch: Patch) = withContext(Dispatchers.IO) {
        val dir = File(root, patch.targetPackage).also { it.mkdirs() }
        File(dir, "${patch.id}.json").writeText(gson.toJson(patch))
        loadAll()
    }

    suspend fun delete(patchId: String) = withContext(Dispatchers.IO) {
        root.walkTopDown()
            .filter { it.isFile && it.nameWithoutExtension == patchId }
            .forEach { it.delete() }
        loadAll()
    }

    suspend fun setStatus(patchId: String, status: PatchStatus) {
        val current = _patches.value.find { it.id == patchId } ?: return
        save(current.copy(status = status))
    }

    suspend fun getPatchesForPackage(packageName: String): List<Patch> =
        withContext(Dispatchers.IO) {
            val dir = File(root, packageName)
            if (!dir.exists()) return@withContext emptyList()
            dir.listFiles()
                ?.filter { it.extension == "json" }
                ?.mapNotNull { runCatching { gson.fromJson(it.readText(), Patch::class.java) }.getOrNull() }
                ?: emptyList()
        }

    /** Exports a patch as a shareable JSON string. */
    suspend fun exportAsJson(patchId: String): String? = withContext(Dispatchers.IO) {
        _patches.value.find { it.id == patchId }?.let { gson.toJson(it) }
    }

    /** Imports a patch from a JSON string. Returns false if the JSON is invalid. */
    suspend fun importFromJson(json: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val patch = gson.fromJson(json, Patch::class.java)
            save(patch)
            true
        }.getOrDefault(false)
    }

    /**
     * Checks all patches against the given map of current installed app versions.
     * Marks patches as [PatchStatus.VERSION_MISMATCH] if the target version has changed.
     */
    suspend fun runVersionGuard(currentVersions: Map<String, Long>) = withContext(Dispatchers.IO) {
        _patches.value.forEach { patch ->
            val currentVc = currentVersions[patch.targetPackage] ?: return@forEach
            if (patch.status == PatchStatus.ACTIVE && currentVc != patch.targetVersionCode) {
                save(patch.copy(status = PatchStatus.VERSION_MISMATCH))
            }
        }
    }
}
