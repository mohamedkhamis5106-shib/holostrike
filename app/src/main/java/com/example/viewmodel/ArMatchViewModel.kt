package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ar.SpatialSensorEngine
import com.example.ar.TacticalFeedback
import com.example.data.model.ArenaPreset
import com.example.data.model.ArenaTargetData
import com.example.data.model.DetectedPersonOverlay
import com.example.data.model.FriendEntry
import com.example.data.model.FurnitureTag
import com.example.data.model.GameMode
import com.example.data.model.LootCategory
import com.example.data.model.LootDrop
import com.example.data.model.MatchEvent
import com.example.data.model.MatchEventType
import com.example.data.model.PlayerState
import com.example.data.model.PowerUpSpec
import com.example.data.model.RoomLobby
import com.example.data.model.RoomPlayer
import com.example.data.model.RoomStatus
import com.example.data.model.TargetType
import com.example.data.model.Team
import com.example.data.model.UserProfile
import com.example.data.model.VirtualTarget
import com.example.data.model.VisualSignature
import com.example.data.model.WeaponSpec
import com.example.data.repository.GameRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.hypot
import kotlin.random.Random

data class MatchHudState(
    val room: RoomLobby? = null,
    val players: List<RoomPlayer> = emptyList(),
    val targets: List<VirtualTarget> = emptyList(),
    val lootDrops: List<LootDrop> = emptyList(),
    val events: List<MatchEvent> = emptyList(),
    val myUid: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val bannerMessage: String? = null,
    // Active weapon & match telemetry
    val unlockedWeapons: List<WeaponSpec> = listOf(WeaponSpec.PULSE_PISTOL),
    val weaponLevels: Map<WeaponSpec, Int> = mapOf(WeaponSpec.PULSE_PISTOL to 1),
    val currentWeapon: WeaponSpec = WeaponSpec.PULSE_PISTOL,
    val ammoInMag: Int = WeaponSpec.PULSE_PISTOL.magSize,
    val isReloading: Boolean = false,
    val lastFireMillis: Long = 0L,
    val hitmarkerMillis: Long = 0L,
    val hitmarkerIsCrit: Boolean = false,
    val blockedFlashMillis: Long = 0L,
    val muzzleFlashMillis: Long = 0L,
    val damageFlashMillis: Long = 0L,
    val timeRemainingSec: Int = 180,
    val reviveCountdownSec: Int = 15,
    val reviveProgress: Float = 0f,
    val shotsFired: Int = 0,
    val shotsHit: Int = 0,
    val strangersBlocked: Int = 0,
    val pointsEarned: Int = 0,
    // Live ML Kit detections
    val detections: List<DetectedPersonOverlay> = emptyList(),
    val lastQrScanned: String? = null,
    // Target placer selection
    val selectedTargetType: TargetType = TargetType.DRONE,
    val selectedFurnitureTag: FurnitureTag = FurnitureTag.SOFA,
    // Final summary
    val didWin: Boolean = false,
    val matchSummaryRecorded: Boolean = false,
) {
    fun levelOf(weapon: WeaponSpec): Int = (weaponLevels[weapon] ?: 1).coerceIn(1, weapon.maxLevel)

    val me: RoomPlayer?
        get() = players.firstOrNull { it.userId == myUid }

    val isHost: Boolean
        get() = room?.hostUid == myUid

    val activePowerUp: PowerUpSpec?
        get() {
            val p = me ?: return null
            return if (p.activePowerUp != null && p.powerUpExpiresAtMillis > System.currentTimeMillis()) {
                p.activePowerUp
            } else null
        }

    val activeTargets: List<VirtualTarget>
        get() = targets.filter { it.isActive }

    val activeLoot: List<LootDrop>
        get() = lootDrops.filter { !it.isClaimed && it.expiresAtMillis > System.currentTimeMillis() }
}

class ArMatchViewModel(
    private val repository: GameRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(MatchHudState())
    val state: StateFlow<MatchHudState> = _state.asStateFlow()

    private var pollJob: Job? = null
    private var matchLoopJob: Job? = null
    private var reloadJob: Job? = null
    private var reviveJob: Job? = null
    private var lastLootSpawnMs = 0L

    fun createRoom(host: UserProfile, mode: GameMode, friends: List<FriendEntry>, onCreated: () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null, myUid = host.id) }
            repository.createRoom(host, mode, friends).fold(
                onSuccess = { (snap, notice) ->
                    val defaultWeapons = (host.ownedWeapons + host.preferredWeapon + WeaponSpec.PULSE_PISTOL).distinct()
                    val starter = if (defaultWeapons.contains(host.preferredWeapon)) host.preferredWeapon else defaultWeapons.first()
                    // Seed enrolled friend slots so hosts can scan them in-room right away even in Local / fallback mode
                    val roster = snap.players.toMutableList()
                    if (friends.isNotEmpty() && (!repository.isSupabaseConfigured || notice != null)) {
                        friends.forEachIndexed { idx, f ->
                            if (roster.none { it.userId == f.userId }) {
                                roster.add(
                                    RoomPlayer(
                                        roomId = snap.room.id,
                                        userId = f.userId,
                                        callsign = f.callsign,
                                        emblemColorHex = f.emblemColorHex,
                                        team = if (mode == GameMode.TEAM_BATTLE) {
                                            if (idx % 2 == 0) Team.RED else Team.BLUE
                                        } else Team.NONE,
                                        isReady = true,
                                        isScanned = false,
                                    )
                                )
                            }
                        }
                    }
                    _state.update {
                        it.copy(
                            isBusy = false,
                            room = snap.room,
                            players = roster,
                            targets = snap.targets,
                            lootDrops = snap.lootDrops,
                            events = snap.events,
                            unlockedWeapons = defaultWeapons,
                            weaponLevels = host.weaponLevels,
                            currentWeapon = starter,
                            ammoInMag = starter.magSizeAtLevel(host.levelOf(starter)),
                            timeRemainingSec = snap.room.durationSeconds,
                            pointsEarned = 0,
                            bannerMessage = notice,
                            matchSummaryRecorded = false,
                        )
                    }
                    if (notice == null) {
                        startPolling(snap.room.id)
                    }
                    onCreated()
                },
                onFailure = { e ->
                    _state.update { it.copy(isBusy = false, errorMessage = e.message ?: "Unable to create room.") }
                }
            )
        }
    }

    fun joinRoomByCode(user: UserProfile, code: String, onJoined: () -> Unit) {
        if (code.trim().length < 4) {
            _state.update { it.copy(errorMessage = "Enter a valid 6-character room code.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null, myUid = user.id) }
            repository.joinRoomByCode(user, code).fold(
                onSuccess = { snap ->
                    val defaultWeapons = (user.ownedWeapons + user.preferredWeapon + WeaponSpec.PULSE_PISTOL).distinct()
                    val starter = if (defaultWeapons.contains(user.preferredWeapon)) user.preferredWeapon else defaultWeapons.first()
                    _state.update {
                        it.copy(
                            isBusy = false,
                            room = snap.room,
                            players = snap.players,
                            targets = snap.targets,
                            lootDrops = snap.lootDrops,
                            events = snap.events,
                            unlockedWeapons = defaultWeapons,
                            weaponLevels = user.weaponLevels,
                            currentWeapon = starter,
                            ammoInMag = starter.magSizeAtLevel(user.levelOf(starter)),
                            timeRemainingSec = snap.room.durationSeconds,
                            pointsEarned = 0,
                            matchSummaryRecorded = false,
                        )
                    }
                    startPolling(snap.room.id)
                    onJoined()
                },
                onFailure = { e ->
                    _state.update { it.copy(isBusy = false, errorMessage = e.message ?: "Join denied.") }
                }
            )
        }
    }

    fun updateRoomMode(mode: GameMode) {
        val room = _state.value.room ?: return
        val updated = room.copy(mode = mode)
        val updatedPlayers = _state.value.players.mapIndexed { idx, p ->
            p.copy(
                team = when (mode) {
                    GameMode.TEAM_BATTLE -> if (idx % 2 == 0) Team.BLUE else Team.RED
                    else -> Team.NONE
                }
            )
        }
        _state.update { it.copy(room = updated, players = updatedPlayers) }
        viewModelScope.launch {
            repository.syncRoomState(updated)
            updatedPlayers.forEach { repository.syncPlayer(it) }
        }
    }

    fun switchTeam(userId: String, team: Team) {
        val updated = _state.value.players.map {
            if (it.userId == userId) it.copy(team = team) else it
        }
        _state.update { it.copy(players = updated) }
        updated.firstOrNull { it.userId == userId }?.let { p ->
            viewModelScope.launch { repository.syncPlayer(p) }
        }
    }

    fun toggleReady() {
        val myUid = _state.value.myUid
        val updated = _state.value.players.map {
            if (it.userId == myUid) it.copy(isReady = !it.isReady) else it
        }
        _state.update { it.copy(players = updated) }
        updated.firstOrNull { it.userId == myUid }?.let { p ->
            viewModelScope.launch { repository.syncPlayer(p) }
        }
    }

    fun updateDetections(detections: List<DetectedPersonOverlay>) {
        _state.update { it.copy(detections = detections) }
    }

    fun onQrScanned(code: String) {
        if (code == _state.value.lastQrScanned) return
        _state.update { it.copy(lastQrScanned = code, bannerMessage = "QR Badge detected: $code") }
    }

    fun clearBanner() {
        _state.update { it.copy(bannerMessage = null, errorMessage = null) }
    }

    /**
     * Binds the live ML Kit visual signature to a whitelisted room player so strangers are ignored in-match.
     */
    fun enrollPlayerSignature(targetUserId: String, signature: VisualSignature) {
        val updated = _state.value.players.map {
            if (it.userId == targetUserId) it.copy(isScanned = true, visualSignature = signature, isReady = true) else it
        }
        val player = updated.firstOrNull { it.userId == targetUserId }
        _state.update {
            it.copy(
                players = updated,
                bannerMessage = "${player?.callsign ?: "Operator"} visually enrolled · Whitelist lock active",
            )
        }
        if (player != null) {
            viewModelScope.launch { repository.syncPlayer(player) }
        }
    }

    // ---- Furniture Target Placement ----

    fun selectTargetType(type: TargetType) {
        _state.update { it.copy(selectedTargetType = type) }
    }

    fun selectFurnitureTag(tag: FurnitureTag) {
        _state.update { it.copy(selectedFurnitureTag = tag) }
    }

    fun placeTargetAtAim(yawDeg: Float, pitchDeg: Float, distanceMeters: Float = 2.5f) {
        val s = _state.value
        val room = s.room ?: return
        val type = s.selectedTargetType
        val target = VirtualTarget(
            id = UUID.randomUUID().toString(),
            roomId = room.id,
            type = type,
            furnitureTag = s.selectedFurnitureTag,
            yawDeg = SpatialSensorEngine.normalizeYaw(yawDeg),
            pitchDeg = pitchDeg.coerceIn(-45f, 45f),
            distanceMeters = distanceMeters,
            hp = type.baseHp,
            maxHp = type.baseHp,
            isActive = true,
            points = type.points,
            placedByUid = s.myUid,
            waveNumber = room.currentWave,
        )
        _state.update {
            it.copy(
                targets = it.targets + target,
                bannerMessage = "Pinned ${type.label} on ${s.selectedFurnitureTag.label}",
            )
        }
        viewModelScope.launch { repository.syncTarget(target) }
    }

    fun loadArenaPreset(preset: ArenaPreset) {
        val s = _state.value
        val room = s.room ?: return
        val newTargets = preset.targets.map { t ->
            VirtualTarget(
                id = UUID.randomUUID().toString(),
                roomId = room.id,
                type = t.type,
                furnitureTag = t.furnitureTag,
                yawDeg = t.yawDeg,
                pitchDeg = t.pitchDeg,
                distanceMeters = t.distanceMeters,
                hp = t.type.baseHp,
                maxHp = t.type.baseHp,
                isActive = true,
                points = t.type.points,
                placedByUid = s.myUid,
                waveNumber = room.currentWave,
            )
        }
        _state.update {
            it.copy(targets = newTargets, bannerMessage = "Loaded ${preset.name} (${newTargets.size} targets)")
        }
        viewModelScope.launch { newTargets.forEach { repository.syncTarget(it) } }
    }

    fun buildPresetFromCurrent(name: String): ArenaPreset? {
        val targets = _state.value.targets
        if (targets.isEmpty()) return null
        return ArenaPreset(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Living Room" },
            targets = targets.map {
                ArenaTargetData(it.type, it.furnitureTag, it.yawDeg, it.pitchDeg, it.distanceMeters)
            }
        )
    }

    fun removeTarget(targetId: String) {
        _state.update { it.copy(targets = it.targets.filterNot { t -> t.id == targetId }) }
        viewModelScope.launch { repository.deleteTargetRemote(targetId) }
    }

    private fun seedQuickRoomTargetsIfEmpty(room: RoomLobby, myUid: String): List<VirtualTarget> {
        val seeds = listOf(
            Triple(TargetType.DRONE, FurnitureTag.SOFA, -22f to 4f),
            Triple(TargetType.EXPLOSIVE, FurnitureTag.TABLE, 8f to -8f),
            Triple(TargetType.SHIELD, FurnitureTag.WALL, 32f to 6f),
            Triple(TargetType.RELAY, FurnitureTag.LAMP, -48f to 10f),
            Triple(TargetType.DRONE, FurnitureTag.DOORWAY, 60f to 2f),
        )
        return seeds.map { (type, tag, angles) ->
            VirtualTarget(
                id = UUID.randomUUID().toString(),
                roomId = room.id,
                type = type,
                furnitureTag = tag,
                yawDeg = angles.first,
                pitchDeg = angles.second,
                distanceMeters = 2.6f,
                hp = type.baseHp,
                maxHp = type.baseHp,
                isActive = true,
                points = type.points,
                placedByUid = myUid,
                waveNumber = room.currentWave,
            )
        }
    }

    // ---- Match Lifecycle ----

    fun startMatch(
        starterWeapon: WeaponSpec? = null,
        ownedWeapons: List<WeaponSpec>? = null,
        weaponLevels: Map<WeaponSpec, Int>? = null,
    ) {
        val s = _state.value
        val room = s.room ?: return
        val nextLevels = weaponLevels ?: s.weaponLevels
        val baseUnlocked = (ownedWeapons ?: s.unlockedWeapons).ifEmpty { listOf(WeaponSpec.PULSE_PISTOL) }
        val chosen = (starterWeapon ?: s.currentWeapon).let {
            if (baseUnlocked.contains(it)) it else baseUnlocked.first()
        }
        val nextUnlocked = (baseUnlocked + chosen).distinct()
        val chosenLevel = (nextLevels[chosen] ?: 1).coerceIn(1, chosen.maxLevel)

        val targets = if (s.targets.isEmpty()) seedQuickRoomTargetsIfEmpty(room, s.myUid) else s.targets.map {
            it.copy(hp = it.maxHp, isActive = true)
        }
        val resetPlayers = s.players.map {
            it.copy(
                hp = 100,
                maxHp = 100,
                shield = 0,
                state = PlayerState.ALIVE,
                aidKits = 1,
                equippedWeapon = if (it.userId == s.myUid) chosen else it.equippedWeapon,
                activePowerUp = null,
                powerUpExpiresAtMillis = 0L,
                kills = 0,
                deaths = 0,
                targetHits = 0,
                revives = 0,
                score = 0,
            )
        }
        val startedRoom = room.copy(status = RoomStatus.ACTIVE, currentWave = 1, redScore = 0, blueScore = 0)
        // Drop an initial glowing supply crate & aid-kit so the loot system is live right away
        val initialLoot = listOf(
            createRandomLootDrop(room.id, yawDeg = -14f, pitchDeg = -10f, tag = FurnitureTag.TABLE, forceCategory = LootCategory.WEAPON),
            createRandomLootDrop(room.id, yawDeg = 20f, pitchDeg = -12f, tag = FurnitureTag.SOFA, forceCategory = LootCategory.AID_KIT),
        )
        lastLootSpawnMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                room = startedRoom,
                players = resetPlayers,
                targets = targets,
                lootDrops = initialLoot,
                events = emptyList(),
                timeRemainingSec = startedRoom.durationSeconds,
                shotsFired = 0,
                shotsHit = 0,
                strangersBlocked = 0,
                pointsEarned = 0,
                unlockedWeapons = nextUnlocked,
                weaponLevels = nextLevels,
                currentWeapon = chosen,
                ammoInMag = chosen.magSizeAtLevel(chosenLevel),
                isReloading = false,
                reviveProgress = 0f,
                matchSummaryRecorded = false,
                bannerMessage = "MATCH LIVE · ${chosen.label} (Lv $chosenLevel)",
            )
        }
        viewModelScope.launch {
            repository.syncRoomState(startedRoom)
            targets.forEach { repository.syncTarget(it) }
            initialLoot.forEach { repository.syncLootDrop(it) }
            resetPlayers.forEach { repository.syncPlayer(it) }
        }
        startMatchLoop()
    }

    private fun startMatchLoop() {
        matchLoopJob?.cancel()
        matchLoopJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val s = _state.value
                val room = s.room ?: break
                if (room.status != RoomStatus.ACTIVE) break

                val nextTime = (s.timeRemainingSec - 1).coerceAtLeast(0)
                val now = System.currentTimeMillis()
                // Periodic dynamic loot drop around room furniture
                if (now - lastLootSpawnMs >= room.lootIntervalSeconds * 1000L && s.activeLoot.size < 4) {
                    lastLootSpawnMs = now
                    val tags = FurnitureTag.entries
                    val tag = tags[Random.nextInt(tags.size)]
                    val yaw = Random.nextFloat() * 140f - 70f
                    val pitch = Random.nextFloat() * 24f - 14f
                    val drop = createRandomLootDrop(room.id, yaw, pitch, tag)
                    _state.update {
                        it.copy(
                            lootDrops = it.lootDrops.filter { l -> l.expiresAtMillis > now } + drop,
                            bannerMessage = "SUPPLY DROP: ${drop.displayName} near ${tag.label}",
                        )
                    }
                    repository.syncLootDrop(drop)
                    postLocalAndRemoteEvent(
                        MatchEventType.LOOT_SPAWNED,
                        "Supply drop: ${drop.displayName} at ${tag.label}",
                    )
                }

                // Handle downed bleedout countdown
                val me = s.me
                if (me?.state == PlayerState.DOWNED) {
                    val left = (s.reviveCountdownSec - 1).coerceAtLeast(0)
                    _state.update { it.copy(reviveCountdownSec = left) }
                    if (left == 0) {
                        val respawned = me.copy(hp = 100, shield = 0, state = PlayerState.ALIVE, deaths = me.deaths + 1)
                        updatePlayerLocal(respawned)
                        _state.update { it.copy(bannerMessage = "Respawned at base · 100 HP", reviveCountdownSec = 15) }
                    }
                }

                _state.update { it.copy(timeRemainingSec = nextTime) }
                if (nextTime == 0) {
                    finishMatch()
                    break
                }
            }
        }
    }

    private fun createRandomLootDrop(
        roomId: String,
        yawDeg: Float,
        pitchDeg: Float,
        tag: FurnitureTag,
        forceCategory: LootCategory? = null,
    ): LootDrop {
        val cat = forceCategory ?: when (Random.nextInt(100)) {
            in 0..42 -> LootCategory.WEAPON
            in 43..72 -> LootCategory.POWER_UP
            else -> LootCategory.AID_KIT
        }
        val itemId = when (cat) {
            LootCategory.WEAPON -> listOf(
                WeaponSpec.PLASMA_SMG,
                WeaponSpec.SCATTER_SHOTGUN,
                WeaponSpec.BURST_RIFLE,
                WeaponSpec.RAIL_SNIPER,
            ).random().name
            LootCategory.POWER_UP -> PowerUpSpec.entries.random().name
            LootCategory.AID_KIT -> "MED_KIT"
        }
        return LootDrop(
            id = UUID.randomUUID().toString(),
            roomId = roomId,
            category = cat,
            itemId = itemId,
            furnitureTag = tag,
            yawDeg = SpatialSensorEngine.normalizeYaw(yawDeg),
            pitchDeg = pitchDeg.coerceIn(-35f, 35f),
        )
    }

    // ---- Shooting, Hit Detection & Stranger Suppression ----

    fun switchWeapon(weapon: WeaponSpec) {
        if (!_state.value.unlockedWeapons.contains(weapon)) return
        reloadJob?.cancel()
        val lvl = _state.value.levelOf(weapon)
        _state.update {
            it.copy(
                currentWeapon = weapon,
                ammoInMag = weapon.magSizeAtLevel(lvl),
                isReloading = false,
            )
        }
    }

    fun reloadWeapon(feedback: TacticalFeedback, sound: Boolean) {
        val s = _state.value
        val lvl = s.levelOf(s.currentWeapon)
        val maxMag = s.currentWeapon.magSizeAtLevel(lvl)
        if (s.isReloading || s.ammoInMag >= maxMag) return
        feedback.playReload(sound)
        _state.update { it.copy(isReloading = true) }
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            delay(s.currentWeapon.reloadMsAtLevel(lvl))
            _state.update {
                it.copy(
                    isReloading = false,
                    ammoInMag = it.currentWeapon.magSizeAtLevel(it.levelOf(it.currentWeapon)),
                )
            }
        }
    }

    fun fireTrigger(
        cameraYawDeg: Float,
        cameraPitchDeg: Float,
        feedback: TacticalFeedback,
        sound: Boolean,
        haptics: Boolean,
    ) {
        val s = _state.value
        val room = s.room ?: return
        val me = s.me ?: return
        if (room.status != RoomStatus.ACTIVE || me.state != PlayerState.ALIVE) return
        if (s.isReloading) return
        val now = System.currentTimeMillis()
        val rapidFactor = if (s.activePowerUp == PowerUpSpec.RAPID_FIRE) 0.5f else 1.0f
        if (now - s.lastFireMillis < (s.currentWeapon.fireCooldownMs * rapidFactor).toLong()) return

        if (s.ammoInMag <= 0) {
            reloadWeapon(feedback, sound)
            return
        }

        val dmgMultiplier = if (s.activePowerUp == PowerUpSpec.OVERCHARGE) 1.5f else 1.0f
        val baseDmg = s.currentWeapon.damageAtLevel(s.levelOf(s.currentWeapon))
        val damage = (baseDmg * dmgMultiplier).toInt()
        feedback.playShot(sound, haptics)

        _state.update {
            it.copy(
                lastFireMillis = now,
                muzzleFlashMillis = now,
                ammoInMag = (it.ammoInMag - 1).coerceAtLeast(0),
                shotsFired = it.shotsFired + 1,
            )
        }
        if (s.ammoInMag - 1 <= 0) {
            reloadWeapon(feedback, sound)
        }

        // 1. Check live ML Kit detections near center crosshair (0.5, 0.5)
        val centerPerson = s.detections.firstOrNull { d ->
            0.5f in (d.leftNorm - 0.04f)..(d.rightNorm + 0.04f) &&
                0.5f in (d.topNorm - 0.04f)..(d.bottomNorm + 0.04f)
        }
        if (centerPerson != null) {
            if (!centerPerson.isWhitelistedMatch) {
                // Stranger protection! Shots on non-whitelisted bystanders are automatically blocked.
                feedback.playBlocked(sound, haptics)
                _state.update {
                    it.copy(
                        blockedFlashMillis = now,
                        strangersBlocked = it.strangersBlocked + 1,
                        bannerMessage = "SHOT SUPPRESSED · Bystander not on whitelist",
                    )
                }
                postLocalAndRemoteEvent(MatchEventType.STRANGER_IGNORED, "Unregistered person ignored")
                return
            } else {
                val targetUid = centerPerson.matchedPlayerUid!!
                val victim = s.players.firstOrNull { it.userId == targetUid }
                if (victim != null && victim.state == PlayerState.ALIVE) {
                    val friendlyFire = room.mode == GameMode.COOP_WAVE ||
                        (room.mode == GameMode.TEAM_BATTLE && victim.team == me.team && me.team != Team.NONE)
                    if (!friendlyFire) {
                        applyHitToPlayer(me, victim, damage, s.currentWeapon, feedback, sound, haptics)
                        return
                    }
                }
            }
        }

        // 2. Check furniture-anchored virtual targets in crosshair radius
        val hitTarget = s.activeTargets
            .map { t ->
                val dx = SpatialSensorEngine.angleDelta(cameraYawDeg, t.yawDeg)
                val dy = t.pitchDeg - cameraPitchDeg
                t to hypot(dx.toDouble(), dy.toDouble()).toFloat()
            }
            .filter { it.second <= s.currentWeapon.hitRadiusDeg }
            .minByOrNull { it.second }
            ?.first

        if (hitTarget != null) {
            applyHitToTarget(me, hitTarget, damage, s.currentWeapon, feedback, sound, haptics)
        }
    }

    private fun applyHitToPlayer(
        attacker: RoomPlayer,
        victim: RoomPlayer,
        damage: Int,
        weapon: WeaponSpec,
        feedback: TacticalFeedback,
        sound: Boolean,
        haptics: Boolean,
    ) {
        val now = System.currentTimeMillis()
        val shieldAbsorb = minOf(victim.shield, damage)
        val remainingDmg = damage - shieldAbsorb
        val newShield = victim.shield - shieldAbsorb
        val newHp = (victim.hp - remainingDmg).coerceAtLeast(0)
        val downed = newHp == 0

        val updatedVictim = victim.copy(
            shield = newShield,
            hp = newHp,
            state = if (downed) PlayerState.DOWNED else PlayerState.ALIVE,
        )
        val updatedAttacker = attacker.copy(
            kills = attacker.kills + if (downed) 1 else 0,
            score = attacker.score + if (downed) 250 else 30,
        )
        updatePlayerLocal(updatedVictim)
        updatePlayerLocal(updatedAttacker)

        feedback.playHit(sound, haptics)
        val ptsReward = if (downed) 120 else 25
        _state.update {
            it.copy(
                hitmarkerMillis = now,
                hitmarkerIsCrit = downed || weapon == WeaponSpec.RAIL_SNIPER,
                shotsHit = it.shotsHit + 1,
                pointsEarned = it.pointsEarned + ptsReward,
                bannerMessage = if (downed) "DOWNED ${victim.callsign} (+$ptsReward pts)" else "HIT ${victim.callsign} -$damage (+$ptsReward pts)",
            )
        }
        postLocalAndRemoteEvent(
            type = if (downed) MatchEventType.DOWNED else MatchEventType.HIT,
            message = if (downed) "${attacker.callsign} downed ${victim.callsign}" else "${attacker.callsign} hit ${victim.callsign} ($damage)",
            targetUid = victim.userId,
            damage = damage,
            weaponId = weapon.name,
        )
    }

    private fun applyHitToTarget(
        attacker: RoomPlayer,
        target: VirtualTarget,
        damage: Int,
        weapon: WeaponSpec,
        feedback: TacticalFeedback,
        sound: Boolean,
        haptics: Boolean,
    ) {
        val now = System.currentTimeMillis()
        val room = _state.value.room ?: return
        val newHp = (target.hp - damage).coerceAtLeast(0)
        val destroyed = newHp == 0
        val updatedTarget = target.copy(hp = newHp, isActive = !destroyed)

        val bonusScore = if (destroyed) target.points else 20
        val updatedAttacker = attacker.copy(
            targetHits = attacker.targetHits + 1,
            score = attacker.score + bonusScore,
        )
        updatePlayerLocal(updatedAttacker)
        feedback.playHit(sound, haptics)

        val nextTargets = _state.value.targets.map { if (it.id == target.id) updatedTarget else it }
        var nextRoom = room
        if (room.mode == GameMode.TEAM_BATTLE && destroyed) {
            nextRoom = when (attacker.team) {
                Team.RED -> room.copy(redScore = room.redScore + 1)
                Team.BLUE -> room.copy(blueScore = room.blueScore + 1)
                Team.NONE -> room
            }
        }
        val ptsReward = if (destroyed) (target.points * 0.6f).toInt() else 15
        _state.update {
            it.copy(
                room = nextRoom,
                targets = nextTargets,
                hitmarkerMillis = now,
                hitmarkerIsCrit = destroyed,
                shotsHit = it.shotsHit + 1,
                pointsEarned = it.pointsEarned + ptsReward,
                bannerMessage = if (destroyed) {
                    "${target.type.label.uppercase()} CLEARED · +$ptsReward pts"
                } else {
                    "${target.furnitureTag.label} HIT -$damage · +$ptsReward pts"
                },
            )
        }
        viewModelScope.launch {
            repository.syncTarget(updatedTarget)
            repository.syncPlayer(updatedAttacker)
            if (nextRoom != room) repository.syncRoomState(nextRoom)
        }
        if (destroyed) {
            postLocalAndRemoteEvent(
                MatchEventType.TARGET_DESTROYED,
                "${attacker.callsign} destroyed ${target.type.label} (${target.furnitureTag.label})",
                damage = damage,
                weaponId = weapon.name,
            )
            // Drop guaranteed aid-kit or loot on Explosive Node destruction
            if (target.type == TargetType.EXPLOSIVE || target.type == TargetType.RELAY) {
                val drop = createRandomLootDrop(
                    room.id,
                    target.yawDeg,
                    target.pitchDeg - 4f,
                    target.furnitureTag,
                    if (target.type == TargetType.EXPLOSIVE) LootCategory.AID_KIT else LootCategory.POWER_UP,
                )
                _state.update { it.copy(lootDrops = it.lootDrops + drop) }
                viewModelScope.launch { repository.syncLootDrop(drop) }
            }
            // Advance Co-op wave when all targets are cleared
            if (room.mode == GameMode.COOP_WAVE && nextTargets.none { it.isActive }) {
                advanceCoopWave()
            }
        }
    }

    private fun advanceCoopWave() {
        val room = _state.value.room ?: return
        val nextWave = room.currentWave + 1
        val nextRoom = room.copy(currentWave = nextWave)
        val respawned = seedQuickRoomTargetsIfEmpty(nextRoom, _state.value.myUid).map {
            it.copy(
                maxHp = (it.maxHp * (1f + (nextWave - 1) * 0.25f)).toInt(),
                hp = (it.maxHp * (1f + (nextWave - 1) * 0.25f)).toInt(),
                waveNumber = nextWave,
            )
        }
        val bonusLoot = createRandomLootDrop(
            room.id, 0f, -8f, FurnitureTag.TABLE, LootCategory.AID_KIT
        )
        _state.update {
            it.copy(
                room = nextRoom,
                targets = respawned,
                lootDrops = it.lootDrops + bonusLoot,
                pointsEarned = it.pointsEarned + 150,
                bannerMessage = "WAVE ${nextWave - 1} CLEARED (+150 pts) · WAVE $nextWave INBOUND",
            )
        }
        viewModelScope.launch {
            repository.syncRoomState(nextRoom)
            respawned.forEach { repository.syncTarget(it) }
            repository.syncLootDrop(bonusLoot)
        }
        postLocalAndRemoteEvent(MatchEventType.WAVE_CLEAR, "Wave ${nextWave - 1} cleared! Starting Wave $nextWave")
    }

    // ---- Loot Collection & Health Aid-Kit Self-Revive ----

    fun claimLootDrop(dropId: String, feedback: TacticalFeedback, sound: Boolean, haptics: Boolean) {
        val s = _state.value
        val me = s.me ?: return
        val drop = s.lootDrops.firstOrNull { it.id == dropId && !it.isClaimed } ?: return
        val claimedDrop = drop.copy(isClaimed = true, claimedByUid = me.userId)
        var updatedMe = me
        var nextUnlocked = s.unlockedWeapons
        var nextWeapon = s.currentWeapon
        var nextAmmo = s.ammoInMag

        val banner = when (drop.category) {
            LootCategory.WEAPON -> {
                val spec = runCatching { WeaponSpec.valueOf(drop.itemId) }.getOrDefault(WeaponSpec.BURST_RIFLE)
                nextUnlocked = (nextUnlocked + spec).distinct()
                nextWeapon = spec
                nextAmmo = spec.magSizeAtLevel(s.levelOf(spec))
                updatedMe = me.copy(equippedWeapon = spec)
                "EQUIPPED ${spec.label.uppercase()} (Lv ${s.levelOf(spec)})"
            }
            LootCategory.POWER_UP -> {
                val p = runCatching { PowerUpSpec.valueOf(drop.itemId) }.getOrDefault(PowerUpSpec.OVERCHARGE)
                updatedMe = me.copy(
                    activePowerUp = p,
                    powerUpExpiresAtMillis = System.currentTimeMillis() + p.durationSec * 1000L,
                    shield = if (p == PowerUpSpec.AEGIS_SHIELD) (me.shield + 50).coerceAtMost(100) else me.shield,
                )
                "POWER-UP: ${p.label.uppercase()}"
            }
            LootCategory.AID_KIT -> {
                updatedMe = if (me.hp < me.maxHp && me.state == PlayerState.ALIVE) {
                    me.copy(hp = (me.hp + 45).coerceAtMost(me.maxHp), aidKits = (me.aidKits + 1).coerceAtMost(3))
                } else {
                    me.copy(aidKits = (me.aidKits + 1).coerceAtMost(3))
                }
                "+1 HEALTH AID-KIT (SELF-REVIVE READY)"
            }
        }
        feedback.playLoot(sound, haptics)
        _state.update {
            it.copy(
                lootDrops = it.lootDrops.map { l -> if (l.id == dropId) claimedDrop else l },
                players = it.players.map { p -> if (p.userId == me.userId) updatedMe else p },
                unlockedWeapons = nextUnlocked,
                currentWeapon = nextWeapon,
                ammoInMag = nextAmmo,
                bannerMessage = banner,
            )
        }
        viewModelScope.launch {
            repository.syncLootDrop(claimedDrop)
            repository.syncPlayer(updatedMe)
        }
        postLocalAndRemoteEvent(MatchEventType.LOOT_CLAIMED, "${me.callsign} collected ${drop.displayName}")
    }

    /**
     * Triggers a simulated incoming hit test button only for emergency downed-state demo? No —
     * instead allow players to trigger aid-kit instant heal whenever damaged, AND full self-revive when downed!
     */
    fun useAidKit(feedback: TacticalFeedback, sound: Boolean, haptics: Boolean) {
        val me = _state.value.me ?: return
        if (me.aidKits <= 0) {
            _state.update { it.copy(bannerMessage = "No Health Aid-Kits remaining!") }
            return
        }
        if (me.state == PlayerState.DOWNED) {
            startSelfRevive(feedback, sound, haptics)
        } else if (me.hp < me.maxHp) {
            val healed = me.copy(
                hp = (me.hp + 55).coerceAtMost(me.maxHp),
                aidKits = me.aidKits - 1,
            )
            updatePlayerLocal(healed)
            feedback.playRevive(sound, haptics)
            _state.update { it.copy(bannerMessage = "AID-KIT USED · +55 HP") }
        }
    }

    fun startSelfRevive(feedback: TacticalFeedback, sound: Boolean, haptics: Boolean) {
        if (reviveJob?.isActive == true) return
        val me = _state.value.me ?: return
        if (me.state != PlayerState.DOWNED || me.aidKits <= 0) return
        reviveJob = viewModelScope.launch {
            val steps = 20
            for (i in 1..steps) {
                delay(80L)
                _state.update { it.copy(reviveProgress = i.toFloat() / steps) }
            }
            val current = _state.value.me ?: return@launch
            val revived = current.copy(
                state = PlayerState.ALIVE,
                hp = 65,
                shield = 30,
                aidKits = (current.aidKits - 1).coerceAtLeast(0),
                revives = current.revives + 1,
            )
            updatePlayerLocal(revived)
            feedback.playRevive(sound, haptics)
            _state.update {
                it.copy(
                    reviveProgress = 0f,
                    reviveCountdownSec = 15,
                    bannerMessage = "SELF-REVIVED · +30 AEGIS SHIELD",
                )
            }
            postLocalAndRemoteEvent(MatchEventType.REVIVED, "${revived.callsign} self-revived with Aid-Kit!")
        }
    }

    fun finishMatch() {
        matchLoopJob?.cancel()
        val s = _state.value
        val room = s.room ?: return
        val finishedRoom = room.copy(status = RoomStatus.FINISHED)
        val me = s.me
        val topScore = s.players.maxOfOrNull { it.score } ?: 0
        val won = when (room.mode) {
            GameMode.COOP_WAVE -> room.currentWave >= 2 || (me?.targetHits ?: 0) > 0
            GameMode.TEAM_BATTLE -> (me?.team == Team.BLUE && room.blueScore >= room.redScore) ||
                (me?.team == Team.RED && room.redScore >= room.blueScore)
            GameMode.FFA -> (me?.score ?: 0) >= topScore && (me?.score ?: 0) > 0
        }
        val winBonus = if (won) 100 else 0
        _state.update { it.copy(room = finishedRoom, didWin = won, pointsEarned = it.pointsEarned + winBonus) }
        viewModelScope.launch { repository.syncRoomState(finishedRoom) }
    }

    fun markSummaryRecorded() {
        _state.update { it.copy(matchSummaryRecorded = true) }
    }

    fun leaveRoom() {
        pollJob?.cancel()
        matchLoopJob?.cancel()
        reloadJob?.cancel()
        reviveJob?.cancel()
        _state.value = MatchHudState(myUid = _state.value.myUid)
    }

    private fun updatePlayerLocal(player: RoomPlayer) {
        _state.update { st ->
            st.copy(players = st.players.map { if (it.userId == player.userId) player else it })
        }
        viewModelScope.launch { repository.syncPlayer(player) }
    }

    private fun postLocalAndRemoteEvent(
        type: MatchEventType,
        message: String,
        targetUid: String? = null,
        damage: Int = 0,
        weaponId: String? = null,
    ) {
        val room = _state.value.room ?: return
        val evt = MatchEvent(
            id = UUID.randomUUID().toString(),
            roomId = room.id,
            type = type,
            actorUid = _state.value.myUid,
            targetUid = targetUid,
            weaponId = weaponId,
            damage = damage,
            message = message,
        )
        _state.update { it.copy(events = (listOf(evt) + it.events).take(25)) }
        viewModelScope.launch { repository.postEvent(evt) }
    }

    private fun startPolling(roomId: String) {
        pollJob?.cancel()
        if (!repository.isSupabaseConfigured) return
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(2200L)
                repository.pollRoom(roomId)?.onSuccess { snap ->
                    _state.update {
                        it.copy(
                            room = snap.room,
                            players = snap.players,
                            targets = snap.targets,
                            lootDrops = snap.lootDrops,
                            events = snap.events,
                        )
                    }
                }
            }
        }
    }

    override fun onCleared() {
        pollJob?.cancel()
        matchLoopJob?.cancel()
        reloadJob?.cancel()
        reviveJob?.cancel()
        super.onCleared()
    }
}
