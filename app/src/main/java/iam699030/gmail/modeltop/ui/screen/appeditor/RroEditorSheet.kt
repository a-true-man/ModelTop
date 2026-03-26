package iam699030.gmail.modeltop.ui.screen.appeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import iam699030.gmail.modeltop.R
import iam699030.gmail.modeltop.data.model.InstalledApp
import iam699030.gmail.modeltop.data.model.RroEntry
import iam699030.gmail.modeltop.data.model.RroResourceItem
import iam699030.gmail.modeltop.ui.components.CyberpunkButton
import iam699030.gmail.modeltop.ui.components.EmptyState
import iam699030.gmail.modeltop.ui.components.ModelTopTopBar
import iam699030.gmail.modeltop.ui.components.RroColorPickerDialog
import iam699030.gmail.modeltop.ui.theme.CyanPrimary
import iam699030.gmail.modeltop.ui.theme.LocalAppColors
import iam699030.gmail.modeltop.ui.theme.NeonGreen

private val RRO_TYPES = listOf("bool", "string", "integer", "color", "dimen", "visibility")

private data class RroAddPrefill(val name: String, val type: String, val value: String)

private fun mainTabToType(tab: Int): String =
    RroEditorMainTabTypes.getOrElse(tab) { RroEditorMainTabTypes.first() }

private fun RroResourceItem.effectiveLocaleKey(): String = localeQualifier?.takeIf { it.isNotBlank() } ?: "default"

@Composable
private fun humanizeRroDumpError(raw: String): String {
    val ctx = LocalContext.current
    return when {
        raw.contains("NO_AAPT2", ignoreCase = true) -> ctx.getString(R.string.rro_err_no_aapt2)
        raw.contains("NO_APK_PATH", ignoreCase = true) -> ctx.getString(R.string.rro_err_no_apk)
        else -> ctx.getString(R.string.rro_app_resources_error, raw)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RroEditorSheet(app: InstalledApp, vm: AppEditorViewModel, onDismiss: () -> Unit) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddLocaleDialog by remember { mutableStateOf(false) }
    var addPrefill by remember { mutableStateOf<RroAddPrefill?>(null) }
    var sheetItem by remember { mutableStateOf<RroResourceItem?>(null) }
    val c = LocalAppColors.current
    val primary = MaterialTheme.colorScheme.primary
    val snackHost = remember { SnackbarHostState() }
    val ctx = LocalContext.current

    val state by vm.uiState.collectAsStateWithLifecycle()
    val modifiedCount = remember(state.rroResourceItems) {
        state.rroResourceItems.count { it.isModified }
    }

    LaunchedEffect(app.packageName) {
        vm.loadRroAppResources(app.packageName)
    }

    // Per-locale item count for chip labels
    val localeCountMap = remember(state.rroResourceItems) {
        state.rroResourceItems
            .filter { it.type == "string" }
            .groupingBy { it.effectiveLocaleKey() }
            .eachCount()
    }

    val visibleItems = remember(
        state.rroResourceItems,
        state.rroEditorMainTab,
        state.rroSelectedStringLocale,
        state.rroEditorSearch,
        state.rroShowModifiedOnly
    ) {
        val type = mainTabToType(state.rroEditorMainTab)
        val q = state.rroEditorSearch.trim().lowercase()
        state.rroResourceItems
            .asSequence()
            .filter { it.type == type }
            .filter {
                if (type != "string") true
                else it.effectiveLocaleKey() == state.rroSelectedStringLocale
            }
            .filter {
                if (!state.rroShowModifiedOnly) true
                else it.isModified
            }
            .filter {
                if (q.isBlank()) true
                else {
                    it.resourceName.lowercase().contains(q) ||
                        it.originalValue.lowercase().contains(q) ||
                        it.effectiveValue.lowercase().contains(q)
                }
            }
            .sortedBy { it.resourceName }
            .toList()
    }

    LaunchedEffect(state.snackMessage) {
        val m = state.snackMessage ?: return@LaunchedEffect
        val text = when (m) {
            "GEMINI_NO_KEY" -> ctx.getString(R.string.gemini_hint)
            else -> m
        }
        snackHost.showSnackbar(text)
        vm.clearSnack()
    }

    Scaffold(
        containerColor = c.background,
        snackbarHost = { SnackbarHost(snackHost) },
        topBar = { ModelTopTopBar(stringResource(R.string.rro_editor_title, app.appName), onNavigateUp = onDismiss) },
        bottomBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(c.surface)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CyberpunkButton(
                    onClick = { showSaveDialog = true },
                    text = stringResource(R.string.btn_save_draft),
                    icon = Icons.Default.Save,
                    modifier = Modifier.weight(1f)
                )
                CyberpunkButton(
                    onClick = { showSaveDialog = true },
                    text = stringResource(R.string.btn_apply),
                    icon = Icons.Default.PlayArrow,
                    modifier = Modifier.weight(1f),
                    accentColor = NeonGreen,
                    enabled = modifiedCount > 0
                )
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.rro_modified_count, modifiedCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CyberpunkButton(
                        onClick = {
                            addPrefill = null
                            showAddDialog = true
                        },
                        text = stringResource(R.string.rro_add_override),
                        icon = Icons.Default.Add
                    )
                }
            }

            ScrollableTabRow(
                selectedTabIndex = state.rroEditorMainTab,
                containerColor = c.surface2,
                contentColor = primary,
                edgePadding = 8.dp
            ) {
                Tab(
                    selected = state.rroEditorMainTab == 0,
                    onClick = { vm.setRroEditorMainTab(0) },
                    text = { Text(stringResource(R.string.rro_tab_strings), style = MaterialTheme.typography.labelSmall) }
                )
                Tab(
                    selected = state.rroEditorMainTab == 1,
                    onClick = { vm.setRroEditorMainTab(1) },
                    text = { Text(stringResource(R.string.rro_tab_colors), style = MaterialTheme.typography.labelSmall) }
                )
                Tab(
                    selected = state.rroEditorMainTab == 2,
                    onClick = { vm.setRroEditorMainTab(2) },
                    text = { Text(stringResource(R.string.rro_tab_booleans), style = MaterialTheme.typography.labelSmall) }
                )
                Tab(
                    selected = state.rroEditorMainTab == 3,
                    onClick = { vm.setRroEditorMainTab(3) },
                    text = { Text(stringResource(R.string.rro_tab_integers), style = MaterialTheme.typography.labelSmall) }
                )
                Tab(
                    selected = state.rroEditorMainTab == 4,
                    onClick = { vm.setRroEditorMainTab(4) },
                    text = { Text(stringResource(R.string.rro_tab_dimens), style = MaterialTheme.typography.labelSmall) }
                )
                Tab(
                    selected = state.rroEditorMainTab == 5,
                    onClick = { vm.setRroEditorMainTab(5) },
                    text = { Text(stringResource(R.string.rro_tab_visibility), style = MaterialTheme.typography.labelSmall) }
                )
            }

            if (mainTabToType(state.rroEditorMainTab) == "string") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.rroStringLocales, key = { it }) { loc ->
                        val isDefault = loc == "default"
                        val baseLabel = if (isDefault) stringResource(R.string.rro_locale_default) else loc
                        val count = localeCountMap[loc]
                        // Build label: "Default (42)" or "he (18)"
                        val label = if (count != null) "$baseLabel ($count)" else baseLabel
                        val isModifiedInLocale = state.rroResourceItems
                            .any { it.type == "string" && it.effectiveLocaleKey() == loc && it.isModified }
                        FilterChip(
                            selected = state.rroSelectedStringLocale == loc,
                            onClick = { vm.setRroSelectedStringLocale(loc) },
                            label = {
                                Text(label, style = MaterialTheme.typography.labelMedium)
                            },
                            trailingIcon = if (isModifiedInLocale) {{
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .background(CyanPrimary, RoundedCornerShape(4.dp))
                                )
                            }} else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                    item {
                        FilterChip(
                            selected = false,
                            onClick = { showAddLocaleDialog = true },
                            label = {
                                Text(
                                    stringResource(R.string.rro_add_language_chip),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(4.dp))
            }

            if (state.rroAppResourcesLoading) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = primary)
                    Text(
                        stringResource(R.string.rro_apk_scanning),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
            }
            state.rroAppResourcesError?.let { err ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        humanizeRroDumpError(err),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = { vm.loadRroAppResources(app.packageName) }) {
                        Text(stringResource(R.string.rro_app_resources_retry), color = primary)
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.rroEditorSearch,
                    onValueChange = { vm.setRroEditorSearch(it) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.rro_search_name_or_value), color = c.textDisabled) },
                    textStyle = MaterialTheme.typography.bodySmall,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = primary,
                        unfocusedBorderColor = c.outline,
                        cursorColor = primary,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary
                    ),
                    shape = RoundedCornerShape(10.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = state.rroShowModifiedOnly,
                        onCheckedChange = { vm.setRroShowModifiedOnly(it) }
                    )
                    Text(
                        stringResource(R.string.rro_show_modified_only),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textSecondary,
                        modifier = Modifier
                            .clickable { vm.setRroShowModifiedOnly(!state.rroShowModifiedOnly) }
                            .padding(end = 4.dp)
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (visibleItems.isEmpty()) {
                    item {
                        val sub = when {
                            state.rroAppResourcesLoading -> stringResource(R.string.rro_apk_scanning)
                            state.rroEditorSearch.isNotBlank() || state.rroShowModifiedOnly ->
                                stringResource(R.string.rro_empty_sub)
                            state.rroAppResourcesByType.isEmpty() && state.rroAppResourcesError == null ->
                                stringResource(R.string.rro_apk_scanning)
                            else -> stringResource(R.string.rro_apk_empty)
                        }
                        EmptyState(
                            Icons.Default.Add,
                            stringResource(R.string.rro_empty_filtered),
                            sub
                        )
                    }
                } else {
                    items(visibleItems, key = { it.id }) { item ->
                        RroMtResourceRow(
                            item = item,
                            onClick = { sheetItem = item }
                        )
                    }
                }
            }
        }
    }

    sheetItem?.let { editing ->
        RroEditBottomSheet(
            item = editing,
            vm = vm,
            onDismiss = { sheetItem = null }
        )
    }

    if (showAddLocaleDialog) {
        AddLocaleDialog(
            onConfirm = { code ->
                vm.addStringLocale(code)
                showAddLocaleDialog = false
            },
            onDismiss = { showAddLocaleDialog = false }
        )
    }

    if (showAddDialog) {
        RroAddDialog(
            prefill = addPrefill,
            stringLocale = state.rroSelectedStringLocale,
            onConfirm = { entry ->
                vm.addRroResourceItem(entry.toRroResourceItem(state.rroSelectedStringLocale))
                showAddDialog = false
                addPrefill = null
            },
            onDismiss = {
                showAddDialog = false
                addPrefill = null
            }
        )
    }
    if (showSaveDialog) {
        SavePatchDialog(
            onSave = { n, d, a -> vm.saveDraft(n, d, a); showSaveDialog = false },
            onApply = { n, d, a -> vm.applyPatch(n, d, a); showSaveDialog = false },
            onDismiss = { showSaveDialog = false }
        )
    }
}

private fun RroEntry.toRroResourceItem(selectedStringLocale: String): RroResourceItem {
    val t = resourceType.lowercase()
    val loc = if (t == "string" && selectedStringLocale != "default") selectedStringLocale else null
    val id = if (loc == null) "$t/$resourceName#default" else "$t/$resourceName#$loc"
    return RroResourceItem(
        id = id,
        type = t,
        resourceName = resourceName,
        localeQualifier = loc,
        originalValue = value,
        modifiedValue = null
    )
}

@Composable
private fun RroMtResourceRow(item: RroResourceItem, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val accent = CyanPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(c.surface)
            .border(1.dp, c.outline, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(72.dp)
                .background(if (item.isModified) accent else Color.Transparent)
        )
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text(
                "${item.type}/${item.resourceName}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                item.originalValue,
                style = MaterialTheme.typography.bodySmall,
                color = c.textDisabled,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.isModified) {
                Text(
                    item.modifiedValue.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RroEditBottomSheet(item: RroResourceItem, vm: AppEditorViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = LocalAppColors.current
    val primary = MaterialTheme.colorScheme.primary
    var draft by remember(item.id) { mutableStateOf(item.effectiveValue) }
    var showColorPicker by remember { mutableStateOf(false) }
    val state by vm.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.rroGeminiTranslation) {
        val t = state.rroGeminiTranslation ?: return@LaunchedEffect
        draft = t.trim()
        vm.clearRroGeminiTranslation()
    }

    ModalBottomSheet(
        onDismissRequest = {
            vm.clearRroTranslateError()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = c.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.rro_sheet_edit_resource),
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "${item.type}/${item.resourceName}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = c.textSecondary
            )
            item.localeQualifier?.let { lq ->
                Text("values-$lq", style = MaterialTheme.typography.labelSmall, color = primary)
            }

            when (item.type) {
                "bool" -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.rro_field_value), color = c.textSecondary, style = MaterialTheme.typography.bodySmall)
                        androidx.compose.material3.Switch(
                            checked = draft == "true",
                            onCheckedChange = { draft = if (it) "true" else "false" }
                        )
                    }
                }
                "visibility" -> {
                    var visMenu by remember { mutableStateOf(false) }
                    Box(Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.rro_field_visibility)) },
                            trailingIcon = {
                                IconButton(onClick = { visMenu = !visMenu }) {
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = c.textSecondary)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = primary,
                                unfocusedBorderColor = c.outline,
                                cursorColor = primary,
                                focusedTextColor = c.textPrimary,
                                unfocusedTextColor = c.textPrimary
                            )
                        )
                        DropdownMenu(
                            expanded = visMenu,
                            onDismissRequest = { visMenu = false },
                            containerColor = c.surface2,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            for (v in listOf("visible", "invisible", "gone")) {
                                DropdownMenuItem(
                                    text = { Text(v, color = c.textPrimary) },
                                    onClick = { draft = v; visMenu = false }
                                )
                            }
                        }
                    }
                }
                else -> {
                    val kb = when (item.type) {
                        "integer" -> KeyboardType.Number
                        else -> KeyboardType.Text
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier.weight(1f),
                            label = { Text(stringResource(R.string.rro_field_value)) },
                            minLines = if (item.type == "string") 3 else 1,
                            maxLines = 6,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None,
                                keyboardType = kb
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = primary,
                                unfocusedBorderColor = c.outline,
                                cursorColor = primary,
                                focusedTextColor = c.textPrimary,
                                unfocusedTextColor = c.textPrimary
                            )
                        )
                        if (item.type == "color") {
                            IconButton(onClick = { showColorPicker = true }) {
                                Icon(Icons.Default.Palette, stringResource(R.string.rro_pick_color), tint = primary)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = c.outline)

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        vm.updateRroResourceItem(item.id, draft)
                        onDismiss()
                    },
                    enabled = !state.geminiLoading
                ) {
                    Text(stringResource(R.string.rro_sheet_save), color = primary, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = {
                        vm.revertRroResourceItem(item.id)
                        draft = item.originalValue
                        onDismiss()
                    },
                    enabled = !state.geminiLoading
                ) {
                    Text(stringResource(R.string.rro_sheet_revert), color = c.textSecondary)
                }
                if (item.type == "string") {
                    val target = item.localeQualifier ?: state.rroSelectedStringLocale
                    TextButton(
                        onClick = {
                            vm.requestRroAiTranslation(
                                sourceText = item.effectiveValue,
                                targetLocaleDescription = if (target == "default") "the app default language" else target
                            )
                        },
                        enabled = !state.geminiLoading && item.effectiveValue.isNotBlank()
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.rro_ai_translate), color = CyanPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (state.geminiLoading) {
                Text(stringResource(R.string.loading_generic), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            state.rroTranslateError?.let { err ->
                val msg = when (err) {
                    "GEMINI_NO_KEY" -> stringResource(R.string.gemini_hint)
                    else -> err
                }
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (showColorPicker) {
        RroColorPickerDialog(
            initialHex = draft.ifBlank { "#FFFFFFFF" },
            onDismiss = { showColorPicker = false },
            onConfirm = { hex ->
                draft = hex
                showColorPicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddLocaleDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    val c = LocalAppColors.current
    val primary = MaterialTheme.colorScheme.primary
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(stringResource(R.string.rro_add_language_title), color = c.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text(stringResource(R.string.rro_add_language_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = primary,
                    unfocusedBorderColor = c.outline,
                    cursorColor = primary,
                    focusedTextColor = c.textPrimary,
                    unfocusedTextColor = c.textPrimary
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (code.isNotBlank()) onConfirm(code) },
                enabled = code.isNotBlank()
            ) {
                Text(stringResource(R.string.rro_add_language_confirm), color = primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel), color = c.textSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RroAddDialog(
    prefill: RroAddPrefill?,
    stringLocale: String,
    onConfirm: (RroEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var resourceName by remember { mutableStateOf("") }
    var resourceType by remember { mutableStateOf("bool") }
    var value by remember { mutableStateOf("true") }
    var expanded by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    val c = LocalAppColors.current
    val primary = MaterialTheme.colorScheme.primary

    LaunchedEffect(prefill) {
        if (prefill != null) {
            resourceName = prefill.name
            resourceType = prefill.type
            value = prefill.value
        } else {
            resourceName = ""
            resourceType = "bool"
            value = "true"
        }
    }

    @Composable
    fun fc() = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = primary,
        unfocusedBorderColor = c.outline,
        cursorColor = primary,
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedLabelColor = primary,
        unfocusedLabelColor = c.textSecondary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(stringResource(R.string.rro_add_dialog_title), color = c.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (stringLocale != "default" && resourceType == "string") {
                    Text(
                        "values-$stringLocale",
                        style = MaterialTheme.typography.labelSmall,
                        color = primary
                    )
                }
                OutlinedTextField(
                    value = resourceName,
                    onValueChange = { resourceName = it },
                    label = { Text(stringResource(R.string.rro_field_resource_name)) },
                    placeholder = { Text(stringResource(R.string.rro_field_resource_name_hint), color = c.textDisabled) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fc()
                )
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = resourceType,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.rro_field_type)) },
                        trailingIcon = {
                            IconButton(onClick = { expanded = !expanded }) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = c.textSecondary)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = fc()
                    )
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        containerColor = c.surface2,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        for (t in RRO_TYPES) {
                            DropdownMenuItem(
                                text = { Text(t, color = c.textPrimary) },
                                onClick = { resourceType = t; expanded = false }
                            )
                        }
                    }
                }
                when (resourceType) {
                    "bool" -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.rro_field_value) + ":", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        androidx.compose.material3.Switch(
                            checked = value == "true",
                            onCheckedChange = { value = if (it) "true" else "false" }
                        )
                        Text(value, color = primary, fontWeight = FontWeight.SemiBold)
                    }
                    "visibility" -> {
                        var ve by remember { mutableStateOf(false) }
                        Box(Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = value,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.rro_field_visibility)) },
                                trailingIcon = {
                                    IconButton(onClick = { ve = !ve }) {
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = c.textSecondary)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = fc()
                            )
                            DropdownMenu(
                                expanded = ve,
                                onDismissRequest = { ve = false },
                                containerColor = c.surface2,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                for (v in listOf("visible", "invisible", "gone")) {
                                    DropdownMenuItem(
                                        text = { Text(v, color = c.textPrimary) },
                                        onClick = { value = v; ve = false }
                                    )
                                }
                            }
                        }
                    }
                    "color" -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = value,
                            onValueChange = { value = it },
                            label = { Text(stringResource(R.string.rro_field_value)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = fc()
                        )
                        IconButton(onClick = { showColorPicker = true }) {
                            Icon(Icons.Default.Palette, stringResource(R.string.rro_pick_color), tint = primary)
                        }
                    }
                    "dimen" -> OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text(stringResource(R.string.rro_field_value)) },
                        placeholder = { Text(stringResource(R.string.rro_field_dimen_hint), color = c.textDisabled) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fc()
                    )
                    else -> OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text(stringResource(R.string.rro_field_value)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fc()
                    )
                }
            }
        },
        confirmButton = {
            val canAdd = resourceName.isNotBlank() && value.isNotBlank()
            CyberpunkButton(
                onClick = { if (canAdd) onConfirm(RroEntry(resourceName, resourceType, value)) },
                text = stringResource(R.string.btn_add),
                enabled = canAdd
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel), color = c.textSecondary) } }
    )
    if (showColorPicker) {
        RroColorPickerDialog(
            initialHex = value.ifBlank { "#FFFFFFFF" },
            onDismiss = { showColorPicker = false },
            onConfirm = { hex ->
                value = hex
                showColorPicker = false
            }
        )
    }
}
