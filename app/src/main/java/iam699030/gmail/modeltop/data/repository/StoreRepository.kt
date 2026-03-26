package iam699030.gmail.modeltop.data.repository

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import iam699030.gmail.modeltop.data.model.StorePatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Fetches patches from a GitHub-hosted index.json.
 * The JSON structure is: { "com.package.name": [ StorePatch, … ], … }
 * O(1) lookup by package name via dictionary key.
 */
class StoreRepository {

    companion object {
        // Replace with the actual raw GitHub URL for your index.json
        private const val INDEX_URL =
            "https://raw.githubusercontent.com/modeltop-store/patches/main/index.json"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    /** Full store index keyed by package name. */
    suspend fun fetchIndex(): Result<Map<String, List<StorePatch>>> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(INDEX_URL).build()
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body?.string() ?: error("Empty response")
            val type = object : TypeToken<Map<String, List<StorePatch>>>() {}.type
            gson.fromJson<Map<String, List<StorePatch>>>(body, type)
        }
    }

    /** Returns only patches for a specific [packageName]. */
    suspend fun fetchForPackage(packageName: String): Result<List<StorePatch>> =
        fetchIndex().map { it[packageName] ?: emptyList() }

    /** Downloads a patch JSON from [downloadUrl] and returns the raw JSON string. */
    suspend fun downloadPatch(downloadUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(downloadUrl).build()
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.string() ?: error("Empty response")
        }
    }
}
