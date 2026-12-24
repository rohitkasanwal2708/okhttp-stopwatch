package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.report.formatStartTime
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerType

/** The white card of the number tables. */
@Composable
internal fun TimingCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CARD_RADIUS))
            .background(ProfilerColors.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            style = ProfilerType.bodySmallSemiBold,
            color = ProfilerColors.textPrimary,
            modifier = Modifier.padding(bottom = 2.dp),
        )
        content()
    }
}

@Composable
internal fun TimingNote(text: String) =
    Text(
        text = text,
        style = ProfilerType.labelSmallMedium,
        color = ProfilerColors.textSecondary,
    )

internal val ApiCallTiming.isFailed: Boolean
    get() = httpStatus == null || httpStatus >= FIRST_ERROR_STATUS || error != null

/** Status, start time and what was special about the call, on one line. */
@Composable
internal fun apiCallNotes(call: ApiCallTiming): String =
    listOfNotNull(
        call.httpStatus?.toString() ?: stringResource(R.string.httpstopwatch_list_no_answer),
        call.error,
        LocalSlowCallMillis.current.let { if (call.isSlow(it)) stringResource(R.string.httpstopwatch_list_slow, formatThreshold(it)) else null },
        formatStartTime(call.startedAtMillis),
        when {
            call.steps.isNewConnection -> stringResource(R.string.httpstopwatch_list_new_connection)
            call.steps.isAnsweredByServer -> stringResource(R.string.httpstopwatch_list_reused_connection)
            else -> null
        },
        if (call.hadTokenRefresh) stringResource(R.string.httpstopwatch_list_token_refresh) else null,
    ).joinToString("  ·  ")

internal val CARD_RADIUS = 20.dp
private const val FIRST_ERROR_STATUS = 400
