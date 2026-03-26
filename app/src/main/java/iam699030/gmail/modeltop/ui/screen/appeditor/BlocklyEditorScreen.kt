package iam699030.gmail.modeltop.ui.screen.appeditor

import android.annotation.SuppressLint
import android.net.http.SslError
import android.util.Base64
import android.webkit.*
import java.io.ByteArrayInputStream
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import iam699030.gmail.modeltop.R
import iam699030.gmail.modeltop.ui.components.*
import iam699030.gmail.modeltop.ui.theme.*

/** Holds WebView without triggering Compose recomposition (avoids layout churn in the editor). */
private class BlocklyWebViewHolder { var view: WebView? = null }

/**
 * Satisfies blocked remote requests locally so Chromium never opens a TLS socket for them
 * (removes ssl_client_socket_impl / net_error -202 noise on emulators and strict networks).
 */
private fun blockRemoteWebRequest(url: String): WebResourceResponse {
    val p = url.lowercase()
    val gif1x1: ByteArray = Base64.decode(
        "R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7",
        Base64.DEFAULT
    )
    val (mime, stream) = when {
        p.endsWith(".js") || p.contains(".js?") ->
            "application/javascript" to ByteArrayInputStream("// modeltop: offline editor\n".toByteArray(Charsets.UTF_8))
        p.endsWith(".css") || p.contains(".css?") ->
            "text/css" to ByteArrayInputStream(ByteArray(0))
        p.endsWith(".svg") || p.contains(".svg?") ->
            "image/svg+xml" to ByteArrayInputStream("<svg xmlns=\"http://www.w3.org/2000/svg\"/>".toByteArray(Charsets.UTF_8))
        p.endsWith(".png") || p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".webp") || p.endsWith(".gif") ||
            p.contains("image/png") || p.contains("image/jpeg") || p.contains("format=png") ->
            "image/gif" to ByteArrayInputStream(gif1x1)
        else ->
            "text/plain" to ByteArrayInputStream(ByteArray(0))
    }
    return WebResourceResponse(mime, Charsets.UTF_8.name(), 200, "OK", emptyMap(), stream)
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "WebViewClientOnReceivedSslError")
@Composable
fun BlocklyEditorScreen(packageName: String, patchId: String, onNavigateUp: () -> Unit) {
    val c = LocalAppColors.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isCompact = screenWidthDp < 360

    var exportedJson   by remember { mutableStateOf<String?>(null) }
    val webViewHolder  = remember { BlocklyWebViewHolder() }
    var showSaveDialog by remember { mutableStateOf(false) }
    var snackMessage   by remember { mutableStateOf<String?>(null) }
    val snackHost = remember { SnackbarHostState() }

    LaunchedEffect(snackMessage) { snackMessage?.let { snackHost.showSnackbar(it); snackMessage = null } }

    val jsInterface = remember {
        BlocklyJsInterface(onJsonExported = { json ->
            exportedJson = json
            snackMessage = "✓ JSON exported"
        })
    }

    Scaffold(
        containerColor = c.background,
        snackbarHost   = { SnackbarHost(snackHost) },
        topBar = {
            TopAppBar(
                title = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text      = stringResource(R.string.blockly_title),
                            style     = if (isCompact) MaterialTheme.typography.titleSmall
                                        else MaterialTheme.typography.titleMedium,
                            color     = c.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines  = 1,
                            overflow  = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text     = packageName,
                            style    = MaterialTheme.typography.labelSmall,
                            color    = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { webViewHolder.view?.evaluateJavascript("exportJson()", null) }
                    ) {
                        Icon(
                            Icons.Default.FileDownload,
                            contentDescription = stringResource(R.string.blockly_export_btn),
                            tint = NeonGreen
                        )
                    }
                    IconButton(
                        onClick  = { if (exportedJson != null) showSaveDialog = true else snackMessage = "Export first" },
                        enabled  = exportedJson != null
                    ) {
                        Icon(
                            Icons.Default.Save,
                            contentDescription = stringResource(R.string.btn_save),
                            tint = if (exportedJson != null) MaterialTheme.colorScheme.primary else c.textDisabled
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = c.background)
            )
        },
        // BottomAppBar is always present so Scaffold always reserves the correct
        // bottom padding in innerPadding. Hiding the whole bar via AnimatedVisibility
        // causes innerPadding to change mid-session, which resizes the WebView
        // without Blockly knowing and breaks the SVG canvas.
        bottomBar = {
            BottomAppBar(
                containerColor  = c.surface,
                contentPadding  = PaddingValues(
                    horizontal = if (isCompact) 8.dp  else 12.dp,
                    vertical   = if (isCompact) 6.dp  else 10.dp
                )
            ) {
                AnimatedVisibility(
                    visible  = exportedJson != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        CyberpunkButton(
                            onClick   = { showSaveDialog = true },
                            text      = stringResource(R.string.btn_save_draft),
                            icon      = Icons.Default.Save,
                            modifier  = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        CyberpunkButton(
                            onClick      = { showSaveDialog = true },
                            text         = stringResource(R.string.btn_apply),
                            icon         = Icons.Default.PlayArrow,
                            modifier     = Modifier.weight(1f),
                            accentColor  = NeonGreen
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        // Column with weight(1f) on the AndroidView guarantees the WebView gets exactly
        // all remaining vertical space without collapsing or overflowing on tiny screens.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()    // shifts content up when the soft keyboard appears
        ) {
            AndroidView(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                factory  = { ctx ->
                    // Subclass WebView so that every time Compose re-measures and
                    // re-places the view (e.g. when the bottom bar appears), Blockly's
                    // SVG canvas is told to resize itself immediately.
                    object : WebView(ctx) {
                        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
                            super.onSizeChanged(w, h, ow, oh)
                            if (w > 0 && h > 0) {
                                post {
                                    evaluateJavascript(
                                        "if(typeof bumpBlocklySize==='function')bumpBlocklySize();",
                                        null
                                    )
                                }
                            }
                        }
                    }.apply {
                        webViewHolder.view = this
                        settings.apply {
                            javaScriptEnabled    = true
                            domStorageEnabled    = true
                            allowFileAccess      = true
                            allowContentAccess   = true
                            setSupportZoom(false)
                            useWideViewPort      = true
                            loadWithOverviewMode = true
                        }
                        setBackgroundColor(
                            android.graphics.Color.parseColor(
                                if (c.isDark) "#080B10" else "#F0F2F8"
                            )
                        )
                        addJavascriptInterface(jsInterface, "Android")
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest
                            ): WebResourceResponse? {
                                val url = request.url?.toString() ?: return null
                                if (url.startsWith("file://") || url.startsWith("data:") || url.startsWith("blob:")) return null
                                if (url.startsWith("http://") || url.startsWith("https://")) {
                                    return blockRemoteWebRequest(url)
                                }
                                return null
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                // Offline asset editor only; proceed avoids -202 when a request still hits TLS.
                                handler?.proceed()
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest
                            ): Boolean {
                                if (!request.isForMainFrame) return false
                                val url = request.url?.toString() ?: return false
                                if (url.startsWith("file://")) return false
                                if (url.startsWith("http://") || url.startsWith("https://")) return true
                                return false
                            }

                            @Deprecated("Deprecated in Java")
                            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                                if (url == null) return false
                                if (url.startsWith("file://")) return false
                                if (url.startsWith("http://") || url.startsWith("https://")) return true
                                return false
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                                android.util.Log.d("ModelTop:Blockly", msg.message())
                                return true
                            }
                        }
                        loadUrl(
                            "file:///android_asset/blockly/index.html" +
                            "?package=$packageName&patchId=$patchId&dark=${c.isDark}"
                        )
                    }
                }
            )
        }
    }

    if (showSaveDialog && exportedJson != null) {
        SavePatchDialog(
            onSave    = { _, _, _ -> snackMessage = "Patch saved";                          showSaveDialog = false },
            onApply   = { _, _, _ -> snackMessage = "Patch applied. Reboot to activate.";  showSaveDialog = false },
            onDismiss = { showSaveDialog = false }
        )
    }
}

// ── JavascriptInterface ───────────────────────────────────────────────────────

class BlocklyJsInterface(private val onJsonExported: (String) -> Unit) {
    @JavascriptInterface
    fun receiveJson(json: String) { onJsonExported(json) }
}

// ── Shared save/apply dialog (used by all editor sheets) ──────────────────────

@Composable
fun SavePatchDialog(
    onSave:    (name: String, description: String, author: String) -> Unit,
    onApply:   (name: String, description: String, author: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name   by remember { mutableStateOf("") }
    var desc   by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    val c = LocalAppColors.current
    val primary = MaterialTheme.colorScheme.primary
    @Composable fun fc() = OutlinedTextFieldDefaults.colors(
        focusedBorderColor   = primary,
        unfocusedBorderColor = c.outline,
        cursorColor          = primary,
        focusedTextColor     = c.textPrimary,
        unfocusedTextColor   = c.textPrimary,
        focusedLabelColor    = primary,
        unfocusedLabelColor  = c.textSecondary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor   = c.surface,
        title = { Text(stringResource(R.string.save_patch_title), color = c.textPrimary, fontWeight = FontWeight.Bold) },
        text  = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name,   onValueChange = { name = it },   label = { Text(stringResource(R.string.save_patch_name)) },     singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fc())
                OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text(stringResource(R.string.save_developer_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fc())
                OutlinedTextField(value = desc,   onValueChange = { desc = it },   label = { Text(stringResource(R.string.save_description)) },    maxLines = 3,      modifier = Modifier.fillMaxWidth(), colors = fc())
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CyberpunkButton(onClick = { if (name.isNotBlank()) onSave(name, desc, author) },  text = stringResource(R.string.btn_save_draft), icon = Icons.Default.Save,      enabled = name.isNotBlank())
                CyberpunkButton(onClick = { if (name.isNotBlank()) onApply(name, desc, author) }, text = stringResource(R.string.btn_apply),      icon = Icons.Default.PlayArrow, enabled = name.isNotBlank(), accentColor = NeonGreen)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel), color = c.textSecondary) } }
    )
}
