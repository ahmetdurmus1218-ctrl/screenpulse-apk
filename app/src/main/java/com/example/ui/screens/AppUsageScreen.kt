package com.example.ui.screens

import androidx.compose.ui.res.stringResource
import com.example.R
import android.graphics.drawable.Drawable
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.FilterList
import com.example.ui.icons.PieChart
import com.example.ui.icons.SortByAlpha
import com.example.ui.icons.Timer
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.model.AppUsageItem
import com.example.ui.components.AppIcon
import com.example.ui.components.IconTile
import com.example.ui.components.PulseCard
import com.example.ui.components.PulseProgressBar
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.ScreenPulseViewModel
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUsageScreen(
    viewModel: ScreenPulseViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortBy by viewModel.sortBy.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val hasNotificationAccess = remember { viewModel.hasNotificationAccess(context) }
    AppUsageContent(
        uiState = uiState,
        searchQuery = searchQuery,
        sortBy = sortBy,
        hasNotificationAccess = hasNotificationAccess,
        onSearchQuery = viewModel::setSearchQuery,
        onSortBy = viewModel::setSortBy,
        modifier = modifier
    )
}

/** The Apps screen itself, without the ViewModel (also rendered by the screenshot tests). */
@Composable
fun AppUsageContent(
    uiState: MainUiState,
    searchQuery: String,
    sortBy: ScreenPulseViewModel.SortOption,
    hasNotificationAccess: Boolean,
    onSearchQuery: (String) -> Unit,
    onSortBy: (ScreenPulseViewModel.SortOption) -> Unit,
    modifier: Modifier = Modifier
) {

    var showSortMenu by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        when (val state = uiState) {
            is MainUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is MainUiState.Success -> {
                val filteredList = remember(state.appUsageList, searchQuery, sortBy) {
                    state.appUsageList.filter {
                        it.appName.contains(searchQuery, ignoreCase = true) ||
                                it.packageName.contains(searchQuery, ignoreCase = true)
                    }.sortedWith { a, b ->
                        when (sortBy) {
                            ScreenPulseViewModel.SortOption.USAGE_TIME ->
                                b.screenTimeSinceChargeMs.compareTo(a.screenTimeSinceChargeMs)
                            ScreenPulseViewModel.SortOption.APP_NAME ->
                                a.appName.lowercase(Locale.getDefault())
                                    .compareTo(b.appName.lowercase(Locale.getDefault()))
                            ScreenPulseViewModel.SortOption.PERCENTAGE ->
                                b.percentageOfTotal.compareTo(a.percentageOfTotal)
                        }
                    }
                }

                // Tablets and landscape: the list keeps a readable width, centred; the
                // margins stay part of the list, so a swipe there still scrolls it.
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val extra = com.example.ui.components.Adaptive.side(maxWidth, com.example.ui.components.Adaptive.MAX_SINGLE) - 16.dp
                Column(modifier = Modifier.fillMaxSize()) {
                    // Title
                    Column(modifier = Modifier.padding(start = 20.dp + extra, end = 20.dp + extra, top = 20.dp)) {
                        Text(
                            text = stringResource(R.string.nav_apps),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.apps_count_since_charge, filteredList.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Search & Filter Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp + extra, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextField(
                            value = searchQuery,
                            onValueChange = { onSearchQuery(it) },
                            placeholder = { Text(stringResource(R.string.apps_search)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQuery("") }) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.apps_search_clear))
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Box {
                            FilledIconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.size(54.dp),
                                shape = RoundedCornerShape(18.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = stringResource(R.string.apps_sort_options),
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }

                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                SortMenuItem(
                                    text = stringResource(R.string.apps_sort_usage),
                                    icon = Icons.Outlined.Timer,
                                    selected = sortBy == ScreenPulseViewModel.SortOption.USAGE_TIME,
                                    onClick = {
                                        onSortBy(ScreenPulseViewModel.SortOption.USAGE_TIME)
                                        showSortMenu = false
                                    }
                                )
                                SortMenuItem(
                                    text = stringResource(R.string.apps_sort_name),
                                    icon = Icons.Outlined.SortByAlpha,
                                    selected = sortBy == ScreenPulseViewModel.SortOption.APP_NAME,
                                    onClick = {
                                        onSortBy(ScreenPulseViewModel.SortOption.APP_NAME)
                                        showSortMenu = false
                                    }
                                )
                                SortMenuItem(
                                    text = stringResource(R.string.apps_sort_percent),
                                    icon = Icons.Outlined.PieChart,
                                    selected = sortBy == ScreenPulseViewModel.SortOption.PERCENTAGE,
                                    onClick = {
                                        onSortBy(ScreenPulseViewModel.SortOption.PERCENTAGE)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    if (filteredList.isEmpty()) {
                        EmptyAppSearchState()
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(start = 16.dp + extra, end = 16.dp + extra, top = 2.dp, bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredList, key = { it.packageName }) { item ->
                                AppUsageRow(item = item, hasNotificationAccess = hasNotificationAccess)
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun SortMenuItem(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        },
        leadingIcon = {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        },
        onClick = onClick
    )
}

@Composable
fun AppUsageRow(item: AppUsageItem, hasNotificationAccess: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "appRowChevron"
    )

    PulseCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(16.dp),
        borderColor = if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline,
        onClick = { expanded = !expanded }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            AppIcon(icon = item.icon, contentDescription = item.appName, size = 48.dp, imageSize = 36.dp, corner = 16.dp)

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatTime(item.screenTimeSinceChargeMs),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                PulseProgressBar(
                    progress = (item.percentageOfTotal / 100.0).toFloat().coerceAtLeast(0.02f),
                    color = MaterialTheme.colorScheme.primary,
                    height = 5.dp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.apps_share_of_screen, item.percentageOfTotal),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.apps_expand),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UsageDetailItem(label = stringResource(R.string.apps_today), value = formatTime(item.todayUsageMs), modifier = Modifier.weight(1f))
                    UsageDetailItem(label = stringResource(R.string.apps_daily_avg), value = formatTime(item.dailyAverageMs), modifier = Modifier.weight(1f))
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UsageDetailItem(label = stringResource(R.string.apps_foreground), value = formatTime(item.foregroundTimeMs), modifier = Modifier.weight(1f))
                    UsageDetailItem(
                        label = stringResource(R.string.apps_background),
                        value = if (hasNotificationAccess) formatTime(item.backgroundTimeMs) else stringResource(R.string.permission_needed),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UsageDetailItem(
                        label = stringResource(R.string.apps_battery_impact),
                        value = stringResource(R.string.fmt_percent_decimal, item.estimatedBatteryUsagePct),
                        modifier = Modifier.weight(1f)
                    )
                    UsageDetailItem(label = stringResource(R.string.apps_package_status), value = stringResource(R.string.apps_active), modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun UsageDetailItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun EmptyAppSearchState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        IconTile(
            icon = Icons.Default.Search,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            size = 64.dp,
            iconSize = 30.dp,
            corner = 22.dp
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.apps_not_found),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.apps_not_found_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
