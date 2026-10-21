package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.DeviceIdentity
import com.example.i18n.Fmt
import com.example.ui.components.FitText
import com.example.ui.components.PulseCard
import com.example.ui.components.ScreenOnOffRing
import com.example.ui.components.SectionHeader
import com.example.ui.theme.PulseViolet
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.ScreenPulseViewModel
import com.example.widget.*
import kotlinx.coroutines.launch
import java.util.Locale

// ─────────────────────────────────────────────────────────────────────────
// Widget gallery — shows what the real home-screen widgets look like, using
// the same live data as the rest of the app, and pins the chosen one to the
// launcher. These are plain Compose mockups, not the actual AppWidget
// RemoteViews (those live in com.example.widget).
// ─────────────────────────────────────────────────────────────────────────

/** One widget size: its label, the provider the launcher pins, and the preview's size. */
private class WidgetSize(val label: String, val provider: Class<*>, val width: Dp, val height: Dp)

private val widgetSizes = listOf(
    WidgetSize("2x1", ScreenPulseWidgetProvider2x1::class.java, 120.dp, 60.dp),
    WidgetSize("4x1", ScreenPulseWidgetProvider4x1::class.java, 240.dp, 60.dp),
    WidgetSize("2x2", ScreenPulseWidgetProvider2x2::class.java, 120.dp, 120.dp),
    WidgetSize("4x2", ScreenPulseWidgetProvider4x2::class.java, 240.dp, 120.dp),
    WidgetSize("2x4", ScreenPulseWidgetProvider2x4::class.java, 120.dp, 240.dp),
    WidgetSize("4x4", ScreenPulseWidgetProvider4x4::class.java, 240.dp, 240.dp),
    WidgetSize("1x4", ScreenPulseWidgetProvider1x4::class.java, 60.dp, 240.dp)
)

/** Widgets page, opened from the strip on the home screen. */
@Composable
fun WidgetsScreen(
    viewModel: ScreenPulseViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val isDark by viewModel.isDarkTheme.collectAsState()
    WidgetsContent(state = uiState as? MainUiState.Success, isDark = isDark, onBack = onBack, modifier = modifier)
}

/** The Widgets page itself, without the ViewModel (also rendered by the screenshot tests). */
@Composable
fun WidgetsContent(
    state: MainUiState.Success?,
    isDark: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PageHeader(title = stringResource(R.string.widgets_title), onBack = onBack)
        if (state != null) {
            WidgetGalleryCard(state, isDark)
        } else {
            Box(modifier = Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 3.dp)
            }
        }
    }
}

/** The home screen's one-line way into the widget gallery. */
@Composable
fun WidgetsStrip(state: MainUiState.Success, isDark: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    PulseCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .size(96.dp, 48.dp)
                    .widgetStage(isDark, 96.dp, 48.dp, 14.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StageRing(isDark, state, 30.dp, showText = false)
                Spacer(modifier = Modifier.width(6.dp))
                FitText(
                    Fmt.percent(context, state.batteryInfo.percentage),
                    color = if (isDark) Color(0xFFF1F4FA) else Color(0xFF0E1220),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.widgets_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    stringResource(R.string.widgets_caption, widgetSizes.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Size chips, one widget at a time in a swipeable pager, and the add button. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun WidgetGalleryCard(state: MainUiState.Success, isDark: Boolean) {
    val context = LocalContext.current
    val data = rememberPreviewData(state, isDark)
    val pager = rememberPagerState(initialPage = widgetSizes.indexOfFirst { it.label == "4x2" }) { widgetSizes.size }
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary

    PulseCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            icon = Icons.Outlined.Widgets,
            title = stringResource(R.string.widgets_title),
            caption = stringResource(R.string.widgets_caption, widgetSizes.size),
            accent = PulseViolet
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            widgetSizes.forEachIndexed { index, size ->
                val selected = pager.currentPage == index
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) primary else Color.Transparent)
                        .border(1.dp, if (selected) primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { scope.launch { pager.animateScrollToPage(index) } }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        size.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Every page as tall as the tallest widget, each preview centred in it: no
        // ragged row of different heights.
        HorizontalPager(
            state = pager,
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxWidth().height(240.dp)
        ) { page ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                WidgetPreview(widgetSizes[page], state, isDark, data)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            repeat(widgetSizes.size) { index ->
                val selected = pager.currentPage == index
                val width by animateDpAsState(if (selected) 18.dp else 7.dp, label = "pagerDot")
                Box(
                    modifier = Modifier
                        .size(width, 7.dp)
                        .clip(CircleShape)
                        .background(if (selected) primary else MaterialTheme.colorScheme.outline)
                )
            }
        }

        val canPin = remember { canPinWidgets(context) }
        if (canPin) {
            Button(
                onClick = { pinWidget(context, widgetSizes[pager.currentPage]) },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primary),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.widget_add), fontWeight = FontWeight.SemiBold)
            }
        } else {
            // Launchers without pinning (and Android before 8): the person adds it themselves.
            Text(
                stringResource(R.string.widget_add_manual),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun canPinWidgets(context: Context): Boolean =
    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
        runCatching { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }.getOrDefault(false)

/** Asks the launcher to add this size; it shows its own confirmation. */
private fun pinWidget(context: Context, size: WidgetSize) {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
    AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, size.provider), null, null)
}

/** Live values every preview shows, worked out once for the whole gallery. */
private class PreviewData(
    val phone: ImageBitmap?,
    val battery: String,
    val sot: String,
    val since: String,
    val stageText: Color,
    val stageDim: Color,
    val stageCaption: Color,
    val stageBlue: Color,
    val identity: DeviceIdentity,
    val deviceCaption: String
)

@Composable
private fun rememberPreviewData(state: MainUiState.Success, isDark: Boolean): PreviewData {
    val context = LocalContext.current
    // The same phone still the real widgets use (saved by the 3D showcase), if made yet.
    val phone = remember(state.timeSinceLastChargeMs / 60_000, isDark) {
        val file = ScreenPulseWidgetProvider.phoneImageFile(context, light = !isDark)
        if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.path)?.asImageBitmap() else null
    }
    val identity by produceState(remember { DeviceIdentity.quick() }) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { DeviceIdentity.resolve(context) }
    }
    // Same colours as the real widgets, which follow the app theme.
    return PreviewData(
        phone = phone,
        battery = Fmt.percent(context, state.batteryInfo.percentage),
        sot = formatTime(state.screenOnTimeMs),
        since = formatTime(state.timeSinceLastChargeMs),
        stageText = if (isDark) Color(0xFFF1F4FA) else Color(0xFF0E1220),
        stageDim = if (isDark) Color(0xFFAAB3C8) else Color(0xFF4E5668),
        stageCaption = if (isDark) Color(0xFF7F8AA6) else Color(0xFF7A8499),
        stageBlue = if (isDark) Color(0xFF7EA2FF) else Color(0xFF2F5BFF),
        identity = identity,
        deviceCaption = "${identity.brand} ${identity.model}".uppercase(Locale.ROOT)
    )
}

/** One size, laid out like the real widget (com.example.widget). */
@Composable
private fun WidgetPreview(size: WidgetSize, state: MainUiState.Success, isDark: Boolean, data: PreviewData) = with(data) {
    when (size.label) {
        "4x2" -> WidgetPreviewFrame(size, isDark) {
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
        "4x4" -> WidgetPreviewFrame(size, isDark) {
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
        "2x4" -> WidgetPreviewFrame(size, isDark) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                PreviewPhone(isDark, phone, state, Modifier.fillMaxWidth().weight(1f))
                PreviewCaption(deviceCaption, stageCaption)
                StageRing(isDark, state, 56.dp)
                FitText("$battery · $since", color = stageDim, fontSize = 9.sp)
            }
        }
        "2x2" -> WidgetPreviewFrame(size, isDark) {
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
        "1x4" -> WidgetPreviewFrame(size, isDark) {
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
        "4x1" -> WidgetPreviewFrame(size, isDark) {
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
        "2x1" -> WidgetPreviewFrame(size, isDark) {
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
        else -> Unit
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

/** A widget-sized tile on the same stage as the real widgets (widget_background.xml). */
@Composable
private fun WidgetPreviewFrame(
    size: WidgetSize,
    isDark: Boolean,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier.size(size.width, size.height).widgetStage(isDark, size.width, size.height, 24.dp),
        content = content
    )
}

private fun Modifier.widgetStage(isDark: Boolean, width: Dp, height: Dp, corner: Dp): Modifier = this
    .clip(RoundedCornerShape(corner))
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
    .border(1.dp, if (isDark) Color(0xFF1D2A48) else Color(0xFFD9E1F0), RoundedCornerShape(corner))

