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
import com.example.ui.icons.BatteryChargingFull
import com.example.ui.icons.DarkMode
import com.example.ui.icons.ErrorOutline
import com.example.ui.icons.LightMode
import com.example.ui.icons.LockOpen
import com.example.ui.icons.OpenInNew
import com.example.ui.icons.VisibilityOff
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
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
import kotlinx.coroutines.launch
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
    onOpenSettings: () -> Unit,
    onOpenWidgets: () -> Unit,
    onOpenAnalytics: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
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

                    DashboardContent(
                        state = state,
                        onRefresh = { viewModel.refreshStats() },
                        onOpenSettings = onOpenSettings,
                        onOpenWidgets = onOpenWidgets,
                        onOpenAnalytics = onOpenAnalytics,
                        isDarkTheme = isDark,
                        onToggleTheme = { viewModel.toggleDarkTheme(context) }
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
            // Tablets: the text and button keep a phone's width, centred.
            .padding(horizontal = maxOf(24.dp, (maxWidth - 480.dp) / 2), vertical = 32.dp),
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
    onOpenSettings: () -> Unit = {},
    onOpenWidgets: () -> Unit = {},
    onOpenAnalytics: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {}
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val context = LocalContext.current
    var nameVersion by remember { mutableIntStateOf(0) } // bumped when the name is edited
    var editingName by remember { mutableStateOf(false) }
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

    // The person's own phone with the "since last charge" ring on its screen
    // (replaces the old ring card; battery % and time since charge moved in too).
    val showcase: @Composable () -> Unit = {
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
            onPhoneTap = onOpenAnalytics
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) // short: a long fade/slide-in made the home screen feel late
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Phones: one column. Wider (tablet portrait, foldable, landscape): the stats in two
        // columns under the phone. Widest (tablet landscape): the phone beside the stats.
        val twoColumns = com.example.ui.components.Adaptive.twoColumns(maxWidth)
        val sideBySide = com.example.ui.components.Adaptive.sideBySide(maxWidth)
        val max = if (twoColumns) com.example.ui.components.Adaptive.MAX_WIDE else com.example.ui.components.Adaptive.MAX_SINGLE
        val gap = com.example.ui.components.Adaptive.GAP
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(horizontal = com.example.ui.components.Adaptive.listSides(maxWidth, max).first),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = com.example.ui.components.Adaptive.contentPadding(maxWidth, max, top = 16.dp, bottom = 32.dp)
        ) {
            item { DashboardHeader(isDarkTheme, onToggleTheme, onRefresh, onOpenSettings) }
            item { WidgetDiagnosticBanner() }
            when {
                sideBySide -> item(key = "showcase") {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        Column(modifier = Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                            showcase()
                            TwoStatCardsRow(state)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                            BatteryInfoCard(state, onRefresh)
                            WidgetsStrip(state, isDarkTheme, onClick = onOpenWidgets)
                        }
                    }
                }
                twoColumns -> {
                    item(key = "showcase") { showcase() }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                                StatCardsColumn(state)
                                WidgetsStrip(state, isDarkTheme, onClick = onOpenWidgets)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                BatteryInfoCard(state, onRefresh)
                            }
                        }
                    }
                }
                else -> {
                    item(key = "showcase") { showcase() }
                    item { TwoStatCardsRow(state) }
                    item { BatteryInfoCard(state, onRefresh) }
                    item { WidgetsStrip(state, isDarkTheme, onClick = onOpenWidgets) }
                }
            }
            item {
                Text(
                    stringResource(R.string.footer_copyright) + "\n" + com.example.BuildConfig.VERSION_NAME + " · " + com.example.BuildConfig.BUILD_ID,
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
        title = { Text(com.example.ui.components.deviceString(R.string.device_name_title, R.string.device_name_title_tablet)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    com.example.ui.components.deviceString(R.string.device_name_hint, R.string.device_name_hint_tablet),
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
    onOpenSettings: () -> Unit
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
                icon = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.settings_title),
                onClick = onOpenSettings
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

/** The same two cards one under the other (two-column layout: beside the battery card). */
@Composable
private fun StatCardsColumn(state: MainUiState.Success) {
    Column(verticalArrangement = Arrangement.spacedBy(com.example.ui.components.Adaptive.GAP)) {
        StatCard(
            title = stringResource(R.string.screen_off_time),
            value = formatTime(state.screenOffTimeMs),
            icon = Icons.Outlined.VisibilityOff,
            modifier = Modifier.fillMaxWidth(),
            accentColor = PulseViolet
        )
        StatCard(
            title = stringResource(R.string.unlocks),
            value = "${state.unlockCount}",
            subtitle = stringResource(R.string.unlocks_unit),
            icon = Icons.Outlined.LockOpen,
            modifier = Modifier.fillMaxWidth(),
            accentColor = PulseAmber
        )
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
        val context = LocalContext.current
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
                // Tap to type the count the phone itself shows (e.g. Samsung's Battery
                // information page); the estimate then continues from that number.
                var editCycles by remember { mutableStateOf(false) }
                MetricTile(
                    label = stringResource(R.string.metric_est_cycles),
                    value = "~${info.cycleCount}",
                    progress = info.cycleProgressPct / 100f,
                    caption = if (info.cycleFromUserBase) stringResource(R.string.metric_cycles_your_number)
                        else if (info.hardwareCycleCount < 0) stringResource(R.string.metric_cycles_tap_to_set) else null,
                    modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                        .clickable { editCycles = true }
                )
                if (editCycles) {
                    CycleBaseDialog(
                        current = if (info.cycleFromUserBase) info.cycleCount else null,
                        onSave = { count ->
                            editCycles = false
                            setCycleBase(context, count, onRefresh)
                        },
                        onDismiss = { editCycles = false }
                    )
                }
                MetricTile(
                    label = stringResource(R.string.metric_hw_cycles),
                    value = if (info.hardwareCycleCount >= 0) "${info.hardwareCycleCount}" else "—",
                    caption = if (info.hardwareCycleCount >= 0) com.example.ui.components.deviceString(R.string.metric_from_phone, R.string.metric_from_tablet) else stringResource(R.string.metric_not_supported),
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

/** Saves (or clears, with null) the cycle count typed from the phone's own battery page. */
private fun setCycleBase(context: android.content.Context, count: Int?, onDone: () -> Unit) {
    val app = context.applicationContext as? com.example.ScreenPulseApplication ?: return
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        app.settingsManager.setCycleBase(count)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { onDone() }
    }
}

@Composable
private fun CycleBaseDialog(current: Int?, onSave: (Int?) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current?.toString() ?: "") }
    val typed = com.example.data.battery.BatteryCycles.parseTyped(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(com.example.ui.components.deviceString(R.string.cycle_base_title, R.string.cycle_base_title_tablet)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    com.example.ui.components.deviceString(R.string.cycle_base_hint, R.string.cycle_base_hint_tablet),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter(Char::isDigit).take(5) },
                    label = { Text(stringResource(R.string.cycle_base_field)) },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                    )
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(typed) }, enabled = typed != null) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            Row {
                if (current != null) {
                    TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.cycle_base_clear)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        }
    )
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
        // The label gives way (two lines) so the value never breaks into pieces. A single word
        // too long for the space ("Temperature") would be cut in the middle: the text gets
        // smaller until every line ends between words (drawn only once it fits).
        val base = MaterialTheme.typography.bodySmall
        var fontSize by remember(label) { mutableStateOf(base.fontSize) }
        var fits by remember(label) { mutableStateOf(false) }
        Text(
            label,
            style = base.copy(fontSize = fontSize),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            modifier = Modifier.weight(1f, fill = false).drawWithContent { if (fits) drawContent() },
            onTextLayout = { r ->
                val cutsWord = (0 until r.lineCount - 1).any { i ->
                    val end = r.getLineEnd(i)
                    end in 1 until label.length && !label[end - 1].isWhitespace() && !label[end].isWhitespace() && label[end - 1] != '-'
                }
                if ((cutsWord || r.hasVisualOverflow) && fontSize.value > 8f) fontSize *= 0.92f else fits = true
            }
        )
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
