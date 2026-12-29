package io.github.rohitkasanwal2708.stopwatch

import android.content.ContextWrapper
import io.github.rohitkasanwal2708.stopwatch.apicheck.PublicApiUsage
import io.github.rohitkasanwal2708.stopwatch.internal.StopwatchCore
import com.google.common.truth.Truth.assertThat
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Test
import java.util.concurrent.TimeUnit

/** The public calls of the real library. The no-op library runs the same [PublicApiUsage]. */
class HttpStopwatchTest {
    private val defaults = StopwatchCore.config

    @After
    fun tearDown() {
        StopwatchCore.config = defaults
        StopwatchCore.enabledOverride = null
    }

    @Test
    fun `the defaults are the documented ones`() {
        val config = HttpStopwatchConfig.Builder().build()
        assertThat(config.enabled).isTrue()
        assertThat(config.maxCalls).isEqualTo(200)
        assertThat(config.maxCallsPerApi).isEqualTo(50)
        assertThat(config.keepForMillis).isEqualTo(TimeUnit.DAYS.toMillis(7))
        assertThat(config.maxStorageBytes).isEqualTo(20L * 1024 * 1024)
        assertThat(config.captureBodies).isTrue()
        assertThat(config.maxBodyBytes).isEqualTo(250_000)
        // The whole request is the point of a debug tool: nothing is hidden unless the app asks.
        assertThat(config.redactedHeaders).isEmpty()
        assertThat(config.redactedJsonFields).isEmpty()
        assertThat(config.ignore).isNull()
        assertThat(config.graphQlOperationNames).isFalse()
        assertThat(config.showNotification).isFalse()
        assertThat(HttpStopwatchConfig.LOGIN_HEADERS).containsExactly("authorization", "cookie", "proxy-authorization", "set-cookie")
        assertThat(config.logTag).isEqualTo("HttpStopwatch")
        assertThat(config.apiNamer).isNull()
        assertThat(config.safeToRepeat).isNull()
        assertThat(config.tokenRefreshRequests).isNull()
    }

    @Test
    fun `settings are taken over and odd numbers are brought into range`() {
        PublicApiUsage.configure()
        assertThat(StopwatchCore.config.redactedHeaders).containsAtLeast("x-api-key", "authorization")
        assertThat(StopwatchCore.config.redactedJsonFields).containsExactly("password", "otp")
        assertThat(StopwatchCore.config.apiNamer).isNotNull()
        val odd = HttpStopwatchConfig.Builder().maxCalls(0).maxCallsPerApi(-3).maxBodyBytes(50_000_000).maxStorageBytes(-1).keepFor(1, TimeUnit.SECONDS).build()
        assertThat(listOf(odd.maxCalls.toLong(), odd.maxCallsPerApi.toLong(), odd.maxBodyBytes, odd.maxStorageBytes, odd.keepForMillis))
            .containsExactly(1L, 1L, 500_000L, 0L, 60_000L).inOrder()
        val timings = PublicApiUsage.timingsOnly()
        assertThat(timings.captureBodies).isFalse()
    }

    @Test
    fun `attach keeps the client's pool and dispatcher and adds the listener and the body copier once`() {
        val client = OkHttpClient()
        val attached = PublicApiUsage.attach(client)
        assertThat(attached).isNotSameInstanceAs(client)
        assertThat(attached.connectionPool).isSameInstanceAs(client.connectionPool)
        assertThat(attached.dispatcher).isSameInstanceAs(client.dispatcher)
        assertThat(PublicApiUsage.attach(attached)).isSameInstanceAs(attached)
        assertThat(attached.interceptors).hasSize(1)
    }

    @Test
    fun `one line on the builder adds the stopwatch and the app can go on building`() {
        val mine = Interceptor { it.proceed(it.request()) }
        val builder = PublicApiUsage.addTo(OkHttpClient.Builder().addInterceptor(mine))
        val client = builder.callTimeout(3, TimeUnit.SECONDS).build()
        assertThat(client.interceptors).hasSize(2)
        assertThat(client.interceptors.first()).isSameInstanceAs(mine)
        assertThat(client.callTimeoutMillis).isEqualTo(3_000)
        assertThat(PublicApiUsage.oneLine().interceptors).hasSize(1)
        // Built from the pieces by hand, it is the same stopwatch.
        val byHand = OkHttpClient.Builder().eventListenerFactory(PublicApiUsage.plainListener()).addInterceptor(PublicApiUsage.interceptor()).build()
        assertThat(PublicApiUsage.attach(byHand).interceptors).hasSize(1)
        assertThat(PublicApiUsage.isAvailable()).isTrue()
    }

    @Test
    fun `the app can turn it on and off while it runs, whatever the config says`() {
        HttpStopwatch.configure(HttpStopwatchConfig.Builder().enabled(false).build())
        assertThat(PublicApiUsage.isEnabled()).isFalse()
        val client = PublicApiUsage.attach(OkHttpClient())
        val call = client.newCall(Request.Builder().url("https://host/").build())
        assertThat(client.eventListenerFactory.create(call)).isSameInstanceAs(EventListener.NONE)
        PublicApiUsage.setEnabled(true)
        assertThat(PublicApiUsage.isEnabled()).isTrue()
        // The client that was attached while it was off is timed from now on.
        assertThat(client.eventListenerFactory.create(call)).isNotSameInstanceAs(EventListener.NONE)
        PublicApiUsage.setEnabled(false)
        assertThat(client.eventListenerFactory.create(call)).isSameInstanceAs(EventListener.NONE)
    }

    @Test
    fun `turned off, the listener is the app's own and the screen does not open`() {
        HttpStopwatch.configure(HttpStopwatchConfig.Builder().enabled(false).build())
        val client = OkHttpClient()
        val theirs = object : EventListener() {}
        val call = client.newCall(Request.Builder().url("https://host/").build())
        assertThat(PublicApiUsage.listenerOver(EventListener.Factory { theirs }).create(call)).isSameInstanceAs(theirs)
        assertThat(PublicApiUsage.plainListener().create(call)).isSameInstanceAs(EventListener.NONE)
        assertThat(PublicApiUsage.open(ContextWrapper(null))).isFalse()
    }

    @Test
    fun `a mark is kept while the stopwatch is on and dropped while it is off`() {
        val before = StopwatchCore.repository.marks().size
        PublicApiUsage.mark()
        assertThat(StopwatchCore.repository.marks().drop(before).map { it.label }).containsExactly("Home opened")
        HttpStopwatch.configure(HttpStopwatchConfig.Builder().enabled(false).build())
        PublicApiUsage.mark()
        assertThat(StopwatchCore.repository.marks()).hasSize(before + 1)
    }

    @Test
    fun `turned on, the listener is the stopwatch's and wraps the app's own`() {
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
