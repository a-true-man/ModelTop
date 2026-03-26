package iam699030.gmail.modeltop.ui.screen.appeditor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import iam699030.gmail.modeltop.ModelTopApp
import iam699030.gmail.modeltop.R
import iam699030.gmail.modeltop.data.model.InstalledApp
import iam699030.gmail.modeltop.data.repository.AppListFilter
import iam699030.gmail.modeltop.ui.components.*
import iam699030.gmail.modeltop.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppEditorScreen(
    app: ModelTopApp,
    onNavigateUp: () -> Unit,
    onOpenBlockly: (packageName: String, patchId: String) -> Unit
) {
    val vm: AppEditorViewModel = viewModel(
        factory = AppEditorViewModel.Factory(
            app.appRepository, app.patchRepository, app.storeRepository, app.rootManager, app.rroCompiler
        )
    )
    val state    by vm.uiState.collectAsStateWithLifecycle()
    val filtered by vm.filteredApps.collectAsStateWithLifecycle()
    val snackHost = remember { SnackbarHostState() }
    val c = LocalAppColors.current

    LaunchedEffect(state.snackMessage, state.currentAction) {
        if (state.currentAction == AppAction.EDIT_RRO) return@LaunchedEffect
        state.snackMessage?.let { snackHost.showSnackbar(it); vm.clearSnack() }
    }

    Scaffold(
        containerColor = c.background,
        snackbarHost   = { SnackbarHost(snackHost) },
        topBar = {
            ModelTopTopBar(
                title        = stringResource(R.string.tab_apps),
                onNavigateUp = onNavigateUp,
                actions      = {
                    IconButton(onClick = { vm.loadApps() }) {
                        Icon(Icons.Default.Refresh, stringResource(R.string.btn_refresh), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {

            // ── Search bar ────────────────────────────────────────────────────
            OutlinedTextField(
                value         = state.searchQuery,
                onValueChange = { vm.setSearch(it) },
                modifier      = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder   = { Text(stringResource(R.string.search_apps_hint), color = c.textDisabled) },
                leadingIcon   = { Icon(Icons.Default.Search, null, tint = c.textSecondary) },
                trailingIcon  = if (state.searchQuery.isNotEmpty()) {{
                    IconButton(onClick = { vm.setSearch("") }) { Icon(Icons.Default.Clear, null, tint = c.textSecondary) }
                }} else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor   = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = c.outline,
                    cursorColor          = MaterialTheme.colorScheme.primary,
                    focusedTextColor     = c.textPrimary,
                    unfocusedTextColor   = c.textPrimary
                ),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            // ── App list filter chips ─────────────────────────────────────────
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                item {
                    AppFilterChip(
                        label    = stringResource(R.string.filter_user_apps),
                        selected = state.appListFilter == AppListFilter.USER_ONLY,
                        onClick  = { vm.setAppListFilter(AppListFilter.USER_ONLY) }
                    )
                }
                item {
                    AppFilterChip(
                        label    = stringResource(R.string.filter_system_apps),
                        selected = state.appListFilter == AppListFilter.SYSTEM_ONLY,
                        onClick  = { vm.setAppListFilter(AppListFilter.SYSTEM_ONLY) }
                    )
                }
                item {
                    AppFilterChip(
                        label    = stringResource(R.string.filter_all_apps),
                        selected = state.appListFilter == AppListFilter.ALL,
                        onClick  = { vm.setAppListFilter(AppListFilter.ALL) }
                    )
                }
            }

            // ── Content ───────────────────────────────────────────────────────
            when {
                state.isLoadingApps -> LoadingOverlay(stringResource(R.string.apps_loading))
                filtered.isEmpty()  -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(Icons.Default.AppsOutage, stringResource(R.string.apps_empty_title), stringResource(R.string.apps_empty_sub))
                }
                else -> LazyColumn(
                    contentPadding      = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.packageName }) { appItem ->
                        AppListItem(app = appItem, onClick = { vm.selectApp(appItem) })
                    }
                }
            }
        }
    }

    // ── Action bottom sheet ────────────────────────────────────────────────────
    if (state.showActionSheet && state.selectedApp != null) {
        AppActionSheet(
            app       = state.selectedApp!!,
            onAction  = { vm.setAction(it) },
            onDismiss = { vm.dismissActionSheet() }
        )
    }

    // ── Full-screen editor dialogs ─────────────────────────────────────────────
    val fullScreen = DialogProperties(usePlatformDefaultWidth = false)
    when (state.currentAction) {
        AppAction.EDIT_RRO -> Dialog(onDismissRequest = { vm.dismissActionSheet() }, properties = fullScreen) {
            RroEditorSheet(app = state.selectedApp!!, vm = vm, onDismiss = { vm.dismissActionSheet() })
        }
        AppAction.EDIT_LSPOSED_SIMPLE -> Dialog(onDismissRequest = { vm.dismissActionSheet() }, properties = fullScreen) {
            LsposedEditorSheet(app = state.selectedApp!!, hooks = state.hooks, vm = vm, onDismiss = { vm.dismissActionSheet() })
        }
        AppAction.EDIT_LSPOSED_ADVANCED -> LaunchedEffect(Unit) {
            onOpenBlockly(state.selectedApp!!.packageName, "new"); vm.dismissActionSheet()
        }
        AppAction.SEARCH_STORE -> LaunchedEffect(Unit) { vm.dismissActionSheet() }
        null -> {}
    }
}

// ── Filter chip ───────────────────────────────────────────────────────────────

@Composable
private fun AppFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick  = onClick,
        label    = { Text(label) },
        colors   = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor     = MaterialTheme.colorScheme.primary
        )
    )
}

// ── App list item ─────────────────────────────────────────────────────────────

@Composable
private fun AppListItem(app: InstalledApp, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(1.dp, c.outline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(c.surface2),
            contentAlignment = Alignment.Center
        ) {
            val bmp = remember(app.packageName) { runCatching { app.icon?.toBitmap(44, 44)?.asImageBitmap() }.getOrNull() }
            if (bmp != null) Image(bmp, null, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Default.Android, null, tint = c.textDisabled, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(app.appName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = c.textSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("v${app.versionName}", style = MaterialTheme.typography.labelSmall, color = c.textDisabled)
        Icon(Icons.Default.ChevronRight, null, tint = c.textDisabled, modifier = Modifier.size(16.dp))
    }
}

// ── App action bottom sheet ───────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppActionSheet(app: InstalledApp, onAction: (AppAction) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = LocalAppColors.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = c.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(app.appName, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary, fontWeight = FontWeight.Bold)
            Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            Spacer(Modifier.height(8.dp))
            ActionSheetItem(Icons.Default.Style,      stringResource(R.string.action_edit_rro),             stringResource(R.string.action_edit_rro_sub),             MaterialTheme.colorScheme.primary)    { onAction(AppAction.EDIT_RRO) }
            ActionSheetItem(Icons.Default.Code,       stringResource(R.string.action_edit_lsposed_simple),  stringResource(R.string.action_edit_lsposed_simple_sub),  MaterialTheme.colorScheme.secondary)  { onAction(AppAction.EDIT_LSPOSED_SIMPLE) }
            ActionSheetItem(Icons.Default.AccountTree,stringResource(R.string.action_edit_lsposed_advanced),stringResource(R.string.action_edit_lsposed_advanced_sub), NeonGreen)                           { onAction(AppAction.EDIT_LSPOSED_ADVANCED) }
            ActionSheetItem(Icons.Default.Search,     stringResource(R.string.action_search_store),         stringResource(R.string.action_search_store_sub),          NeonOrange)                          { onAction(AppAction.SEARCH_STORE) }
        }
    }
}

@Composable
private fun ActionSheetItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String, subtitle: String, color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    val c = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(0.07f))
            .border(1.dp, color.copy(0.2f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title,    style = MaterialTheme.typography.titleSmall,  color = c.textPrimary,   fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall,   color = c.textSecondary)
        }
        Icon(Icons.Default.ChevronRight, null, tint = c.textDisabled, modifier = Modifier.size(16.dp))
    }
}
