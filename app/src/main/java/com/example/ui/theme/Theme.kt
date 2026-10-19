package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val AuroraDarkColorScheme = darkColorScheme(
    primary = PulseBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF16245A),
    onPrimaryContainer = Color(0xFFDCE5FF),
    secondary = PulseAqua,
    onSecondary = Color(0xFF002A26),
    secondaryContainer = Color(0xFF123A44),
    onSecondaryContainer = Color(0xFFC8F7F2),
    tertiary = PulseGreen,
    onTertiary = Color(0xFF00271A),
    background = InkBackground,
    onBackground = InkTextPrimary,
    surface = InkSurface,
    onSurface = InkTextPrimary,
    surfaceVariant = InkSurfaceHigh,
    onSurfaceVariant = InkTextSecondary,
    surfaceTint = PulseBlue,
    surfaceContainerLowest = InkBackground,
    surfaceContainerLow = InkSurfaceLow,
    surfaceContainer = InkSurfaceContainer,
    surfaceContainerHigh = InkSurfaceHigh,
    surfaceContainerHighest = InkSurfaceHighest,
    surfaceBright = InkSurfaceHighest,
    surfaceDim = InkBackground,
    outline = InkOutline,
    outlineVariant = InkOutlineSoft,
    error = PulseRed,
)

private val AuroraLightColorScheme = lightColorScheme(
    primary = PulseBlueDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E9FF),
    onPrimaryContainer = Color(0xFF0F1F5C),
    secondary = Color(0xFF0C9E93),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F5F1),
    onSecondaryContainer = Color(0xFF00332E),
    tertiary = Color(0xFF0F9F6E),
    background = MistBackground,
    onBackground = MistTextPrimary,
    surface = MistSurface,
    onSurface = MistTextPrimary,
    surfaceVariant = MistSurfaceHigh,
    onSurfaceVariant = MistTextSecondary,
    surfaceTint = PulseBlueDeep,
    surfaceContainerLowest = MistBackground,
    surfaceContainerLow = MistSurface,
    surfaceContainer = MistSurfaceContainer,
    surfaceContainerHigh = MistSurfaceHigh,
    surfaceContainerHighest = MistSurfaceHighest,
    surfaceBright = MistSurface,
    surfaceDim = MistSurfaceHighest,
    outline = MistOutline,
    outlineVariant = MistOutlineSoft,
    error = Color(0xFFE5484D),
)

/** Soft, generous radii — cards use extraLarge, inner tiles large/medium. */
private val AuroraShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  // Dynamic (wallpaper-based) color is OFF by default: ScreenPulse has its own fixed
  // "Aurora" brand palette and should look the same on every device regardless of wallpaper.
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }

      darkTheme -> AuroraDarkColorScheme
      else -> AuroraLightColorScheme
    }

  MaterialTheme(colorScheme = colorScheme, typography = Typography, shapes = AuroraShapes, content = content)
}
