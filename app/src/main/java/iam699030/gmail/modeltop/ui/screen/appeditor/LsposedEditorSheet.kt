package iam699030.gmail.modeltop.ui.screen.appeditor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import iam699030.gmail.modeltop.R
import iam699030.gmail.modeltop.data.model.*
import iam699030.gmail.modeltop.ui.components.*
import iam699030.gmail.modeltop.ui.theme.*

@Composable
fun LsposedEditorSheet(app: InstalledApp, hooks: List<LsposedHook>, vm: AppEditorViewModel, onDismiss: () -> Unit) {
    val state            by vm.uiState.collectAsStateWithLifecycle()
    var showAddDialog    by remember { mutableStateOf(false) }
    var showSaveDialog   by remember { mutableStateOf(false) }
    var showGeminiDialog by remember { mutableStateOf(false) }
    var geminiPrompt     by remember { mutableStateOf("") }
    val c = LocalAppColors.current

    Scaffold(
        containerColor = c.background,
        topBar = { ModelTopTopBar(stringResource(R.string.lsposed_editor_title, app.appName), onNavigateUp = onDismiss) },
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(c.surface).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CyberpunkButton(onClick = { showSaveDialog = true }, text = stringResource(R.string.btn_save_draft), icon = Icons.Default.Save, modifier = Modifier.weight(1f))
                CyberpunkButton(onClick = { showSaveDialog = true }, text = stringResource(R.string.btn_apply), icon = Icons.Default.PlayArrow, modifier = Modifier.weight(1f), accentColor = NeonGreen, enabled = hooks.isNotEmpty())
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(stringResource(R.string.lsposed_hooks_count, hooks.size), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                CyberpunkButton(onClick = { showAddDialog = true }, text = stringResource(R.string.lsposed_add_hook), icon = Icons.Default.Add, accentColor = MaterialTheme.colorScheme.secondary)
            }
            if (hooks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(Icons.Default.Code, stringResource(R.string.lsposed_empty_title), stringResource(R.string.lsposed_empty_sub))
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(hooks, key = { _, hook -> hook.id }) { index, hook ->
                        HookCard(hook = hook, onDelete = { vm.removeHook(index) }, onAskGemini = { text ->
                            geminiPrompt = text; showGeminiDialog = true
                            vm.askGemini("Explain this Android class/method for Xposed hooking: $text")
                        })
                    }
                }
            }
        }
    }

    if (showAddDialog)  AddHookDialog(onConfirm = { vm.addHook(it); showAddDialog = false }, onDismiss = { showAddDialog = false })
    if (showSaveDialog) SavePatchDialog(
        onSave    = { n, d, a -> vm.saveDraft(n, d, a);  showSaveDialog = false },
        onApply   = { n, d, a -> vm.applyPatch(n, d, a); showSaveDialog = false },
        onDismiss = { showSaveDialog = false }
    )

    if (showGeminiDialog) {
        val c2 = LocalAppColors.current
        AlertDialog(
            onDismissRequest = { showGeminiDialog = false; vm.clearGeminiResult() },
            containerColor   = c2.surface,
            title = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, null, tint = NeonYellow, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.gemini_dialog_title), color = c2.textPrimary, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                if (state.geminiLoading) Box(Modifier.fillMaxWidth(), Alignment.Center) { CircularProgressIndicator(color = NeonYellow, modifier = Modifier.size(32.dp)) }
                else Text(state.geminiResult ?: "—", style = MaterialTheme.typography.bodySmall, color = c2.textPrimary)
            },
            confirmButton = { TextButton(onClick = { showGeminiDialog = false; vm.clearGeminiResult() }) { Text(stringResource(R.string.btn_close), color = MaterialTheme.colorScheme.primary) } }
        )
    }
}

@Composable
private fun HookCard(hook: LsposedHook, onDelete: () -> Unit, onAskGemini: (String) -> Unit) {
    val c = LocalAppColors.current
    val secondary = MaterialTheme.colorScheme.secondary
    val actionLabel = when (val a = hook.action) {
        is LsposedAction.ReturnBoolean -> "Return ${a.value}"
        is LsposedAction.ReturnString  -> "Return \"${a.value}\""
        is LsposedAction.ReturnInt     -> "Return ${a.value}"
        is LsposedAction.ReturnLong    -> "Return ${a.value}L"
        is LsposedAction.ReturnNull    -> "Return null"
        is LsposedAction.CustomAst     -> "Custom AST"
    }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface)
            .border(1.dp, secondary.copy(0.25f), RoundedCornerShape(12.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Bolt, null, tint = secondary, modifier = Modifier.size(16.dp))
                Surface(shape = RoundedCornerShape(4.dp), color = secondary.copy(0.12f)) {
                    Text(if (hook.hookBefore) stringResource(R.string.lsposed_timing_before) else stringResource(R.string.lsposed_timing_after),
                        Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = secondary)
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.Delete, null, tint = NeonRed.copy(0.7f), modifier = Modifier.size(16.dp)) }
        }
        Text(stringResource(R.string.lsposed_target_class) + ":", style = MaterialTheme.typography.labelSmall, color = c.textDisabled)
        Text(hook.targetClass, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.pointerInput(hook.targetClass) { detectTapGestures(onLongPress = { onAskGemini(hook.targetClass) }) })
        Text(stringResource(R.string.lsposed_method_name) + ":", style = MaterialTheme.typography.labelSmall, color = c.textDisabled)
        Text(hook.targetMethod, style = MaterialTheme.typography.bodySmall, color = c.textPrimary, fontWeight = FontWeight.Medium,
            modifier = Modifier.pointerInput(hook.targetMethod) { detectTapGestures(onLongPress = { onAskGemini("${hook.targetClass}.${hook.targetMethod}") }) })
        if (hook.paramTypes.isNotEmpty())
            Text("${stringResource(R.string.lsposed_param_types)}: ${hook.paramTypes.joinToString()}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        HorizontalDivider(color = c.outline)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Output, null, tint = NeonGreen, modifier = Modifier.size(14.dp))
            Text(actionLabel, style = MaterialTheme.typography.bodySmall, color = NeonGreen, fontWeight = FontWeight.SemiBold)
        }
        Text(stringResource(R.string.lsposed_long_press_hint), style = MaterialTheme.typography.labelSmall, color = c.textDisabled)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddHookDialog(onConfirm: (LsposedHook) -> Unit, onDismiss: () -> Unit) {
    var targetClass  by remember { mutableStateOf("") }
    var targetMethod by remember { mutableStateOf("") }
    var params       by remember { mutableStateOf("") }
    var actionOption by remember { mutableStateOf("Return True") }
    var actionValue  by remember { mutableStateOf("") }
    var hookBefore   by remember { mutableStateOf(true) }
    var expanded     by remember { mutableStateOf(false) }
    val c = LocalAppColors.current
    val secondary = MaterialTheme.colorScheme.secondary
    @Composable fun fc() = OutlinedTextFieldDefaults.colors(focusedBorderColor = secondary, unfocusedBorderColor = c.outline, cursorColor = secondary, focusedTextColor = c.textPrimary, unfocusedTextColor = c.textPrimary, focusedLabelColor = secondary, unfocusedLabelColor = c.textSecondary)
    val actionOptions = listOf(
        stringResource(R.string.lsposed_action_return_true),
        stringResource(R.string.lsposed_action_return_false),
        stringResource(R.string.lsposed_action_return_string),
        stringResource(R.string.lsposed_action_return_int),
        stringResource(R.string.lsposed_action_return_null)
    )

    AlertDialog(onDismissRequest = onDismiss, containerColor = c.surface,
        title = { Text(stringResource(R.string.lsposed_add_hook_title), color = c.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = targetClass, onValueChange = { targetClass = it }, label = { Text(stringResource(R.string.lsposed_target_class)) }, placeholder = { Text(stringResource(R.string.lsposed_target_class_hint), color = c.textDisabled) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fc())
                OutlinedTextField(value = targetMethod, onValueChange = { targetMethod = it }, label = { Text(stringResource(R.string.lsposed_method_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fc())
                OutlinedTextField(value = params, onValueChange = { params = it }, label = { Text(stringResource(R.string.lsposed_param_types)) }, placeholder = { Text(stringResource(R.string.lsposed_param_types_hint), color = c.textDisabled) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fc())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.lsposed_timing), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    FilterChip(selected = hookBefore, onClick = { hookBefore = true }, label = { Text(stringResource(R.string.lsposed_timing_before)) })
                    FilterChip(selected = !hookBefore, onClick = { hookBefore = false }, label = { Text(stringResource(R.string.lsposed_timing_after)) })
                }
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(value = actionOption, onValueChange = {}, readOnly = true, label = { Text(stringResource(R.string.lsposed_action)) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.fillMaxWidth().menuAnchor(), colors = fc())
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = c.surface2) {
                        actionOptions.forEach { opt -> DropdownMenuItem(text = { Text(opt, color = c.textPrimary) }, onClick = { actionOption = opt; expanded = false }) }
                    }
                }
                if (actionOption.contains("String", ignoreCase = true) || actionOption.contains("Int", ignoreCase = true))
                    OutlinedTextField(value = actionValue, onValueChange = { actionValue = it }, label = { Text(stringResource(R.string.lsposed_return_value)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fc())
            }
        },
        confirmButton = {
            CyberpunkButton(
                onClick = {
                    val pl = params.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    val action: LsposedAction = when {
                        actionOption.contains("True",   true) -> LsposedAction.ReturnBoolean(true)
                        actionOption.contains("False",  true) -> LsposedAction.ReturnBoolean(false)
                        actionOption.contains("String", true) -> LsposedAction.ReturnString(actionValue)
                        actionOption.contains("Int",    true) -> LsposedAction.ReturnInt(actionValue.toIntOrNull() ?: 0)
                        else                                   -> LsposedAction.ReturnNull
                    }
                    onConfirm(LsposedHook(targetClass = targetClass, targetMethod = targetMethod, paramTypes = pl, action = action, hookBefore = hookBefore))
                },
                text = stringResource(R.string.lsposed_add_hook_btn),
                enabled = targetClass.isNotBlank() && targetMethod.isNotBlank(),
                accentColor = secondary
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_cancel), color = c.textSecondary) } }
    )
}
