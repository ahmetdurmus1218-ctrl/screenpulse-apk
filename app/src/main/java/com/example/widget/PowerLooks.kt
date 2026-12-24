package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The look of each placed Watt widget. It keeps the one it was added with (owner's decision,
 * 2026-12): picking another on the Widgets page is for the next one, not for those already there.
 */
internal object PowerLooks {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("power_looks", Context.MODE_PRIVATE)

    /** The widget's own look; one seen for the first time takes [chosen], the page's choice. */
    @Synchronized
    fun of(context: Context, id: Int, chosen: PowerLook): PowerLook {
        val saved = prefs(context).getString(id.toString(), null)
        if (saved != null) return PowerLook.of(saved)
        set(context, id, chosen)
        return chosen
    }

    @Synchronized
    fun set(context: Context, id: Int, look: PowerLook) =
        prefs(context).edit().putString(id.toString(), look.key).apply()

    /** Before the page's choice changes from [chosen]: every widget in [placed] keeps what it
     *  shows, and what is left of removed ones goes (the system may give their ids again). */
    @Synchronized
    fun settle(context: Context, placed: List<Int>, chosen: PowerLook) {
        if (placed.isEmpty()) return // none, or the system didn't say
        placed.forEach { of(context, it, chosen) }
        forget(context, prefs(context).all.keys.mapNotNull { it.toIntOrNull() } - placed.toSet())
    }

    @Synchronized
    fun forget(context: Context, ids: List<Int>) {
        if (ids.isEmpty()) return
        prefs(context).edit().apply { ids.forEach { remove(it.toString()) } }.apply()
    }
}

/** The launcher has added the widget asked for on the Widgets page: it gets the look it was shown
 *  in there, however late the launcher is. (Launchers that don't tell: [PowerLooks.of].) */
class WidgetPinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val look = intent.getStringExtra(EXTRA_LOOK) ?: return
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ScreenPulseWidgetProvider.setPowerLook(app, id, PowerLook.of(look))
            } finally {
                try { pending.finish() } catch (_: Throwable) {}
            }
        }
    }

    companion object {
        private const val EXTRA_LOOK = "look"

        /** For requestPinAppWidget. Mutable: the system writes the new widget's id into it. */
        internal fun callback(context: Context, look: PowerLook): PendingIntent = PendingIntent.getBroadcast(
            context, 100 + look.ordinal,
            Intent(context, WidgetPinnedReceiver::class.java).putExtra(EXTRA_LOOK, look.key),
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        )
    }
}
