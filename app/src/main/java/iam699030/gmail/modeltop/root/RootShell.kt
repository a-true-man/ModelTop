package iam699030.gmail.modeltop.root

import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Thin wrapper around libsu [Shell] for executing root commands.
 * All methods are suspend functions and must be called from a coroutine.
 */
object RootShell {

    /**
     * Executes one or more root commands and returns stdout lines.
     * Throws [SecurityException] if root is not available.
     */
    suspend fun exec(vararg commands: String): List<String> = withContext(Dispatchers.IO) {
        val result = Shell.cmd(*commands).exec()
        if (!result.isSuccess) {
            val err = result.err.joinToString("\n")
            throw RuntimeException("Shell error: $err")
        }
        result.out
    }

    /**
     * Returns true when root is available AND a shell can be obtained.
     */
    suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        Shell.getShell().isRoot
    }

    /**
     * Executes commands silently; returns true on success.
     */
    suspend fun execSilent(vararg commands: String): Boolean = withContext(Dispatchers.IO) {
        Shell.cmd(*commands).exec().isSuccess
    }

    /**
     * Runs a single shell command string DIRECTLY in the libsu root shell session (no `sh -c`
     * wrapper). This preserves the root shell's SELinux context (e.g. u:r:magisk:s0) and avoids
     * spawning a subshell that might inherit a restricted context.
     *
     * Pipes and redirections in [cmd] work natively because the libsu root shell is itself a sh.
     *
     * Unlike [exec], this method does NOT throw on a non-zero exit code — the caller decides
     * whether partial output is acceptable (e.g. aapt2 may exit non-zero yet produce valid lines).
     *
     * Returns stdout lines (possibly empty on total failure).
     */
    suspend fun execCapture(cmd: String): List<String> = withContext(Dispatchers.IO) {
        Shell.cmd(cmd).exec().out
    }

    /** Like [execCapture] but also returns the exit-success flag for diagnostic purposes. */
    suspend fun execCaptureWithStatus(cmd: String): Pair<Boolean, List<String>> = withContext(Dispatchers.IO) {
        val r = Shell.cmd(cmd).exec()
        r.isSuccess to r.out
    }

    /** Tests if a path exists (file or directory). */
    suspend fun pathExists(path: String): Boolean =
        execSilent("test -e \"$path\"")

    /** Creates a directory with root permission. */
    suspend fun mkdir(path: String): Boolean =
        execSilent("mkdir -p \"$path\"")

    /** Reads a text file as root. */
    suspend fun readFile(path: String): String = withContext(Dispatchers.IO) {
        exec("cat \"$path\"").joinToString("\n")
    }

    /** Writes text to a file as root. */
    suspend fun writeFile(path: String, content: String): Boolean = withContext(Dispatchers.IO) {
        // Write via a heredoc to avoid shell escaping issues
        val escaped = content.replace("'", "'\\''")
        execSilent("printf '%s' '$escaped' > \"$path\"")
    }

    /** Sets file permissions as root (octal mode, e.g. "644"). */
    suspend fun chmod(path: String, mode: String): Boolean =
        execSilent("chmod $mode \"$path\"")
}
