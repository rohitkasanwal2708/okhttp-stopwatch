package io.github.rohitkasanwal2708.stopwatch.internal.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The stopwatch's own look, so it is the same in every app and borrows nothing from the app's
 * theme. Light or dark with the phone.
 */
@Composable
internal fun StopwatchTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Set before anything below reads a colour.
    StopwatchColors.use(dark)
    val colors =
        if (dark) {
            darkColorScheme(
                primary = StopwatchColors.primary,
                onPrimary = StopwatchColors.surface,
                background = StopwatchColors.page,
                onBackground = StopwatchColors.textPrimary,
                surface = StopwatchColors.surface,
                onSurface = StopwatchColors.textPrimary,
                error = StopwatchColors.error,
            )
        } else {
            lightColorScheme(
                primary = StopwatchColors.primary,
                onPrimary = StopwatchColors.surface,
                background = StopwatchColors.page,
                onBackground = StopwatchColors.textPrimary,
                surface = StopwatchColors.surface,
                onSurface = StopwatchColors.textPrimary,
                error = StopwatchColors.error,
            )
        }
    MaterialTheme(colorScheme = colors, content = content)
}

/** The colours of the theme in use. Every screen reads them here, so a new theme is one more [Palette]. */
internal object StopwatchColors {
    private var palette by mutableStateOf(Light)

    fun use(dark: Boolean) {
        palette = if (dark) Dark else Light
    }

    val isDark get() = palette === Dark
    val page get() = palette.page
    val surface get() = palette.surface
    val textPrimary get() = palette.textPrimary
    val textLabel get() = palette.textLabel
    val textSecondary get() = palette.textSecondary
    val inactive get() = palette.inactive
    val title get() = palette.title
    val primary get() = palette.primary
    val primaryLight get() = palette.primaryLight
    val accent get() = palette.accent
    val error get() = palette.error
    val cardBorder get() = palette.cardBorder
    val track get() = palette.track
    val backFill get() = palette.backFill
    val backBorder get() = palette.backBorder
    val backShadow get() = palette.backShadow
    val segmentShadow get() = palette.segmentShadow
    val segmentSelectedText get() = palette.segmentSelectedText
    val segmentText get() = palette.segmentText
    val scrim get() = palette.scrim
    val spinnerTrack get() = palette.spinnerTrack
    val highlight get() = palette.highlight

    // The graph: connection and app code beside the request's blue. The three stay apart for
    // colour-blind readers and reach 3:1 on the card. The light ones reach to the slowest call.
    val chartConnection get() = palette.chartConnection
    val chartConnectionLight get() = palette.chartConnection.copy(alpha = LIGHT_ALPHA)
    val chartRequestLight get() = palette.accent.copy(alpha = LIGHT_ALPHA)
    val chartAppCode get() = palette.chartAppCode
    val chartAppCodeLight get() = palette.chartAppCode.copy(alpha = LIGHT_ALPHA)

    // Where a request's two parts are shown apart: waiting keeps the blue, the download is lighter.
    val downloadShare get() = palette.downloadShare

    private const val LIGHT_ALPHA = 0.24f
}

internal class Palette(
    val page: Color,
    val surface: Color,
    val textPrimary: Color,
    val textLabel: Color,
    val textSecondary: Color,
    val inactive: Color,
    val title: Color,
    val primary: Color,
    val primaryLight: Color,
    val accent: Color,
    val error: Color,
    val cardBorder: Color,
    val track: Color,
    val backFill: Color,
    val backBorder: Color,
    val backShadow: Color,
    val segmentShadow: Color,
    val segmentSelectedText: Color,
    val segmentText: Color,
    val scrim: Color,
    val spinnerTrack: Color,
    val highlight: Color,
    val chartConnection: Color,
    val chartAppCode: Color,
    val downloadShare: Color,
)

private val Light =
    Palette(
        page = Color(0xFFF9FBFF),
        surface = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF1A1A1A),
        textLabel = Color(0xFF606060),
        textSecondary = Color(0xFF818181),
        inactive = Color(0xFFAEAEB2),
        title = Color(0xFF2F376D),
        primary = Color(0xFF29368F),
        primaryLight = Color(0xFFC5DEFF),
        accent = Color(0xFF3344B3),
        error = Color(0xFFEF4444),
        cardBorder = Color(0xFFF0F0F1),
        track = Color(0xFFF0F0F1),
        backFill = Color(0xFFF7F7F7),
        backBorder = Color(0xFFE2E2E2),
        backShadow = Color(0x26000000),
        segmentShadow = Color(0x26727272),
        segmentSelectedText = Color(0xFF0E2C63),
        segmentText = Color(0x80000000),
        scrim = Color(0x52000000),
        spinnerTrack = Color(0x1AFFFFFF),
        highlight = Color(0xFFFFE08A),
        chartConnection = Color(0xFFE8710A),
        chartAppCode = Color(0xFF129EAF),
        downloadShare = Color(0xFF9AA5E0),
    )

private val Dark =
    Palette(
        page = Color(0xFF0F1115),
        surface = Color(0xFF1A1D24),
        textPrimary = Color(0xFFECEEF2),
        textLabel = Color(0xFFB4B8C2),
        textSecondary = Color(0xFF8C919C),
        inactive = Color(0xFF5E636E),
        title = Color(0xFFC9D2FF),
        primary = Color(0xFF9DACFF),
        primaryLight = Color(0xFF26315E),
        accent = Color(0xFF8FA0FF),
        error = Color(0xFFFF6B6B),
        cardBorder = Color(0xFF262A33),
        track = Color(0xFF262A33),
        backFill = Color(0xFF20242C),
        backBorder = Color(0xFF323742),
        backShadow = Color(0x40000000),
        segmentShadow = Color(0x40000000),
        segmentSelectedText = Color(0xFFDDE4FF),
        segmentText = Color(0x99FFFFFF),
        scrim = Color(0x99000000),
        spinnerTrack = Color(0x33000000),
        highlight = Color(0xFF6B5A16),
        chartConnection = Color(0xFFF08A2C),
        chartAppCode = Color(0xFF2FBACB),
        downloadShare = Color(0xFF5A66A8),
    )

/** The system font in the few sizes these screens use. */
internal object StopwatchType {
    val heading1SemiBold =
        TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.4.sp, letterSpacing = (-0.64).sp)
    val heading5Medium =
        TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 19.2.sp, letterSpacing = (-0.64).sp)
    val bodySmallMedium =
        TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 21.7.sp, letterSpacing = (-0.14).sp)
    val bodySmallSemiBold = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 21.7.sp)
    val buttonSmallSemiBold = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 19.2.sp)
    val labelSmallBold = TextStyle(fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 14.4.sp)
    val labelSmallMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 15.84.sp)

    /** Headers and bodies: every letter the same width, so JSON lines up. */
    val code = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp)
}
