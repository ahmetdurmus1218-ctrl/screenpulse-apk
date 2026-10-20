package com.example.data.model

import android.content.Context
import android.os.Build
import android.provider.Settings

/**
 * The phone's marketing name ("vivo Y36", "Redmi Note 13", "Galaxy A54 5G"), resolved
 * entirely on-device — no internet, no permission. Build.MODEL alone is often just a code
 * ("V2247", "SM-A546B"), so the OEM's own system properties are tried first.
 */
data class DeviceIdentity(
    val brand: String,     // first line in the showcase, e.g. "vivo"
    val model: String,     // second line, e.g. "Y36"
    val family: Family,    // decides the drawn camera layout on the phone's back
    val androidVersion: String
) {
    enum class Family { VIVO, SAMSUNG, XIAOMI, OPPO, PIXEL, HONOR, GENERIC }

    companion object {
        // Marketing-name properties used by the big OEMs (first non-empty wins).
        private val MARKET_NAME_PROPS = listOf(
            "ro.vivo.market.name",
            "ro.product.marketname",
            "ro.product.vendor.marketname",
            "ro.vendor.oplus.market.name",
            "ro.oppo.market.name",
            "ro.vendor.oplus.market.enname",
            "ro.config.marketing_name",
            "ro.product.odm.marketname"
        )

        /** Instant placeholder from Build alone, shown until [resolve] finishes. */
        fun quick(): DeviceIdentity {
            val (brand, model) = splitBrand(Build.MODEL.orEmpty().trim(), Build.MANUFACTURER.orEmpty().trim())
            return DeviceIdentity(brand, model, familyOf("${Build.MANUFACTURER} ${Build.BRAND}".lowercase()), "Android ${Build.VERSION.RELEASE}")
        }

        /** Reads system properties (may spawn getprop) — call off the main thread. */
        fun resolve(context: Context): DeviceIdentity {
            val manufacturer = Build.MANUFACTURER.orEmpty().trim()
            val family = familyOf("${Build.MANUFACTURER} ${Build.BRAND}".lowercase())

            val fromProps = MARKET_NAME_PROPS.firstNotNullOfOrNull { key -> readProp(key).takeIf { it.isNotBlank() } }
            // Samsung keeps the marketing name only as the default device name; elsewhere
            // that setting is often renamed by the user ("Ahmet'in telefonu"), so it's
            // only trusted when it at least mentions the brand.
            val fromSettings = try {
                Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            } catch (_: Throwable) {
                null
            }?.trim()?.takeIf { name ->
                name.isNotBlank() && (family == Family.SAMSUNG ||
                    name.contains(manufacturer, ignoreCase = true) ||
                    name.contains(Build.BRAND.orEmpty(), ignoreCase = true))
            }
            val fullName = fromProps ?: fromSettings ?: Build.MODEL.orEmpty().trim()

            val (brand, model) = splitBrand(fullName, manufacturer)
            return DeviceIdentity(
                brand = brand,
                model = model,
                family = family,
                androidVersion = "Android ${Build.VERSION.RELEASE}"
            )
        }

        private fun familyOf(id: String): Family = when {
            "vivo" in id || "iqoo" in id -> Family.VIVO
            "samsung" in id -> Family.SAMSUNG
            "xiaomi" in id || "redmi" in id || "poco" in id -> Family.XIAOMI
            "oppo" in id || "realme" in id || "oneplus" in id -> Family.OPPO
            "google" in id -> Family.PIXEL
            "honor" in id || "huawei" in id -> Family.HONOR
            else -> Family.GENERIC
        }

        /** "vivo Y36" → ("vivo", "Y36"); "Galaxy A54 5G" → ("Samsung", "Galaxy A54 5G"). */
        private fun splitBrand(fullName: String, manufacturer: String): Pair<String, String> {
            val mfr = manufacturer.replaceFirstChar { it.uppercase() }
            if (fullName.isBlank()) return mfr to Build.MODEL.orEmpty()
            val firstSpace = fullName.indexOf(' ')
            val knownBrands = listOf("vivo", "iqoo", "redmi", "poco", "xiaomi", "oppo", "realme", "oneplus",
                "honor", "huawei", "samsung", "pixel", "google", "motorola", "moto", "nokia", "tecno", "infinix")
            if (firstSpace > 0) {
                val first = fullName.substring(0, firstSpace)
                if (first.lowercase() in knownBrands || first.equals(manufacturer, ignoreCase = true)) {
                    return first to fullName.substring(firstSpace + 1).trim()
                }
            }
            return mfr to fullName
        }

        /** Reads an Android system property; "" when absent or not readable. */
        private fun readProp(key: String): String {
            try {
                @Suppress("PrivateApi")
                val cls = Class.forName("android.os.SystemProperties")
                val value = cls.getMethod("get", String::class.java).invoke(null, key) as? String
                if (!value.isNullOrBlank()) return value.trim()
            } catch (_: Throwable) {
            }
            // Fallback if reflection is blocked: the getprop tool any app may run.
            return try {
                val process = Runtime.getRuntime().exec(arrayOf("getprop", key))
                process.inputStream.bufferedReader().use { it.readLine().orEmpty().trim() }
            } catch (_: Throwable) {
                ""
            }
        }
    }
}
