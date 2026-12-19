package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.LootAmber
import com.example.ui.theme.TeamBlue
import com.example.ui.theme.TeamRed
import kotlin.math.abs
import kotlin.math.min

enum class GameMode(val label: String, val subtitle: String, val badgeColor: Color) {
    FFA("Free-for-All", "Every verified operator fights solo for top score", HoloCyan),
    TEAM_BATTLE("Team Battle", "Red vs Blue living-room squad skirmish", TeamRed),
    COOP_WAVE("Co-op Waves", "Squad up to clear escalating target waves", AidEmerald),
}

enum class RoomStatus {
    LOBBY,
    SCANNING,
    SETUP,
    ACTIVE,
    FINISHED,
}

enum class Team(val label: String, val color: Color) {
    NONE("SOLO", HoloCyan),
    RED("RED", TeamRed),
    BLUE("BLUE", TeamBlue),
}

enum class PlayerState {
    ALIVE,
    DOWNED,
    ELIMINATED,
}

enum class TargetType(
    val label: String,
    val baseHp: Int,
    val points: Int,
    val color: Color,
) {
    DRONE("Holo Drone", 50, 100, HoloCyan),
    SHIELD("Cover Shield", 90, 150, TeamBlue),
    EXPLOSIVE("Explosive Node", 35, 200, TeamRed),
    RELAY("Bonus Relay", 60, 250, LootAmber),
}

enum class FurnitureTag(val label: String) {
    SOFA("SOFA"),
    TABLE("TABLE"),
    CHAIR("CHAIR"),
    WALL("WALL"),
    DOORWAY("DOORWAY"),
    SHELF("SHELF"),
    LAMP("LAMP"),
    TV("TV STAND"),
}

enum class LootCategory(val label: String, val color: Color) {
    WEAPON("WEAPON", LootAmber),
    POWER_UP("POWER-UP", HoloCyan),
    AID_KIT("AID-KIT", AidEmerald),
}

enum class WeaponSpec(
    val label: String,
    val damage: Int,
    val magSize: Int,
    val fireCooldownMs: Long,
    val reloadMs: Long,
    val reticleSpread: Float,
    val hitRadiusDeg: Float,
    val color: Color,
    val tag: String,
    val buyCost: Int,
    val baseUpgradeCost: Int,
    val maxLevel: Int = 5,
) {
    PULSE_PISTOL("Pulse Pistol", 24, 12, 240L, 1100L, 1.0f, 11f, HoloCyan, "SIDEARM", 0, 100),
    PLASMA_SMG("Plasma SMG", 16, 28, 110L, 1300L, 1.25f, 12f, TeamBlue, "RAPID", 250, 120),
    BURST_RIFLE("Burst Rifle", 32, 18, 320L, 1450L, 1.05f, 11f, AidEmerald, "TACTICAL", 350, 140),
    SCATTER_SHOTGUN("Scatter Shotgun", 46, 6, 560L, 1700L, 1.8f, 18f, LootAmber, "CLOSE", 450, 160),
    RAIL_SNIPER("Rail Sniper", 80, 4, 900L, 2000L, 0.7f, 8.5f, TeamRed, "PRECISION", 650, 200);

    fun upgradeCostFor(currentLevel: Int): Int {
        val lvl = currentLevel.coerceIn(1, maxLevel)
        return (baseUpgradeCost * (1f + (lvl - 1) * 0.65f)).toInt()
    }

    fun damageAtLevel(level: Int): Int {
        val lvl = level.coerceIn(1, maxLevel)
        return (damage * (1f + (lvl - 1) * 0.18f)).toInt()
    }

    fun magSizeAtLevel(level: Int): Int {
        val lvl = level.coerceIn(1, maxLevel)
        return (magSize * (1f + (lvl - 1) * 0.15f)).toInt()
    }

    fun reloadMsAtLevel(level: Int): Long {
        val lvl = level.coerceIn(1, maxLevel)
        return (reloadMs * (1f - (lvl - 1) * 0.1f).coerceAtLeast(0.5f)).toLong()
    }
}

enum class PowerUpSpec(
    val label: String,
    val shortLabel: String,
    val durationSec: Int,
    val color: Color,
) {
    OVERCHARGE("Overcharge ×1.5 DMG", "OVERCHARGE", 20, TeamRed),
    AEGIS_SHIELD("Aegis +50 Shield", "SHIELD", 25, TeamBlue),
    RAPID_FIRE("Rapid Fire ×2", "RAPID", 18, LootAmber),
    RADAR_PING("Target Ping Scan", "PING", 20, HoloCyan),
}

enum class MatchEventType {
    HIT,
    ELIM,
    TARGET_DESTROYED,
    LOOT_SPAWNED,
    LOOT_CLAIMED,
    DOWNED,
    REVIVED,
    WAVE_CLEAR,
    STRANGER_IGNORED,
}

data class VisualSignature(
    val upperHue: Float = 0f,
    val upperSat: Float = 0f,
    val upperVal: Float = 0f,
    val lowerHue: Float = 0f,
    val lowerSat: Float = 0f,
    val lowerVal: Float = 0f,
    val upperColorHex: String = "#00E5FF",
    val lowerColorHex: String = "#1E293B",
    val faceAspectRatio: Float = 0.78f,
    val shoulderToHeadRatio: Float = 2.1f,
    val signatureVersion: Int = 1,
) {
    /**
     * Computes similarity [0f..1f] between a live camera person signature and an enrolled friend.
     * Higher score indicates closer visual match on outfit HSV color + body/face proportions.
     */
    fun similarityTo(other: VisualSignature): Float {
        val uHueDist = min(abs(upperHue - other.upperHue), 360f - abs(upperHue - other.upperHue)) / 180f
        val lHueDist = min(abs(lowerHue - other.lowerHue), 360f - abs(lowerHue - other.lowerHue)) / 180f
        val upperDist = (uHueDist * 0.6f + abs(upperSat - other.upperSat) * 0.25f + abs(upperVal - other.upperVal) * 0.15f)
        val lowerDist = (lHueDist * 0.5f + abs(lowerSat - other.lowerSat) * 0.25f + abs(lowerVal - other.lowerVal) * 0.25f)
        val faceDist = (abs(faceAspectRatio - other.faceAspectRatio) / 0.45f).coerceIn(0f, 1f)
        val poseDist = (abs(shoulderToHeadRatio - other.shoulderToHeadRatio) / 1.5f).coerceIn(0f, 1f)

        val totalDist = upperDist * 0.42f + lowerDist * 0.24f + faceDist * 0.18f + poseDist * 0.16f
        return (1f - totalDist).coerceIn(0f, 1f)
    }
}

data class UserProfile(
    val id: String,
    val email: String? = null,
    val displayName: String,
    val callsign: String,
    val operatorCode: String,
    val emblemColorHex: String = "#22D3EE",
    val preferredWeapon: WeaponSpec = WeaponSpec.PULSE_PISTOL,
    val points: Int = 250,
    val ownedWeapons: List<WeaponSpec> = listOf(WeaponSpec.PULSE_PISTOL),
    val weaponLevels: Map<WeaponSpec, Int> = mapOf(WeaponSpec.PULSE_PISTOL to 1),
    val matchesPlayed: Int = 0,
    val wins: Int = 0,
    val eliminations: Int = 0,
    val targetsHit: Int = 0,
    val revives: Int = 0,
    val shotsFired: Int = 0,
    val shotsHit: Int = 0,
    val strangerShotsBlocked: Int = 0,
) {
    val accuracyPercent: Int
        get() = if (shotsFired <= 0) 0 else ((shotsHit.toFloat() / shotsFired) * 100f).toInt().coerceIn(0, 100)

    fun levelOf(weapon: WeaponSpec): Int = (weaponLevels[weapon] ?: 1).coerceIn(1, weapon.maxLevel)

    fun owns(weapon: WeaponSpec): Boolean = ownedWeapons.contains(weapon)
}

data class FriendEntry(
    val userId: String,
    val callsign: String,
    val operatorCode: String,
    val emblemColorHex: String = "#00E5FF",
)

data class FriendRequest(
    val id: String,
    val fromUid: String,
    val fromCallsign: String,
    val toUid: String,
    val status: String = "PENDING",
)

data class ArenaTargetData(
    val type: TargetType,
    val furnitureTag: FurnitureTag,
    val yawDeg: Float,
    val pitchDeg: Float,
    val distanceMeters: Float = 2.5f,
)

data class ArenaPreset(
    val id: String,
    val name: String,
    val targets: List<ArenaTargetData>,
)

data class RoomLobby(
    val id: String,
    val code: String,
    val hostUid: String,
    val mode: GameMode,
    val status: RoomStatus,
    val allowedUids: List<String>,
    val memberUids: List<String>,
    val scoreLimit: Int = 15,
    val durationSeconds: Int = 180,
    val lootIntervalSeconds: Int = 22,
    val currentWave: Int = 1,
    val redScore: Int = 0,
    val blueScore: Int = 0,
    val startedAtMillis: Long? = null,
    val endsAtMillis: Long? = null,
)

data class RoomPlayer(
    val roomId: String,
    val userId: String,
    val callsign: String,
    val emblemColorHex: String = "#00E5FF",
    val team: Team = Team.NONE,
    val isReady: Boolean = false,
    val isScanned: Boolean = false,
    val visualSignature: VisualSignature? = null,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val shield: Int = 0,
    val state: PlayerState = PlayerState.ALIVE,
    val aidKits: Int = 1,
    val equippedWeapon: WeaponSpec = WeaponSpec.PULSE_PISTOL,
    val activePowerUp: PowerUpSpec? = null,
    val powerUpExpiresAtMillis: Long = 0L,
    val kills: Int = 0,
    val deaths: Int = 0,
    val targetHits: Int = 0,
    val revives: Int = 0,
    val score: Int = 0,
)

data class VirtualTarget(
    val id: String,
    val roomId: String,
    val type: TargetType,
    val furnitureTag: FurnitureTag,
    val yawDeg: Float,
    val pitchDeg: Float,
    val distanceMeters: Float = 2.5f,
    val hp: Int = type.baseHp,
    val maxHp: Int = type.baseHp,
    val isActive: Boolean = true,
    val points: Int = type.points,
    val placedByUid: String = "",
    val waveNumber: Int = 1,
)

data class LootDrop(
    val id: String,
    val roomId: String,
    val category: LootCategory,
    val itemId: String,
    val furnitureTag: FurnitureTag,
    val yawDeg: Float,
    val pitchDeg: Float,
    val distanceMeters: Float = 2.2f,
    val isClaimed: Boolean = false,
    val claimedByUid: String? = null,
    val spawnedAtMillis: Long = System.currentTimeMillis(),
    val expiresAtMillis: Long = System.currentTimeMillis() + 45_000L,
) {
    val displayName: String
        get() = when (category) {
            LootCategory.WEAPON -> runCatching { WeaponSpec.valueOf(itemId).label }.getOrDefault(itemId)
            LootCategory.POWER_UP -> runCatching { PowerUpSpec.valueOf(itemId).shortLabel }.getOrDefault(itemId)
            LootCategory.AID_KIT -> "Health Aid-Kit"
        }
}

data class MatchEvent(
    val id: String,
    val roomId: String,
    val type: MatchEventType,
    val actorUid: String,
    val targetUid: String? = null,
    val weaponId: String? = null,
    val damage: Int = 0,
    val message: String,
    val timestampMillis: Long = System.currentTimeMillis(),
)

/**
 * Real-time person bounding box from ML Kit Face/Pose Detection mapped to viewport normalized coords [0..1].
 */
data class DetectedPersonOverlay(
    val trackingId: String,
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val signature: VisualSignature,
    val matchedPlayerUid: String? = null,
    val matchedCallsign: String? = null,
    val matchedTeam: Team = Team.NONE,
    val matchedHp: Int = 100,
    val matchedMaxHp: Int = 100,
    val confidence: Float = 0f,
    val hasFace: Boolean = false,
    val hasPose: Boolean = false,
) {
    val isWhitelistedMatch: Boolean
        get() = matchedPlayerUid != null
}

data class RoomSnapshot(
    val room: RoomLobby,
    val players: List<RoomPlayer>,
    val targets: List<VirtualTarget>,
    val lootDrops: List<LootDrop>,
    val events: List<MatchEvent>,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
