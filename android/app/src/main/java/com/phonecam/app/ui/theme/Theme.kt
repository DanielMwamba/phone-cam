package com.phonecam.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Status colours (the "tally light"). Custom colours outside Material's ColorScheme: they keep
 * their meaning (green = live, amber = waiting) whatever dynamic color picks from the wallpaper.
 */
@Immutable
data class StatusColors(
    val live: Color,
    val onLive: Color,
    val liveContainer: Color,
    val onLiveContainer: Color,
    val wait: Color,
    val onWait: Color,
    val waitContainer: Color,
    val onWaitContainer: Color,
)

/** Camera chrome sits on the picture, so it is the same in every theme. */
object VideoColors {
    val background = Color.Black
    val scrim = Color.Black.copy(alpha = 0.6f)
    val content = Color.White
    val liveDot = Color(0xFF5BE38B)
}

val LocalStatusColors = staticCompositionLocalOf { lightStatusColors }

@Composable
fun PhoneCamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= 31 -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkScheme
        else -> lightScheme
    }
    CompositionLocalProvider(LocalStatusColors provides if (darkTheme) darkStatusColors else lightStatusColors) {
        MaterialTheme(colorScheme = colorScheme, typography = PhoneCamTypography, content = content)
    }
}
