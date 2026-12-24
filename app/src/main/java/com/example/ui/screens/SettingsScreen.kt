package com.example.ui.screens

import android.content.Intent
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.example.ui.icons.BatteryChargingFull
import com.example.ui.icons.Bolt
import com.example.ui.icons.ChevronRight
import com.example.ui.icons.Language
import com.example.ui.icons.MusicNote
import com.example.ui.icons.NotificationsOff
import com.example.ui.icons.Schedule
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.PulseCard
import com.example.ui.components.PulseIconButton
import com.example.ui.components.SectionHeader
import com.example.ui.components.SegmentedControl
import com.example.ui.theme.PulseAmber
import com.example.ui.theme.PulseGreen
import com.example.ui.viewmodel.ScreenPulseViewModel

/** Settings, opened from the gear at the top of the home screen. */
@Composable
fun SettingsScreen(
    viewModel: ScreenPulseViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val notificationMode by viewModel.lockScreenNotificationMode.collectAsState()
    val notificationStyle by viewModel.notificationStyle.collectAsState()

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

    SettingsContent(
        notificationMode = notificationMode,
        onSetNotificationMode = onSetNotificationMode,
        notificationStyle = notificationStyle,
        onSetNotificationStyle = { style -> viewModel.setNotificationStyle(context, style) },
        onBack = onBack,
        modifier = modifier
    )
}

/** The Settings screen itself, without the ViewModel (also rendered by the screenshot tests). */
@Composable
fun SettingsContent(
    notificationMode: String,
    onSetNotificationMode: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    notificationStyle: String = com.example.notification.NotificationHelper.Style.DEFAULT,
    onSetNotificationStyle: (String) -> Unit = {}
) {
    val context = LocalContext.current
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

    // Tablets and landscape: a readable width, centred (Adaptive).
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    val max = com.example.ui.components.Adaptive.MAX_SINGLE
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = com.example.ui.components.Adaptive.listSides(maxWidth, max).first),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = com.example.ui.components.Adaptive.contentPadding(maxWidth, max, top = 16.dp, bottom = 32.dp)
    ) {
        item { PageHeader(title = stringResource(R.string.settings_title), onBack = onBack) }
        item {
            LockScreenNotificationCard(
                currentMode = notificationMode,
                onSelectMode = onSetNotificationMode,
                currentStyle = notificationStyle,
                onSelectStyle = onSetNotificationStyle
            )
        }
        item { BackgroundMediaAccessCard() }
        item { LanguageCard(onClick = { choosingLanguage = true }) }
        item { ManualCycleBaseCard() }
    }
    }
}

/** Back button and title at the top of a page opened from the home screen. */
@Composable
fun PageHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PulseIconButton(
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.action_back),
            onClick = onBack
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun LanguageCard(onClick: () -> Unit) {
    val context = LocalContext.current
    val tag = remember { com.example.i18n.AppLanguage.get(context) }
    val current = com.example.i18n.AppLanguage.options.firstOrNull { it.first == tag }?.second
        ?.takeIf { tag.isNotEmpty() } ?: stringResource(R.string.language_system)
    PulseCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        SectionHeader(
            icon = Icons.Outlined.Language,
            title = stringResource(R.string.language_title),
            caption = current,
            accent = MaterialTheme.colorScheme.primary,
            trailing = {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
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
        title = { Text(stringResource(R.string.language_title), Modifier.fillMaxWidth()) },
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
    onSelectMode: (String) -> Unit,
    currentStyle: String,
    onSelectStyle: (String) -> Unit
) {
    PulseCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.lock_title),
            accent = PulseAmber
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            com.example.ui.components.deviceString(R.string.lock_body, R.string.lock_body_tablet),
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

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            stringResource(R.string.notif_style_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))
        NotificationStylePicker(selected = currentStyle, onSelect = onSelectStyle)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            com.example.ui.components.deviceString(R.string.notif_style_hint, R.string.notif_style_hint_tablet),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** The notification's looks side by side, each as a small sketch of the notification. */
@Composable
private fun NotificationStylePicker(selected: String, onSelect: (String) -> Unit) {
    val styles = com.example.notification.NotificationHelper.Style
    val options = listOf(
        styles.PLAIN to R.string.notif_style_plain,
        styles.RING to R.string.notif_style_ring,
        styles.WIDE to R.string.notif_style_wide,
        styles.PHONE to if (com.example.ui.components.rememberIsTablet()) R.string.notif_style_tablet else R.string.notif_style_phone,
        styles.LARGE to R.string.notif_style_large
    )
    // All five side by side, sharing the card's width.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (style, label) ->
            val on = style == selected
            val accent = MaterialTheme.colorScheme.primary
            val shape = RoundedCornerShape(12.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .clickable { onSelect(style) }
                    .padding(bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(if (on) 2.dp else 1.dp, if (on) accent else MaterialTheme.colorScheme.outline, shape)
                ) {
                    StyleSketch(style, Modifier.fillMaxSize().padding(7.dp))
                }
                Spacer(modifier = Modifier.height(6.dp))
                com.example.ui.components.FitText(
                    stringResource(label),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (on) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

/** A tiny drawing of one look: text lines, the ring, the phone where that look has them. */
@Composable
private fun StyleSketch(style: String, modifier: Modifier) {
    val styles = com.example.notification.NotificationHelper.Style
    val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val strong = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
    val ringOn = com.example.ui.theme.PulseBlue
    val ringOff = com.example.ui.theme.PulsePeriwinkle.copy(alpha = 0.5f)
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val u = h / 10f
        fun bar(x: Float, y: Float, len: Float, thick: Float = u * 1.1f, c: Color = line) =
            drawRoundRect(c, androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(len, thick), androidx.compose.ui.geometry.CornerRadius(thick / 2))
        fun ring(cx: Float, cy: Float, r: Float) {
            val st = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.32f)
            drawCircle(ringOff, r, androidx.compose.ui.geometry.Offset(cx, cy), style = st)
            drawArc(ringOn, -90f, 100f, false, androidx.compose.ui.geometry.Offset(cx - r, cy - r), androidx.compose.ui.geometry.Size(2 * r, 2 * r), style = st)
        }
        fun phone(x: Float, y: Float, ph: Float) {
            val pw = ph * 0.52f
            drawRoundRect(Color(0xFF1B2232), androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(pw, ph), androidx.compose.ui.geometry.CornerRadius(pw * 0.2f))
            drawRoundRect(Color(0xFF223A78), androidx.compose.ui.geometry.Offset(x + pw * 0.1f, y + ph * 0.06f), androidx.compose.ui.geometry.Size(pw * 0.8f, ph * 0.88f), androidx.compose.ui.geometry.CornerRadius(pw * 0.14f))
            ring(x + pw / 2, y + ph / 2, pw * 0.24f)
        }
        // The system's header row every look shares.
        drawCircle(ringOn, u * 0.8f, androidx.compose.ui.geometry.Offset(u * 0.8f, u * 0.8f))
        bar(u * 2.2f, u * 0.3f, w * 0.4f, u)
        when (style) {
            styles.PLAIN -> { bar(0f, u * 3.6f, w * 0.45f, c = strong); bar(0f, u * 6.4f, w * 0.35f) }
            styles.RING -> { bar(0f, u * 3.6f, w * 0.45f, c = strong); bar(0f, u * 6.4f, w * 0.35f); ring(w - u * 2.4f, u * 5.6f, u * 1.9f) }
            styles.WIDE -> { ring(u * 2.2f, u * 6f, u * 1.9f); bar(u * 5.2f, u * 4f, w * 0.42f, u * 1.6f, strong); bar(u * 5.2f, u * 7f, w * 0.28f) }
            styles.PHONE -> { phone(0f, u * 2.4f, u * 7.6f); bar(u * 5.2f, u * 4.2f, w * 0.42f, u * 1.6f, strong); bar(u * 5.2f, u * 7f, w * 0.28f) }
            else -> { phone(0f, u * 2f, u * 8f); bar(u * 5.4f, u * 2.6f, w * 0.26f, u * 1.8f, strong); bar(u * 5.4f, u * 5.2f, w * 0.4f, u * 1.8f, strong); bar(u * 5.4f, u * 8f, w * 0.28f) }
        }
    }
}

@Composable
private fun ManualCycleBaseCard() {
    val context = LocalContext.current
    val manager = remember(context) { com.example.data.datastore.SettingsManager(context.applicationContext) }
    val saved by manager.manualCycleBase.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var entry by remember { mutableStateOf("") }
    // Same look as the language card: icon, title, current value, chevron; a tap opens the dialog.
    PulseCard(modifier = Modifier.fillMaxWidth(), onClick = { entry = saved?.toString().orEmpty(); open = true }) {
        SectionHeader(
            icon = Icons.Outlined.BatteryChargingFull,
            title = stringResource(R.string.cycle_start_title),
            caption = saved?.let { stringResource(R.string.cycle_start_saved, it) } ?: stringResource(R.string.cycle_start_none),
            accent = MaterialTheme.colorScheme.primary,
            trailing = {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = stringResource(R.string.cycle_start_edit),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        )
    }
    if (open) {
        val parsed = entry.toIntOrNull()?.takeIf { it in 0..1_000_000 }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.cycle_start_title), Modifier.fillMaxWidth()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.cycle_start_body))
                    OutlinedTextField(value = entry, onValueChange = { value -> entry = value.filter(Char::isDigit).take(7) },
                        label = { Text(stringResource(R.string.cycle_start_field)) }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                    if (saved != null) TextButton(onClick = { scope.launch { manager.setManualCycleBase(null); open = false } }) { Text(stringResource(R.string.cycle_start_remove)) }
                }
            },
            confirmButton = {
                TextButton(enabled = parsed != null, onClick = {
                    val value = parsed ?: return@TextButton
                    scope.launch { manager.setManualCycleBase(value); open = false }
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
