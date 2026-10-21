package com.example.i18n

import android.content.Context
import com.example.R

/** Shared, language-aware formats ("1sa 6dk" / "1h 6m", "%96" / "96%"). */
object Fmt {
    fun duration(context: Context, ms: Long): String {
        val totalMin = (ms / 60_000).coerceAtLeast(0)
        return if (totalMin >= 60) {
            L10n.s(context, R.string.fmt_duration_hm, (totalMin / 60).toInt(), (totalMin % 60).toInt())
        } else {
            L10n.s(context, R.string.fmt_duration_m, totalMin.toInt())
        }
    }

    fun duration(ms: Long): String = duration(L10n.appContext(), ms)

    fun percent(context: Context, value: Int): String = L10n.s(context, R.string.fmt_percent, value)
}
