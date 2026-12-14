package com.ahmed.netquota.member

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.VpnService
import android.net.wifi.WifiManager
import android.os.Process
import com.ahmed.netquota.data.HomeNetwork

object NetUtil {

    data class CurrentWifi(val ssid: String, val bssid: String)

    /** Current Wi-Fi SSID/BSSID, or null. Needs location permission on Android 10+. */
    fun currentWifi(context: Context): CurrentWifi? {
        return try {
            val wifi = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val info = wifi.connectionInfo ?: return null
            val ssid = info.ssid?.trim('"')?.trim().orEmpty()
            if (ssid.isBlank() || ssid == "<unknown ssid>") return null
            val bssid = info.bssid?.takeIf { it.isNotBlank() && it != "02:00:00:00:00:00" } ?: ""
            CurrentWifi(ssid, bssid)
        } catch (_: Exception) {
            null
        }
    }

    fun isOnHomeNetwork(context: Context, home: List<HomeNetwork>): Boolean {
        if (home.isEmpty()) return false
        val current = currentWifi(context) ?: return false
        return home.any { net ->
            net.ssid.equals(current.ssid, ignoreCase = true) &&
                (net.bssid.isBlank() || current.bssid.isBlank() ||
                    net.bssid.equals(current.bssid, ignoreCase = true))
        }
    }

    fun hasUsageAccess(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    /** True when the user already granted VPN consent (prepare() returns null). */
    fun hasVpnConsent(context: Context): Boolean =
        try {
            VpnService.prepare(context) == null
        } catch (_: Exception) {
            false
        }

    /**
     * Total Wi-Fi bytes (rx+tx) for this device between [startMs] and [endMs],
     * from OS counters. Requires Usage Access. Returns -1 on failure.
     * Note: this is ALL Wi-Fi; home attribution happens by sampling while
     * connected to a registered home network (see MemberService).
     */
    fun wifiTotalBytes(context: Context, startMs: Long, endMs: Long): Long {
        return try {
            val manager = context.getSystemService(Context.NETWORK_STATS_SERVICE)
                as NetworkStatsManager
            @Suppress("DEPRECATION")
            val bucket: NetworkStats.Bucket = manager.querySummaryForDevice(
                ConnectivityManager.TYPE_WIFI, null, startMs, endMs
            )
            bucket.rxBytes + bucket.txBytes
        } catch (_: Exception) {
            -1L
        }
    }
}
