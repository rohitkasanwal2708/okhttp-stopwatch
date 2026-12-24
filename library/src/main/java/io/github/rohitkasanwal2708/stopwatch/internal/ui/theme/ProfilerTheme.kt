package io.github.rohitkasanwal2708.stopwatch.internal.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The profiler's own look, so it is the same in every app and borrows nothing from the app's
 * theme. Always light: it is a tool screen, read next to logs and numbers.
 */
@Composable
internal fun ProfilerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme =
        lightColorScheme(
            primary = ProfilerColors.primary,
            onPrimary = ProfilerColors.surface,
            background = ProfilerColors.page,
            onBackground = ProfilerColors.textPrimary,
            surface = ProfilerColors.surface,
            onSurface = ProfilerColors.textPrimary,
            error = ProfilerColors.error,
        ),
        content = content,
    )
}

internal object ProfilerColors {
    val page = Color(0xFFF9FBFF)
    val surface = Color(0xFFFFFFFF)
    val textPrimary = Color(0xFF1A1A1A)
    val textLabel = Color(0xFF606060)
    val textSecondary = Color(0xFF818181)
    val inactive = Color(0xFFAEAEB2)
    val title = Color(0xFF2F376D)
    val primary = Color(0xFF29368F)
    val primaryLight = Color(0xFFC5DEFF)
    val accent = Color(0xFF3344B3)
    val error = Color(0xFFEF4444)
    val cardBorder = Color(0xFFF0F0F1)
    val track = Color(0xFFF0F0F1)
    val backFill = Color(0xFFF7F7F7)
    val backBorder = Color(0xFFE2E2E2)
    val backShadow = Color(0x26000000)
    val segmentShadow = Color(0x26727272)
    val segmentSelectedText = Color(0xFF0E2C63)
    val segmentText = Color(0x80000000)
    val scrim = Color(0x52000000)
    val spinnerTrack = Color(0x1AFFFFFF)

    // The graph: connection and app code beside the request's blue. The three stay apart for
    // colour-blind readers and reach 3:1 on white. The light ones reach to the slowest call.
    val chartConnection = Color(0xFFE8710A)
    val chartConnectionLight = Color(0x3DE8710A)
    val chartRequestLight = Color(0x3D3344B3)
    val chartAppCode = Color(0xFF129EAF)
    val chartAppCodeLight = Color(0x3D129EAF)

    // Where a request's two parts are shown apart: waiting keeps the blue, the download is lighter.
    val downloadShare = Color(0xFF9AA5E0)
}

/** The system font in the few sizes these screens use. */
internal object ProfilerType {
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
}
