package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchType

/** The round back button on the left and the screen's title in the middle. */
@Composable
internal fun BackHeader(
    title: String,
    titleStyle: TextStyle,
    topGap: Dp,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().padding(top = topGap)) {
        Box(
            modifier =
            Modifier
                .align(Alignment.CenterStart)
                .size(BACK_DISC_SIZE)
                .shadow(
                    elevation = 3.dp,
                    shape = CircleShape,
                    ambientColor = StopwatchColors.backShadow,
                    spotColor = StopwatchColors.backShadow,
                )
                .clip(CircleShape)
                .background(StopwatchColors.backFill)
                .border(HAIRLINE, StopwatchColors.backBorder, CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            // The chevron points right; mirrored to point back.
            Image(
                painter = painterResource(R.drawable.httpstopwatch_ic_back),
                contentDescription = stringResource(R.string.httpstopwatch_back),
                modifier = Modifier.size(BACK_CHEVRON_SIZE).graphicsLayer { scaleX = -1f },
            )
        }
        Text(
            text = title,
            style = titleStyle,
            color = StopwatchColors.textPrimary,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/**
 * A pill track with its options sharing the width; the selected one is lifted on white. A tap on
 * the selected option does nothing.
 */
@Composable
internal fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    onSelected: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TRACK_RADIUS))
            .background(StopwatchColors.track)
            .padding(TRACK_PADDING),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val shape = RoundedCornerShape(TRACK_RADIUS)
            Box(
                modifier =
                Modifier
                    .weight(1f)
                    .height(SEGMENT_HEIGHT)
                    .then(
                        if (isSelected) {
                            Modifier
                                .shadow(
                                    elevation = SEGMENT_ELEVATION,
                                    shape = shape,
                                    ambientColor = StopwatchColors.segmentShadow,
                                    spotColor = StopwatchColors.segmentShadow,
                                )
                                .clip(shape)
                                .background(StopwatchColors.surface)
                        } else {
                            Modifier.clip(shape)
                        },
                    )
                    .clickable { if (!isSelected) onSelected(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    style = StopwatchType.bodySmallMedium,
                    color = if (isSelected) StopwatchColors.segmentSelectedText else StopwatchColors.segmentText,
                    // Four pages share the width: a label is cut short before it wraps.
                    maxLines = 1,
                )
            }
        }
    }
}

/** The small ring that turns inside a dark button while its work runs. */
@Composable
internal fun ActionSpinner(modifier: Modifier = Modifier) {
    val rotation by rememberInfiniteTransition(label = "actionSpinner").animateFloat(
        initialValue = 0f,
        targetValue = FULL_TURN_DEGREES,
        animationSpec =
        infiniteRepeatable(
            animation = tween(durationMillis = SPINNER_REVOLUTION_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "actionSpinnerRotation",
    )
    Canvas(modifier = modifier.size(SPINNER_SIZE)) {
        val stroke = SPINNER_STROKE.toPx()
        rotate(rotation) {
            drawCircle(
                brush = Brush.sweepGradient(listOf(StopwatchColors.spinnerTrack, StopwatchColors.surface)),
                radius = (size.minDimension - stroke) / 2f,
                style = Stroke(width = stroke),
            )
        }
    }
}

/** [clickable] that runs [onClick] at once and then ignores more taps for half a second. */
internal fun Modifier.singleClickable(
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier =
    composed {
        val latest by rememberUpdatedState(onClick)
        val lastTap = remember { longArrayOf(NEVER) }
        clickable(enabled = enabled) {
            // elapsedRealtime, so a change of the wall clock can neither swallow nor replay a tap.
            val now = SystemClock.elapsedRealtime()
            if (lastTap[0] == NEVER || now - lastTap[0] >= CLICK_DEBOUNCE_MS) {
                lastTap[0] = now
                latest()
            }
        }
    }

private val BACK_DISC_SIZE = 36.dp
private val BACK_CHEVRON_SIZE = 20.971.dp
private val HAIRLINE = 0.874.dp
private val TRACK_RADIUS = 100.dp
private val TRACK_PADDING = 3.5.dp
private val SEGMENT_HEIGHT = 31.5.dp
private val SEGMENT_ELEVATION = 2.dp
private val SPINNER_SIZE = 14.dp
private val SPINNER_STROKE = 2.dp
private const val SPINNER_REVOLUTION_MS = 700
private const val FULL_TURN_DEGREES = 360f
private const val CLICK_DEBOUNCE_MS = 500L
private const val NEVER = -1L
