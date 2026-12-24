package com.example.i18n

import android.content.Context
import com.example.R

/** Shared, language-aware formats ("1sa 6dk" / "1h 6m", "%96" / "96%"). */
object Fmt {
    /** Onward, in the reading direction of the app's language (AppLanguage sets the default locale). */
    val onward: String get() = if (rtl) "←" else "→"
    val back: String get() = if (rtl) "→" else "←"
    private val rtl get() = android.text.TextUtils.getLayoutDirectionFromLocale(java.util.Locale.getDefault()) == android.view.View.LAYOUT_DIRECTION_RTL

    fun duration(context: Context, ms: Long): String {
        val totalMin = (ms / 60_000).coerceAtLeast(0)
        return if (totalMin >= 60) {
            L10n.s(context, R.string.fmt_duration_hm, (totalMin / 60).toInt(), (totalMin % 60).toInt())
        } else {
            L10n.s(context, R.string.fmt_duration_m, totalMin.toInt())
        }
    }

    /** "3sa 25dk" as "3sa" and "25dk", to stand over each other; "25dk" alone stays one line.
     *  Split before the minutes' digits: not every language has a space there ("3時間25分"),
     *  some have more ("3 godz. 25 min"). */
    fun durationLines(text: String): List<String> {
        val m = Regex("^(.*\\P{Nd})(\\p{Nd}+\\P{Nd}*)$").find(text) ?: return listOf(text)
        val hours = m.groupValues[1].trim()
        return if (hours.none(Char::isDigit)) listOf(text) else listOf(hours, m.groupValues[2].trim())
    }

    fun duration(ms: Long): String = duration(L10n.appContext(), ms)

    fun percent(context: Context, value: Int): String = L10n.s(context, R.string.fmt_percent, value)
}
