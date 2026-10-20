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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.R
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
import java.text.SimpleDateFormat
import java.util.*

// ─────────────────────────────────────────────────────────────────────────
// Entry point
// ─────────────────────────────────────────────────────────────────────────

@Composable
fun DashboardScreen(
    viewModel: ScreenPulseViewModel,
    onNavigateToApps: () -> Unit,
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
                contentDescription = "Kullanım İzni Görseli",
                modifier = Modifier
                    .size(148.dp)
                    .clip(RoundedCornerShape(36.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(36.dp))
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        StatusChip(
            text = "Yalnızca cihazınızda",
            color = MaterialTheme.colorScheme.primary,
            icon = Icons.Outlined.Lock
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Kullanım Erişimi Gerekli",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "ScreenPulse; ekran açık kalma süresini, pil sağlığını ve uygulama kullanım verilerini güvenli Android sistem API'leri ile yalnızca cihazınızda takip eder. Hiçbir kişisel veri cihazınızdan dışarı çıkmaz.",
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
            Text("İzin Ver", fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    notificationMode: String = "off",
    onSetNotificationMode: (String) -> Unit = {}
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(400)) + slideInVertically(tween(400)) { it / 10 }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)
        ) {
            item { DashboardHeader(isDarkTheme, onToggleTheme, onRefresh) }
            item { WidgetDiagnosticBanner() }
            item { HeroRingCard(state) }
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
                    "© 2026 ScreenPulseDev — Tüm hakları saklıdır",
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

@Composable
private fun DashboardHeader(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onRefresh: () -> Unit
) {
    // Purely presentational: today's date as a small overline above the wordmark.
    val today = remember {
        SimpleDateFormat("EEEE, d MMMM", Locale("tr")).format(Date())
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
                icon = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                contentDescription = if (isDarkTheme) "Açık temaya geç" else "Koyu temaya geç",
                onClick = onToggleTheme
            )
            Spacer(modifier = Modifier.width(10.dp))
            RoundIconButton(
                icon = Icons.Default.Refresh,
                contentDescription = "Yenile",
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
private fun HeroRingCard(state: MainUiState.Success) {
    val heroShape = RoundedCornerShape(32.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), heroShape)
    ) {
        // Ambient glow behind the ring
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp)
                .size(240.dp)
                .background(
                    Brush.radialGradient(
                        listOf(PulseBlue.copy(alpha = 0.22f), Color.Transparent)
                    )
                )
        )
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(22.dp))

            StatusChip(
                text = "Son Şarjdan Beri",
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = Icons.Outlined.Bolt
            )

            Spacer(modifier = Modifier.height(18.dp))

            Box(contentAlignment = Alignment.TopCenter) {
                ScreenOnOffRing(
                    screenOnMs = state.screenOnTimeMs,
                    screenOffMs = state.screenOffTimeMs,
                    modifier = Modifier.size(184.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                LegendDot(color = PulseBlue, label = "Ekran açık")
                LegendDot(color = PulsePeriwinkle.copy(alpha = 0.7f), label = "Ekran kapalı")
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroStat(
                    value = "${state.batteryInfo.percentage}%",
                    label = "Pil Seviyesi",
                    icon = Icons.Outlined.BatteryStd,
                    accent = PulseGreen,
                    modifier = Modifier.weight(1f)
                )
                HeroStat(
                    value = formatTime(state.timeSinceLastChargeMs),
                    label = "Şarjdan Beri",
                    icon = Icons.Outlined.Schedule,
                    accent = PulseAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroStat(
    value: String,
    label: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon = icon, tint = accent, size = 34.dp, iconSize = 17.dp, corner = 11.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TwoStatCardsRow(state: MainUiState.Success) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard(
            title = "Ekran Kapalı Süresi",
            value = formatTime(state.screenOffTimeMs),
            icon = Icons.Outlined.VisibilityOff,
            modifier = Modifier.weight(1f),
            accentColor = PulseViolet
        )
        StatCard(
            title = "Kilit Açma",
            value = "${state.unlockCount}",
            subtitle = "Açılış",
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
            title = "En Çok Kullanılan Uygulamalar",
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
                        "Tümünü Gör",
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
                text = String.format(Locale.getDefault(), "Toplamın %%%.1f'i", percentage),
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
            title = "Pil Bilgisi",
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
                        contentDescription = "Yenile",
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
                        text = "${state.batteryInfo.percentage}%",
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
                CompactStatRow("Sıcaklık", String.format(Locale.getDefault(), "%.1f°C", state.batteryInfo.temperature))
                CompactStatRow("Voltaj", String.format(Locale.getDefault(), "%.2f V", state.batteryInfo.voltage))
                CompactStatRow("Pil Sağlığı", state.batteryInfo.health)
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
                    label = "Fişten çekilme",
                    value = if (unplugged > 0) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(unplugged)) else "—",
                    caption = if (unplugged > 0) "${formatTime((System.currentTimeMillis() - unplugged).coerceAtLeast(0L))} önce" else "bilinmiyor",
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                MetricTile(
                    label = "Harcanan",
                    value = "%${info.batteryUsedSinceCharge}",
                    caption = "bu şarjda",
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "Tahmini döngü",
                    value = "~${info.cycleCount}",
                    progress = info.cycleProgressPct / 100f,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                MetricTile(
                    label = "Donanım döngüsü",
                    value = if (info.hardwareCycleCount >= 0) "${info.hardwareCycleCount}" else "—",
                    caption = if (info.hardwareCycleCount >= 0) "telefonun verdiği" else "desteklenmiyor",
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
                    text = "Fişe takma sayısı",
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
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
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
            Text(text = caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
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
fun GridBatteryMetrics(info: BatteryInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            BatteryMetricItem("Pil Tüketimi", "${info.batteryUsedSinceCharge}%", Icons.Outlined.TrendingDown, Modifier.weight(1f))
            BatteryMetricItem("Sıcaklık", String.format(Locale.getDefault(), "%.1f°C", info.temperature), Icons.Outlined.Thermostat, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            BatteryMetricItem("Voltaj", String.format(Locale.getDefault(), "%.2f V", info.voltage), Icons.Outlined.ElectricBolt, Modifier.weight(1f))
            BatteryMetricItem("Pil Sağlığı", info.health, Icons.Outlined.HealthAndSafety, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            BatteryMetricItem(
                "Sağlık Döngüsü (Tahmini)",
                "~${info.cycleCount} (sonraki: %${info.cycleProgressPct})",
                Icons.Outlined.Cached,
                Modifier.weight(1f)
            )
            BatteryMetricItem(
                "Donanım Döngüsü",
                if (info.hardwareCycleCount >= 0) "${info.hardwareCycleCount}" else "Desteklenmiyor",
                Icons.Outlined.Memory,
                Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            BatteryMetricItem(
                "Fişe Takma Sayısı",
                "${info.plugInCount}",
                Icons.Outlined.Power,
                Modifier.weight(1f)
            )
            val dateStr = if (info.lastUnpluggedTimeMs > 0) {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(info.lastUnpluggedTimeMs))
            } else "Bilinmiyor"
            BatteryMetricItem("Fişten Çekilme", dateStr, Icons.Outlined.Power, Modifier.weight(1f))
        }
    }
}

@Composable
fun BatteryMetricItem(label: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Row(modifier = modifier.padding(4.dp), verticalAlignment = Alignment.Top) {
        IconTile(icon = icon, tint = MaterialTheme.colorScheme.primary, size = 40.dp, iconSize = 19.dp, corner = 13.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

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
        Text(text = title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(text = value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            if (subtitle != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
    }
}

fun formatTime(timeMs: Long): String {
    val totalMinutes = (timeMs / 1000) / 60
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}sa ${minutes}dk" else "${minutes}dk"
}

// ─────────────────────────────────────────────────────────────────────────
// In-app "Widget Örnekleri" preview panel — shows what the real home-screen
// widgets look like, using the same live data as the rest of the app.
// These are plain Compose mockups for preview purposes, not the actual
// AppWidget RemoteViews (those live in com.example.widget).
// ─────────────────────────────────────────────────────────────────────────

@Composable
private fun WidgetPreviewsSection(state: MainUiState.Success, isDark: Boolean) {
    val textPrimary = if (isDark) Color.White else Color(0xFF1A1A2E)
    val textDim = if (isDark) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.5f)
    val textDimmer = if (isDark) Color.White.copy(alpha = 0.6f) else Color.Black.copy(alpha = 0.6f)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f)

    Column {
        SectionHeader(
            icon = Icons.Outlined.Widgets,
            title = "Widget Örnekleri",
            accent = PulseViolet,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 14.dp)
        )

        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            item {
                WidgetPreviewFrame(label = "4x2 Widget", width = 220.dp, height = 110.dp, isDark = isDark) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Outlined.WbSunny, null, tint = Color(0xFFFFC857), modifier = Modifier.align(Alignment.Start).size(14.dp))
                            MiniRing(state, size = 62.dp, isDark = isDark)
                        }
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
                            Text("%${state.batteryInfo.percentage}", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Pil Seviyesi", color = textDim, fontSize = 8.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(formatTime(state.timeSinceLastChargeMs), color = Color(0xFF7A97FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("Şarjdan Beri", color = textDim, fontSize = 8.sp)
                        }
                    }
                }
            }
            item {
                WidgetPreviewFrame(label = "2x2 Widget", width = 130.dp, height = 130.dp, isDark = isDark) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        MiniRing(state, size = 66.dp, isDark = isDark)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("%${state.batteryInfo.percentage}", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(Modifier.width(4.dp))
                            MiniBatteryIcon(state.batteryInfo.percentage, isDark = isDark)
                        }
                    }
                }
            }
            item {
                WidgetPreviewFrame(label = "2x4 Widget", width = 130.dp, height = 220.dp, isDark = isDark) {
                    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WbSunny, null, tint = Color(0xFFFFC857), modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Son Şarjdan Beri", color = textDimmer, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.weight(1f))
                        Text(formatTime(state.screenOnTimeMs), color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        Text("Ekran Açık Süresi", color = Color(0xFF7A97FF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        HorizontalDivider(color = dividerColor)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("%${state.batteryInfo.percentage}", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Spacer(Modifier.width(4.dp))
                            MiniBatteryIcon(state.batteryInfo.percentage, isDark = isDark)
                        }
                        Text("Pil Seviyesi", color = textDim, fontSize = 8.sp)
                    }
                }
            }
            item {
                WidgetPreviewFrame(label = "1x4 Widget", width = 88.dp, height = 220.dp, isDark = isDark) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.weight(1f))
                        MiniRing(state, size = 48.dp, isDark = isDark)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("%${state.batteryInfo.percentage}", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Spacer(Modifier.width(3.dp))
                            MiniBatteryIcon(state.batteryInfo.percentage, small = true, isDark = isDark)
                        }
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Outlined.Bolt, null, tint = Color(0xFFFFC857), modifier = Modifier.size(12.dp))
                        Text(
                            formatTime(state.timeSinceLastChargeMs),
                            color = Color(0xFF7A97FF),
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center
                        )
                        Text("Şarjdan Beri", color = textDim, fontSize = 7.sp)
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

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
                    Brush.linearGradient(
                        colors = if (isDark) {
                            listOf(Color(0xFF181B26), Color(0xFF12141C), Color(0xFF08090D))
                        } else {
                            listOf(Color(0xFFFFFFFF), Color(0xFFF7F8FC), Color(0xFFEDEFF7))
                        }
                    )
                )
                .border(
                    1.dp,
                    if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.1f),
                    RoundedCornerShape(24.dp)
                ),
            content = content
        )
        Spacer(Modifier.height(8.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MiniRing(state: MainUiState.Success, size: androidx.compose.ui.unit.Dp, isDark: Boolean) {
    val total = (state.screenOnTimeMs + state.screenOffTimeMs).toFloat()
    val onPct = if (total > 0) state.screenOnTimeMs / total else 0f
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = size.toPx() * 0.12f
            drawArc(
                color = Color(0xFF6F98FF).copy(alpha = 0.25f),
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = Color(0xFF2B66FF),
                startAngle = -90f, sweepAngle = 360f * onPct, useCenter = false,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Text(
            formatTime(state.screenOnTimeMs),
            color = if (isDark) Color.White else Color(0xFF1A1A2E),
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.16f).sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun MiniBatteryIcon(percentage: Int, small: Boolean = false, isDark: Boolean = true) {
    val w = if (small) 16.dp else 20.dp
    val h = if (small) 8.dp else 10.dp
    Canvas(modifier = Modifier.size(width = w, height = h)) {
        val bodyRight = size.width - 3f
        drawRoundRect(
            color = if (isDark) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.5f),
            topLeft = Offset(0f, 0f),
            size = Size(bodyRight, size.height),
            cornerRadius = CornerRadius(2f, 2f),
            style = Stroke(width = 1.5f)
        )
        drawRoundRect(
            color = Color(0xFF00C853),
            topLeft = Offset(2f, 2f),
            size = Size((bodyRight - 4f) * (percentage / 100f), size.height - 4f),
            cornerRadius = CornerRadius(1f, 1f)
        )
    }
}

/**
 * Prompts for Notification Access, the one permission that lets us see real background
 * media playback (e.g. YouTube/Spotify running with the screen off) via MediaSession —
 * something regular screen-time tracking can never see, since it only knows about apps
 * that were actually visible on screen.
 */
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
            title = "Arka Plan Medya Takibi",
            accent = Color(0xFFF472B6)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "YouTube, Spotify gibi uygulamaların ekran kapalıyken arka planda çalma süresini görmek için Bildirim Erişimi izni gerekir.",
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
                    "İzin verildi — takip aktif",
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
                Text("İzin Ver", fontWeight = FontWeight.SemiBold)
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
            title = "Kilit Ekranı Bildirimi",
            accent = PulseAmber
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Pil % ve ekran açık süresini bildirim olarak gösterir. Cihazınızın bildirim ayarlarından kilit ekranı/AOD'de görünmesini açabilirsiniz.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))

        val options = listOf(
            Triple("off", "Kapalı", Icons.Outlined.NotificationsOff),
            Triple("continuous", "Sürekli Açık", Icons.Outlined.Bolt),
            Triple("periodic", "Periyodik", Icons.Outlined.Schedule)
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
                "Sürekli açık modda bildirim her zaman görünür kalır ve yaklaşık her dakika güncellenir.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (currentMode == "periodic") {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Periyodik modda bildirim yaklaşık 15 dakikada bir güncellenir, daha az pil kullanır.",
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
                    "Widget güncellemesi hata verdi:",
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
