package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiMedian
import io.github.rohitkasanwal2708.stopwatch.internal.model.Baseline
import io.github.rohitkasanwal2708.stopwatch.internal.data.BaselineStore
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.apiSteps
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** In these tests a call's id is also the millisecond it started in. */
class CompareTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `one median per api, over the calls that count`() {
        val calls =
            listOf(
                call(1, "GET /v1/wallet", 300.0),
                call(2, "GET /v1/wallet", 100.0),
                call(3, "GET /v1/wallet", 200.0),
                call(4, "GET /v1/home", 400.0),
                call(5, "GET /v1/home", 600.0),
                apiCall(id = 6, api = "GET /v1/home", httpStatus = 500, steps = apiSteps(total = 9_000.0)),
                apiCall(id = 7, api = "GET /v1/broken", httpStatus = null, error = "IOException"),
            )
        assertThat(calls.mediansByApi())
            .containsExactly(ApiMedian("GET /v1/home", 500.0, 2), ApiMedian("GET /v1/wallet", 200.0, 3)).inOrder()
    }

    @Test
    fun `only calls made after the baseline are the after side`() {
        val before = listOf(call(100, "GET /v1/wallet", 400.0), call(200, "GET /v1/home", 600.0))
        val baseline = Baseline(savedAtMillis = 1_000, apis = before.mediansByApi())
        val nothingYet = before.compareWith(baseline)
        assertThat(nothingYet.compared).isEqualTo(0)
        assertThat(nothingYet.changes.map { it.after }).containsExactly(null, null)

        val after = before + call(2_000, "GET /v1/wallet", 300.0) + call(3_000, "GET /v1/wallet", 320.0)
        val comparison = after.compareWith(baseline)
        assertThat(comparison.compared).isEqualTo(1)
        assertThat(comparison.beforeMillis).isEqualTo(400.0)
        assertThat(comparison.afterMillis).isEqualTo(310.0)
        val wallet = comparison.changes.first()
        assertThat(wallet.api).isEqualTo("GET /v1/wallet")
        assertThat(wallet.changeMillis).isEqualTo(-90.0)
        assertThat(wallet.changePercent).isEqualTo(-22.5)
        assertThat(wallet.after?.calls).isEqualTo(2)
    }

    @Test
    fun `the biggest change is on top, then apis not called since, then apis not in the baseline`() {
        val baseline =
            Baseline(
                savedAtMillis = 0,
                apis = listOf(ApiMedian("GET /a", 100.0, 1), ApiMedian("GET /b", 100.0, 1), ApiMedian("GET /gone", 100.0, 1)),
            )
        val calls = listOf(call(1, "GET /a", 110.0), call(2, "GET /b", 40.0), call(3, "GET /new", 5.0))
        val changes = calls.compareWith(baseline).changes
        assertThat(changes.map { it.api }).containsExactly("GET /b", "GET /a", "GET /gone", "GET /new").inOrder()
        assertThat(changes.map { it.changeMillis }).containsExactly(-60.0, 10.0, null, null).inOrder()
        assertThat(changes.last().changePercent).isNull()
    }

    @Test
    fun `a baseline of zero milliseconds has no percent`() {
        val change = ApiChange("GET /a", ApiMedian("GET /a", 0.0, 1), ApiMedian("GET /a", 5.0, 1))
        assertThat(change.changeMillis).isEqualTo(5.0)
        assertThat(change.changePercent).isNull()
    }

    @Test
    fun `the baseline is saved, read back and cleared`() {
        val file = File(folder.root, "baseline.json")
        val store = BaselineStore { file }
        assertThat(store.read()).isNull()
        val baseline = Baseline(savedAtMillis = 1_700_000_000_000, apis = listOf(ApiMedian("GET /v1/home?x", 412.5, 7), ApiMedian("POST /v1/sync", 80.0, 1)))
        assertThat(store.save(baseline)).isTrue()
        assertThat(BaselineStore { file }.read()).isEqualTo(baseline)
        store.clear()
        assertThat(file.exists()).isFalse()
        assertThat(store.read()).isNull()
    }

    @Test
    fun `a broken file or no folder is no baseline`() {
        val file = File(folder.root, "baseline.json").apply { writeText("{\"saved_at\":") }
        assertThat(BaselineStore { file }.read()).isNull()
        val nowhere = BaselineStore { null }
        assertThat(nowhere.read()).isNull()
        assertThat(nowhere.save(Baseline(0, emptyList()))).isFalse()
        nowhere.clear()
    }

    private fun call(
        startedAt: Long,
        api: String,
        total: Double,
    ) = apiCall(id = startedAt, api = api, steps = apiSteps(total = total))
}
