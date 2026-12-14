package com.ahmed.netquota.member

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.ahmed.netquota.LocaleManager
import com.ahmed.netquota.R

/**
 * Local blackhole VPN. Active ONLY while the member is blocked or out of quota:
 * establishes a TUN with a default route and forwards nothing, so home internet
 * pauses on this phone. No traffic leaves the device through this app.
 *
 * MemberService briefly stops it every few minutes (sync window) so the phone
 * can check whether the admin unblocked it, then re-enables if still blocked.
 */
class BlackholeVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopBlackhole()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> startBlackhole()
        }
        return START_STICKY
    }

    private fun startBlackhole() {
        if (tun != null) return
        try {
            startForeground(NOTIF_ID, buildNotification())
            tun = Builder()
                .setSession("NetQuota")
                .addAddress("10.8.0.2", 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("10.8.0.1")
                .setMtu(1500)
                .establish()
            isRunning = tun != null
        } catch (_: Exception) {
            isRunning = false
        }
    }

    private fun stopBlackhole() {
        try {
            tun?.close()
        } catch (_: Exception) {
        }
        tun = null
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onRevoke() {
        stopBlackhole()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopBlackhole()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val ctx = LocaleManager.wrap(this)
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Net Quota", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(ctx.getString(R.string.blocked_notification_title))
            .setContentText(ctx.getString(R.string.blocked_notification_text))
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_START = "com.ahmed.netquota.VPN_START"
        const val ACTION_STOP = "com.ahmed.netquota.VPN_STOP"
        private const val CHANNEL = "netquota_blocked"
        private const val NOTIF_ID = 4202

        @Volatile var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (isRunning) return
            val intent = Intent(context, BlackholeVpnService::class.java).setAction(ACTION_START)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BlackholeVpnService::class.java).setAction(ACTION_STOP)
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
