package iam699030.gmail.modeltop.root

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

// ── Install lifecycle ─────────────────────────────────────────────────────────

sealed class InstallPhase {
    object Idle : InstallPhase()
    data class Downloading(val progress: Float) : InstallPhase()
    data class Flashing(val rootVariant: String) : InstallPhase()
    object Success : InstallPhase()
    data class Failure(val message: String) : InstallPhase()
}

// ── Installer ─────────────────────────────────────────────────────────────────

/**
 * Downloads the LSPosed Zygisk release ZIP and flashes it via the detected root manager.
 *
 * State machine: Idle → Downloading(0..1) → Flashing(variant) → Success | Failure(msg)
 *
 * The instance is application-scoped so install progress survives navigation.
 */
class DependencyInstaller(private val context: Context) {

    companion object {
        private const val LSPOSED_URL =
            "https://github.com/LSPosed/LSPosed/releases/download/v1.9.2/LSPosed-v1.9.2-7024-zygisk-release.zip"
        private const val LSPOSED_ZIP = "LSPosed-v1.9.2-7024-zygisk-release.zip"
    }

    private val _phase = MutableStateFlow<InstallPhase>(InstallPhase.Idle)
    val phase: StateFlow<InstallPhase> = _phase

    /**
     * Downloads and flashes LSPosed. Safe to call from any coroutine scope;
     * all blocking I/O is dispatched to [Dispatchers.IO] internally.
     */
    suspend fun install(rootVariant: String?) = withContext(Dispatchers.IO) {
        try {
            val zip = downloadZip()
            flashZip(zip, rootVariant)
            _phase.value = InstallPhase.Success
        } catch (e: Exception) {
            _phase.value = InstallPhase.Failure(e.message ?: "Unknown error")
        }
    }

    private suspend fun downloadZip(): File = withContext(Dispatchers.IO) {
        _phase.value = InstallPhase.Downloading(0f)

        val client = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        val response = client.newCall(Request.Builder().url(LSPOSED_URL).build()).execute()
        if (!response.isSuccessful) throw RuntimeException("Download failed: HTTP ${response.code}")

        val body  = response.body ?: throw RuntimeException("Empty response body")
        val total = body.contentLength().takeIf { it > 0 } ?: 1L
        val dest  = File(context.cacheDir, LSPOSED_ZIP)

        body.byteStream().use { input ->
            dest.outputStream().use { output ->
                val buf = ByteArray(8 * 1024)
                var read: Int
                var received = 0L
                while (input.read(buf).also { read = it } != -1) {
                    output.write(buf, 0, read)
                    received += read
                    _phase.value = InstallPhase.Downloading(
                        (received.toFloat() / total).coerceIn(0f, 1f)
                    )
                }
            }
        }
        dest
    }

    private suspend fun flashZip(zip: File, rootVariant: String?) {
        val variant = rootVariant ?: "Magisk"
        _phase.value = InstallPhase.Flashing(variant)

        val cmd = if (rootVariant?.contains("KernelSU", ignoreCase = true) == true) {
            "ksud module install \"${zip.absolutePath}\""
        } else {
            "magisk --install-module \"${zip.absolutePath}\""
        }

        if (!RootShell.execSilent(cmd)) {
            throw RuntimeException("Flash command failed — verify root manager is active and try again.")
        }
    }

    /** Issues a reboot command via root. Tries graceful svc first, falls back to raw reboot. */
    suspend fun reboot() {
        if (!RootShell.execSilent("svc power reboot")) {
            RootShell.execSilent("reboot")
        }
    }

    /** Resets to [InstallPhase.Idle] so the user can retry after a failure. */
    fun reset() { _phase.value = InstallPhase.Idle }
}
