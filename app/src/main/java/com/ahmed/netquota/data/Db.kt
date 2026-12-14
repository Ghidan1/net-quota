package com.ahmed.netquota.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/** One registered home Wi-Fi network. BSSID may be empty (match by SSID only). */
data class HomeNetwork(val ssid: String, val bssid: String = "") {
    fun toJson(): JSONObject = JSONObject().put("ssid", ssid).put("bssid", bssid)
    companion object {
        fun fromJson(o: JSONObject) = HomeNetwork(o.optString("ssid"), o.optString("bssid"))
        fun listToJson(list: List<HomeNetwork>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
        fun listFromJson(json: String): List<HomeNetwork> = try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
                .filter { it.ssid.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

/**
 * Single-row local state + policy store. Enforced offline on the member phone:
 * quota/blocked/reset day/home networks are cached here from the cloud.
 */
@Entity(tableName = "policy")
data class PolicyEntity(
    @PrimaryKey val id: Int = 1,
    val role: String = "",              // "admin" | "member" | "" (not chosen)
    val name: String = "",
    val roomCode: String = "",
    val uid: String = "",
    val quotaBytes: Long = 0L,
    val blocked: Boolean = false,
    val resetDay: Int = 1,
    val homeNetworksJson: String = "[]",
    val usedBytes: Long = 0L,           // home Wi-Fi bytes this period
    val periodKey: String = "",         // e.g. "2026-12-14" = period start date
    val lastWifiTotal: Long = -1L,      // last sampled total Wi-Fi bytes in period window
    val lastSampleAt: Long = 0L
) {
    val homeNetworks: List<HomeNetwork> get() = HomeNetwork.listFromJson(homeNetworksJson)
    val exhausted: Boolean get() = quotaBytes > 0 && usedBytes >= quotaBytes
    val enforcementOn: Boolean get() = role == "member" && (blocked || exhausted)
}

@Dao
interface PolicyDao {
    @Query("SELECT * FROM policy WHERE id = 1")
    fun observe(): Flow<PolicyEntity?>

    @Query("SELECT * FROM policy WHERE id = 1")
    suspend fun get(): PolicyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(policy: PolicyEntity)

    @Query("DELETE FROM policy")
    suspend fun clear()
}

@Database(entities = [PolicyEntity::class], version = 1, exportSchema = false)
abstract class NetQuotaDatabase : RoomDatabase() {
    abstract fun policyDao(): PolicyDao

    companion object {
        @Volatile private var instance: NetQuotaDatabase? = null
        fun get(context: Context): NetQuotaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NetQuotaDatabase::class.java,
                    "netquota.db"
                ).build().also { instance = it }
            }
    }
}
