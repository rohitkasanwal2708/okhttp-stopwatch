package io.github.rohitkasanwal2708.stopwatch.internal.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * The name of the network the phone is on, such as `Wi-Fi + VPN`. It asks the system once and then
 * listens for changes, so a finished call reads a saved value and makes no system call of its own.
 */
internal class NetworkWatcher(private val context: () -> Context?) {
    @Volatile
    private var current: String? = null
    private var isWatching = false

    /** Null when it is not known: no context, no permission, or no network. */
    fun name(): String? {
        if (!isWatching) startWatching()
        return current
    }

    @Synchronized
    private fun startWatching() {
        if (isWatching) return
        val manager = context()?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        isWatching = true
        // Without ACCESS_NETWORK_STATE both calls throw, and the name simply stays unknown.
        runCatching {
            current = manager.getNetworkCapabilities(manager.activeNetwork)?.let(::nameOf)
            manager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) {
                        current = nameOf(capabilities)
                    }

                    override fun onLost(network: Network) {
                        current = null
                    }
                },
            )
        }
    }

    private fun nameOf(network: NetworkCapabilities): String? =
        listOfNotNull(
            "Wi-Fi".takeIf { network.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) },
            "Mobile data".takeIf { network.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) },
            "Ethernet".takeIf { network.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) },
            "VPN".takeIf { network.hasTransport(NetworkCapabilities.TRANSPORT_VPN) },
        ).joinToString(" + ").ifEmpty { null }
}
