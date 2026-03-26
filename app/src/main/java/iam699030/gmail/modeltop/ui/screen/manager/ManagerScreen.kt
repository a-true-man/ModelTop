package iam699030.gmail.modeltop.ui.screen.manager

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import iam699030.gmail.modeltop.ModelTopApp
import iam699030.gmail.modeltop.R
import iam699030.gmail.modeltop.data.model.Patch
import iam699030.gmail.modeltop.data.model.PatchStatus
import iam699030.gmail.modeltop.data.model.PatchType
import iam699030.gmail.modeltop.ui.components.*
import iam699030.gmail.modeltop.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ManagerScreen(app: ModelTopApp, onNavigateUp: () -> Unit) {
    val vm: ManagerViewModel = viewModel(
        factory = ManagerViewModel.Factory(app.patchRepository, app.appRepository, app.rootManager, app.rroCompiler, app.rescueZipGenerator)
    )
    val state     by vm.uiState.collectAsStateWithLifecycle()
    val snackHost  = remember { SnackbarHostState() }
    val context    = LocalContext.current
    val c = LocalAppColors.current
    var confirmDelete by remember { mutableStateOf<Patch?>(null) }
    var confirmRescue by remember { mutableStateOf(false) }

    LaunchedEffect(state.snackMessage) { state.snackMessage?.let { snackHost.showSnackbar(it); vm.clearSnack() } }

    Scaffold(
        containerColor = c.background,
        snackbarHost   = { SnackbarHost(snackHost) },
        topBar         = { ModelTopTopBar(stringResource(R.string.manager_title), onNavigateUp) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {

            // Version-mismatch banner
            if (state.versionMismatchCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp)).background(NeonYellow.copy(0.08f))
                        .border(1.dp, NeonYellow.copy(0.3f), RoundedCornerShape(10.dp)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, null, tint = NeonYellow, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.manager_mismatch_banner, state.versionMismatchCount), style = MaterialTheme.typography.bodySmall, color = NeonYellow)
                }
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(stringResource(R.string.manager_patches_count, state.patches.size), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                CyberpunkButton(
                    onClick     = { confirmRescue = true },
                    text        = stringResource(R.string.manager_rescue_zip),
                    icon        = if (state.isGeneratingZip) Icons.Default.HourglassEmpty else Icons.Default.Archive,
                    accentColor = NeonOrange,
                    enabled     = !state.isGeneratingZip && state.patches.isNotEmpty()
                )
            }

            when {
                state.isLoading -> LoadingOverlay(stringResource(R.string.manager_loading))
                state.patches.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(Icons.Default.Tune, stringResource(R.string.manager_empty_title), stringResource(R.string.manager_empty_sub))
                }
                else -> LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.patches, key = { it.id }) { patch ->
                        PatchCard(
                            patch    = patch,
                            onToggle = { vm.togglePatch(patch) },
                            onDelete = { confirmDelete = patch },
                            onShare  = {
                                vm.exportPatch(patch) { json ->
                                    context.startActivity(Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, json); putExtra(Intent.EXTRA_SUBJECT, "ModelTop Patch: ${patch.name}") },
                                        null
                                    ))
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // Delete confirmation
    confirmDelete?.let { patch ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor   = c.surface,
            icon    = { Icon(Icons.Default.Delete, null, tint = NeonRed) },
            title   = { Text(stringResource(R.string.manager_delete_title), color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text    = { Text(stringResource(R.string.manager_delete_msg, patch.name), color = c.textSecondary) },
            confirmButton = {
                CyberpunkButton(onClick = { vm.deletePatch(patch); confirmDelete = null }, text = stringResource(R.string.btn_delete), icon = Icons.Default.Delete, accentColor = NeonRed)
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.btn_cancel), color = c.textSecondary) } }
        )
    }

    // Rescue ZIP confirmation
    if (confirmRescue) {
        AlertDialog(
            onDismissRequest = { confirmRescue = false },
            containerColor   = c.surface,
            icon    = { Icon(Icons.Default.Archive, null, tint = NeonOrange) },
            title   = { Text(stringResource(R.string.manager_rescue_title), color = c.textPrimary, fontWeight = FontWeight.Bold) },
            text    = { Text(stringResource(R.string.manager_rescue_msg), color = c.textSecondary) },
            confirmButton = {
                CyberpunkButton(onClick = { vm.generateRescueZip(); confirmRescue = false }, text = stringResource(R.string.btn_generate), icon = Icons.Default.Build, accentColor = NeonOrange)
            },
            dismissButton = { TextButton(onClick = { confirmRescue = false }) { Text(stringResource(R.string.btn_cancel), color = c.textSecondary) } }
        )
    }
}

@Composable
private fun PatchCard(patch: Patch, onToggle: () -> Unit, onDelete: () -> Unit, onShare: () -> Unit) {
    val c = LocalAppColors.current
    val (statusColor, statusLabel) = when (patch.status) {
        PatchStatus.ACTIVE           -> Pair(NeonGreen,   stringResource(R.string.status_active))
        PatchStatus.DISABLED         -> Pair(c.textDisabled, stringResource(R.string.status_disabled))
        PatchStatus.VERSION_MISMATCH -> Pair(NeonYellow,  stringResource(R.string.status_version_mismatch))
    }
    val typeColor   = if (patch.type == PatchType.RRO) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    val borderColor = when (patch.status) {
        PatchStatus.ACTIVE           -> typeColor.copy(0.25f)
        PatchStatus.VERSION_MISMATCH -> NeonYellow.copy(0.35f)
        else                         -> c.outline
    }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(shape = RoundedCornerShape(6.dp), color = typeColor.copy(0.12f)) {
                    Text(patch.type.name, Modifier.padding(horizontal = 7.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = typeColor, fontWeight = FontWeight.Bold)
                }
                Text(patch.name, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Switch(
                checked  = patch.status == PatchStatus.ACTIVE,
                onCheckedChange = { onToggle() },
                colors   = SwitchDefaults.colors(
                    checkedThumbColor   = NeonGreen, checkedTrackColor   = NeonGreen.copy(0.3f),
                    uncheckedThumbColor = c.textDisabled, uncheckedTrackColor = c.outline
                )
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Android, null, tint = c.textDisabled, modifier = Modifier.size(12.dp))
            Text("${patch.targetPackage} v${patch.targetVersionName}", style = MaterialTheme.typography.labelSmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (patch.description.isNotBlank())
            Text(patch.description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                Text(statusLabel, style = MaterialTheme.typography.labelSmall, color = statusColor)
            }
            Text(SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(patch.createdAt)), style = MaterialTheme.typography.labelSmall, color = c.textDisabled)
        }
        if (patch.status == PatchStatus.VERSION_MISMATCH) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(NeonYellow.copy(0.08f)).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, null, tint = NeonYellow, modifier = Modifier.size(14.dp))
                Text(stringResource(R.string.manager_version_mismatch_detail), style = MaterialTheme.typography.labelSmall, color = NeonYellow)
            }
        }
        HorizontalDivider(color = c.outline)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onShare, modifier = Modifier.weight(1f), colors = ButtonDefaults.textButtonColors(contentColor = c.textSecondary)) {
                Icon(Icons.Default.Share, null, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.btn_share), style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onDelete, modifier = Modifier.weight(1f), colors = ButtonDefaults.textButtonColors(contentColor = NeonRed.copy(0.7f))) {
                Icon(Icons.Default.Delete, null, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.btn_delete), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
