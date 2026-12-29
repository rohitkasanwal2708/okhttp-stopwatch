package io.github.rohitkasanwal2708.stopwatch.internal.ui

/**
 * Decides, each time the rows of the list change, whether the list should show its top or stay
 * where the tester is reading, and counts the calls that arrived meanwhile.
 *
 * Rows are keyed by call id, so the list itself keeps the row on screen in place when calls land
 * above it. That is also how "was at the top" is recognised: the row at the top of the screen is
 * still the one that was first in the list before the change.
 */
internal class NewCallTracker {
    private var seen: Set<Long> = emptySet()
    private var top: Long? = null
    private var list: Any? = null
    private var hasRows = false

    /** What the list does after its rows changed: go to its top, or stay and show how many calls are new. */
    data class Update(
        val scrollsToTop: Boolean,
        val unseen: Int,
    )

    /**
     * [list] stands for the filter and the order: another one is another list, which starts at its
     * top. [firstVisible] is the id of the row at the top of the screen, null when no row is laid
     * out; [firstVisibleIndex] is its place in the list.
     */
    fun onRows(
        list: Any?,
        ids: List<Long>,
        firstVisible: Long?,
        firstVisibleIndex: Int,
    ): Update {
        val isFirstTime = !hasRows
        val isOtherList = !isFirstTime && list != this.list
        hasRows = true
        this.list = list
        return when {
            // Back from a call's details: the list is where the tester left it, and nothing is new.
            isFirstTime -> seenAll(ids, scrollsToTop = firstVisibleIndex == 0)
            isOtherList || firstVisible == null || firstVisible == top || firstVisibleIndex == 0 -> seenAll(ids, scrollsToTop = true)
            else -> {
                top = ids.firstOrNull()
                Update(scrollsToTop = false, unseen = ids.count { it !in seen })
            }
        }
    }

    /** The tester reached the top, by hand or with the chip. */
    fun onReachedTop(ids: List<Long>) {
        seenAll(ids, scrollsToTop = false)
    }

    private fun seenAll(
        ids: List<Long>,
        scrollsToTop: Boolean,
    ): Update {
        seen = ids.toHashSet()
        top = ids.firstOrNull()
        return Update(scrollsToTop = scrollsToTop, unseen = 0)
    }
}
