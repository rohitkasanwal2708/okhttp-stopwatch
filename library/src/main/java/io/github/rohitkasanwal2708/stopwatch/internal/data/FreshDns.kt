package io.github.rohitkasanwal2708.stopwatch.internal.data

import android.net.DnsResolver
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.RequiresApi
import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The phone's normal DNS, except for the one lookup after [skipCacheOnce]: that one ignores the
 * answers the phone has saved. The network's own DNS server may still answer from its memory.
 * Android can only do this from version 10 on; before that every lookup is the normal one.
 */
internal class FreshDns(
    private val normal: Dns = Dns.SYSTEM,
    private val uncached: Dns? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) UncachedDns else null,
) : Dns {
    private val skipsNext = AtomicBoolean()

    fun skipCacheOnce() = skipsNext.set(true)

    override fun lookup(hostname: String): List<InetAddress> {
        val skipsCache = skipsNext.getAndSet(false)
        val fresh = uncached
        if (!skipsCache || fresh == null) return normal.lookup(hostname)
        // A failed fresh lookup must not fail the app's call.
        return runCatching { fresh.lookup(hostname) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: normal.lookup(hostname)
    }
}

@RequiresApi(Build.VERSION_CODES.Q)
private object UncachedDns : Dns {
    private const val TIMEOUT_SECONDS = 5L

    override fun lookup(hostname: String): List<InetAddress> {
        val result = CompletableFuture<List<InetAddress>>()
        val cancellation = CancellationSignal()
        DnsResolver.getInstance().query(
            null,
            hostname,
            DnsResolver.FLAG_NO_CACHE_LOOKUP,
            Runnable::run,
            cancellation,
            object : DnsResolver.Callback<List<InetAddress>> {
                override fun onAnswer(
                    answer: List<InetAddress>,
                    rcode: Int,
                ) {
                    result.complete(answer)
                }

                override fun onError(error: DnsResolver.DnsException) {
                    result.completeExceptionally(UnknownHostException(hostname))
                }
            },
        )
        return try {
            result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } finally {
            if (!result.isDone) cancellation.cancel()
        }
    }
}
