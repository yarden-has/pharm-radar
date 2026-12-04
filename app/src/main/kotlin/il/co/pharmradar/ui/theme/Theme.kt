package il.co.pharmradar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

private val PharmLightColorScheme = lightColorScheme(
    primary = PharmColors.CoursePlum,
    onPrimary = PharmColors.SurfaceWhite,
    primaryContainer = PharmColors.CoursePlumSoft,
    onPrimaryContainer = PharmColors.CoursePlum,
    secondary = PharmColors.PineDeep,
    onSecondary = PharmColors.SurfaceWhite,
    secondaryContainer = PharmColors.LegendSage,
    onSecondaryContainer = PharmColors.PineDeep,
    background = PharmColors.MapCanvas,
    onBackground = PharmColors.InkPrimary,
    surface = PharmColors.SurfaceWhite,
    onSurface = PharmColors.InkPrimary,
    surfaceVariant = PharmColors.LegendSage,
    onSurfaceVariant = PharmColors.InkMuted,
    outline = PharmColors.HairlineStrong,
    outlineVariant = PharmColors.Hairline,
    error = PharmColors.StockOut,
    onError = PharmColors.SurfaceWhite,
    errorContainer = PharmColors.StockOutBg,
    onErrorContainer = PharmColors.StockOut,
)

@Composable
fun PharmRadarTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = PharmLightColorScheme,
            typography = PharmTypography,
            content = content,
        )
    }
}
