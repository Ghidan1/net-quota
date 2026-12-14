package com.ahmed.netquota.member

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ahmed.netquota.LocaleManager
import com.ahmed.netquota.R
import com.ahmed.netquota.cloud.Cloud
import com.ahmed.netquota.data.HomeNetwork
import com.ahmed.netquota.data.NetQuotaDatabase
import com.ahmed.netquota.data.PolicyEntity
import com.ahmed.netquota.data.QuotaLogic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * Member-side engine (foreground service):
 *  - samples OS Wi-Fi counters every ~60s; deltas count only while connected
 *    to a registered home network (mobile data / other Wi-Fi never counted)
 *  - pulls policy (quota / blocked / reset day / home networks) from Firestore
 *  - sends heartbeat + usage to the admin
 *  - enforces blocked/exhausted via the local blackhole VPN, with a brief
 *    sync window every 5 minutes so a remote unblock can get through
 * Policy is cached in Room, so enforcement continues offline.
 */
class MemberService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null
    private var lastSyncWindowAt: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, buildNotification())
        if (loopJob?.isActive != true) {
            loopJob = scope.launch { runLoop() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun runLoop() {
        val dao = NetQuotaDatabase.get(this).policyDao()
        while (scope.isActive) {
            try {
                var policy = dao.get()
                if (policy == null || policy.role != "member" || policy.roomCode.isBlank()) {
                    BlackholeVpnService.stop(this)
                    stopSelf()
                    return
                }
                policy = rollPeriodIfNeeded(dao, policy)
                policy = syncPolicyFromCloud(dao, policy)
                policy = sampleUsage(dao, policy)
                heartbeat(policy)
                enforce(policy)

                // Sync window: while paused, briefly drop the blackhole so a
                // remote unblock / quota raise can reach this phone.
                if (policy.enforcementOn && BlackholeVpnService.isRunning &&
                    System.currentTimeMillis() - lastSyncWindowAt >= SYNC_WINDOW_INTERVAL_MS
                ) {
                    lastSyncWindowAt = System.currentTimeMillis()
                    BlackholeVpnService.stop(this)
                    delay(SYNC_WINDOW_MS)
                    var refreshed = dao.get() ?: policy
                    refreshed = rollPeriodIfNeeded(dao, refreshed)
                    refreshed = syncPolicyFromCloud(dao, refreshed)
                    heartbeat(refreshed)
                    enforce(refreshed)
                }
            } catch (_: Exception) {
                // Never crash the loop; next tick retries.
            }
            delay(TICK_MS)
        }
    }

    private suspend fun rollPeriodIfNeeded(
        dao: com.ahmed.netquota.data.PolicyDao,
        policy: PolicyEntity
    ): PolicyEntity {
        val key = QuotaLogic.periodKey(LocalDate.now(), policy.resetDay)
        if (policy.periodKey == key) return policy
        val rolled = policy.copy(
            periodKey = key,
            usedBytes = 0L,
            lastWifiTotal = -1L,
            lastSampleAt = System.currentTimeMillis()
        )
        dao.save(rolled)
        return rolled
    }

    private suspend fun syncPolicyFromCloud(
        dao: com.ahmed.netquota.data.PolicyDao,
        policy: PolicyEntity
    ): PolicyEntity {
        if (Cloud.isPlaceholder()) return policy
        return try {
            val room = Cloud.getRoom(policy.roomCode) ?: return policy
            val member = Cloud.getMember(policy.roomCode, policy.uid) ?: return policy
            val updated = policy.copy(
                quotaBytes = member.quotaBytes,
                blocked = member.blocked,
                resetDay = room.resetDay,
                homeNetworksJson = HomeNetwork.listToJson(room.homeNetworks)
            )
            if (updated != policy) dao.save(updated)
            // Reset-day change may move the period boundary.
            rollPeriodIfNeeded(dao, updated)
        } catch (_: Exception) {
            policy // offline: cached policy keeps enforcing
        }
    }

    private suspend fun sampleUsage(
        dao: com.ahmed.netquota.data.PolicyDao,
        policy: PolicyEntity
    ): PolicyEntity {
        if (!NetUtil.hasUsageAccess(this)) return policy
        val periodStartMs = QuotaLogic.periodStart(LocalDate.now(), policy.resetDay)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val total = NetUtil.wifiTotalBytes(this, periodStartMs, now)
        if (total < 0L) return policy
        val onHome = NetUtil.isOnHomeNetwork(this, policy.homeNetworks)
        val delta = QuotaLogic.attributableDelta(policy.lastWifiTotal, total, onHome)
        val updated = policy.copy(
            usedBytes = policy.usedBytes + delta,
            lastWifiTotal = total,
            lastSampleAt = now
        )
        dao.save(updated)
        return updated
    }

    private suspend fun heartbeat(policy: PolicyEntity) {
        if (Cloud.isPlaceholder() || policy.uid.isBlank()) return
        try {
            Cloud.heartbeat(
                code = policy.roomCode,
                uid = policy.uid,
                usedBytes = policy.usedBytes,
                periodKey = policy.periodKey,
                usageAccess = NetUtil.hasUsageAccess(this),
                vpnConsent = NetUtil.hasVpnConsent(this),
                exhausted = policy.exhausted
            )
        } catch (_: Exception) {
        }
    }

    private fun enforce(policy: PolicyEntity) {
        if (policy.enforcementOn) {
            if (NetUtil.hasVpnConsent(this)) BlackholeVpnService.start(this)
        } else {
            BlackholeVpnService.stop(this)
        }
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
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(ctx.getString(R.string.service_notification_title))
            .setContentText(ctx.getString(R.string.service_notification_text))
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "netquota_counting"
        private const val NOTIF_ID = 4201
        private const val TICK_MS = 60_000L
        private const val SYNC_WINDOW_INTERVAL_MS = 5 * 60_000L
        private const val SYNC_WINDOW_MS = 25_000L

        fun start(context: Context) {
            val intent = Intent(context, MemberService::class.java)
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
            try {
                context.stopService(Intent(context, MemberService::class.java))
            } catch (_: Exception) {
            }
            BlackholeVpnService.stop(context)
        }
    }
}
