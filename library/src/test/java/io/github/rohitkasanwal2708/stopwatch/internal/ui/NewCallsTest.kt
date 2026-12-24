package io.github.rohitkasanwal2708.stopwatch.internal.ui

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NewCallsTest {
    private val newCalls = NewCalls()
    private val all = "all"
    private val toTop = NewCalls.Update(scrollsToTop = true, unseen = 0)

    private fun stays(unseen: Int) = NewCalls.Update(scrollsToTop = false, unseen = unseen)

    @Test
    fun `at the top the list follows new calls and nothing counts as new`() {
        assertThat(newCalls.onRows(all, listOf(2, 1), firstVisible = null, firstVisibleIndex = 0)).isEqualTo(toTop)
        // Read before the list laid the new row out: the old top is still first on screen.
        assertThat(newCalls.onRows(all, listOf(3, 2, 1), firstVisible = 2, firstVisibleIndex = 0)).isEqualTo(toTop)
        // Read after: the keyed row was held in place, so the old top is now further down.
        assertThat(newCalls.onRows(all, listOf(5, 4, 3, 2, 1), firstVisible = 3, firstVisibleIndex = 2)).isEqualTo(toTop)
    }

    @Test
    fun `scrolled away the list stays and counts what arrived`() {
        newCalls.onRows(all, listOf(3, 2, 1), firstVisible = null, firstVisibleIndex = 0)
        assertThat(newCalls.onRows(all, listOf(4, 3, 2, 1), firstVisible = 1, firstVisibleIndex = 3)).isEqualTo(stays(unseen = 1))
        assertThat(newCalls.onRows(all, listOf(6, 5, 4, 3, 2, 1), firstVisible = 1, firstVisibleIndex = 5)).isEqualTo(stays(unseen = 3))
    }

    @Test
    fun `scrolled back up to the old top, but not to the new calls, it still does not jump`() {
        newCalls.onRows(all, listOf(3, 2, 1), firstVisible = null, firstVisibleIndex = 0)
        newCalls.onRows(all, listOf(4, 3, 2, 1), firstVisible = 1, firstVisibleIndex = 3)
        // The row that used to be first is at the top of the screen, with one new call above it.
        assertThat(newCalls.onRows(all, listOf(5, 4, 3, 2, 1), firstVisible = 3, firstVisibleIndex = 2)).isEqualTo(stays(unseen = 2))
    }

    @Test
    fun `reaching the top or tapping the chip clears the count`() {
        newCalls.onRows(all, listOf(2, 1), firstVisible = null, firstVisibleIndex = 0)
        assertThat(newCalls.onRows(all, listOf(3, 2, 1), firstVisible = 1, firstVisibleIndex = 2)).isEqualTo(stays(unseen = 1))
        newCalls.onReachedTop(listOf(3, 2, 1))
        assertThat(newCalls.onRows(all, listOf(4, 3, 2, 1), firstVisible = 3, firstVisibleIndex = 0)).isEqualTo(toTop)
        assertThat(newCalls.onRows(all, listOf(5, 4, 3, 2, 1), firstVisible = 2, firstVisibleIndex = 3)).isEqualTo(stays(unseen = 1))
    }

    @Test
    fun `another filter or order starts at its top instead of calling its rows new`() {
        newCalls.onRows(all, listOf(4, 2), firstVisible = null, firstVisibleIndex = 0)
        assertThat(newCalls.onRows(all, listOf(5, 4, 2), firstVisible = 2, firstVisibleIndex = 2)).isEqualTo(stays(unseen = 1))
        // The filter is taken off: rows 3 and 1 were never shown, but they are not new calls.
        assertThat(newCalls.onRows("other", listOf(5, 4, 3, 2, 1), firstVisible = 2, firstVisibleIndex = 3)).isEqualTo(toTop)
        assertThat(newCalls.onRows("other", listOf(6, 5, 4, 3, 2, 1), firstVisible = 1, firstVisibleIndex = 5)).isEqualTo(stays(unseen = 1))
    }

    @Test
    fun `coming back from a call's details the list is left where it was, with nothing new`() {
        // The scroll position was restored, and no row is laid out yet.
        assertThat(newCalls.onRows(all, listOf(9, 8, 7, 6), firstVisible = null, firstVisibleIndex = 3)).isEqualTo(stays(unseen = 0))
        assertThat(newCalls.onRows(all, listOf(10, 9, 8, 7, 6), firstVisible = 6, firstVisibleIndex = 4)).isEqualTo(stays(unseen = 1))
    }

    @Test
    fun `a cleared list follows again`() {
        newCalls.onRows(all, listOf(2, 1), firstVisible = null, firstVisibleIndex = 0)
        newCalls.onRows(all, listOf(3, 2, 1), firstVisible = 1, firstVisibleIndex = 2)
        assertThat(newCalls.onRows(all, emptyList(), firstVisible = null, firstVisibleIndex = 0)).isEqualTo(toTop)
        assertThat(newCalls.onRows(all, listOf(4), firstVisible = null, firstVisibleIndex = 0)).isEqualTo(toTop)
    }
}
