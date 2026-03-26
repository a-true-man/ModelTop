package iam699030.gmail.modeltop.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import iam699030.gmail.modeltop.R
import iam699030.gmail.modeltop.ui.theme.*

// ── Convenience accessor ───────────────────────────────────────────────────────
val colors: AppColors @Composable get() = LocalAppColors.current

// ── GlowingCard ───────────────────────────────────────────────────────────────

@Composable
fun GlowingCard(
    modifier: Modifier = Modifier,
    glowColor: Color = Color.Unspecified,
    containerColor: Color = Color.Unspecified,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val resolvedGlow      = if (glowColor == Color.Unspecified) MaterialTheme.colorScheme.primary else glowColor
    val resolvedContainer = if (containerColor == Color.Unspecified) LocalAppColors.current.surface else containerColor

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(listOf(
                        resolvedGlow.copy(alpha = 0.55f),
                        resolvedGlow.copy(alpha = 0.10f),
                        resolvedGlow.copy(alpha = 0.55f)
                    )),
                    shape = shape
                )
        )
        Column(
            modifier = Modifier
                .clip(shape)
                .background(resolvedContainer)
                .padding(16.dp),
            content = content
        )
    }
}

// ── StatusIndicator ───────────────────────────────────────────────────────────

@Composable
fun StatusIndicator(
    label: String,
    isOk: Boolean,
    detail: String? = null,
    modifier: Modifier = Modifier
) {
    val color = if (isOk) NeonGreen else NeonRed
    val icon  = if (isOk) Icons.Default.CheckCircle else Icons.Default.Cancel
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.4f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Row(
        modifier          = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = if (isOk) color else color.copy(alpha = pulse), modifier = Modifier.size(18.dp))
            Column {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.textPrimary, fontWeight = FontWeight.Medium)
                if (!detail.isNullOrBlank())
                    Text(detail, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textSecondary)
            }
        }
        Surface(shape = RoundedCornerShape(6.dp), color = color.copy(alpha = 0.15f)) {
            Text(
                text     = if (isOk) stringResource(R.string.status_ok) else stringResource(R.string.status_missing),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style    = MaterialTheme.typography.labelSmall,
                color    = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ── SectionHeader ─────────────────────────────────────────────────────────────

@Composable
fun SectionHeader(
    title: String,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier          = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null)
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = LocalAppColors.current.textPrimary, fontWeight = FontWeight.SemiBold)
        }
        action?.invoke()
    }
}

// ── CyberpunkButton ───────────────────────────────────────────────────────────

@Composable
fun CyberpunkButton(
    onClick: () -> Unit,
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    accentColor: Color = Color.Unspecified,
    enabled: Boolean = true
) {
    val resolved = if (accentColor == Color.Unspecified) MaterialTheme.colorScheme.primary else accentColor
    Button(
        onClick  = onClick,
        enabled  = enabled,
        modifier = modifier,
        colors   = ButtonDefaults.buttonColors(
            containerColor         = resolved.copy(alpha = 0.15f),
            contentColor           = resolved,
            disabledContainerColor = LocalAppColors.current.outline,
            disabledContentColor   = LocalAppColors.current.textDisabled
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (enabled) resolved.copy(alpha = 0.5f) else LocalAppColors.current.outline
        ),
        shape = RoundedCornerShape(10.dp)
    ) {
        if (icon != null) {
            Icon(icon, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

// ── Top app bar ───────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelTopTopBar(
    title: String,
    onNavigateUp: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = {
            Text(title, style = MaterialTheme.typography.titleLarge,
                color = LocalAppColors.current.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = {
            if (onNavigateUp != null)
                IconButton(onClick = onNavigateUp) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.btn_back),
                        tint = MaterialTheme.colorScheme.primary)
                }
        },
        actions = actions,
        colors  = TopAppBarDefaults.topAppBarColors(
            containerColor              = LocalAppColors.current.background,
            titleContentColor           = LocalAppColors.current.textPrimary,
            navigationIconContentColor  = MaterialTheme.colorScheme.primary,
            actionIconContentColor      = MaterialTheme.colorScheme.primary
        )
    )
}

// ── InfoChip ──────────────────────────────────────────────────────────────────

@Composable
fun InfoChip(
    label: String,
    value: String,
    color: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val resolved = if (color == Color.Unspecified) MaterialTheme.colorScheme.primary else color
    val c = LocalAppColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(resolved.copy(alpha = 0.08f))
            .border(1.dp, resolved.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = resolved,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ── LoadingOverlay ────────────────────────────────────────────────────────────

@Composable
fun LoadingOverlay(message: String = "") {
    val c = LocalAppColors.current
    Box(
        modifier = Modifier.fillMaxSize().background(c.background.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            if (message.isNotBlank())
                Text(message, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
    }
}

// ── EmptyState ────────────────────────────────────────────────────────────────

@Composable
fun EmptyState(
    icon: ImageVector = Icons.Default.Inbox,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    val c = LocalAppColors.current
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = c.textDisabled, modifier = Modifier.size(56.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = c.textSecondary)
        if (subtitle != null)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textDisabled,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

// ── Bottom navigation ─────────────────────────────────────────────────────────

@Composable
fun ModelTopBottomNav(selectedIndex: Int, rootOk: Boolean, onItemSelected: (Int) -> Unit) {
    val items = listOf(
        Triple(stringResource(R.string.tab_dashboard), Icons.Default.Dashboard,  0),
        Triple(stringResource(R.string.tab_apps),      Icons.Default.Apps,        1),
        Triple(stringResource(R.string.tab_store),     Icons.Default.Store,       2),
        Triple(stringResource(R.string.tab_manager),   Icons.Default.Tune,        3)
    )
    val c = LocalAppColors.current
    NavigationBar(containerColor = c.surface, tonalElevation = 0.dp) {
        items.forEach { (label, icon, idx) ->
            val enabled = idx == 0 || rootOk
            NavigationBarItem(
                selected = selectedIndex == idx,
                enabled  = enabled,
                onClick  = { if (enabled) onItemSelected(idx) },
                icon     = { Icon(icon, label) },
                label    = { Text(label, fontSize = 10.sp) },
                colors   = NavigationBarItemDefaults.colors(
                    selectedIconColor   = MaterialTheme.colorScheme.primary,
                    selectedTextColor   = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = c.textSecondary,
                    unselectedTextColor = c.textSecondary,
                    indicatorColor      = MaterialTheme.colorScheme.primaryContainer,
                    disabledIconColor   = c.textSecondary.copy(alpha = 0.35f),
                    disabledTextColor   = c.textSecondary.copy(alpha = 0.35f)
                )
            )
        }
    }
}
