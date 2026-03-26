package iam699030.gmail.modeltop

import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Temporary diagnostic logger for the RRO resource-scan pipeline.
 * Logs to Logcat (tag = "ModelTopDebug") AND posts NDJSON to the debug-session HTTP endpoint.
 *
 * REMOVE THIS FILE once the debug session is closed.
 *
 * HTTP endpoint requires ADB reverse tunnel when running on a real device:
 *   adb reverse tcp:7295 tcp:7295
 */
object DebugLogger {

    private const val TAG = "ModelTopDebug"
    private const val ENDPOINT =
        "http://127.0.0.1:7295/ingest/e3ce33a4-39c8-465a-858a-8ff142829b41"
    private const val SESSION = "3f0471"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    fun log(
        location: String,
        message: String,
        data: Map<String, Any?> = emptyMap(),
        hyp: String = "",
        runId: String = "run1"
    ) {
        val dataStr = data.entries.joinToString(" | ") { "${it.key}=${it.value}" }
        Log.d(TAG, "[H:$hyp] $location — $message — $dataStr")

        Thread {
            runCatching {
                val ts = System.currentTimeMillis()
                val id = "log_${ts}_${(Math.random() * 9999).toInt()}"
                val dataJson = data.entries.joinToString(",") { (k, v) ->
                    val safe = v.toString()
                        .replace("\\", "\\\\")
                        .replace("\"", "\\\"")
                        .replace("\n", "\\n")
                        .take(500)
                    "\"$k\":\"$safe\""
                }
                val body = """{"sessionId":"$SESSION","id":"$id","timestamp":$ts,"location":"$location","message":"$message","data":{$dataJson},"runId":"$runId","hypothesisId":"$hyp"}"""
                val req = Request.Builder()
                    .url(ENDPOINT)
                    .addHeader("X-Debug-Session-Id", SESSION)
                    .post(body.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().close()
            }
        }.start()
    }
}
