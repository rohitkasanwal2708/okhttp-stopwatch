package io.github.rohitkasanwal2708.stopwatch

import android.content.ContextWrapper
import io.github.rohitkasanwal2708.stopwatch.apicheck.PublicApiUsage
import io.github.rohitkasanwal2708.stopwatch.internal.Profiler
import com.google.common.truth.Truth.assertThat
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Test

/** The public calls of the real library. The no-op library runs the same [PublicApiUsage]. */
class HttpStopwatchTest {
    private val defaults = Profiler.config

    @After
    fun tearDown() {
        Profiler.config = defaults
    }

    @Test
    fun `the defaults are the documented ones`() {
        val config = HttpStopwatchConfig.Builder().build()
        assertThat(config.enabled).isTrue()
        assertThat(config.maxCalls).isEqualTo(50)
        assertThat(config.maxCallsPerApi).isEqualTo(15)
        assertThat(config.saveDelayMillis).isEqualTo(2_000)
        assertThat(config.showSensitiveHeaders).isTrue()
        assertThat(config.sensitiveHeaders).containsExactly("authorization", "cookie", "proxy-authorization", "set-cookie")
        assertThat(config.logTag).isEqualTo("HttpStopwatch")
        assertThat(config.apiName).isNull()
        assertThat(config.safeToRepeat).isNull()
        assertThat(config.tokenRefresh).isNull()
    }

    @Test
    fun `settings are taken over and odd numbers are brought into range`() {
        PublicApiUsage.configure()
        assertThat(Profiler.config.sensitiveHeaders).contains("x-api-key")
        assertThat(Profiler.config.apiName).isNotNull()
        val odd = HttpStopwatchConfig.Builder().maxCalls(0).maxCallsPerApi(-3).saveDelayMillis(-1).build()
        assertThat(listOf(odd.maxCalls.toLong(), odd.maxCallsPerApi.toLong(), odd.saveDelayMillis)).containsExactly(1L, 1L, 0L).inOrder()
    }

    @Test
    fun `attach keeps the client's pool and dispatcher and adds the listener once`() {
        val client = OkHttpClient()
        val attached = PublicApiUsage.attach(client)
        assertThat(attached).isNotSameInstanceAs(client)
        assertThat(attached.connectionPool).isSameInstanceAs(client.connectionPool)
        assertThat(attached.dispatcher).isSameInstanceAs(client.dispatcher)
        assertThat(PublicApiUsage.attach(attached)).isSameInstanceAs(attached)
    }

    @Test
    fun `turned off, the client and the listener are the app's own and the screen does not open`() {
        HttpStopwatch.configure(HttpStopwatchConfig.Builder().enabled(false).build())
        val client = OkHttpClient()
        assertThat(PublicApiUsage.attach(client)).isSameInstanceAs(client)
        val theirs = object : EventListener() {}
        val call = client.newCall(Request.Builder().url("https://host/").build())
        assertThat(PublicApiUsage.listenerOver(EventListener.Factory { theirs }).create(call)).isSameInstanceAs(theirs)
        assertThat(PublicApiUsage.plainListener().create(call)).isSameInstanceAs(EventListener.NONE)
        assertThat(PublicApiUsage.open(ContextWrapper(null))).isFalse()
    }

    @Test
    fun `a mark is kept while the profiler is on and dropped while it is off`() {
        val before = Profiler.marks.all().size
        PublicApiUsage.mark()
        assertThat(Profiler.marks.all().drop(before).map { it.label }).containsExactly("Home opened")
        HttpStopwatch.configure(HttpStopwatchConfig.Builder().enabled(false).build())
        PublicApiUsage.mark()
        assertThat(Profiler.marks.all()).hasSize(before + 1)
    }

    @Test
    fun `turned on, the listener is the profiler's and wraps the app's own`() {
        var created = 0
        val own =
            object : EventListener.Factory {
                override fun create(call: Call): EventListener = EventListener.NONE.also { created++ }
            }
        val call = OkHttpClient().newCall(Request.Builder().url("https://host/").build())
        assertThat(PublicApiUsage.listenerOver(own).create(call)).isNotSameInstanceAs(EventListener.NONE)
        assertThat(created).isEqualTo(1)
        assertThat(PublicApiUsage.open(ContextWrapper(null))).isTrue()
    }
}
