package com.ahmed.netquota

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ahmed.netquota.cloud.Cloud
import com.ahmed.netquota.cloud.MemberInfo
import com.ahmed.netquota.cloud.RoomInfo
import com.ahmed.netquota.data.HomeNetwork
import com.ahmed.netquota.data.NetQuotaDatabase
import com.ahmed.netquota.data.PolicyEntity
import com.ahmed.netquota.data.QuotaLogic
import com.ahmed.netquota.member.MemberService
import com.ahmed.netquota.member.NetUtil
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = NetQuotaDatabase.get(app).policyDao()

    val policy = MutableStateFlow<PolicyEntity?>(null)
    val room = MutableStateFlow<RoomInfo?>(null)
    val members = MutableStateFlow<List<MemberInfo>>(emptyList())
    val busy = MutableStateFlow(false)
    val errorRes = MutableStateFlow<Int?>(null)
    val infoRes = MutableStateFlow<Int?>(null)
    val cloudPlaceholder: Boolean = Cloud.isPlaceholder()

    private var registrations: List<ListenerRegistration> = emptyList()
    private var listeningKey: String = ""

    init {
        viewModelScope.launch {
            dao.observe().collect { p ->
                policy.value = p
                ensureListeners(p)
                if (p?.role == "member" && p.roomCode.isNotBlank()) {
                    MemberService.start(getApplication())
                }
            }
        }
    }

    private fun ensureListeners(p: PolicyEntity?) {
        val key = if (p == null || p.roomCode.isBlank() || cloudPlaceholder) ""
        else "${p.role}:${p.roomCode}:${p.uid}"
        if (key == listeningKey) return
        registrations.forEach { it.remove() }
        registrations = emptyList()
        listeningKey = key
        if (key.isBlank() || p == null) return
        val regs = mutableListOf<ListenerRegistration>()
        regs += Cloud.listenRoom(p.roomCode) { r ->
            room.value = r
            if (r != null) viewModelScope.launch {
                val current = dao.get() ?: return@launch
                val updated = current.copy(
                    resetDay = r.resetDay,
                    homeNetworksJson = HomeNetwork.listToJson(r.homeNetworks)
                )
                if (updated != current) dao.save(updated)
            }
        }
        if (p.role == "admin") {
            regs += Cloud.listenMembers(p.roomCode) { members.value = it }
        } else if (p.role == "member" && p.uid.isNotBlank()) {
            regs += Cloud.listenMember(p.roomCode, p.uid) { m ->
                if (m != null) viewModelScope.launch {
                    val current = dao.get() ?: return@launch
                    val updated = current.copy(quotaBytes = m.quotaBytes, blocked = m.blocked)
                    if (updated != current) dao.save(updated)
                }
            }
        }
        registrations = regs
    }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = true
            errorRes.value = null
            try {
                if (cloudPlaceholder) {
                    errorRes.value = R.string.error_firebase_not_configured
                    return@launch
                }
                block()
            } catch (_: Exception) {
                errorRes.value = R.string.error_generic
            } finally {
                busy.value = false
            }
        }
    }

    fun createRoomAsAdmin(name: String, resetDay: Int) {
        if (name.isBlank()) { errorRes.value = R.string.error_name_required; return }
        run {
            val created = Cloud.createRoom(name.trim(), resetDay)
            val uid = Cloud.ensureSignedIn()
            dao.save(
                PolicyEntity(
                    role = "admin", name = name.trim(), roomCode = created.code,
                    uid = uid, resetDay = created.resetDay
                )
            )
            room.value = created
        }
    }

    fun joinRoomAsMember(name: String, code: String) {
        if (name.isBlank()) { errorRes.value = R.string.error_name_required; return }
        if (!QuotaLogic.isValidRoomCode(code.trim())) {
            errorRes.value = R.string.error_code_invalid; return
        }
        run {
            val found = Cloud.getRoom(code.trim())
            if (found == null) {
                errorRes.value = R.string.error_room_not_found
                return@run
            }
            val member = Cloud.joinRoom(code.trim(), name.trim())
            val uid = Cloud.ensureSignedIn()
            dao.save(
                PolicyEntity(
                    role = "member", name = name.trim(), roomCode = code.trim(),
                    uid = uid, quotaBytes = member.quotaBytes, blocked = member.blocked,
                    resetDay = found.resetDay,
                    homeNetworksJson = HomeNetwork.listToJson(found.homeNetworks),
                    usedBytes = member.usedBytes, periodKey = member.periodKey
                )
            )
            room.value = found
            MemberService.start(getApplication())
        }
    }

    fun addCurrentNetwork() {
        val p = policy.value ?: return
        val current = NetUtil.currentWifi(getApplication())
        if (current == null) {
            errorRes.value = R.string.current_network_unknown
            return
        }
        addNetwork(HomeNetwork(current.ssid, current.bssid), p)
    }

    fun addManualNetwork(ssid: String, bssid: String) {
        val p = policy.value ?: return
        if (ssid.isBlank()) return
        addNetwork(HomeNetwork(ssid.trim(), bssid.trim()), p)
    }

    private fun addNetwork(network: HomeNetwork, p: PolicyEntity) {
        val existing = room.value?.homeNetworks ?: p.homeNetworks
        if (existing.any { it.ssid.equals(network.ssid, true) && it.bssid == network.bssid }) return
        val updated = existing + network
        run {
            Cloud.updateHomeNetworks(p.roomCode, updated)
            infoRes.value = R.string.network_added
        }
    }

    fun removeNetwork(network: HomeNetwork) {
        val p = policy.value ?: return
        val updated = (room.value?.homeNetworks ?: p.homeNetworks)
            .filterNot { it.ssid == network.ssid && it.bssid == network.bssid }
        run { Cloud.updateHomeNetworks(p.roomCode, updated) }
    }

    fun setResetDay(day: Int) {
        val p = policy.value ?: return
        run { Cloud.updateResetDay(p.roomCode, day) }
    }

    fun setMemberQuota(member: MemberInfo, quotaGb: Double) {
        val p = policy.value ?: return
        run {
            Cloud.setMemberQuota(p.roomCode, member.uid, (quotaGb * QuotaLogic.GB).toLong())
            infoRes.value = R.string.saved
        }
    }

    fun toggleMemberBlocked(member: MemberInfo) {
        val p = policy.value ?: return
        run { Cloud.setMemberBlocked(p.roomCode, member.uid, !member.blocked) }
    }

    fun leaveRoom() {
        viewModelScope.launch {
            MemberService.stop(getApplication())
            registrations.forEach { it.remove() }
            registrations = emptyList()
            listeningKey = ""
            room.value = null
            members.value = emptyList()
            dao.clear()
        }
    }

    fun clearMessages() {
        errorRes.value = null
        infoRes.value = null
    }

    override fun onCleared() {
        registrations.forEach { it.remove() }
        super.onCleared()
    }
}
