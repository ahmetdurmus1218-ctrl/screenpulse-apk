package com.example.notification

import com.example.i18n.Fmt
import com.example.i18n.L10n

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.content.res.Configuration
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.example.widget.ScreenPulseWidgetProvider
import com.example.data.model.DeviceIdentity
import com.example.MainActivity
import com.example.R
import com.example.data.model.BatteryInfo
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Builds the compact battery + screen-time notification used for the lock-screen /
 * AOD display feature. The content is a small custom view in the system's own frame
 * (DecoratedCustomViewStyle): the 3D phone floating as on a slow wave (frames of the showcase's phone,
 * played by the system itself: see notif_phone_sway) with the ring on its screen, the
 * screen-on time big, battery under it. Kept to plain views and the system's notification
 * text styles; the standard title + text stay set under it, so anything that can't show
 * the custom view (or a failure building it) still gets the old compact notification.
 */
object NotificationHelper {

    // v2: bumped from IMPORTANCE_LOW to IMPORTANCE_DEFAULT — on this device's launcher,
    // LOW-importance notifications were being posted successfully (visible in the shade,
    // AOD icon showing) but silently excluded from the actual lock screen list. A NEW
    // channel ID is required here: Android does not let app code change the importance
    // of a channel that already exists, so bumping the constant alone would do nothing
    // for anyone who already had the old "screenpulse_lockscreen" channel created.
    // v3: the channel says outright that the notification shows on the lock screen
    // (lockscreenVisibility PUBLIC). Without it some skins (Honor's MagicOS) kept it off
    // the lock screen although the person had allowed lock-screen notifications. That
    // can only be set when a channel is created, hence the new ID.
    const val CHANNEL_ID = "screenpulse_lockscreen_v3"
    const val NOTIFICATION_ID = 4201

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Clean up the orphaned pre-v2 channel — it's dead weight in system notification
        // settings for anyone who had the app before the importance-level fix. Safe no-op
        // if it was never created.
        // (Refused while a foreground service still shows its notification there: then
        // it goes on a later call, once the notification is on the new channel.)
        for (old in listOf("screenpulse_lockscreen", "screenpulse_lockscreen_v2")) {
            try {
                manager.deleteNotificationChannel(old)
            } catch (_: Throwable) {
            }
        }
        // Created every time on purpose: re-creating an existing channel only updates its
        // name/description, which keeps them in the app's current language.
        val channel = NotificationChannel(
            CHANNEL_ID,
            L10n.s(context, R.string.notif_channel_name),
            // DEFAULT: still no heads-up popup (that needs HIGH), but visible/eligible for
            // lock screen display on OEM skins that filter LOW out of that list.
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = L10n.s(context, R.string.notif_channel_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun buildPlaceholderNotification(context: Context): android.app.Notification {
        ensureChannel(context)
        val openAppIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_pulse)
            .setContentTitle("ScreenPulse")
            .setContentText(L10n.s(context, R.string.loading))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
    }

    /** The looks the person can choose in Settings (SettingsManager.notificationStyle). */
    object Style {
        const val PLAIN = "plain"   // the system's title + text
        const val RING = "ring"     // the same, with the ring as its picture
        const val WIDE = "wide"     // like the 4x1 widget: ring, screen time, battery
        const val PHONE = "phone"   // the 3D phone with the ring, screen time, battery
        const val LARGE = "large"   // like the 4x2 widget: the phone's name over the phone
        const val DEFAULT = PHONE
        val ALL = listOf(PLAIN, RING, WIDE, PHONE, LARGE)
    }

    fun buildNotification(
        context: Context,
        batteryInfo: BatteryInfo,
        screenOnMs: Long,
        ongoing: Boolean,
        screenOffMs: Long = 0L,
        sinceChargeMs: Long = -1L,
        style: String = Style.DEFAULT
    ): android.app.Notification {
        ensureChannel(context)

        val screenOnStr = Fmt.duration(context, screenOnMs)
        val chargeStr = if (batteryInfo.isCharging) " ⚡" else ""
        val contentText = L10n.s(
            context, R.string.notif_text,
            Fmt.percent(context, batteryInfo.percentage), chargeStr, screenOnStr
        )

        val openAppIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_pulse)
            .setContentTitle("ScreenPulse")
            .setContentText(contentText)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        try {
            if (style == Style.RING) {
                val battery = Fmt.percent(context, batteryInfo.percentage) + chargeStr
                builder.setContentTitle(L10n.s(context, R.string.label_screen_on) + " " + screenOnStr + "  •  " + battery)
                if (sinceChargeMs >= 0) builder.setContentText(L10n.s(context, R.string.w_since_x, Fmt.duration(context, sinceChargeMs)))
                builder.setLargeIcon(ScreenPulseWidgetProvider().drawSunRing(context, 64, screenOnMs, screenOffMs, null, isNight(context)))
            } else {
                contentViews(context, batteryInfo, screenOnMs, screenOffMs, sinceChargeMs, style)?.let { (collapsed, expanded) ->
                    builder.setStyle(NotificationCompat.DecoratedCustomViewStyle())
                        .setCustomContentView(collapsed)
                        .setCustomBigContentView(expanded)
                }
            }
        } catch (_: Throwable) {
            // The plain title + text above stay.
        }
        return builder.build()
    }

    /** One line next to a [phoneWidthDp] wide phone, shrunk (13 → 10sp) to stay on one line:
     *  wrapped, "…bu yana 4sa" / "0dk" looked broken. The room is the screen's width less
     *  the notification's frame (~110dp on the lock screen and in the shade) and the phone. */
    private fun fitLine(context: Context, views: RemoteViews, id: Int, text: String, phoneWidthDp: Int) {
        views.setTextViewText(id, text)
        val metrics = context.resources.displayMetrics
        val roomDp = context.resources.configuration.screenWidthDp - 110f - phoneWidthDp - 20f
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        var sp = 13f
        while (sp > 10f) {
            paint.textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sp, metrics)
            if (paint.measureText(text) <= roomDp * metrics.density) break
            sp -= 0.5f
        }
        views.setTextViewTextSize(id, android.util.TypedValue.COMPLEX_UNIT_SP, sp)
    }

    private fun isNight(context: Context) =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** The custom content for [style]: collapsed (short, Android limits its height) and
     *  expanded; null for the looks that use the system's own layout. */
    internal fun contentViews(
        context: Context,
        batteryInfo: BatteryInfo,
        screenOnMs: Long,
        screenOffMs: Long,
        sinceChargeMs: Long,
        style: String = Style.DEFAULT
    ): Pair<RemoteViews, RemoteViews>? {
        if (style == Style.PLAIN || style == Style.RING) return null
        val night = isNight(context)
        val provider = ScreenPulseWidgetProvider()
        val battery = Fmt.percent(context, batteryInfo.percentage) + if (batteryInfo.isCharging) " ⚡" else ""
        val sot = Fmt.duration(context, screenOnMs)
        val since = if (sinceChargeMs >= 0) Fmt.duration(context, sinceChargeMs) else null
        // The screen-on time is the big text; "Ekran açık" and the battery go under it.
        val label = L10n.s(context, R.string.label_screen_on)
        val sinceLine = since?.let { L10n.s(context, R.string.w_since_x, it) }
        val screenLine = "$label · $battery"
        val oneLine = listOfNotNull(label, battery, sinceLine).joinToString(" · ")

        // Like the 4x1 widget: the ring first, then the screen-on time and the one line.
        fun wide(): RemoteViews = RemoteViews(context.packageName, R.layout.notification_wide).apply {
            setImageViewBitmap(R.id.notif_ring, provider.drawSunRing(context, 44, screenOnMs, screenOffMs, null, night))
            setTextViewText(R.id.notif_battery, sot)
            setTextViewText(R.id.notif_metric, "· $label")
            setTextViewText(R.id.notif_line, listOfNotNull(battery, sinceLine).joinToString(" · "))
        }

        // A tablet on tablets; on Honor / Huawei the device and the waves still
        // (see ScreenPulseWidgetProvider.framesPlay).
        fun stills(views: RemoteViews, wavesDp: Int) {
            ScreenPulseWidgetProvider.showDevice(context, views, R.id.notif_phone, R.id.notif_phone_still, R.id.notif_tablet, R.id.notif_tablet_still)
            ScreenPulseWidgetProvider.useStillWaves(context, views, R.id.notif_waves, R.id.notif_waves_still, wavesDp)
        }

        fun phoneRow(): RemoteViews = RemoteViews(context.packageName, R.layout.notification_collapsed).apply {
            stills(this, 28)
            setTextViewText(R.id.notif_battery, sot)
            setTextViewText(R.id.notif_line, oneLine)
            // The ring turning with the phone on its screen (too small here for the texts).
            ScreenPulseWidgetProvider.addRingLayer(context, this, R.id.notif_ring_box, 25, 48, screenOnMs, screenOffMs)
        }

        return when (style) {
            Style.WIDE -> wide() to wide()
            Style.LARGE -> phoneRow() to RemoteViews(context.packageName, R.layout.notification_large).apply {
                stills(this, 64)
                val identity = DeviceIdentity.resolve(context)
                // Locale.ROOT: the Turkish locale would turn "vivo" into "VİVO".
                setTextViewText(R.id.notif_device, "${identity.brand} ${identity.model}".trim().uppercase(Locale.ROOT))
                setTextViewText(R.id.notif_battery, sot)
                fitLine(context, this, R.id.notif_line1, screenLine, 74)
                if (sinceLine != null) fitLine(context, this, R.id.notif_line2, sinceLine, 74) else setViewVisibility(R.id.notif_line2, View.GONE)
                ScreenPulseWidgetProvider.addRingLayer(context, this, R.id.notif_ring_box, 74, 142, screenOnMs, screenOffMs)
                // The phone's screen is dark whatever the system's theme.
                setImageViewBitmap(R.id.notif_ring, ScreenPulseWidgetProvider.ringText(context, 74, screenOnMs, screenOffMs, sot, true))
            }
            else -> phoneRow() to RemoteViews(context.packageName, R.layout.notification_expanded).apply {
                stills(this, 64)
                setTextViewText(R.id.notif_battery, sot)
                fitLine(context, this, R.id.notif_line1, screenLine, 78)
                if (sinceLine != null) fitLine(context, this, R.id.notif_line2, sinceLine, 78) else setViewVisibility(R.id.notif_line2, View.GONE)
                ScreenPulseWidgetProvider.addRingLayer(context, this, R.id.notif_ring_box, 78, 150, screenOnMs, screenOffMs)
                setImageViewBitmap(R.id.notif_ring, ScreenPulseWidgetProvider.ringText(context, 78, screenOnMs, screenOffMs, sot, true))
            }
        }
    }
}
