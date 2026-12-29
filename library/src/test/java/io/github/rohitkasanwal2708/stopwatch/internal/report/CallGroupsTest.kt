package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.Mark
import io.github.rohitkasanwal2708.stopwatch.internal.data.Marks
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.apiSteps
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** In these tests a call's id is also the millisecond it started in. */
class CallGroupsTest {
    @Test
    fun `calls less than two seconds apart are one group and the newest group is first`() {
        // The second call ends at 400: one that starts at 2399 still belongs, one at 2400 does not.
        val calls = listOf(call(0, 300), call(100, 300), call(2_400, 200), call(9_000, 100))
        val callGroups = calls.shuffled().callGroups()
        assertThat(callGroups.map { group -> group.calls.map { it.id } })
            .containsExactly(listOf(9_000L), listOf(2_400L), listOf(0L, 100L)).inOrder()
        assertThat(listOf(call(0, 300), call(100, 300), call(2_399, 200)).callGroups()).hasSize(1)
        assertThat(callGroups.last().lengthMillis).isEqualTo(400)
        assertThat(callGroups.last().startedAtMillis).isEqualTo(0)
    }

    @Test
    fun `the gap is counted from the end of the longest call, not from the last start`() {
        // The first call is still running when the third starts, so it is one screen's work.
        val callGroups = listOf(call(0, 5_000), call(100, 200), call(4_000, 300), call(6_999, 100), call(9_100, 100)).callGroups()
        assertThat(callGroups.map { it.calls.size }).containsExactly(1, 4).inOrder()
        assertThat(callGroups.last().lengthMillis).isEqualTo(7_099)
    }

    @Test
    fun `it counts the most calls that ran at one moment`() {
        val together = listOf(call(0, 500), call(100, 500), call(200, 100), call(700, 100)).callGroups().single()
        assertThat(together.atTheSameTime).isEqualTo(3)
        // One ends in the millisecond the next starts: that is one after the other.
        assertThat(listOf(call(0, 100), call(100, 100)).callGroups().single().atTheSameTime).isEqualTo(1)
        assertThat(listOf(call(0, 0)).callGroups().single().atTheSameTime).isEqualTo(1)
    }

    @Test
    fun `a mark names the calls that start after it`() {
        val calls = listOf(call(1_000, 100), call(1_100, 100), call(8_000, 100))
        val callGroups = calls.callGroups(listOf(Mark(atMillis = 400, label = "Home opened")))
        assertThat(callGroups.map { it.label }).containsExactly(null, "Home opened").inOrder()
    }

    @Test
    fun `a mark splits calls that would otherwise be one group, and the last of two marks wins`() {
        val calls = listOf(call(0, 100), call(500, 100), call(900, 100))
        val marks = listOf(Mark(atMillis = 300, label = "Old"), Mark(atMillis = 500, label = "Wallet opened"))
        val callGroups = calls.callGroups(marks)
        assertThat(callGroups.map { group -> group.calls.map { it.id } }).containsExactly(listOf(500L, 900L), listOf(0L)).inOrder()
        assertThat(callGroups.map { it.label }).containsExactly("Wallet opened", null).inOrder()
    }

    @Test
    fun `a group keeps its id while calls join it`() {
        val first = listOf(call(0, 100)).callGroups().single()
        val grown = listOf(call(0, 100), call(50, 100)).callGroups().single()
        assertThat(grown.id).isEqualTo(first.id)
        assertThat(emptyList<io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming>().callGroups()).isEmpty()
    }

    @Test
    fun `only the last thirty marks are kept, trimmed, and an empty one is ignored`() {
        var now = 0L
        val marks = Marks(now = { now++ })
        marks.add("   ")
        repeat(35) { marks.add("  screen $it  ") }
        marks.add("x".repeat(200))
        val kept = marks.all()
        assertThat(kept).hasSize(30)
        assertThat(kept.first().label).isEqualTo("screen 6")
        assertThat(kept.last().label).hasLength(60)
        assertThat(kept.map { it.atMillis }).isInOrder()
    }

    private fun call(
        startedAt: Long,
        total: Long,
    ) = apiCall(id = startedAt, steps = apiSteps(total = total.toDouble()))
}
