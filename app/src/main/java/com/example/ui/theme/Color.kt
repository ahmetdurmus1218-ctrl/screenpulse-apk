package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ScreenPulse "Aurora" palette — fixed, does not depend on device wallpaper.
// Deep ink surfaces that step up in small even increments, one cobalt brand
// accent, and a small set of data hues that mean the same thing everywhere
// (blue = screen on, periwinkle = screen off/standby, green = battery,
// amber = charging/unlocks, violet = secondary series).

// Dark surfaces
val InkBackground = Color(0xFF06080D)
val InkSurface = Color(0xFF0C0F16)
val InkSurfaceLow = Color(0xFF0F131B)
val InkSurfaceContainer = Color(0xFF131823)
val InkSurfaceHigh = Color(0xFF19202D)
val InkSurfaceHighest = Color(0xFF212938)
val InkOutline = Color(0xFF222A3A)
val InkOutlineSoft = Color(0xFF1A2030)
val InkTextPrimary = Color(0xFFF1F4FA)
val InkTextSecondary = Color(0xFF8C95AA)

// Light surfaces
val MistBackground = Color(0xFFF3F5FA)
val MistSurface = Color(0xFFFFFFFF)
val MistSurfaceContainer = Color(0xFFFFFFFF)
val MistSurfaceHigh = Color(0xFFEDF0F7)
val MistSurfaceHighest = Color(0xFFE4E8F1)
val MistOutline = Color(0xFFE1E5EE)
val MistOutlineSoft = Color(0xFFECEFF5)
val MistTextPrimary = Color(0xFF0E1220)
val MistTextSecondary = Color(0xFF5D6577)

// Brand + data hues
val PulseBlue = Color(0xFF5B8CFF)        // brand accent on dark, screen-on series
val PulseBlueDeep = Color(0xFF2F5BFF)    // brand accent on light
val PulsePeriwinkle = Color(0xFFA9BCFF)  // screen-off / standby series
val PulseAqua = Color(0xFF3CE3D3)
val PulseGreen = Color(0xFF34D399)       // battery
val PulseAmber = Color(0xFFFFB547)       // charging, unlocks
val PulseViolet = Color(0xFFA78BFA)
val PulseCoral = Color(0xFFFF7A59)       // estimated battery impact
val PulseRed = Color(0xFFFF6B6B)
