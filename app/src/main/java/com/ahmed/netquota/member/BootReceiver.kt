package com.ahmed.netquota.member

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ahmed.netquota.data.NetQuotaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Restart member counting/enforcement after reboot or app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val policy = NetQuotaDatabase.get(context).policyDao().get()
                if (policy?.role == "member" && policy.roomCode.isNotBlank()) {
                    MemberService.start(context)
                }
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}
