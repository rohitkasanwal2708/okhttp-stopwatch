package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepTimes
import io.github.rohitkasanwal2708.stopwatch.internal.model.TimingStep
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchType
import java.util.Locale

@Composable
internal fun Stat(
    @StringRes label: Int,
    millis: Double?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = stringResource(label), style = StopwatchType.labelSmallMedium, color = StopwatchColors.textSecondary)
        Text(text = shortMillis(millis), style = StopwatchType.heading5Medium, color = StopwatchColors.textPrimary)
    }
}

/** Connection, request and app code side by side; the group rows under it are its legend. */
@Composable
internal fun SplitBar(steps: StepTimes) {
    val parts = GROUPS.mapNotNull { group -> group.millis(steps)?.takeIf { it > 0 }?.let { it to colorOf(group) } }
    Canvas(modifier = Modifier.fillMaxWidth().height(SPLIT_BAR_HEIGHT).clip(RoundedCornerShape(BAR_RADIUS))) {
        val gap = PART_GAP.toPx()
        val width = size.width - gap * (parts.size - 1)
        val sum = parts.sumOf { it.first }
        var start = 0f
        parts.forEach { (millis, color) ->
            val partWidth = (width * (millis / sum)).toFloat()
            drawRect(color, topLeft = Offset(start, 0f), size = Size(partWidth, size.height))
            start += partWidth + gap
        }
    }
}

/** One step over many calls: the average in figures and as the solid bar, the fastest and slowest under it. */
@Composable
internal fun RangeRow(
    stats: StepStats,
    scale: Double,
    label: String = stats.step.label,
    note: String? = null,
    dot: Color? = null,
) {
    val average = stats.average
    val min = stats.min
    val max = stats.max
    if (average == null || min == null || max == null) {
        RowLabel(label = label, value = shortMillis(null), note = note, dot = dot)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
        RowLabel(label = label, value = shortMillis(average), note = note, dot = dot)
        TimeBar(
            average = average / scale,
            color = colorOf(stats.step),
            min = min / scale,
            max = max / scale,
            maxColor = lightColorOf(stats.step),
        )
        TimingNote(stringResource(R.string.httpstopwatch_graph_range, shortMillis(min), shortMillis(max)))
    }
}

@Composable
internal fun RowLabel(
    label: String,
    value: String,
    note: String? = null,
    dot: Color? = null,
) {
    val isGroup = dot != null
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) Box(modifier = Modifier.padding(end = 8.dp).size(10.dp).background(dot, CircleShape))
        Text(
            text = label,
            style = if (isGroup) StopwatchType.bodySmallSemiBold else StopwatchType.bodySmallMedium,
            color = if (isGroup) StopwatchColors.textPrimary else StopwatchColors.textLabel,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        if (note != null) {
            Text(
                text = note,
                style = StopwatchType.bodySmallMedium,
                color = StopwatchColors.textSecondary,
                modifier = Modifier.padding(end = 12.dp),
            )
        }
        Text(
            text = value,
            style = if (isGroup) StopwatchType.bodySmallSemiBold else StopwatchType.bodySmallMedium,
            color = StopwatchColors.textPrimary,
        )
    }
}

/**
 * Solid up to [average], light up to [max], with a notch at [min], all as parts of the full width.
 * The row's text carries the same values, so the drawing needs no description.
 */
@Composable
internal fun TimeBar(
    average: Double,
    color: Color,
    min: Double = average,
    max: Double = average,
    maxColor: Color = color,
) {
    Canvas(modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT)) {
        drawBar(width = size.width, color = StopwatchColors.track)
        // A step of a few milliseconds still has to be seen.
        fun widthOf(part: Double) = (size.width * part).toFloat().coerceIn(MIN_BAR_WIDTH.toPx(), size.width)
        if (max > average) drawBar(width = widthOf(max), color = maxColor)
        drawBar(width = widthOf(average), color = color)
        val notch = widthOf(min)
        val room = NOTCH_WIDTH.toPx() * 2
        if (notch > room && notch < widthOf(average) - room) {
            drawRect(StopwatchColors.surface, topLeft = Offset(notch, 0f), size = Size(NOTCH_WIDTH.toPx(), size.height))
        }
    }
}

/** A bar that starts where its call started, as parts of the full width. */
@Composable
internal fun SpanBar(
    from: Double,
    to: Double,
    color: Color,
) {
    val track = StopwatchColors.track
    Canvas(modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT)) {
        val radius = CornerRadius(BAR_RADIUS.toPx())
        drawRoundRect(track, cornerRadius = radius)
        val width = (size.width * (to - from)).toFloat().coerceAtLeast(BAR_HEIGHT.toPx())
        val left = (size.width * from).toFloat().coerceAtMost(size.width - width)
        drawRoundRect(color, topLeft = Offset(left, 0f), size = Size(width, size.height), cornerRadius = radius)
    }
}

/** Square where it starts; the end that carries the value is rounded. */
private fun DrawScope.drawBar(
    width: Float,
    color: Color,
) {
    val radius = CornerRadius(minOf(BAR_RADIUS.toPx(), width))
    val bar = RoundRect(rect = Rect(Offset.Zero, Size(width, size.height)), topRight = radius, bottomRight = radius)
    drawPath(Path().apply { addRoundRect(bar) }, color)
}

/** One colour per group, shared by the steps inside it; the total across APIs takes the request's navy. */
@Composable
internal fun colorOf(step: TimingStep): Color {
    return when (groupOf(step)) {
        TimingStep.CONNECTION -> StopwatchColors.chartConnection
        TimingStep.APP_CODE -> StopwatchColors.chartAppCode
        else -> StopwatchColors.accent
    }
}

@Composable
private fun lightColorOf(step: TimingStep): Color {
    return when (groupOf(step)) {
        TimingStep.CONNECTION -> StopwatchColors.chartConnectionLight
        TimingStep.APP_CODE -> StopwatchColors.chartAppCodeLight
        else -> StopwatchColors.chartRequestLight
    }
}

/** The steps are listed under their group, so a step's group is the last one before it. */
private fun groupOf(step: TimingStep): TimingStep = GROUPS.lastOrNull { it <= step } ?: TimingStep.TOTAL

internal fun stepsIn(group: TimingStep): List<TimingStep> = TimingStep.entries.filter { it !in GROUPS && groupOf(it) == group }

/** Whole milliseconds read faster; the Numbers view has the exact value. */
internal fun shortMillis(value: Double?): String =
    when {
        value == null -> "-"
        value < ONE_DECIMAL_BELOW -> String.format(Locale.US, "%.1f ms", value)
        else -> String.format(Locale.US, "%,.0f ms", value)
    }

internal val GROUPS = listOf(TimingStep.CONNECTION, TimingStep.REQUEST, TimingStep.APP_CODE)

internal val STEP_GAP = 14.dp

internal val BAR_GAP = 6.dp

private val SPLIT_BAR_HEIGHT = 16.dp

internal val BAR_HEIGHT = 8.dp

internal val BAR_RADIUS = 4.dp

private val MIN_BAR_WIDTH = 2.dp

private val PART_GAP = 2.dp

private val NOTCH_WIDTH = 2.dp
