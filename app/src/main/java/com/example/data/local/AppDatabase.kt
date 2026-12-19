package com.example.data.local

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
import com.example.data.model.ArenaPreset
import com.example.data.model.ArenaTargetData
import com.example.data.model.FriendEntry
import com.example.data.model.FurnitureTag
import com.example.data.model.TargetType
import com.example.data.model.UserProfile
import com.example.data.model.WeaponSpec
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "local_profiles")
data class LocalProfileEntity(
    @PrimaryKey val id: String,
    val email: String?,
    val displayName: String,
    val callsign: String,
    val operatorCode: String,
    val emblemColorHex: String,
    val preferredWeapon: String,
    val points: Int,
    val ownedWeaponsJson: String,
    val weaponLevelsJson: String,
    val matchesPlayed: Int,
    val wins: Int,
    val eliminations: Int,
    val targetsHit: Int,
    val revives: Int,
    val shotsFired: Int,
    val shotsHit: Int,
    val strangerShotsBlocked: Int,
)

@Entity(tableName = "local_friends")
data class LocalFriendEntity(
    @PrimaryKey val userId: String,
    val ownerId: String,
    val callsign: String,
    val operatorCode: String,
    val emblemColorHex: String,
)

@Entity(tableName = "local_arenas")
data class LocalArenaEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val name: String,
    val targetsJson: String,
)

@Dao
interface HoloDao {
    @Query("SELECT * FROM local_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfile(id: String): LocalProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProfile(profile: LocalProfileEntity)

    @Query("SELECT * FROM local_friends WHERE ownerId = :ownerId ORDER BY callsign ASC")
    suspend fun getFriends(ownerId: String): List<LocalFriendEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveFriend(friend: LocalFriendEntity)

    @Query("DELETE FROM local_friends WHERE ownerId = :ownerId AND userId = :friendId")
    suspend fun deleteFriend(ownerId: String, friendId: String)

    @Query("SELECT * FROM local_arenas WHERE ownerId = :ownerId ORDER BY name ASC")
    suspend fun getArenas(ownerId: String): List<LocalArenaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveArena(arena: LocalArenaEntity)

    @Query("DELETE FROM local_arenas WHERE id = :id")
    suspend fun deleteArena(id: String)
}

@Database(
    entities = [LocalProfileEntity::class, LocalFriendEntity::class, LocalArenaEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun holoDao(): HoloDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "holostrike_local.db",
                ).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
    }
}

fun UserProfile.toEntity(): LocalProfileEntity {
    val ownedArr = JSONArray().apply { ownedWeapons.distinct().forEach { put(it.name) } }
    val levelsObj = JSONObject().apply { weaponLevels.forEach { (w, lvl) -> put(w.name, lvl) } }
    return LocalProfileEntity(
        id = id,
        email = email,
        displayName = displayName,
        callsign = callsign,
        operatorCode = operatorCode,
        emblemColorHex = emblemColorHex,
        preferredWeapon = preferredWeapon.name,
        points = points,
        ownedWeaponsJson = ownedArr.toString(),
        weaponLevelsJson = levelsObj.toString(),
        matchesPlayed = matchesPlayed,
        wins = wins,
        eliminations = eliminations,
        targetsHit = targetsHit,
        revives = revives,
        shotsFired = shotsFired,
        shotsHit = shotsHit,
        strangerShotsBlocked = strangerShotsBlocked,
    )
}

fun LocalProfileEntity.toDomain(): UserProfile {
    val owned = runCatching {
        val a = JSONArray(ownedWeaponsJson)
        (0 until a.length()).mapNotNull { i ->
            runCatching { WeaponSpec.valueOf(a.getString(i)) }.getOrNull()
        }
    }.getOrDefault(listOf(WeaponSpec.PULSE_PISTOL)).ifEmpty { listOf(WeaponSpec.PULSE_PISTOL) }
    val levels = runCatching {
        val o = JSONObject(weaponLevelsJson)
        val map = mutableMapOf<WeaponSpec, Int>()
        o.keys().forEach { k ->
            runCatching { WeaponSpec.valueOf(k) }.getOrNull()?.let { w ->
                map[w] = o.optInt(k, 1).coerceIn(1, w.maxLevel)
            }
        }
        map
    }.getOrDefault(mapOf(WeaponSpec.PULSE_PISTOL to 1))
    return UserProfile(
        id = id,
        email = email,
        displayName = displayName,
        callsign = callsign,
        operatorCode = operatorCode,
        emblemColorHex = emblemColorHex,
        preferredWeapon = runCatching { WeaponSpec.valueOf(preferredWeapon) }.getOrDefault(WeaponSpec.PULSE_PISTOL),
        points = points,
        ownedWeapons = owned,
        weaponLevels = levels,
        matchesPlayed = matchesPlayed,
        wins = wins,
        eliminations = eliminations,
        targetsHit = targetsHit,
        revives = revives,
        shotsFired = shotsFired,
        shotsHit = shotsHit,
        strangerShotsBlocked = strangerShotsBlocked,
    )
}

fun FriendEntry.toEntity(ownerId: String) = LocalFriendEntity(
    userId = userId,
    ownerId = ownerId,
    callsign = callsign,
    operatorCode = operatorCode,
    emblemColorHex = emblemColorHex,
)

fun LocalFriendEntity.toDomain() = FriendEntry(
    userId = userId,
    callsign = callsign,
    operatorCode = operatorCode,
    emblemColorHex = emblemColorHex,
)

fun ArenaPreset.toEntity(ownerId: String): LocalArenaEntity {
    val arr = JSONArray().apply {
        targets.forEach { t ->
            put(
                JSONObject()
                    .put("type", t.type.name)
                    .put("furnitureTag", t.furnitureTag.name)
                    .put("yawDeg", t.yawDeg.toDouble())
                    .put("pitchDeg", t.pitchDeg.toDouble())
                    .put("distanceMeters", t.distanceMeters.toDouble())
            )
        }
    }
    return LocalArenaEntity(id = id, ownerId = ownerId, name = name, targetsJson = arr.toString())
}

fun LocalArenaEntity.toDomain(): ArenaPreset {
    val arr = runCatching { JSONArray(targetsJson) }.getOrDefault(JSONArray())
    val targets = (0 until arr.length()).mapNotNull { i ->
        runCatching {
            val o = arr.getJSONObject(i)
            ArenaTargetData(
                type = TargetType.valueOf(o.getString("type")),
                furnitureTag = FurnitureTag.valueOf(o.getString("furnitureTag")),
                yawDeg = o.getDouble("yawDeg").toFloat(),
                pitchDeg = o.getDouble("pitchDeg").toFloat(),
                distanceMeters = o.optDouble("distanceMeters", 2.5).toFloat(),
            )
        }.getOrNull()
    }
    return ArenaPreset(id = id, name = name, targets = targets)
}
