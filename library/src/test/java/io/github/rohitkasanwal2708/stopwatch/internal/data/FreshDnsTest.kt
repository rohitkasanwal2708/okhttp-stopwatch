package io.github.rohitkasanwal2708.stopwatch.internal.data

import com.google.common.truth.Truth.assertThat
import okhttp3.Dns
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class FreshDnsTest {
    private val saved = listOf(InetAddress.getByAddress(byteArrayOf(10, 0, 0, 1)))
    private val fresh = listOf(InetAddress.getByAddress(byteArrayOf(10, 0, 0, 2)))
    private var freshLookup: () -> List<InetAddress> = { fresh }
    private val dns = FreshDns(normal = dnsOf { saved }, uncached = dnsOf { freshLookup() })

    @Test
    fun `only the first lookup after closing skips the saved answer`() {
        assertThat(dns.lookup("host")).isEqualTo(saved)
        dns.skipCacheOnce()
        assertThat(dns.lookup("host")).isEqualTo(fresh)
        assertThat(dns.lookup("host")).isEqualTo(saved)
    }

    @Test
    fun `a failed or empty fresh lookup falls back to the normal one`() {
        freshLookup = { throw UnknownHostException("host") }
        dns.skipCacheOnce()
        assertThat(dns.lookup("host")).isEqualTo(saved)
        freshLookup = { emptyList() }
        dns.skipCacheOnce()
        assertThat(dns.lookup("host")).isEqualTo(saved)
    }

    @Test
    fun `before Android 10 there is no fresh lookup and every lookup is the normal one`() {
        val old = FreshDns(normal = dnsOf { saved }, uncached = null)
        old.skipCacheOnce()
        assertThat(old.lookup("host")).isEqualTo(saved)
    }

    private fun dnsOf(answer: () -> List<InetAddress>) =
        object : Dns {
            override fun lookup(hostname: String) = answer()
        }
}
