package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.FrameLayout
import androidx.annotation.LayoutRes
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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

// ─────────────────────────────────────────────────────────────────────────
// Widget gallery — shows what the real home-screen widgets look like, using
// the same live data as the rest of the app, and pins the chosen one to the
// launcher. These are plain Compose mockups, not the actual AppWidget
// RemoteViews (those live in com.example.widget).
// ─────────────────────────────────────────────────────────────────────────

/** One widget size: its label, the provider the launcher pins, its layout and its cells. */
private class WidgetSize(val label: String, val provider: Class<*>, @LayoutRes val layout: Int, val columns: Int, val rows: Int) {
    // A typical launcher cell (as in LocaleScreenshotTest): the real widget's size on a home screen.
    val width: Dp get() = (columns * 80).dp
    val height: Dp get() = (rows * 92).dp
}

private val widgetSizes = listOf(
    WidgetSize("2x1", ScreenPulseWidgetProvider2x1::class.java, R.layout.widget_2x1, 2, 1),
    WidgetSize("4x1", ScreenPulseWidgetProvider4x1::class.java, R.layout.widget_4x1, 4, 1),
    WidgetSize("2x2", ScreenPulseWidgetProvider2x2::class.java, R.layout.widget_2x2, 2, 2),
    WidgetSize("4x2", ScreenPulseWidgetProvider4x2::class.java, R.layout.widget_4x2, 4, 2),
    WidgetSize("2x4", ScreenPulseWidgetProvider2x4::class.java, R.layout.widget_2x4, 2, 4),
    WidgetSize("4x4", ScreenPulseWidgetProvider4x4::class.java, R.layout.widget_4x4, 4, 4),
    WidgetSize("1x4", ScreenPulseWidgetProvider1x4::class.java, R.layout.widget_1x4, 1, 4)
)

/** The pager's height: every widget is shrunk to fit its page, keeping its proportions. */
private val PREVIEW_H = 260.dp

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
    // Tablets and landscape: a readable width, centred; the margins still scroll the page.
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val side = com.example.ui.components.Adaptive.side(maxWidth, com.example.ui.components.Adaptive.MAX_SINGLE)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(start = side, end = side, top = 16.dp, bottom = 32.dp),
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
    val identity by produceState(remember { DeviceIdentity.quick() }) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { DeviceIdentity.resolve(context) }
    }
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

        // Every page the same height, each preview centred in it: no ragged row of
        // different heights.
        HorizontalPager(
            state = pager,
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxWidth().height(PREVIEW_H)
        ) { page ->
            BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                WidgetPreview(widgetSizes[page], state, isDark, identity, maxWidth, maxHeight)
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

/**
 * The real widget (the same RemoteViews the launcher shows), laid out at its home-screen
 * size and shrunk to fit the page, so it looks and fits exactly as it will when added.
 */
@Composable
private fun WidgetPreview(
    size: WidgetSize,
    state: MainUiState.Success,
    isDark: Boolean,
    identity: DeviceIdentity,
    maxWidth: Dp,
    maxHeight: Dp
) {
    val context = LocalContext.current
    val views = remember(size, state, isDark, identity) {
        val provider = ScreenPulseWidgetProvider()
        val metrics = provider.widgetMetrics(context, state.batteryInfo)
        runCatching {
            provider.populateWidgetViews(
                context = context,
                targetLayoutResId = size.layout,
                batteryInfo = state.batteryInfo,
                identity = identity,
                screenOnMs = state.screenOnTimeMs,
                screenOffMs = state.screenOffTimeMs,
                timeSinceChargeMs = state.timeSinceLastChargeMs,
                metric = metrics.first(),
                allMetrics = metrics,
                isDark = isDark
            )
        }.getOrNull()
    }
    val scale = minOf(1f, maxWidth / size.width, maxHeight / size.height)
    Box(modifier = Modifier.size(size.width * scale, size.height * scale), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { FrameLayout(it) },
            update = { host ->
                host.removeAllViews()
                if (views != null) {
                    runCatching { views.apply(context, host) }.getOrNull()?.let {
                        host.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                    }
                }
            },
            modifier = Modifier
                .requiredSize(size.width, size.height)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        )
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

