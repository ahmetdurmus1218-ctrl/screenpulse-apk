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

        private const val PREFS = "device_identity"
        @Volatile private var autoCache: DeviceIdentity? = null

        /** The person's own name for their phone, used instead of the detected one
         *  everywhere (home screen, widgets) — for models the lists don't know right. */
        fun setCustomName(context: Context, brand: String, model: String) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("brand", brand.trim()).putString("model", model.trim()).apply()
        }

        fun clearCustomName(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        }

        fun hasCustomName(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains("brand")

        /** Custom name if set, else the detected one (cached for the process: detection
         *  reads system properties and scans the bundled device list). Off the main thread. */
        fun resolve(context: Context): DeviceIdentity {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val customBrand = prefs.getString("brand", null)
            if (customBrand != null) {
                val customModel = prefs.getString("model", "").orEmpty()
                return DeviceIdentity(
                    brand = customBrand,
                    model = customModel,
                    family = familyOf("$customBrand ${Build.MANUFACTURER}".lowercase()),
                    androidVersion = "Android ${Build.VERSION.RELEASE}"
                )
            }
            return autoCache ?: detect(context).also { autoCache = it }
        }

        private fun detect(context: Context): DeviceIdentity {
            val manufacturer = Build.MANUFACTURER.orEmpty().trim()
            val family = familyOf("${Build.MANUFACTURER} ${Build.BRAND}".lowercase())

            val fromProps = MARKET_NAME_PROPS.firstNotNullOfOrNull { key -> readProp(key).takeIf { it.isNotBlank() } }
            // Newer OEM builds (e.g. vivo on Android 16+) no longer let apps read those
            // properties, so Build.MODEL is looked up in a bundled copy of Google Play's
            // public device list ("V2515" -> vivo "X300"); see tools/update_devices.py.
            val fromList = if (fromProps == null) lookupModel(context, Build.MODEL.orEmpty().trim()) else null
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
            if (fromList != null) {
                val (listBrand, listName) = fromList
                // The list's names usually leave the brand out ("X300"), sometimes not ("Redmi Note 13").
                val model = if (listName.startsWith("$listBrand ", ignoreCase = true)) listName.substring(listBrand.length + 1) else listName
                return DeviceIdentity(
                    brand = listBrand.ifBlank { manufacturer.replaceFirstChar { it.uppercase() } },
                    model = model,
                    family = family,
                    androidVersion = "Android ${Build.VERSION.RELEASE}"
                )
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

        /** (brand, marketing name) for a model code from assets/devices.tsv.gz, or null. */
        private fun lookupModel(context: Context, modelCode: String): Pair<String, String>? {
            if (modelCode.isBlank()) return null
            val key = modelCode.lowercase() + "\t"
            return try {
                context.assets.open("devices.tsv.gz").use { raw ->
                    java.util.zip.GZIPInputStream(raw).bufferedReader().useLines { lines ->
                        lines.firstOrNull { it.startsWith(key) }?.split('\t')
                            ?.takeIf { it.size >= 3 && it[2].isNotBlank() }
                            ?.let { it[1] to it[2] }
                    }
                }
            } catch (_: Throwable) {
                null
            }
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
