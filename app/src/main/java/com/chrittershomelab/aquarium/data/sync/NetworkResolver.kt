package com.chrittershomelab.aquarium.data.sync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Active network transport classification used for endpoint routing.
 */
enum class ConnectionType {
    WIFI,
    CELLULAR,
    OTHER,
    OFFLINE
}

/**
 * Safely inspects active network transport type and connected Wi-Fi SSID
 * using [ConnectivityManager], [NetworkCapabilities], and [WifiManager] / [WifiInfo].
 */
class NetworkResolver(
    context: Context
) {
    private val appContext: Context = context.applicationContext

    private val connectivityManager: ConnectivityManager?
        get() = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val wifiManager: WifiManager?
        get() = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val locationManager: LocationManager?
        get() = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    fun getConnectionType(): ConnectionType {
        val cm = connectivityManager ?: return ConnectionType.OFFLINE
        val activeNetwork = cm.activeNetwork ?: return ConnectionType.OFFLINE
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return ConnectionType.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> ConnectionType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> ConnectionType.CELLULAR
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> ConnectionType.OTHER
            else -> ConnectionType.OFFLINE
        }
    }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return runCatching { lm.isLocationEnabled }.getOrDefault(false)
    }

    /**
     * Reads the currently connected Wi-Fi SSID safely.
     * Strips surrounding double quotes, trims whitespace, and returns `null` when
     * not on Wi-Fi, permission is missing, or Android reports `<unknown ssid>`.
     */
    fun getCurrentWifiSsid(): String? {
        if (getConnectionType() != ConnectionType.WIFI) return null
        if (!hasLocationPermission()) return null

        val cm = connectivityManager
        val activeCaps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val transportSsid = (activeCaps?.transportInfo as? WifiInfo)?.ssid
        normalizeSsid(transportSsid)?.let { return it }

        val managerSsid = try {
            @Suppress("DEPRECATION")
            wifiManager?.connectionInfo?.ssid
        } catch (_: SecurityException) {
            null
        } catch (e: Exception) {
            Log.w(SyncApiClient.TAG, "Unable to read Wi-Fi SSID: ${e.message}")
            null
        }
        return normalizeSsid(managerSsid)
    }

    /**
     * Returns true ONLY when the active Wi-Fi SSID is readable, non-blank, and matches
     * [savedHomeSsid] (case-insensitive, normalized). Never returns true on unreadable SSIDs.
     */
    fun isOnHomeWifi(savedHomeSsid: String): Boolean {
        val normalizedSaved = normalizeSsid(savedHomeSsid) ?: return false
        val currentSsid = getCurrentWifiSsid() ?: return false
        return currentSsid.equals(normalizedSaved, ignoreCase = true)
    }

    /**
     * Registers a [ConnectivityManager.NetworkCallback] on the application context so
     * network transitions (e.g., home Wi-Fi <-> mobile data) can trigger background re-checks.
     */
    fun registerNetworkCallback(
        onNetworkChanged: () -> Unit
    ): ConnectivityManager.NetworkCallback? {
        val cm = connectivityManager ?: return null
        val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onAvailable(network: Network) = onNetworkChanged()
                override fun onLost(network: Network) = onNetworkChanged()
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    onNetworkChanged()
                }
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = onNetworkChanged()
                override fun onLost(network: Network) = onNetworkChanged()
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    onNetworkChanged()
                }
            }
        }

        return try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            callback
        } catch (e: Exception) {
            Log.w(SyncApiClient.TAG, "Failed to register NetworkCallback: ${e.message}")
            null
        }
    }

    fun unregisterNetworkCallback(callback: ConnectivityManager.NetworkCallback?) {
        if (callback == null) return
        runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
    }

    companion object {
        private const val UNKNOWN_SSID = "<unknown ssid>"

        /**
         * Strips surrounding double quotes and trims whitespace.
         * Returns `null` for blank, `<unknown ssid>`, or `0x` sentinel values.
         */
        fun normalizeSsid(rawSsid: String?): String? {
            if (rawSsid == null) return null
            val cleaned = SyncPreferences.normalizeSsid(rawSsid)
            if (cleaned.isEmpty()) return null
            if (cleaned.equals(UNKNOWN_SSID, ignoreCase = true)) return null
            if (cleaned.equals("0x", ignoreCase = true)) return null
            return cleaned
        }
    }
}
