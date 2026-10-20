package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.example.i18n.Fmt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.R
import com.example.ui.components.FitText
import com.example.data.model.BatteryInfo
import com.example.ui.components.AppIcon
import com.example.ui.components.IconTile
import com.example.ui.components.LegendDot
import com.example.ui.components.PulseCard
import com.example.ui.components.PulseIconButton
import com.example.ui.components.PulseProgressBar
import com.example.ui.components.ScreenOnOffRing
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedControl
import com.example.ui.components.StatusChip
import com.example.ui.theme.PulseAmber
import com.example.ui.theme.PulseAqua
import com.example.ui.theme.PulseBlue
import com.example.ui.theme.PulseGreen
import com.example.ui.theme.PulsePeriwinkle
import com.example.ui.theme.PulseViolet
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.ScreenPulseViewModel
import com.example.data.model.DeviceIdentity
import com.example.ui.components.DeviceShowcase
import java.text.SimpleDateFormat
import java.util.*

// ─────────────────────────────────────────────────────────────────────────
// Entry point
// ─────────────────────────────────────────────────────────────────────────

@Composable
fun DashboardScreen(
    viewModel: ScreenPulseViewModel,
    onNavigateToApps: () -> Unit,
    onOpenAnalytics: ((androidx.compose.ui.geometry.Offset) -> Unit)? = null,
    returningFromAnalytics: Boolean = false,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (val state = uiState) {
            is MainUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 3.dp)
                }
            }
            is MainUiState.Success -> {
                if (!state.hasPermission) {
                    PermissionOnboarding(onRequestPermission = {
                        val intent = try {
                            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                        } catch (e: Exception) {
                            Intent(Settings.ACTION_SETTINGS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                        }
                        context.startActivity(intent)
                    })
                } else {
                    val isDark by viewModel.isDarkTheme.collectAsState()
                    val notificationMode by viewModel.lockScreenNotificationMode.collectAsState()

                    val pendingNotificationMode = remember { mutableStateOf("off") }

                    // Android 13+ requires this runtime permission before any notification —
                    // including our lock-screen summary — can actually be shown.
                    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        if (granted) {
                            viewModel.setLockScreenNotificationMode(context, pendingNotificationMode.value)
                        }
                    }

                    val onSetNotificationMode: (String) -> Unit = { mode ->
                        if (mode == "off" || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                            viewModel.setLockScreenNotificationMode(context, mode)
                        } else {
                            val alreadyGranted = androidx.core.content.ContextCompat.checkSelfPermission(
                                context, android.Manifest.permission.POST_NOTIFICATIONS
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (alreadyGranted) {
                                viewModel.setLockScreenNotificationMode(context, mode)
                            } else {
                                pendingNotificationMode.value = mode
                                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }

                    DashboardContent(
                        state = state,
                        onRefresh = { viewModel.refreshStats() },
                        onNavigateToApps = onNavigateToApps,
                        onOpenAnalytics = onOpenAnalytics,
                        returningFromAnalytics = returningFromAnalytics,
                        isDarkTheme = isDark,
                        onToggleTheme = { viewModel.toggleDarkTheme(context) },
                        notificationMode = notificationMode,
                        onSetNotificationMode = onSetNotificationMode
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────
// Permission onboarding
// ─────────────────────────────────────────────────────────────────────────

@Composable
fun PermissionOnboarding(onRequestPermission: () -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Soft brand halo behind the illustration
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Image(
                painter = painterResource(id = R.drawable.img_permission_pulse_1783019355690),
                contentDescription = stringResource(R.string.perm_image_desc),
                modifier = Modifier
                    .size(148.dp)
                    .clip(RoundedCornerShape(36.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(36.dp))
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        StatusChip(
            text = stringResource(R.string.perm_on_device),
            color = MaterialTheme.colorScheme.primary,
            icon = Icons.Outlined.Lock
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.perm_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.perm_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp
        )
        Spacer(modifier = Modifier.height(28.dp))
        Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
        ) {
            Icon(imageVector = Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(stringResource(R.string.action_allow), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
    }
}

// ─────────────────────────────────────────────────────────────────────────
// Main content
// ─────────────────────────────────────────────────────────────────────────

@Composable
fun DashboardContent(
    state: MainUiState.Success,
    onRefresh: () -> Unit,
    onNavigateToApps: () -> Unit,
    onOpenAnalytics: ((androidx.compose.ui.geometry.Offset) -> Unit)? = null,
    returningFromAnalytics: Boolean = false,
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    notificationMode: String = "off",
    onSetNotificationMode: (String) -> Unit = {}
) {
    // No fade-in when the ring transition brings the page back: it is already revealing it.
    var visible by remember { mutableStateOf(returningFromAnalytics) }
    LaunchedEffect(Unit) { visible = true }

    val context = LocalContext.current
    var nameVersion by remember { mutableIntStateOf(0) } // bumped when the name is edited
    var editingName by remember { mutableStateOf(false) }
    var choosingLanguage by remember { mutableStateOf(false) }
    if (choosingLanguage) {
        LanguageDialog(
            current = remember { com.example.i18n.AppLanguage.get(context) },
            onSelect = { tag ->
                choosingLanguage = false
                if (tag != com.example.i18n.AppLanguage.get(context)) {
                    com.example.i18n.AppLanguage.set(context, tag)
                    com.example.widget.ScreenPulseWidgetProvider.updateAllWidgets(context)
                    // Re-created activity picks the language up in attachBaseContext.
                    context.findActivity()?.recreate()
                }
            },
            onDismiss = { choosingLanguage = false }
        )
    }
    val identity by produceState(initialValue = remember { DeviceIdentity.quick() }, nameVersion) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { DeviceIdentity.resolve(context) }
    }
    if (editingName) {
        DeviceNameDialog(
            current = identity,
            isCustom = remember { DeviceIdentity.hasCustomName(context) },
            onSave = { brand, model ->
                DeviceIdentity.setCustomName(context, brand, model)
                nameVersion++
                editingName = false
                com.example.widget.ScreenPulseWidgetProvider.updateAllWidgets(context)
            },
            onReset = {
                DeviceIdentity.clearCustomName(context)
                nameVersion++
                editingName = false
                com.example.widget.ScreenPulseWidgetProvider.updateAllWidgets(context)
            },
            onDismiss = { editingName = false }
        )
    }
    val showcase3d = com.example.ui.components.rememberShowcase3D()
    // How far the showcase has scrolled off the top (0 → 1), read by its animation layers.
    val listState = rememberLazyListState()
    val showcaseProgress: () -> Float = {
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "showcase" }
        when {
            item != null && item.size > 0 -> (-item.offset.toFloat() / item.size).coerceIn(0f, 1f)
            listState.firstVisibleItemIndex > 2 -> 1f
            else -> 0f
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) // short: a long fade/slide-in made the home screen feel late
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)
        ) {
            item { DashboardHeader(isDarkTheme, onToggleTheme, onRefresh, onLanguage = { choosingLanguage = true }) }
            item { WidgetDiagnosticBanner() }
            // The person's own phone with the "since last charge" ring on its screen
            // (replaces the old ring card; battery % and time since charge moved in too).
            item(key = "showcase") {
                DeviceShowcase(
                    identity = identity,
                    batteryPct = state.batteryInfo.percentage,
                    sinceChargeMs = state.timeSinceLastChargeMs,
                    health = state.batteryInfo.health,
                    temperatureC = state.batteryInfo.temperature,
                    screenOnMs = state.screenOnTimeMs,
                    screenOffMs = state.screenOffTimeMs,
                    scrollProgress = showcaseProgress,
                    view3d = showcase3d,
                    isDark = isDarkTheme,
                    onEditName = { editingName = true },
                    onPhoneTap = onOpenAnalytics,
                    returning = returningFromAnalytics
                )
            }
            item { TwoStatCardsRow(state) }
            if (state.appUsageList.isNotEmpty()) {
                item { MostUsedAppsCard(state, onNavigateToApps) }
            }
            item { BatteryInfoCard(state, onRefresh) }
            item {
                LockScreenNotificationCard(
                    currentMode = notificationMode,
                    onSelectMode = onSetNotificationMode
                )
            }
            item { BackgroundMediaAccessCard() }
            item { WidgetPreviewsSection(state, isDarkTheme) }
            item {
                Text(
                    stringResource(R.string.footer_copyright),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 16.dp)
                )
            }
        }
    }
}

private fun android.content.Context.findActivity(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

/** The app's language, independent of the phone's (AppLanguage); each in its own name. */
@Composable
private fun LanguageDialog(current: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language_title)) },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(com.example.i18n.AppLanguage.options.size) { index ->
                    val (tag, name) = com.example.i18n.AppLanguage.options[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(tag) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = tag == current, onClick = { onSelect(tag) })
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (tag.isEmpty()) stringResource(R.string.language_system) else name,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

/** Lets the person type their phone's real brand and model when detection is off. */
@Composable
private fun DeviceNameDialog(
    current: DeviceIdentity,
    isCustom: Boolean,
    onSave: (brand: String, model: String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var brand by remember { mutableStateOf(current.brand) }
    var model by remember { mutableStateOf(current.model) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.device_name_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.device_name_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it.take(24) },
                    label = { Text(stringResource(R.string.device_name_brand)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it.take(32) },
                    label = { Text(stringResource(R.string.device_name_model)) },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(brand, model) },
                enabled = brand.isNotBlank()
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (isCustom) {
                    TextButton(onClick = onReset) { Text(stringResource(R.string.device_name_auto)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    )
}

@Composable
private fun DashboardHeader(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onRefresh: () -> Unit,
    onLanguage: () -> Unit
) {
    // Purely presentational: today's date as a small overline above the wordmark.
    val today = remember {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
            .replaceFirstChar { it.uppercase() }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = today,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(listOf(PulseBlue, PulseAqua))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_widget_pulse),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "ScreenPulse",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = (-0.6).sp
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(
                icon = Icons.Outlined.Language,
                contentDescription = stringResource(R.string.language_title),
                onClick = onLanguage
            )
            Spacer(modifier = Modifier.width(10.dp))
            RoundIconButton(
                icon = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                contentDescription = stringResource(if (isDarkTheme) R.string.theme_to_light else R.string.theme_to_dark),
                onClick = onToggleTheme
            )
            Spacer(modifier = Modifier.width(10.dp))
            RoundIconButton(
                icon = Icons.Default.Refresh,
                contentDescription = stringResource(R.string.action_refresh),
                onClick = onRefresh
            )
        }
    }
}

@Composable
private fun RoundIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    PulseIconButton(icon = icon, contentDescription = contentDescription, onClick = onClick)
}

@Composable
private fun TwoStatCardsRow(state: MainUiState.Success) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard(
            title = stringResource(R.string.screen_off_time),
            value = formatTime(state.screenOffTimeMs),
            icon = Icons.Outlined.VisibilityOff,
            modifier = Modifier.weight(1f),
            accentColor = PulseViolet
        )
        StatCard(
            title = stringResource(R.string.unlocks),
            value = "${state.unlockCount}",
            subtitle = stringResource(R.string.unlocks_unit),
            icon = Icons.Outlined.LockOpen,
            modifier = Modifier.weight(1f),
            accentColor = PulseAmber
        )
    }
}

@Composable
private fun MostUsedAppsCard(state: MainUiState.Success, onNavigateToApps: () -> Unit) {
    DashboardSectionCard {
        SectionHeader(
            icon = Icons.Outlined.Apps,
            title = stringResource(R.string.most_used_apps),
            trailing = {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .clickable { onNavigateToApps() }
                        .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.see_all),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        )
        Spacer(modifier = Modifier.height(18.dp))

        val topApps = state.appUsageList.sortedByDescending { it.screenTimeSinceChargeMs }.take(4)
        val maxUsage = topApps.maxOfOrNull { it.screenTimeSinceChargeMs }?.coerceAtLeast(1L) ?: 1L

        topApps.forEachIndexed { index, app ->
            MostUsedAppRow(app.appName, app.icon, app.screenTimeSinceChargeMs, app.percentageOfTotal, maxUsage)
            if (index != topApps.lastIndex) Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MostUsedAppRow(
    appName: String,
    icon: android.graphics.drawable.Drawable?,
    usageMs: Long,
    percentage: Double,
    maxUsage: Long
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(icon = icon, contentDescription = appName, size = 42.dp, imageSize = 30.dp, corner = 14.dp)

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = appName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatTime(usageMs),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            PulseProgressBar(
                progress = (usageMs.toFloat() / maxUsage.toFloat()).coerceIn(0.02f, 1f),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.share_of_total, percentage),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BatteryInfoCard(state: MainUiState.Success, onRefresh: () -> Unit) {
    DashboardSectionCard {
        SectionHeader(
            icon = Icons.Outlined.BatteryChargingFull,
            title = stringResource(R.string.battery_info),
            accent = PulseGreen,
            trailing = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onRefresh() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Left: vertical battery illustration + big percentage
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VerticalBatteryIcon(
                    percentage = state.batteryInfo.percentage,
                    isCharging = state.batteryInfo.isCharging,
                    modifier = Modifier.size(width = 30.dp, height = 54.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = Fmt.percent(LocalContext.current, state.batteryInfo.percentage),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StatusChip(
                        text = state.batteryInfo.chargingStatus,
                        color = if (state.batteryInfo.isCharging) PulseAmber else PulseGreen
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Right: compact 3-row info list
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CompactStatRow(stringResource(R.string.temperature), String.format(Locale.getDefault(), "%.1f°C", state.batteryInfo.temperature))
                CompactStatRow(stringResource(R.string.voltage), String.format(Locale.getDefault(), "%.2f V", state.batteryInfo.voltage))
                CompactStatRow(stringResource(R.string.battery_health), state.batteryInfo.health)
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        Spacer(modifier = Modifier.height(16.dp))

        // Equal tiles: short label on top, big value below — nothing wraps onto a second
        // line (the old icon + long-label rows wrapped and left the grid uneven).
        val info = state.batteryInfo
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val unplugged = info.lastUnpluggedTimeMs
                MetricTile(
                    label = stringResource(R.string.metric_unplugged),
                    value = if (unplugged > 0) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(unplugged)) else "—",
                    caption = if (unplugged > 0) stringResource(R.string.metric_ago, formatTime((System.currentTimeMillis() - unplugged).coerceAtLeast(0L))) else stringResource(R.string.metric_unknown_lower),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                MetricTile(
                    label = stringResource(R.string.metric_used),
                    value = Fmt.percent(LocalContext.current, info.batteryUsedSinceCharge),
                    caption = stringResource(R.string.metric_this_charge),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = stringResource(R.string.metric_est_cycles),
                    value = "~${info.cycleCount}",
                    progress = info.cycleProgressPct / 100f,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                MetricTile(
                    label = stringResource(R.string.metric_hw_cycles),
                    value = if (info.hardwareCycleCount >= 0) "${info.hardwareCycleCount}" else "—",
                    caption = stringResource(if (info.hardwareCycleCount >= 0) R.string.metric_from_phone else R.string.metric_not_supported),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.metric_plug_ins),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${info.plugInCount}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    progress: Float? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        FitText(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, minScale = 0.8f)
        Spacer(modifier = Modifier.height(2.dp))
        FitText(text = value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        if (progress != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
        if (caption != null) {
            FitText(text = caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, minScale = 0.85f)
        }
    }
}

@Composable
private fun CompactStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The label gives way (two lines) so the value never breaks into pieces.
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
        Spacer(modifier = Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
    }
}

/** Realistic vertical battery illustration that fills proportionally to charge level. */
@Composable
private fun VerticalBatteryIcon(percentage: Int, isCharging: Boolean, modifier: Modifier = Modifier) {
    val fillColor = if (isCharging) PulseAmber else PulseGreen
    val outlineColor = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = modifier) {
        val capHeight = size.height * 0.08f
        val bodyTop = capHeight
        val bodyHeight = size.height - capHeight
        val cornerRadius = CornerRadius(size.width * 0.28f, size.width * 0.28f)

        // Cap (the little nub on top)
        drawRoundRect(
            color = outlineColor.copy(alpha = 0.45f),
            topLeft = Offset(size.width * 0.3f, 0f),
            size = Size(size.width * 0.4f, capHeight + 2f),
            cornerRadius = CornerRadius(3f, 3f)
        )

        // Outline
        drawRoundRect(
            color = outlineColor.copy(alpha = 0.35f),
            topLeft = Offset(0f, bodyTop),
            size = Size(size.width, bodyHeight),
            cornerRadius = cornerRadius,
            style = Stroke(width = 2.5f)
        )

        // Fill, from the bottom up, with a soft vertical gradient
        val inset = 5f
        val fillHeight = (bodyHeight - inset * 2) * (percentage.coerceIn(0, 100) / 100f)
        val fillTop = bodyTop + bodyHeight - inset - fillHeight
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(fillColor, fillColor.copy(alpha = 0.7f)),
                startY = fillTop,
                endY = fillTop + fillHeight.coerceAtLeast(4f)
            ),
            topLeft = Offset(inset, fillTop),
            size = Size(size.width - inset * 2, fillHeight.coerceAtLeast(4f)),
            cornerRadius = CornerRadius(size.width * 0.2f, size.width * 0.2f)
        )
    }
}

/** Shared rounded card shell used by every dashboard section below the hero card. */
@Composable
private fun DashboardSectionCard(content: @Composable ColumnScope.() -> Unit) {
    PulseCard(modifier = Modifier.fillMaxWidth(), content = content)
}

// ─────────────────────────────────────────────────────────────────────────
// Reusable pieces
// ─────────────────────────────────────────────────────────────────────────

@Composable
fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accentColor: Color = PulseViolet,
    subtitle: String? = null
) {
    PulseCard(
        modifier = modifier,
        contentPadding = PaddingValues(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = icon, tint = accentColor)
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.8f))
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(text = title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            FitText(text = value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f, fill = false))
            if (subtitle != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
    }
}

fun formatTime(timeMs: Long): String = com.example.i18n.Fmt.duration(timeMs)

// ─────────────────────────────────────────────────────────────────────────
// In-app "Widget Örnekleri" preview panel — shows what the real home-screen
// widgets look like, using the same live data as the rest of the app.
// These are plain Compose mockups for preview purposes, not the actual
// AppWidget RemoteViews (those live in com.example.widget).
// ─────────────────────────────────────────────────────────────────────────

@Composable
private fun WidgetPreviewsSection(state: MainUiState.Success, isDark: Boolean) {
    val context = LocalContext.current
    // The same phone still the real widgets use (saved by the 3D showcase), if made yet.
    val phone = remember(state.timeSinceLastChargeMs / 60_000) {
        val file = java.io.File(context.filesDir, com.example.widget.ScreenPulseWidgetProvider.PHONE_IMAGE_FILE)
        if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.path)?.asImageBitmap() else null
    }
    val battery = Fmt.percent(context, state.batteryInfo.percentage)
    val sot = formatTime(state.screenOnTimeMs)
    val since = formatTime(state.timeSinceLastChargeMs)
    // Same colours as the real widgets, which follow the app theme.
    val stageText = if (isDark) Color(0xFFF1F4FA) else Color(0xFF0E1220)
    val stageDim = if (isDark) Color(0xFFAAB3C8) else Color(0xFF4E5668)
    val stageCaption = if (isDark) Color(0xFF7F8AA6) else Color(0xFF7A8499)
    val stageBlue = if (isDark) Color(0xFF7EA2FF) else Color(0xFF2F5BFF)
    val identity = remember { com.example.data.model.DeviceIdentity.quick() }.let { quick ->
        produceState(quick) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.example.data.model.DeviceIdentity.resolve(context)
            }
        }.value
    }
    val deviceCaption = "${identity.brand} ${identity.model}".uppercase(Locale.ROOT)

    Column {
        SectionHeader(
            icon = Icons.Outlined.Widgets,
            title = stringResource(R.string.widget_examples),
            accent = PulseViolet,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 14.dp)
        )

        // All seven sizes, in the same layout as the real widgets (com.example.widget).
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Bottom,
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            item {
                WidgetPreviewFrame(label = "4x2", width = 240.dp, height = 120.dp, isDark = isDark) {
                    Column(modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp)) {
                        PreviewCaption(deviceCaption, stageCaption)
                        Spacer(Modifier.height(2.dp))
                        StageRing(isDark, state, 58.dp)
                        Spacer(Modifier.height(2.dp))
                        FitText(stringResource(R.string.w_battery_since, battery, since), color = stageDim, fontSize = 9.5.sp)
                        FitText(stringResource(R.string.w_est_cycles_x, "~${state.batteryInfo.cycleCount}"), color = stageCaption, fontSize = 8.5.sp)
                    }
                    PreviewPhone(isDark, phone, state, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp, top = 6.dp, bottom = 6.dp).fillMaxHeight())
                }
            }
            item {
                WidgetPreviewFrame(label = "4x4", width = 240.dp, height = 240.dp, isDark = isDark) {
                    // Top block, then the ring in whatever height is left, then the two lines
                    // pinned to the bottom: with a large system font nothing runs off the card.
                    Column(modifier = Modifier.fillMaxHeight().fillMaxWidth(0.58f).padding(start = 14.dp, top = 14.dp, bottom = 12.dp)) {
                        PreviewCaption(stringResource(R.string.showcase_caption), stageCaption)
                        FitText(identity.brand, color = stageText, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        FitText(identity.model, color = stageText, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Spacer(Modifier.height(4.dp))
                        FitText(battery, color = stageText, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            StageRing(isDark, state, minOf(70.dp, maxHeight, maxWidth))
                        }
                        Spacer(Modifier.height(4.dp))
                        FitText(stringResource(R.string.w_off_temp, formatTime(state.screenOffTimeMs), state.batteryInfo.temperature), color = stageDim, fontSize = 8.5.sp)
                        FitText(stringResource(R.string.w_cycles_short, "~${state.batteryInfo.cycleCount}", "${state.batteryInfo.plugInCount}"), color = stageCaption, fontSize = 8.5.sp)
                    }
                    PreviewPhone(isDark, phone, state, Modifier.align(Alignment.CenterEnd).padding(end = 4.dp, top = 20.dp, bottom = 20.dp).fillMaxHeight())
                }
            }
            item {
                WidgetPreviewFrame(label = "2x4", width = 120.dp, height = 240.dp, isDark = isDark) {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        PreviewPhone(isDark, phone, state, Modifier.fillMaxWidth().weight(1f))
                        PreviewCaption(deviceCaption, stageCaption)
                        StageRing(isDark, state, 56.dp)
                        FitText("$battery · $since", color = stageDim, fontSize = 9.sp)
                    }
                }
            }
            item {
                WidgetPreviewFrame(label = "2x2", width = 120.dp, height = 120.dp, isDark = isDark) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        StageRing(isDark, state, 70.dp)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(battery, color = stageText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(" · $since", color = stageDim, fontSize = 8.5.sp, modifier = Modifier.padding(bottom = 2.dp))
                        }
                    }
                }
            }
            item {
                WidgetPreviewFrame(label = "1x4", width = 60.dp, height = 240.dp, isDark = isDark) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        StageRing(isDark, state, 44.dp, showText = false)
                        Spacer(Modifier.height(8.dp))
                        Text(battery, color = stageText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.w_screen), color = stageDim, fontSize = 8.5.sp)
                        FitText(sot, color = stageBlue, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 3.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.w_since), color = stageDim, fontSize = 8.5.sp)
                        FitText(since, color = stageText, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 3.dp))
                    }
                }
            }
            item {
                WidgetPreviewFrame(label = "4x1", width = 240.dp, height = 60.dp, isDark = isDark) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StageRing(isDark, state, 40.dp, showText = false)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(battery, color = stageText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            FitText(stringResource(R.string.w_screen_on_since, sot, since), color = stageDim, fontSize = 9.sp)
                        }
                    }
                }
            }
            item {
                WidgetPreviewFrame(label = "2x1", width = 120.dp, height = 60.dp, isDark = isDark) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StageRing(isDark, state, 38.dp, showText = false)
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(battery, color = stageText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            FitText(stringResource(R.string.w_x_on, sot), color = stageBlue, fontSize = 9.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewCaption(text: String, color: Color) {
    Text(text, color = color, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, maxLines = 1)
}

/** The real widgets' phone still if the 3D showcase has saved one, else the ring. */
@Composable
private fun PreviewPhone(isDark: Boolean, phone: androidx.compose.ui.graphics.ImageBitmap?, state: MainUiState.Success, modifier: Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (phone != null) {
            androidx.compose.foundation.Image(bitmap = phone, contentDescription = null, modifier = Modifier.fillMaxHeight())
        } else {
            StageRing(isDark, state, 70.dp)
        }
    }
}

/** The app's ring, recoloured for the widgets' dark stage whatever the app theme is. */
@Composable
private fun StageRing(isDark: Boolean, state: MainUiState.Success, size: androidx.compose.ui.unit.Dp, showText: Boolean = true) {
    MaterialTheme(
        colorScheme = if (isDark) MaterialTheme.colorScheme.copy(
            onSurface = Color(0xFFF1F4FA),
            onSurfaceVariant = Color(0xFFAAB3C8),
            surfaceContainerHigh = Color(0xFF1C2742)
        ) else MaterialTheme.colorScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        if (showText) {
            ScreenOnOffRing(state.screenOnTimeMs, state.screenOffTimeMs, Modifier.size(size))
        } else {
            // Ring only: the compact ring's centre text would not fit at this size.
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                ScreenOnOffRing(state.screenOnTimeMs, state.screenOffTimeMs, Modifier.size(size))
                Box(Modifier.size(size * 0.62f).clip(CircleShape).background(if (isDark) Color(0xFF0B1226) else Color(0xFFEEF2FB)))
            }
        }
    }
}

/** A widget-sized tile on the same dark stage as the real widgets (widget_background.xml). */
@Composable
private fun WidgetPreviewFrame(
    label: String,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    isDark: Boolean,
    content: @Composable BoxScope.() -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(width)
                .height(height)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        if (isDark) listOf(Color(0xFF0A1226), Color(0xFF070B16), Color(0xFF05070D))
                        else listOf(Color(0xFFF6F8FC), Color(0xFFEEF2FB), Color(0xFFE8EDF8))
                    )
                )
                .background(
                    Brush.radialGradient(
                        listOf(if (isDark) Color(0xFF13244D) else Color(0xFFD9E4FF), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(width.value * 2f, height.value * 0.6f),
                        radius = 400f
                    )
                )
                .border(1.dp, if (isDark) Color(0xFF1D2A48) else Color(0xFFD9E1F0), RoundedCornerShape(24.dp)),
            content = content
        )
        Spacer(Modifier.height(8.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BackgroundMediaAccessCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var hasAccess by remember { mutableStateOf(false) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    // Re-check whenever the screen resumes (e.g. coming back from the settings page
    // after granting/revoking access), not just once on first composition.
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasAccess = android.provider.Settings.Secure.getString(
                    context.contentResolver, "enabled_notification_listeners"
                )?.contains(context.packageName) ?: false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PulseCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            icon = Icons.Outlined.MusicNote,
            title = stringResource(R.string.media_title),
            accent = Color(0xFFF472B6)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            stringResource(R.string.media_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))

        if (hasAccess) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = PulseGreen,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    stringResource(R.string.media_granted),
                    style = MaterialTheme.typography.labelMedium,
                    color = PulseGreen,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Button(
                onClick = {
                    context.startActivity(
                        Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    )
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(stringResource(R.string.action_allow), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Lets the person choose how (or whether) the compact battery + screen-time summary
 * shows up as a notification — which, depending on their OEM's own notification
 * display settings (the "Hatırlatma modu" screen in system settings), can then also
 * surface on the lock screen / AOD. Deliberately a picker, not a single switch: the
 * person explicitly asked for both an always-on and a battery-friendlier periodic
 * option to choose between here in the app.
 */
@Composable
private fun LockScreenNotificationCard(
    currentMode: String,
    onSelectMode: (String) -> Unit
) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.lock_title),
            accent = PulseAmber
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            stringResource(R.string.lock_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))

        val options = listOf(
            Triple("off", stringResource(R.string.lock_off), Icons.Outlined.NotificationsOff),
            Triple("continuous", stringResource(R.string.lock_continuous), Icons.Outlined.Bolt),
            Triple("periodic", stringResource(R.string.lock_periodic), Icons.Outlined.Schedule)
        )

        SegmentedControl(
            options = options.map { it.second },
            icons = options.map { it.third },
            selectedIndex = options.indexOfFirst { it.first == currentMode },
            onSelect = { index -> onSelectMode(options[index].first) }
        )

        if (currentMode == "continuous") {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                stringResource(R.string.lock_continuous_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (currentMode == "periodic") {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                stringResource(R.string.lock_periodic_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Temporary diagnostic banner: shows the last widget update error (if any) directly
 * inside the app, so problems can be reported without needing a computer or adb.
 * Reads from the same SharedPreferences the widget provider writes to on failure.
 */
@Composable
private fun WidgetDiagnosticBanner() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("widget_diag", android.content.Context.MODE_PRIVATE) }
    // Deliberately NOT using remember for the value itself — re-read fresh every time
    // this composes so a widget error captured after the app was last opened still shows.
    val lastError = prefs.getString("last_error", null)

    if (!lastError.isNullOrBlank()) {
        PulseCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(16.dp),
            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.widget_update_error),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                lastError.take(500),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                fontSize = 11.sp
            )
        }
    }
}
