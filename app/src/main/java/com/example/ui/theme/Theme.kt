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

private val DarkColorScheme =
  darkColorScheme(
    primary = ElectricTeal,
    onPrimary = MidnightNavy,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = TealContainerLight,
    secondary = AzureBlue,
    onSecondary = MidnightNavy,
    tertiary = AmberAlert,
    background = MidnightNavy,
    onBackground = DarkOnSurface,
    surface = DeepSlate,
    onSurface = DarkOnSurface,
    surfaceVariant = Color(0xFF1B2B44),
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = SlateBorder,
    error = CoralLive
  )

private val LightColorScheme =
  lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = MidnightNavy,
    secondary = DeepAzure,
    onSecondary = Color.White,
    tertiary = AmberAlert,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = Color(0xFFCBD5E1),
    error = CoralLive
  )

private val RutaVivaShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
  )

@Composable
fun RutaVivaTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit
) {
  val colorScheme =
    when {
      dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      }
      darkTheme -> DarkColorScheme
      else -> LightColorScheme
    }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = RutaVivaTypography,
    shapes = RutaVivaShapes,
    content = content
  )
}
