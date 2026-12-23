package com.example.notification

import com.example.i18n.Fmt
import com.example.i18n.L10n

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.content.res.Configuration
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.example.widget.ScreenPulseWidgetProvider
import com.example.MainActivity
import com.example.R

/**
 * Builds the screen-time notification used for the lock-screen /
 * AOD display feature. The content is a small custom view in the system's own frame
 * (DecoratedCustomViewStyle): the 3D phone floating as on a slow wave (frames of the showcase's phone,
 * played by the system itself: see notif_phone_sway) with the ring on its screen, the
 * screen-on time big, in the ring and beside the phone, and nothing else (owner's decision). Kept to plain views and the system's notification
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
        const val WIDE = "wide"     // like the 4x1 widget: the ring and the screen time
        const val PHONE = "phone"   // the 3D phone with the ring, screen time
        const val LARGE = "large"   // like the 4x4 widget: a bigger phone, the time in two lines
        const val DEFAULT = PHONE
        val ALL = listOf(PLAIN, RING, WIDE, PHONE, LARGE)
    }

    fun buildNotification(
        context: Context,
        screenOnMs: Long,
        ongoing: Boolean,
        screenOffMs: Long = 0L,
        style: String = Style.DEFAULT
    ): android.app.Notification {
        ensureChannel(context)

        val screenOnStr = Fmt.duration(context, screenOnMs)

        val openAppIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_pulse)
            .setContentTitle(screenOnStr)
            .setContentText(L10n.s(context, R.string.label_screen_on))
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        try {
            if (style == Style.RING) {
                builder.setLargeIcon(ScreenPulseWidgetProvider().drawSunRing(context, 64, screenOnMs, screenOffMs, screenOnStr, isNight(context)))
            } else {
                contentViews(context, screenOnMs, screenOffMs, style)?.let { (collapsed, expanded) ->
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

    /** [text] next to a [phoneWidthDp] wide phone, shrunk from [maxSp] so that its longest line
     *  fits: the room is the screen's width less the notification's frame (~110dp on the lock
     *  screen and in the shade) and the phone. */
    private fun fitText(context: Context, views: RemoteViews, id: Int, text: String, phoneWidthDp: Int, maxSp: Float, bold: Boolean) {
        views.setTextViewText(id, text)
        val metrics = context.resources.displayMetrics
        val roomDp = context.resources.configuration.screenWidthDp - 110f - phoneWidthDp - 20f
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        if (bold) paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        var sp = maxSp
        while (sp > 10f) {
            paint.textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, sp, metrics)
            if (text.lines().all { paint.measureText(it) <= roomDp * metrics.density }) break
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
        screenOnMs: Long,
        screenOffMs: Long,
        style: String = Style.DEFAULT
    ): Pair<RemoteViews, RemoteViews>? {
        if (style == Style.PLAIN || style == Style.RING) return null
        val sot = Fmt.duration(context, screenOnMs)
        val label = L10n.s(context, R.string.label_screen_on)

        // Like the 4x1 widget: the ring with the time in it, then the time again.
        fun wide(): RemoteViews = RemoteViews(context.packageName, R.layout.notification_wide).apply {
            setImageViewBitmap(R.id.notif_ring, ScreenPulseWidgetProvider().drawSunRing(context, 46, screenOnMs, screenOffMs, sot, isNight(context)))
            setTextViewText(R.id.notif_time, sot)
            setTextViewText(R.id.notif_label, label)
        }

        // A tablet on tablets; on Honor / Huawei the device and the waves still
        // (see ScreenPulseWidgetProvider.framesPlay).
        fun stills(views: RemoteViews, wavesDp: Int) {
            ScreenPulseWidgetProvider.showDevice(context, views, R.id.notif_phone, R.id.notif_phone_still, R.id.notif_tablet, R.id.notif_tablet_still)
            ScreenPulseWidgetProvider.useStillWaves(context, views, R.id.notif_waves, R.id.notif_waves_still, wavesDp)
        }

        fun phoneRow(): RemoteViews = RemoteViews(context.packageName, R.layout.notification_collapsed).apply {
            stills(this, 28)
            setTextViewText(R.id.notif_time, sot)
            setTextViewText(R.id.notif_label, label)
            // The ring turning with the phone on its screen (too small here for the texts).
            ScreenPulseWidgetProvider.addRingLayer(context, this, R.id.notif_ring_box, 25, 48, screenOnMs, screenOffMs)
        }

        // The phone in a [w] x [h] box (the layout's), the time in its ring and big beside it.
        fun phoneExpanded(layout: Int, w: Int, h: Int, time: String, timeSp: Float, labelSp: Float) =
            RemoteViews(context.packageName, layout).apply {
                stills(this, 64)
                fitText(context, this, R.id.notif_time, time, w, timeSp, bold = true)
                fitText(context, this, R.id.notif_label, label, w, labelSp, bold = false)
                ScreenPulseWidgetProvider.addRingLayer(context, this, R.id.notif_ring_box, w, h, screenOnMs, screenOffMs)
                // The phone's screen is dark whatever the system's theme.
                setImageViewBitmap(R.id.notif_ring, ScreenPulseWidgetProvider.ringText(context, w, screenOnMs, screenOffMs, sot, true))
            }

        return when (style) {
            Style.WIDE -> wide() to wide()
            Style.LARGE -> phoneRow() to phoneExpanded(R.layout.notification_large, 94, 180, Fmt.durationLines(sot).joinToString("\n"), 44f, 17f)
            else -> phoneRow() to phoneExpanded(R.layout.notification_expanded, 78, 150, sot, 38f, 16f)
        }
    }
}
