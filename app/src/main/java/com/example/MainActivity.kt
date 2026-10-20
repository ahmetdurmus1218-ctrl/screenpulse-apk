package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.AnalyticsChartsScreen
import com.example.ui.screens.AppUsageScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.ScreenPulseViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import com.example.ui.components.ZoomSource
import com.example.ui.components.ZoomTarget
import com.example.ui.components.ZoomTransitionState
import androidx.compose.ui.graphics.luminance

enum class ScreenRoute(
    val route: String,
    @androidx.annotation.StringRes val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", R.string.nav_summary, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    APPS("apps", R.string.nav_apps, Icons.Filled.Apps, Icons.Outlined.Apps),
    CHARTS("charts", R.string.nav_analytics, Icons.Filled.BarChart, Icons.Outlined.BarChart)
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

        setContent {
            val isDark by viewModel.isDarkTheme.collectAsState()
            MyApplicationTheme(darkTheme = isDark) {
                CompositionLocalProvider(com.example.ui.components.LocalShowcase3D provides showcase) {
                    MainContainer(viewModel = viewModel)
                }
            }
        }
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
    val zoom = com.example.ui.components.rememberZoomTransitionState()
    val reducedMotion = com.example.ui.components.rememberReducedMotion()
    val scope = rememberCoroutineScope()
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
                // Floating pill nav. navigationBarsPadding keeps it clear of the system
                // gesture/3-button bar now that the activity draws edge-to-edge.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .navigationBarsPadding()
                        .padding(horizontal = 28.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = 16.dp,
                                shape = RoundedCornerShape(32.dp),
                                ambientColor = Color.Black.copy(alpha = 0.35f),
                                spotColor = Color.Black.copy(alpha = 0.35f)
                            )
                            .clip(RoundedCornerShape(32.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(32.dp))
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val screens = listOf(ScreenRoute.DASHBOARD, ScreenRoute.APPS, ScreenRoute.CHARTS)
                        screens.forEach { screen ->
                            val selected = currentRoute == screen.route
                            val bgColor by androidx.compose.animation.animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                label = "navItemBg"
                            )
                            val fgColor by androidx.compose.animation.animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                label = "navItemFg"
                            )
                            val interactionSource = remember { MutableInteractionSource() }
                            val isPressed by interactionSource.collectIsPressedAsState()
                            val scale by animateFloatAsState(
                                targetValue = if (isPressed) 0.88f else 1f,
                                animationSpec = spring(dampingRatio = 0.5f, stiffness = 800f),
                                label = "navItemScale"
                            )
                            Row(
                                modifier = Modifier
                                    .graphicsLayer { scaleX = scale; scaleY = scale }
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(bgColor)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null
                                    ) {
                                        zoom.enteredByZoom = false
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                    .animateContentSize()
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                                    contentDescription = androidx.compose.ui.res.stringResource(screen.titleRes),
                                    tint = fgColor,
                                    modifier = Modifier.size(22.dp)
                                )
                                if (selected) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = androidx.compose.ui.res.stringResource(screen.titleRes),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = fgColor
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
            NavHost(
                navController = navController,
                startDestination = ScreenRoute.DASHBOARD.route,
                modifier = Modifier.padding(innerPadding),
                // During the zoom both screens stay fully drawn; ZoomSource/ZoomTarget move them.
                enterTransition = { if (zoom.active) EnterTransition.None else fadeIn() },
                exitTransition = { if (zoom.active) ExitTransition.None else fadeOut() }
            ) {
                composable(ScreenRoute.DASHBOARD.route) {
                    ZoomSource(zoom) {
                        DashboardScreen(
                            viewModel = viewModel,
                            onNavigateToApps = { goTo(ScreenRoute.APPS.route) },
                            // Tap on the showcase phone: its screen grows into Analytics.
                            onOpenAnalytics = { card ->
                                if (reducedMotion) {
                                    goTo(ScreenRoute.CHARTS.route)
                                } else if (!zoom.active) scope.launch {
                                    zoom.cardRect = card
                                    zoom.active = true
                                    delay(ZoomTransitionState.DIVE_LEAD_MS) // the 3D phone flies in first
                                    zoom.enteredByZoom = true
                                    goTo(ScreenRoute.CHARTS.route)
                                    delay(ZoomTransitionState.ZOOM_MS + 120L)
                                    zoom.active = false
                                }
                            },
                            returningFromAnalytics = zoom.returning
                        )
                    }
                }
                composable(ScreenRoute.APPS.route) {
                    AppUsageScreen(viewModel = viewModel)
                }
                composable(ScreenRoute.CHARTS.route) {
                    // Back after opening it from the phone: shrink back into the phone's screen.
                    BackHandler(enabled = zoom.enteredByZoom && !zoom.active) {
                        scope.launch {
                            zoom.active = true
                            zoom.returning = true
                            zoom.enteredByZoom = false
                            navController.popBackStack()
                            delay(ZoomTransitionState.ZOOM_MS + 120L)
                            zoom.active = false
                            zoom.returning = false
                        }
                    }
                    ZoomTarget(zoom, light = MaterialTheme.colorScheme.background.luminance() > 0.5f) {
                        AnalyticsChartsScreen(viewModel = viewModel)
                    }
                }
            }
        }
    }
}
