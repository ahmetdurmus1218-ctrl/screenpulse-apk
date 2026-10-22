package com.example.notification

import com.example.i18n.Fmt
import com.example.i18n.L10n

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.example.widget.ScreenPulseWidgetProvider
import com.example.MainActivity
import com.example.R
import com.example.data.model.BatteryInfo
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Builds the compact battery + screen-time notification used for the lock-screen /
 * AOD display feature. The content is a small custom view in the system's own frame
 * (DecoratedCustomViewStyle): the 3D phone still the showcase saved for the widgets,
 * battery and screen time, the ring. Kept to plain views and the system's notification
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
    const val CHANNEL_ID = "screenpulse_lockscreen_v2"
    const val NOTIFICATION_ID = 4201

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Clean up the orphaned pre-v2 channel — it's dead weight in system notification
        // settings for anyone who had the app before the importance-level fix. Safe no-op
        // if it was never created.
        try {
            manager.deleteNotificationChannel("screenpulse_lockscreen")
        } catch (_: Throwable) {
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

    fun buildNotification(
        context: Context,
        batteryInfo: BatteryInfo,
        screenOnMs: Long,
        ongoing: Boolean,
        screenOffMs: Long = 0L,
        sinceChargeMs: Long = -1L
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
            val (collapsed, expanded) = contentViews(context, batteryInfo, screenOnMs, screenOffMs, sinceChargeMs)
            builder.setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(collapsed)
                .setCustomBigContentView(expanded)
        } catch (_: Throwable) {
            // The plain title + text above stay.
        }
        return builder.build()
    }

    /** The custom content: collapsed (short, Android limits its height) and expanded. */
    internal fun contentViews(
        context: Context,
        batteryInfo: BatteryInfo,
        screenOnMs: Long,
        screenOffMs: Long,
        sinceChargeMs: Long
    ): Pair<RemoteViews, RemoteViews> {
        val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val provider = ScreenPulseWidgetProvider()
        val battery = Fmt.percent(context, batteryInfo.percentage) + if (batteryInfo.isCharging) " ⚡" else ""
        val sot = Fmt.duration(context, screenOnMs)
        val since = if (sinceChargeMs >= 0) Fmt.duration(context, sinceChargeMs) else null
        val screenLine = L10n.s(context, R.string.label_screen_on) + " " + sot

        val collapsed = RemoteViews(context.packageName, R.layout.notification_collapsed)
        collapsed.setTextViewText(R.id.notif_battery, battery)
        collapsed.setTextViewText(R.id.notif_line, if (since != null) L10n.s(context, R.string.w_screen_on_since, sot, since) else screenLine)
        collapsed.setImageViewBitmap(R.id.notif_ring, provider.drawSunRing(context, 40, screenOnMs, screenOffMs, null, night))
        setPhone(context, collapsed, provider, 48, screenOnMs, screenOffMs)

        val expanded = RemoteViews(context.packageName, R.layout.notification_expanded)
        expanded.setTextViewText(R.id.notif_battery, battery)
        expanded.setTextViewText(R.id.notif_line1, screenLine)
        if (since != null) {
            expanded.setTextViewText(R.id.notif_line2, L10n.s(context, R.string.w_since_x, since))
        } else {
            expanded.setViewVisibility(R.id.notif_line2, View.GONE)
        }
        expanded.setImageViewBitmap(R.id.notif_ring, provider.drawSunRing(context, 58, screenOnMs, screenOffMs, null, night))
        setPhone(context, expanded, provider, 116, screenOnMs, screenOffMs)
        return collapsed to expanded
    }

    private fun setPhone(context: Context, views: RemoteViews, provider: ScreenPulseWidgetProvider, heightDp: Int, screenOnMs: Long, screenOffMs: Long) {
        val phone = phoneBitmap(context, heightDp)
        if (phone == null) {
            // The app hasn't saved the phone yet (it does once its home screen has shown).
            views.setViewVisibility(R.id.notif_phone, View.GONE)
            return
        }
        // Today's ring on the phone's screen (the saved still shows only its wallpaper).
        val out = phone.copy(Bitmap.Config.ARGB_8888, true)
        val density = context.resources.displayMetrics.density
        val ringPx = out.width * 0.52f
        val ring = provider.drawSunRing(context, (ringPx / density).toInt().coerceAtLeast(8), screenOnMs, screenOffMs, null, true)
        val cx = out.width * 0.49f
        val cy = out.height * 0.48f
        // A little narrower than tall: the phone is turned slightly away.
        val dst = RectF(cx - ringPx * 0.46f, cy - ringPx / 2, cx + ringPx * 0.46f, cy + ringPx / 2)
        Canvas(out).drawBitmap(ring, null, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        views.setImageViewBitmap(R.id.notif_phone, out)
    }

    private var phoneCache: Pair<String, Bitmap>? = null

    /** The showcase's saved phone (the widgets' too), cropped to the phone, [heightDp] tall.
     *  The crop is kept (one per saved still); only the scaling runs on each refresh. */
    private fun phoneBitmap(context: Context, heightDp: Int): Bitmap? {
        val file = ScreenPulseWidgetProvider.phoneImageFile(context, light = false).takeIf { it.exists() }
            ?: ScreenPulseWidgetProvider.phoneImageFile(context, light = true).takeIf { it.exists() }
            ?: return null
        val density = context.resources.displayMetrics.density.coerceAtMost(2f)
        val target = (heightDp * density).toInt().coerceAtLeast(16)
        val key = "${file.path}:${file.lastModified()}"
        val cropped = phoneCache?.takeIf { it.first == key }?.second ?: cropPhone(file)?.also { phoneCache = key to it } ?: return null
        return Bitmap.createScaledBitmap(cropped, (cropped.width * target / cropped.height).coerceAtLeast(1), target, true)
    }

    private fun cropPhone(file: java.io.File): Bitmap? {
        val decoded = BitmapFactory.decodeFile(file.path) ?: return null
        // The still has empty space around the phone: keep only the phone.
        val w = decoded.width
        val h = decoded.height
        val px = IntArray(w * h)
        decoded.getPixels(px, 0, w, 0, 0, w, h)
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) {
            if ((px[y * w + x] ushr 24) > 16) {
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
        }
        if (x1 < x0 || y1 < y0) return null
        return Bitmap.createBitmap(decoded, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }
}
