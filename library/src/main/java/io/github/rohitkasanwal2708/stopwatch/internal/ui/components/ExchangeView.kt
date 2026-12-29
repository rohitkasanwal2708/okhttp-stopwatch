package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import io.github.rohitkasanwal2708.stopwatch.internal.report.bytesText
import io.github.rohitkasanwal2708.stopwatch.internal.report.linesOf
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchType

/**
 * One side of a call: a first line, its headers and its body. The body is a list of lines, so a
 * large one costs only what is on screen, and it can be searched.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ExchangeView(
    firstLine: String,
    headers: List<Pair<String, String>>,
    body: BodyText,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lines = remember(body.text) { body.text?.let(::linesOf).orEmpty() }
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(lines, query) { if (query.isBlank()) emptyList() else lines.indices.filter { lines[it].contains(query, ignoreCase = true) } }
    var match by remember(matches) { mutableIntStateOf(0) }
    val list = rememberLazyListState()
    var headerHeight by remember { mutableIntStateOf(0) }
    // The line with the match comes into view, a little below the search box that stays on top.
    LaunchedEffect(matches, match) { matches.getOrNull(match)?.let { list.animateScrollToItem(ITEMS_ABOVE_BODY + it, -(headerHeight + SCROLL_BELOW_SEARCH)) } }

    LazyColumn(state = list, modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 16.dp)) {
        item(key = "first") {
            Card {
                SelectionContainer { Text(text = firstLine, style = StopwatchType.code, color = StopwatchColors.textPrimary) }
            }
        }
        item(key = "headers") {
            Card(modifier = Modifier.padding(top = 12.dp)) {
                Text(
                    text = stringResource(R.string.httpstopwatch_exchange_headers, headers.size),
                    style = StopwatchType.bodySmallSemiBold,
                    color = StopwatchColors.textPrimary,
                )
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { headers.forEach { (name, value) -> Text(text = headerLine(name, value), style = StopwatchType.code) } }
                }
            }
        }
        // Stays on top while the body scrolls under it, so the search is always at hand.
        stickyHeader(key = "body") {
            Box(modifier = Modifier.fillMaxWidth().background(StopwatchColors.page).onSizeChanged { headerHeight = it.height }) {
                BodyHeader(
                    body = body,
                    query = query,
                    onQuery = { query = it },
                    match = match,
                    matches = matches.size,
                    onStep = { step -> if (matches.isNotEmpty()) match = (match + step + matches.size) % matches.size },
                    onCopy = { body.text?.let { onCopy(lines.joinToString("\n")) } },
                )
            }
        }
        itemsIndexed(lines) { index, line ->
            val isLast = index == lines.lastIndex
            Text(
                text = if (query.isBlank()) AnnotatedString(line) else highlighted(line, query, isCurrent = matches.getOrNull(match) == index),
                style = StopwatchType.code,
                color = StopwatchColors.textPrimary,
                modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(if (isLast) RoundedCornerShape(bottomStart = CARD_RADIUS, bottomEnd = CARD_RADIUS) else RoundedCornerShape(0.dp))
                    .background(StopwatchColors.surface)
                    .padding(start = 16.dp, end = 16.dp, bottom = if (isLast) 16.dp else 0.dp),
            )
        }
    }
}

/** The top of the body's card: what it is, why a part is missing, and the search. Its lines follow as rows of their own. */
@Composable
private fun BodyHeader(
    body: BodyText,
    query: String,
    onQuery: (String) -> Unit,
    match: Int,
    matches: Int,
    onStep: (Int) -> Unit,
    onCopy: () -> Unit,
) {
    val hasText = body.text != null
    val shape = if (hasText) RoundedCornerShape(topStart = CARD_RADIUS, topEnd = CARD_RADIUS) else RoundedCornerShape(CARD_RADIUS)
    Column(
        modifier =
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(StopwatchColors.surface)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (hasText) 10.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.httpstopwatch_exchange_body), style = StopwatchType.bodySmallSemiBold, color = StopwatchColors.textPrimary)
                val about = listOfNotNull(body.contentType, body.bytes?.let(::bytesText)).joinToString("  ·  ")
                if (about.isNotEmpty()) Text(text = about, style = StopwatchType.labelSmallMedium, color = StopwatchColors.textSecondary)
            }
            if (hasText) TextAction(label = stringResource(R.string.httpstopwatch_exchange_copy), onClick = onCopy)
        }
        bodyNote(body)?.let { Text(text = it, style = StopwatchType.labelSmallMedium, color = StopwatchColors.textLabel) }
        if (hasText) {
            SearchField(text = query, hint = stringResource(R.string.httpstopwatch_exchange_search), onChange = onQuery, onSearch = { onStep(1) })
            if (query.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text =
                        if (matches == 0) {
                            stringResource(R.string.httpstopwatch_exchange_no_match)
                        } else {
                            stringResource(R.string.httpstopwatch_exchange_matches, match + 1, matches)
                        },
                        style = StopwatchType.labelSmallMedium,
                        color = StopwatchColors.textLabel,
                        modifier = Modifier.weight(1f),
                    )
                    if (matches > 1) {
                        TextAction(label = "↑", description = stringResource(R.string.httpstopwatch_exchange_previous), onClick = { onStep(-1) })
                        TextAction(label = "↓", description = stringResource(R.string.httpstopwatch_exchange_next), onClick = { onStep(1) })
                    }
                }
            }
        }
    }
}

@Composable
private fun Card(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(CARD_RADIUS)).background(StopwatchColors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun TextAction(
    label: String,
    onClick: () -> Unit,
    description: String = label,
) {
    Text(
        text = label,
        style = StopwatchType.bodySmallSemiBold,
        color = StopwatchColors.accent,
        modifier =
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** Why there is no text, or not all of it. Null when the whole body is shown. */
@Composable
private fun bodyNote(body: BodyText): String? =
    when (body.note) {
        BodyNote.COMPLETE -> null
        BodyNote.EMPTY -> stringResource(R.string.httpstopwatch_body_empty)
        BodyNote.CUT ->
            body.bytes?.let { stringResource(R.string.httpstopwatch_body_cut, bytesText(it)) } ?: stringResource(R.string.httpstopwatch_body_cut_unknown)
        BodyNote.NOT_TEXT -> stringResource(R.string.httpstopwatch_body_not_text)
        BodyNote.NOT_READ -> stringResource(R.string.httpstopwatch_body_not_read)
        BodyNote.ONE_SHOT -> stringResource(R.string.httpstopwatch_body_one_shot)
        BodyNote.ENCODED -> stringResource(R.string.httpstopwatch_body_encoded)
        BodyNote.OFF -> stringResource(R.string.httpstopwatch_body_off)
        BodyNote.NOT_CAPTURED -> stringResource(R.string.httpstopwatch_body_not_captured)
        BodyNote.REMOVED -> stringResource(R.string.httpstopwatch_body_removed)
    }

@Composable
private fun headerLine(
    name: String,
    value: String,
): AnnotatedString =
    buildAnnotatedString {
        pushStyle(SpanStyle(color = StopwatchColors.accent, fontWeight = FontWeight.SemiBold))
        append(name)
        append(": ")
        pop()
        pushStyle(SpanStyle(color = StopwatchColors.textPrimary))
        append(value)
        pop()
    }

@Composable
private fun highlighted(
    line: String,
    query: String,
    isCurrent: Boolean,
): AnnotatedString {
    val mark = SpanStyle(background = StopwatchColors.highlight, fontWeight = if (isCurrent) FontWeight.Bold else null)
    return buildAnnotatedString {
        append(line)
        var from = line.indexOf(query, ignoreCase = true)
        while (from != -1) {
            addStyle(mark, from, from + query.length)
            from = line.indexOf(query, from + query.length, ignoreCase = true)
        }
    }
}

/** The first line, the headers and the top of the body come before the body's lines. */
private const val ITEMS_ABOVE_BODY = 3
private const val SCROLL_BELOW_SEARCH = 24
