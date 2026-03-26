package iam699030.gmail.modeltop.ui.screen.dashboard

import android.content.Intent
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import iam699030.gmail.modeltop.ModelTopApp
import iam699030.gmail.modeltop.R
import iam699030.gmail.modeltop.data.model.DependencyStatus
import iam699030.gmail.modeltop.data.model.DeviceInfo
import iam699030.gmail.modeltop.root.InstallPhase
import iam699030.gmail.modeltop.ui.components.*
import iam699030.gmail.modeltop.ui.theme.*

@Composable
fun DashboardScreen(app: ModelTopApp) {
    val vm: DashboardViewModel = viewModel(
        factory = DashboardViewModel.Factory(
            app.rootManager,
            app.appRepository,
            app.dependencyInstaller
        )
    )
    val state        by vm.uiState.collectAsStateWithLifecycle()
    val installPhase by vm.installPhase.collectAsStateWithLifecycle()
    val c            = LocalAppColors.current
    val context      = LocalContext.current

    LaunchedEffect(state.apiKeySaved) { if (state.apiKeySaved) vm.clearApiKeySavedFlag() }

    Scaffold(
        containerColor = c.background,
        topBar = {
            ModelTopTopBar(
                title   = stringResource(R.string.dashboard_title),
                actions = {
                    IconButton(onClick = { vm.refresh() }) {
                        Icon(Icons.Default.Refresh, stringResource(R.string.btn_refresh),
                            tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { padding ->
        if (state.isLoading) {
            LoadingOverlay(stringResource(R.string.loading_generic))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HeroBanner(state.depStatus)

            state.depStatus?.let { deps ->
                DependencyCard(
                    deps           = deps,
                    installPhase   = installPhase,
                    onInstall      = { vm.installLSPosed() },
                    onReboot       = { vm.rebootDevice() },
                    onResetInstall = { vm.resetInstaller() },
                    onEnableModule = {
                        val intent = Intent().apply {
                            setClassName(
                                "org.lsposed.manager",
                                "org.lsposed.manager.ui.MainActivity"
                            )
                            putExtra("module", context.packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    }
                )
            }

            state.deviceInfo?.let { DeviceInfoCard(it) }
            GeminiApiKeyCard(current = state.geminiApiKey, onSave = vm::saveGeminiApiKey)
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ── Hero Banner ───────────────────────────────────────────────────────────────

@Composable
private fun HeroBanner(deps: DependencyStatus?) {
    val allGreen   = deps?.hasRoot == true && deps.hasLSPosed && deps.isModuleActive
    val partialOk  = deps?.hasRoot == true && deps.hasLSPosed && deps.isModuleActive == false
    val c          = LocalAppColors.current

    val gradientStart = when {
        allGreen  -> MaterialTheme.colorScheme.primaryContainer
        partialOk -> Color(0xFF2D2200)   // muted amber — module inactive
        else      -> Color(0xFF2D0A00)   // muted red   — root/LSPosed missing
    }
    val accentColor = when {
        allGreen  -> MaterialTheme.colorScheme.primary
        partialOk -> NeonYellow
        else      -> NeonOrange
    }
    val icon = when {
        allGreen  -> Icons.Default.Shield
        partialOk -> Icons.Default.Shield
        else      -> Icons.Default.Warning
    }
    val titleRes = when {
        allGreen  -> R.string.dashboard_system_ready
        partialOk -> R.string.dashboard_module_inactive
        else      -> R.string.dashboard_setup_required
    }
    val detailRes = when {
        allGreen  -> R.string.dashboard_system_ready_detail
        partialOk -> R.string.dashboard_module_inactive_detail
        else      -> R.string.dashboard_setup_required_detail
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(gradientStart, c.surface)))
            .border(1.dp, accentColor.copy(.3f), RoundedCornerShape(20.dp))
            .padding(20.dp)
    ) {
        Row(
            verticalAlignment      = Alignment.CenterVertically,
            horizontalArrangement  = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector     = icon,
                contentDescription = null,
                tint            = accentColor,
                modifier        = Modifier.size(40.dp)
            )
            Column {
                Text(
                    text       = stringResource(titleRes),
                    style      = MaterialTheme.typography.headlineSmall,
                    color      = c.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text  = stringResource(detailRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
            }
        }
    }
}

// ── Dependency Card ───────────────────────────────────────────────────────────

@Composable
private fun DependencyCard(
    deps: DependencyStatus,
    installPhase: InstallPhase,
    onInstall: () -> Unit,
    onReboot: () -> Unit,
    onResetInstall: () -> Unit,
    onEnableModule: () -> Unit
) {
    val glowColor = when {
        deps.hasRoot && deps.hasLSPosed && deps.isModuleActive -> MaterialTheme.colorScheme.primary
        deps.hasRoot && deps.hasLSPosed                         -> NeonYellow
        deps.hasRoot                                            -> NeonOrange
        else                                                    -> NeonRed
    }

    GlowingCard(glowColor = glowColor) {
        SectionHeader(stringResource(R.string.section_dependencies), Icons.Default.SettingsApplications)
        Spacer(Modifier.height(12.dp))

        StatusIndicator(
            label  = stringResource(R.string.dep_root),
            isOk   = deps.hasRoot,
            detail = if (deps.hasRoot)
                "${deps.rootVariant.orEmpty()} ${deps.rootVersion.orEmpty()}".trim()
            else null
        )
        Spacer(Modifier.height(8.dp))
        StatusIndicator(
            label  = stringResource(R.string.dep_lsposed),
            isOk   = deps.hasLSPosed,
            detail = deps.lsposedVersion?.let { "v$it" }
        )
        Spacer(Modifier.height(8.dp))
        StatusIndicator(
            label  = stringResource(R.string.dep_module_active),
            isOk   = deps.isModuleActive,
            detail = if (!deps.isModuleActive && deps.hasLSPosed)
                stringResource(R.string.dep_module_hint)
            else null
        )

        // ── Contextual action area ────────────────────────────────
        when {
            !deps.hasRoot -> {
                Spacer(Modifier.height(12.dp))
                RootErrorBanner()
            }
            !deps.hasLSPosed -> {
                Spacer(Modifier.height(16.dp))
                LSPosedInstallSection(
                    phase          = installPhase,
                    rootVariant    = deps.rootVariant,
                    onInstall      = onInstall,
                    onReboot       = onReboot,
                    onResetInstall = onResetInstall
                )
            }
            !deps.isModuleActive -> {
                Spacer(Modifier.height(16.dp))
                EnableModuleSection(onEnableModule = onEnableModule)
            }
        }
    }
}

// ── Root Error Banner ─────────────────────────────────────────────────────────

@Composable
private fun RootErrorBanner() {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(NeonRed.copy(alpha = 0.10f))
            .border(1.dp, NeonRed.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Default.Block, null, tint = NeonRed, modifier = Modifier.size(20.dp))
        Text(
            text  = stringResource(R.string.dep_root_error),
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary
        )
    }
}

// ── LSPosed Install Section ───────────────────────────────────────────────────

@Composable
private fun LSPosedInstallSection(
    phase: InstallPhase,
    rootVariant: String?,
    onInstall: () -> Unit,
    onReboot: () -> Unit,
    onResetInstall: () -> Unit
) {
    val c = LocalAppColors.current

    when (phase) {
        is InstallPhase.Idle -> {
            Text(
                text  = stringResource(R.string.install_lsposed_hint),
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
            Spacer(Modifier.height(10.dp))
            GlowingInstallButton(
                text      = stringResource(R.string.btn_install_lsposed),
                glowColor = NeonOrange,
                onClick   = onInstall
            )
        }

        is InstallPhase.Downloading -> {
            Text(
                text  = stringResource(R.string.install_downloading, (phase.progress * 100).toInt()),
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress     = { phase.progress },
                modifier     = Modifier.fillMaxWidth(),
                color        = NeonOrange,
                trackColor   = c.outline
            )
        }

        is InstallPhase.Flashing -> {
            Text(
                text  = stringResource(R.string.install_flashing, phase.rootVariant),
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                modifier   = Modifier.fillMaxWidth(),
                color      = NeonOrange,
                trackColor = c.outline
            )
        }

        is InstallPhase.Success -> {
            Text(
                text  = stringResource(R.string.install_success),
                style = MaterialTheme.typography.bodySmall,
                color = NeonGreen,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            CyberpunkButton(
                onClick     = onReboot,
                text        = stringResource(R.string.btn_reboot),
                icon        = Icons.Default.RestartAlt,
                modifier    = Modifier.fillMaxWidth(),
                accentColor = NeonGreen
            )
        }

        is InstallPhase.Failure -> {
            Text(
                text  = stringResource(R.string.install_error, phase.message),
                style = MaterialTheme.typography.bodySmall,
                color = NeonRed
            )
            Spacer(Modifier.height(10.dp))
            CyberpunkButton(
                onClick     = onResetInstall,
                text        = stringResource(R.string.btn_retry),
                icon        = Icons.Default.Refresh,
                modifier    = Modifier.fillMaxWidth(),
                accentColor = NeonOrange
            )
        }
    }
}

// ── Enable Module Section ─────────────────────────────────────────────────────

@Composable
private fun EnableModuleSection(onEnableModule: () -> Unit) {
    CyberpunkButton(
        onClick     = onEnableModule,
        text        = stringResource(R.string.btn_enable_module),
        icon        = Icons.Default.OpenInNew,
        modifier    = Modifier.fillMaxWidth(),
        accentColor = NeonYellow
    )
}

// ── Glowing Install Button (animated pulse border) ───────────────────────────

@Composable
private fun GlowingInstallButton(
    text: String,
    glowColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulse by rememberInfiniteTransition(label = "installGlow").animateFloat(
        initialValue = 0.35f,
        targetValue  = 1f,
        animationSpec = infiniteRepeatable(
            tween(900, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )
    Button(
        onClick  = onClick,
        modifier = modifier.fillMaxWidth(),
        colors   = ButtonDefaults.buttonColors(
            containerColor = glowColor.copy(alpha = 0.15f),
            contentColor   = glowColor
        ),
        border = BorderStroke(1.5.dp, glowColor.copy(alpha = pulse)),
        shape  = RoundedCornerShape(10.dp)
    ) {
        Icon(Icons.Default.Download, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.Bold)
    }
}

// ── Device Info Card ──────────────────────────────────────────────────────────

@Composable
private fun DeviceInfoCard(info: DeviceInfo) {
    GlowingCard(glowColor = MaterialTheme.colorScheme.secondary) {
        SectionHeader(stringResource(R.string.section_device_info), Icons.Default.PhoneAndroid)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InfoChip(stringResource(R.string.label_model),   "${info.manufacturer} ${info.model}",
                modifier = Modifier.weight(1f))
            InfoChip(stringResource(R.string.label_android), info.androidVersion,
                color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
            InfoChip(stringResource(R.string.label_api),     info.apiLevel.toString(),
                modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            info.kernelVersion.take(60),
            style = MaterialTheme.typography.labelSmall,
            color = LocalAppColors.current.textDisabled
        )
    }
}

// ── Gemini API Key Card ───────────────────────────────────────────────────────

@Composable
private fun GeminiApiKeyCard(current: String, onSave: (String) -> Unit) {
    var text    by remember(current) { mutableStateOf(current) }
    var showKey by remember { mutableStateOf(false) }
    val focus   = LocalFocusManager.current
    val c       = LocalAppColors.current

    GlowingCard(glowColor = NeonYellow) {
        SectionHeader(stringResource(R.string.section_gemini_api), Icons.Default.Key)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.gemini_hint),
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value         = text,
            onValueChange = { text = it },
            modifier      = Modifier.fillMaxWidth(),
            placeholder   = { Text(stringResource(R.string.gemini_placeholder), color = c.textDisabled) },
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); onSave(text) }),
            trailingIcon = {
                Row {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            null, tint = c.textSecondary
                        )
                    }
                    IconButton(onClick = { focus.clearFocus(); onSave(text) }) {
                        Icon(Icons.Default.Save, stringResource(R.string.btn_save), tint = NeonYellow)
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor   = NeonYellow,
                unfocusedBorderColor = c.outline,
                cursorColor          = NeonYellow,
                focusedTextColor     = c.textPrimary,
                unfocusedTextColor   = c.textPrimary
            ),
            singleLine = true
        )
    }
}
