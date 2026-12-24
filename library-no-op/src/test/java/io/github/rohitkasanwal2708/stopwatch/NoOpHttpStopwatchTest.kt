package io.github.rohitkasanwal2708.stopwatch

import android.content.ContextWrapper
import io.github.rohitkasanwal2708.stopwatch.apicheck.PublicApiUsage
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Runs the same [PublicApiUsage] the real library's tests compile. That this file builds at all is
 * the proof that the no-op library has every public call; the tests add that each one does nothing.
 */
class NoOpHttpStopwatchTest {
    private val client = OkHttpClient()
    private val call = client.newCall(Request.Builder().url("https://host/").build())

    @Test
    fun `attach hands the same client back`() {
        PublicApiUsage.configure()
        PublicApiUsage.mark()
        assertSame(client, PublicApiUsage.attach(client))
        val builder = OkHttpClient.Builder()
        assertSame(builder, PublicApiUsage.install(builder))
        assertSame(EventListener.NONE, PublicApiUsage.oneLine().eventListenerFactory.create(call))
        assertTrue(PublicApiUsage.oneLine().interceptors.isEmpty())
        assertFalse(PublicApiUsage.timingsOnly().captureBodies)
    }

    @Test
    fun `the listener is the app's own, or one that does nothing`() {
        val theirs = object : EventListener() {}
        val own = EventListener.Factory { theirs }
        assertSame(own, PublicApiUsage.listenerOver(own))
        assertSame(EventListener.NONE, PublicApiUsage.plainListener().create(call))
    }

    @Test
    fun `there is no screen to open`() {
        assertFalse(PublicApiUsage.open(ContextWrapper(null)))
        assertNull(PublicApiUsage.intent(ContextWrapper(null)))
        assertFalse(PublicApiUsage.isAvailable())
    }

    @Test
    fun `it cannot be turned on and a listener hears nothing`() {
        PublicApiUsage.setEnabled(true)
        assertFalse(PublicApiUsage.isEnabled())
        val heard = mutableListOf<String>()
        PublicApiUsage.stopListening(PublicApiUsage.listen(heard))
        assertTrue(heard.isEmpty())
        assertNotNull(PublicApiUsage.interceptor())
    }
}
