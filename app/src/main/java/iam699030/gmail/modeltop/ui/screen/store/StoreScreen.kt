package iam699030.gmail.modeltop.ui.screen.store

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import iam699030.gmail.modeltop.ModelTopApp
import iam699030.gmail.modeltop.R
import iam699030.gmail.modeltop.data.model.StorePatch
import iam699030.gmail.modeltop.ui.components.*
import iam699030.gmail.modeltop.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(app: ModelTopApp, onNavigateUp: () -> Unit) {
    val vm: StoreViewModel = viewModel(
        factory = StoreViewModel.Factory(app.storeRepository, app.patchRepository, app.appRepository, app.rootManager)
    )
    val state    by vm.uiState.collectAsStateWithLifecycle()
    val visible  by vm.visiblePatches.collectAsStateWithLifecycle()
    val snackHost = remember { SnackbarHostState() }
    val c = LocalAppColors.current

    LaunchedEffect(state.snackMessage) { state.snackMessage?.let { snackHost.showSnackbar(it); vm.clearSnack() } }

    Scaffold(
        containerColor = c.background,
        snackbarHost   = { SnackbarHost(snackHost) },
        topBar = {
            ModelTopTopBar(
                title        = stringResource(R.string.store_title),
                onNavigateUp = onNavigateUp,
                actions      = {
                    IconButton(onClick = { vm.load() }) {
                        Icon(Icons.Default.Refresh, stringResource(R.string.btn_refresh), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Search
            OutlinedTextField(
                value = state.searchQuery, onValueChange = { vm.setSearch(it) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(stringResource(R.string.search_patches_hint), color = c.textDisabled) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = c.textSecondary) },
                trailingIcon = if (state.searchQuery.isNotEmpty()) {{
                    IconButton(onClick = { vm.setSearch("") }) { Icon(Icons.Default.Clear, null, tint = c.textSecondary) }
                }} else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = c.outline,
                    cursorColor = MaterialTheme.colorScheme.primary, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary
                ),
                singleLine = true, shape = RoundedCornerShape(12.dp)
            )
            // Filter chips
            Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.filter == StoreFilter.ALL, onClick = { vm.setFilter(StoreFilter.ALL) },
                    label = { Text(stringResource(R.string.filter_all_patches)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer, selectedLabelColor = MaterialTheme.colorScheme.primary)
                )
                FilterChip(
                    selected = state.filter == StoreFilter.INSTALLED_ONLY, onClick = { vm.setFilter(StoreFilter.INSTALLED_ONLY) },
                    label = { Text(stringResource(R.string.filter_for_my_apps)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer, selectedLabelColor = MaterialTheme.colorScheme.primary)
                )
            }

            when {
                state.isLoading -> LoadingOverlay(stringResource(R.string.store_loading))
                state.errorMessage != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(Icons.Default.CloudOff, stringResource(R.string.store_error_title), state.errorMessage)
                        Spacer(Modifier.height(16.dp))
                        CyberpunkButton(onClick = { vm.load() }, text = stringResource(R.string.btn_retry), icon = Icons.Default.Refresh)
                    }
                }
                visible.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(Icons.Default.SearchOff, stringResource(R.string.store_empty_title), stringResource(R.string.store_empty_sub))
                }
                else -> {
                    Text(
                        text     = if (visible.size == 1) stringResource(R.string.store_patches_count, visible.size) else stringResource(R.string.store_patches_count_plural, visible.size),
                        style    = MaterialTheme.typography.bodySmall, color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visible, key = { it.id }) { patch ->
                            StoreCard(patch = patch, isInstalled = state.installedPackages.contains(patch.targetPackage)) { vm.selectPatch(patch) }
                        }
                    }
                }
            }
        }
    }

    state.selectedPatch?.let { patch ->
        PatchDetailSheet(patch = patch, isDownloading = state.isDownloading, onInstall = { vm.downloadAndInstall(patch) }, onDismiss = { vm.selectPatch(null) })
    }
}

@Composable
private fun StoreCard(patch: StorePatch, isInstalled: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val typeColor = if (patch.patchType.uppercase() == "RRO") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface)
            .border(1.dp, typeColor.copy(0.2f), RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(shape = RoundedCornerShape(6.dp), color = typeColor.copy(0.12f)) {
                    Text(patch.patchType.uppercase(), Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall, color = typeColor, fontWeight = FontWeight.Bold)
                }
                Text(patch.name, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
            }
            Text(patch.date, style = MaterialTheme.typography.labelSmall, color = c.textDisabled)
        }
        Text(patch.description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Person, null, tint = c.textDisabled, modifier = Modifier.size(12.dp))
                Text(patch.developer, style = MaterialTheme.typography.labelSmall, color = c.textDisabled)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isInstalled) {
                    Surface(shape = RoundedCornerShape(6.dp), color = NeonGreen.copy(0.12f)) {
                        Text(stringResource(R.string.store_app_installed_badge), Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = NeonGreen)
                    }
                }
                Text(stringResource(R.string.label_version, patch.version), style = MaterialTheme.typography.labelSmall, color = c.textDisabled)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PatchDetailSheet(patch: StorePatch, isDownloading: Boolean, onInstall: () -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = LocalAppColors.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(patch.name, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoChip(stringResource(R.string.label_type),    patch.patchType.uppercase(), color = if (patch.patchType.uppercase() == "RRO") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
                InfoChip(stringResource(R.string.label_version, patch.version), patch.version)
                InfoChip(stringResource(R.string.label_date),    patch.date, color = c.textSecondary)
            }
            GlowingCard(glowColor = c.outline) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
                    Text(patch.developer, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                Spacer(Modifier.height(6.dp))
                Text(patch.description, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Android, null, tint = c.textSecondary, modifier = Modifier.size(14.dp))
                Text("${stringResource(R.string.label_target)}: ${patch.targetPackage}", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
            }
            HorizontalDivider(color = c.outline)
            if (isDownloading) {
                Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
                    CircularProgressIndicator(color = NeonGreen, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.store_downloading), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            } else {
                CyberpunkButton(onClick = onInstall, text = stringResource(R.string.store_install_btn), icon = Icons.Default.CloudDownload, modifier = Modifier.fillMaxWidth(), accentColor = NeonGreen)
            }
        }
    }
}
