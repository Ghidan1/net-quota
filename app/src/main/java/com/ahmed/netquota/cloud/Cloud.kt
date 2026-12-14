package com.ahmed.netquota.cloud

import com.ahmed.netquota.data.HomeNetwork
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

data class RoomInfo(
    val code: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    val resetDay: Int = 1,
    val homeNetworks: List<HomeNetwork> = emptyList()
)

data class MemberInfo(
    val uid: String = "",
    val name: String = "",
    val quotaBytes: Long = 0L,
    val blocked: Boolean = false,
    val usedBytes: Long = 0L,
    val periodKey: String = "",
    val lastSeen: Long = 0L,
    val usageAccess: Boolean = false,
    val vpnConsent: Boolean = false,
    val exhausted: Boolean = false
) {
    val online: Boolean get() = System.currentTimeMillis() - lastSeen < 150_000L
}

/**
 * Firestore sync (anonymous auth). Schema:
 *   rooms/{6-digit code}                 {adminUid, adminName, resetDay, homeNetworks:[{ssid,bssid}], createdAt}
 *   rooms/{code}/members/{uid}           {name, quotaBytes, blocked, usedBytes, periodKey,
 *                                         lastSeen, usageAccess, vpnConsent, exhausted}
 *
 * Until Ahmed replaces the placeholder google-services.json with his real
 * Firebase project config, [isPlaceholder] is true and cloud calls are skipped.
 */
object Cloud {

    fun isPlaceholder(): Boolean = try {
        FirebaseApp.getInstance().options.projectId == "netquota-placeholder"
    } catch (_: Exception) {
        true
    }

    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    suspend fun ensureSignedIn(): String {
        auth.currentUser?.let { return it.uid }
        val result = auth.signInAnonymously().await()
        return result.user?.uid ?: throw IllegalStateException("anonymous sign-in failed")
    }

    private fun roomRef(code: String) = db.collection("rooms").document(code)
    private fun memberRef(code: String, uid: String) =
        roomRef(code).collection("members").document(uid)

    suspend fun createRoom(adminName: String, resetDay: Int): RoomInfo {
        val uid = ensureSignedIn()
        repeat(10) {
            val code = (100000 + Random.nextInt(900000)).toString()
            val ref = roomRef(code)
            if (!ref.get().await().exists()) {
                val room = RoomInfo(code, uid, adminName, resetDay.coerceIn(1, 28), emptyList())
                ref.set(
                    mapOf(
                        "adminUid" to room.adminUid,
                        "adminName" to room.adminName,
                        "resetDay" to room.resetDay,
                        "homeNetworks" to emptyList<Map<String, String>>(),
                        "createdAt" to System.currentTimeMillis()
                    )
                ).await()
                return room
            }
        }
        throw IllegalStateException("could not allocate room code")
    }

    suspend fun getRoom(code: String): RoomInfo? {
        ensureSignedIn()
        val snap = roomRef(code).get().await()
        return if (snap.exists()) snap.toRoom(code) else null
    }

    /** Creates the member doc if absent (quota 0 = not set yet); returns current member state. */
    suspend fun joinRoom(code: String, name: String): MemberInfo {
        val uid = ensureSignedIn()
        val ref = memberRef(code, uid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "name" to name,
                    "quotaBytes" to 0L,
                    "blocked" to false,
                    "usedBytes" to 0L,
                    "periodKey" to "",
                    "lastSeen" to System.currentTimeMillis(),
                    "usageAccess" to false,
                    "vpnConsent" to false,
                    "exhausted" to false
                )
            ).await()
        } else if (snap.getString("name").isNullOrBlank()) {
            ref.set(mapOf("name" to name), SetOptions.merge()).await()
        }
        val fresh = ref.get().await()
        return fresh.toMember(uid)
    }

    suspend fun getMember(code: String, uid: String): MemberInfo? {
        if (uid.isBlank()) return null
        ensureSignedIn()
        val snap = memberRef(code, uid).get().await()
        return if (snap.exists()) snap.toMember(uid) else null
    }

    suspend fun updateHomeNetworks(code: String, networks: List<HomeNetwork>) {
        ensureSignedIn()
        roomRef(code).set(
            mapOf("homeNetworks" to networks.map { mapOf("ssid" to it.ssid, "bssid" to it.bssid) }),
            SetOptions.merge()
        ).await()
    }

    suspend fun updateResetDay(code: String, resetDay: Int) {
        ensureSignedIn()
        roomRef(code).set(mapOf("resetDay" to resetDay.coerceIn(1, 28)), SetOptions.merge()).await()
    }

    suspend fun setMemberQuota(code: String, uid: String, quotaBytes: Long) {
        ensureSignedIn()
        memberRef(code, uid).set(mapOf("quotaBytes" to quotaBytes), SetOptions.merge()).await()
    }

    suspend fun setMemberBlocked(code: String, uid: String, blocked: Boolean) {
        ensureSignedIn()
        memberRef(code, uid).set(mapOf("blocked" to blocked), SetOptions.merge()).await()
    }

    /** Member heartbeat + usage report (throttled by caller to ~60s). */
    suspend fun heartbeat(
        code: String,
        uid: String,
        usedBytes: Long,
        periodKey: String,
        usageAccess: Boolean,
        vpnConsent: Boolean,
        exhausted: Boolean
    ) {
        ensureSignedIn()
        memberRef(code, uid).set(
            mapOf(
                "usedBytes" to usedBytes,
                "periodKey" to periodKey,
                "lastSeen" to System.currentTimeMillis(),
                "usageAccess" to usageAccess,
                "vpnConsent" to vpnConsent,
                "exhausted" to exhausted
            ),
            SetOptions.merge()
        ).await()
    }

    fun listenRoom(code: String, onChange: (RoomInfo?) -> Unit): ListenerRegistration =
        roomRef(code).addSnapshotListener { snap, _ ->
            onChange(if (snap != null && snap.exists()) snap.toRoom(code) else null)
        }

    fun listenMembers(code: String, onChange: (List<MemberInfo>) -> Unit): ListenerRegistration =
        roomRef(code).collection("members").addSnapshotListener { snap, _ ->
            val list = snap?.documents?.map { it.toMember(it.id) }
                ?.sortedBy { it.name.lowercase() } ?: emptyList()
            onChange(list)
        }

    fun listenMember(code: String, uid: String, onChange: (MemberInfo?) -> Unit): ListenerRegistration =
        memberRef(code, uid).addSnapshotListener { snap, _ ->
            onChange(if (snap != null && snap.exists()) snap.toMember(uid) else null)
        }

    private fun com.google.firebase.firestore.DocumentSnapshot.toRoom(code: String): RoomInfo {
        val nets = (get("homeNetworks") as? List<*>)?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            HomeNetwork(m["ssid"]?.toString() ?: "", m["bssid"]?.toString() ?: "")
        }?.filter { it.ssid.isNotBlank() } ?: emptyList()
        return RoomInfo(
            code = code,
            adminUid = getString("adminUid") ?: "",
            adminName = getString("adminName") ?: "",
            resetDay = (getLong("resetDay") ?: 1L).toInt().coerceIn(1, 28),
            homeNetworks = nets
        )
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toMember(uid: String): MemberInfo =
        MemberInfo(
            uid = uid,
            name = getString("name") ?: "",
            quotaBytes = getLong("quotaBytes") ?: 0L,
            blocked = getBoolean("blocked") ?: false,
            usedBytes = getLong("usedBytes") ?: 0L,
            periodKey = getString("periodKey") ?: "",
            lastSeen = getLong("lastSeen") ?: 0L,
            usageAccess = getBoolean("usageAccess") ?: false,
            vpnConsent = getBoolean("vpnConsent") ?: false,
            exhausted = getBoolean("exhausted") ?: false
        )
}
