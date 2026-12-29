package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.Mark
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming

/**
 * Calls that belong together, such as everything one screen asked for when it opened: each started
 * less than [GROUP_GAP_MILLIS] after the one before it ended.
 */
internal data class CallGroup(
    /** In the order they started. Never empty. */
    val calls: List<CallTiming>,
    /** What the app called this moment with `HttpStopwatch.mark`, if it did. */
    val label: String?,
    /** The most calls that were running at one moment. */
    val atTheSameTime: Int,
) {
    val startedAtMillis: Long
        get() = calls.first().startedAtMillis

    /** From the first call's start to the last call's end: what the user waited for. */
    val lengthMillis: Long
        get() = (calls.maxOf { it.endedAtMillis } - startedAtMillis).coerceAtLeast(1)

    /** Unique, and the same while more calls join the group. */
    val id: Long
        get() = calls.first().id
}

/**
 * The calls as callGroups, the newest group first. A quiet gap ends a group, and so does a mark: calls
 * that start after a mark are a new group with the mark's name.
 */
internal fun List<CallTiming>.callGroups(
    marks: List<Mark> = emptyList(),
    gapMillis: Long = GROUP_GAP_MILLIS,
): List<CallGroup> {
    val byTime = marks.sortedBy { it.atMillis }
    val groups = ArrayList<MutableList<CallTiming>>()
    val labels = ArrayList<String?>()
    var end = Long.MIN_VALUE
    var previousStart = Long.MIN_VALUE
    for (call in sortedWith(compareBy({ it.startedAtMillis }, { it.id }))) {
        val mark = byTime.lastOrNull { it.atMillis > previousStart && it.atMillis <= call.startedAtMillis }
        if (groups.isEmpty() || mark != null || call.startedAtMillis - end >= gapMillis) {
            groups += ArrayList<CallTiming>()
            labels += mark?.label
            end = call.endedAtMillis
        }
        groups.last() += call
        end = maxOf(end, call.endedAtMillis)
        previousStart = call.startedAtMillis
    }
    return groups.indices.reversed().map { CallGroup(calls = groups[it], label = labels[it], atTheSameTime = groups[it].mostAtOnce()) }
}

/** A call that ends in the same millisecond another starts is not counted as running with it. */
private fun List<CallTiming>.mostAtOnce(): Int {
    val changes = flatMap { listOf(it.startedAtMillis to 1, it.endedAtMillis.coerceAtLeast(it.startedAtMillis + 1) to -1) }
    var running = 0
    var most = 0
    for ((_, change) in changes.sortedWith(compareBy({ it.first }, { it.second }))) {
        running += change
        most = maxOf(most, running)
    }
    return most
}

internal const val GROUP_GAP_MILLIS = 2_000L
