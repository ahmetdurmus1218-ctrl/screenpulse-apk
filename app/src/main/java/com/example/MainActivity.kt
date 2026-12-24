package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.Apps
import com.example.ui.icons.BarChart
import com.example.ui.icons.Dashboard
import com.example.ui.icons.Widgets
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.AnalyticsChartsScreen
import com.example.ui.screens.AppUsageScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WidgetsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ScreenPulseViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

enum class ScreenRoute(
    val route: String,
    @androidx.annotation.StringRes val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", R.string.nav_summary, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    APPS("apps", R.string.nav_apps, Icons.Filled.Apps, Icons.Outlined.Apps),
    CHARTS("charts", R.string.nav_analytics, Icons.Filled.BarChart, Icons.Outlined.BarChart),
    SETTINGS("settings", R.string.settings_title, Icons.Filled.Settings, Icons.Outlined.Settings),
    WIDGETS("widgets", R.string.widgets_title, Icons.Filled.Widgets, Icons.Outlined.Widgets)
}

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: ScreenPulseViewModel

    // Home-screen 3D showcase, created right away so its page (three.js) loads while the
    // stats are still being computed, instead of only once the home screen first shows.
    private var showcase3d: com.example.ui.components.Showcase3DView? = null

    // Real-time Power Unplug/Plug State Broadcast Listener
    private val powerStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val app = context.applicationContext as ScreenPulseApplication
            val repo = app.repository

            CoroutineScope(Dispatchers.IO).launch {
                repo.checkAndUpdateChargeTransition()

                // Refresh statistics immediately
                launch(Dispatchers.Main) {
                    viewModel.refreshStats()
                }
            }
        }
    }

    // The app's own language choice (AppLanguage), applied to everything this activity shows.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.example.i18n.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // The splash stays only until the first home-screen data is ready (capped at 1.2s);
        // it used to be held a fixed 650ms on top of that, delaying everything.
        var splashTimedOut = false
        splashScreen.setKeepOnScreenCondition {
            !splashTimedOut && (!::viewModel.isInitialized || viewModel.uiState.value is com.example.ui.viewmodel.MainUiState.Loading)
        }
        android.os.Handler(mainLooper).postDelayed({ splashTimedOut = true }, 1200)
        splashScreen.setOnExitAnimationListener { splashScreenView ->
            splashScreenView.view.animate()
                .alpha(0f)
                .setDuration(300)
                .withEndAction { splashScreenView.remove() }
                .start()
        }

        val app = application as ScreenPulseApplication
        val factory = ScreenPulseViewModel.Factory(app.repository, app.settingsManager)
        val vm by viewModels<ScreenPulseViewModel> { factory }
        viewModel = vm

        // Register power listeners
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        // Android 13+ (API 33) requires RECEIVER_EXPORTED/RECEIVER_NOT_EXPORTED to be
        // specified explicitly, otherwise registerReceiver() throws a SecurityException
        // at runtime. This app's targetSdk is 36, so this flag is mandatory.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(powerStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(powerStateReceiver, filter)
        }

        val showcase = try {
            com.example.ui.components.Showcase3DView(this)
        } catch (_: Throwable) {
            null // no WebView on this device: the home screen falls back to the drawn phone
        }
        showcase3d = showcase
        // The 3D view goes into the window itself, above the Compose UI (ShowcaseHost).
        val host = showcase?.let {
            com.example.ui.components.ShowcaseHost(it, findViewById(android.R.id.content), lifecycleScope)
        }

        setContent {
            val isDark by viewModel.isDarkTheme.collectAsState()
            MyApplicationTheme(darkTheme = isDark) {
                CompositionLocalProvider(
                    com.example.ui.components.LocalShowcase3D provides showcase,
                    com.example.ui.components.LocalShowcaseHost provides host
                ) {
                    MainContainer(viewModel = viewModel)
                }
            }
        }
        host?.attach() // after setContent, so it sits above the Compose view
    }

    override fun onPause() {
        super.onPause()
        showcase3d?.setPaused(true)
    }

    override fun onResume() {
        super.onResume()
        showcase3d?.setPaused(false)
        // Auto-refresh when returning to app (useful if permission granted in settings)
        viewModel.checkPermissionAndRefresh()
    }

    override fun onDestroy() {
        super.onDestroy()
        showcase3d?.let { (it.parent as? android.view.ViewGroup)?.removeView(it); it.destroy() }
        showcase3d = null
        try {
            unregisterReceiver(powerStateReceiver)
        } catch (e: Exception) {
            // Ignore if not registered
        }
    }
}

@Composable
fun MainContainer(viewModel: ScreenPulseViewModel) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    // The showcase phone's product-detail view (ShowcaseHost).
    val host = com.example.ui.components.LocalShowcaseHost.current
    // The Analytics charts' detail view (ChartDetail.kt), drawn over everything.
    val chartDetail = remember { com.example.ui.screens.ChartDetailController() }
    val showcase3d = com.example.ui.components.LocalShowcase3D.current
    val uiState by viewModel.uiState.collectAsState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val topInset = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(density)
    val bottomInset = androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(density)
    val detail = (uiState as? com.example.ui.viewmodel.MainUiState.Success)?.let {
        com.example.ui.components.detailJson(it, topInset, bottomInset)
    }
    // Read at the tap: the pages below may keep an older lambda.
    val detailNow by androidx.compose.runtime.rememberUpdatedState(detail)
    // Refreshed while it's open: its texts follow (the ring on the phone does by itself).
    if (host != null && detail != null) LaunchedEffect(host, detail.first) { host.updateItems(detail.first) }
    // Analytics opens from the detail view (and keeps Back to the home screen).
    if (host != null) LaunchedEffect(host) {
        host.onMore = { navController.navigate(ScreenRoute.CHARTS.route) { launchSingleTop = true } }
    }
    androidx.activity.compose.BackHandler(enabled = host?.detailOpen == true) { host?.close() }
    // The 3D phone sits above the pages: hide it the moment another page is chosen.
    LaunchedEffect(currentRoute) { host?.setRouteShown(currentRoute == null || currentRoute == ScreenRoute.DASHBOARD.route) }
    val goTo = { route: String ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                // Floating icon-only pill. navigationBarsPadding keeps it clear of the system
                // gesture/3-button bar now that the activity draws edge-to-edge.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .navigationBarsPadding()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Analytics is reached from the showcase phone, not from here.
                    val screens = listOf(ScreenRoute.DASHBOARD, ScreenRoute.APPS)
                    val selectedIndex = screens.indexOfFirst { it.route == currentRoute }
                    val primary = MaterialTheme.colorScheme.primary
                    val view = LocalView.current
                    val itemWidth = 76.dp
                    val itemHeight = 52.dp
                    // The lit pill slides to the chosen item; on Analytics nothing is lit.
                    val indicatorX by animateDpAsState(
                        targetValue = itemWidth * selectedIndex.coerceAtLeast(0),
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
                        label = "navIndicatorX"
                    )
                    val indicatorAlpha by animateFloatAsState(
                        targetValue = if (selectedIndex >= 0) 1f else 0f,
                        label = "navIndicatorAlpha"
                    )
                    Box(
                        modifier = Modifier
                            .shadow(
                                elevation = 16.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black.copy(alpha = 0.35f),
                                spotColor = Color.Black.copy(alpha = 0.35f)
                            )
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .padding(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .offset(x = indicatorX)
                                .size(itemWidth, itemHeight)
                                .graphicsLayer { alpha = indicatorAlpha }
                                .shadow(12.dp, CircleShape, ambientColor = primary, spotColor = primary)
                                .clip(CircleShape)
                                .background(Brush.verticalGradient(listOf(lerp(primary, Color.White, 0.22f), primary)))
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            screens.forEach { screen ->
                                val selected = currentRoute == screen.route
                                val iconColor by androidx.compose.animation.animateColorAsState(
                                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    label = "navItemFg"
                                )
                                val interactionSource = remember { MutableInteractionSource() }
                                val isPressed by interactionSource.collectIsPressedAsState()
                                val scale by animateFloatAsState(
                                    targetValue = when {
                                        isPressed -> 0.84f
                                        selected -> 1.1f
                                        else -> 1f
                                    },
                                    animationSpec = spring(dampingRatio = 0.45f, stiffness = 700f),
                                    label = "navItemScale"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(itemWidth, itemHeight)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = interactionSource,
                                            indication = null,
                                            role = Role.Tab
                                        ) {
                                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                            // From Analytics (opened from the phone, above the home screen in the
                                            // back stack) Summary goes back down to the home screen.
                                            if (screen == ScreenRoute.DASHBOARD && navController.popBackStack(ScreenRoute.DASHBOARD.route, false)) return@clickable
                                            navController.navigate(screen.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                                        contentDescription = androidx.compose.ui.res.stringResource(screen.titleRes),
                                        tint = iconColor,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .graphicsLayer { scaleX = scale; scaleY = scale }
                                    )
                                }
                            }
                        }
                    }
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            // The home screen sinks back while the phone's detail view opens over it. Only
            // while the 3D view is out in the detail layer: inside a graphics layer (like
            // under a clip) the WebView is never drawn on some phones (seen on vivo), and
            // the app then falls back to the flat phone.
            val sink by animateFloatAsState(
                targetValue = if (host?.sunk == true) 1f else 0f,
                // Same curves and lengths as the phone's flight (scene.js): in quickly, back gently.
                animationSpec = if (host?.sunk == true) {
                    androidx.compose.animation.core.tween(720, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))
                } else {
                    androidx.compose.animation.core.tween(800, easing = androidx.compose.animation.core.CubicBezierEasing(0.65f, 0f, 0.35f, 1f))
                },
                label = "sink"
            )
            val chartSink = chartDetail.amount
            Box(modifier = Modifier.padding(innerPadding).then(
                if (host?.detailOpen == true || sink > 0f || chartSink > 0f) Modifier.graphicsLayer {
                    val p = maxOf(sink, chartSink)
                    val s = 1f - 0.06f * p
                    scaleX = s
                    scaleY = s
                    alpha = 1f - 0.85f * p
                } else Modifier
            )) {
            NavHost(
                navController = navController,
                startDestination = ScreenRoute.DASHBOARD.route,
                // Fade through: the old page leaves quickly and the new one fades in just after,
                // instead of the two cross-fading over each other. No zoom: the 3D phone is a
                // separate view over the home page and wouldn't follow it.
                enterTransition = { fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 70)) },
                exitTransition = { fadeOut(androidx.compose.animation.core.tween(90)) }
            ) {
                composable(ScreenRoute.DASHBOARD.route) {
                    DashboardScreen(
                        viewModel = viewModel,
                        // Both pages sit above the home screen in the back stack, so Back returns to it.
                        onOpenSettings = { navController.navigate(ScreenRoute.SETTINGS.route) { launchSingleTop = true } },
                        onOpenWidgets = { navController.navigate(ScreenRoute.WIDGETS.route) { launchSingleTop = true } },
                        // Tap on the showcase phone: its detail view opens from the card
                        // (without WebGL there is no 3D phone to open: straight to Analytics).
                        onOpenAnalytics = { _ ->
                            if (host == null || showcase3d == null || showcase3d.webGlFailed) {
                                // Temporary diagnostics: why the detail view could not open.
                                android.widget.Toast.makeText(
                                    navController.context,
                                    "3D: " + (showcase3d?.failReason?.ifEmpty { "off" } ?: "none") + " · " + BuildConfig.BUILD_ID,
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                                goTo(ScreenRoute.CHARTS.route)
                            } else detailNow?.let { (items, ui) -> host.open(items, ui) }
                        }
                    )
                }
                composable(ScreenRoute.APPS.route) {
                    AppUsageScreen(viewModel = viewModel)
                }
                composable(ScreenRoute.CHARTS.route) {
                    AnalyticsChartsScreen(viewModel = viewModel, detail = chartDetail)
                }
                composable(ScreenRoute.SETTINGS.route) {
                    SettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                }
                composable(ScreenRoute.WIDGETS.route) {
                    WidgetsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                }
            }
            }
        }
        com.example.ui.screens.ChartDetailHost(
            controller = chartDetail,
            uiState = uiState,
            loadRangeApps = viewModel::getAppUsageForRange,
            onOpenApps = {
                chartDetail.dismiss()
                goTo(ScreenRoute.APPS.route)
            }
        )
    }
}
