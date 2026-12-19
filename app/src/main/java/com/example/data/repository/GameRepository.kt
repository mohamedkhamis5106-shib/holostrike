package com.example.data.repository

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.SessionStore
import com.example.data.local.StoredSession
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.model.ArenaPreset
import com.example.data.model.FriendEntry
import com.example.data.model.FriendRequest
import com.example.data.model.GameMode
import com.example.data.model.LootDrop
import com.example.data.model.MatchEvent
import com.example.data.model.RoomLobby
import com.example.data.model.RoomPlayer
import com.example.data.model.RoomSnapshot
import com.example.data.model.RoomStatus
import com.example.data.model.Team
import com.example.data.model.UserProfile
import com.example.data.model.VirtualTarget
import com.example.data.remote.SupabaseApi
import com.example.data.remote.SupabaseConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.UUID
import kotlin.random.Random

/**
 * Unified repository backed by Supabase (PostgREST + GoTrue) when configured via BuildConfig secrets,
 * with Room local persistence for instant offline AR practice and caching.
 */
class GameRepository(context: Context) {
    private val db = AppDatabase.getInstance(context)
    private val dao = db.holoDao()
    val sessionStore = SessionStore(context)
    private val supabase = SupabaseApi()

    val isSupabaseConfigured: Boolean
        get() = SupabaseConfig.isConfigured

    val sessionFlow: Flow<StoredSession> = sessionStore.sessionFlow

    suspend fun currentSession(): StoredSession = sessionFlow.first()

    private fun generateOperatorCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val suffix = (1..5).map { chars[Random.nextInt(chars.length)] }.joinToString("")
        return "HS-$suffix"
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    sealed interface CloudSignUpResult {
        data class SignedIn(val profile: UserProfile, val warning: String? = null) : CloudSignUpResult
        data class ConfirmationRequired(val email: String) : CloudSignUpResult
    }

    suspend fun signInCloud(email: String, password: String): Result<UserProfile> {
        if (!isSupabaseConfigured) {
            return Result.failure(IllegalStateException("Cloud sync isn't set up yet. You can play right away with Local Play, or add SUPABASE_URL & SUPABASE_ANON_KEY in AI Studio Secrets."))
        }
        val sessionRes = supabase.signIn(email, password)
        val session = sessionRes.getOrElse { return Result.failure(it) }
        sessionStore.saveCloudSession(session.userId, session.accessToken, session.refreshToken, session.email)
        val existing = supabase.fetchProfile(session.accessToken, session.userId).getOrNull()
        val profile = existing ?: UserProfile(
            id = session.userId,
            email = session.email,
            displayName = email.substringBefore("@").ifBlank { "Player" },
            callsign = email.substringBefore("@").take(10).uppercase().ifBlank { "STRIKER" },
            operatorCode = generateOperatorCode(),
        ).also { runCatching { supabase.upsertProfile(session.accessToken, it) } }
        dao.saveProfile(profile.toEntity())
        return Result.success(profile)
    }

    suspend fun signUpCloud(email: String, password: String, callsign: String): Result<CloudSignUpResult> {
        if (!isSupabaseConfigured) {
            return Result.failure(IllegalStateException("Cloud sync isn't set up yet. Tap 'Play Right Away' below to jump in locally, or add SUPABASE_URL & SUPABASE_ANON_KEY in AI Studio Secrets."))
        }
        val cleanCallsign = callsign.trim().uppercase().take(12).ifBlank { "PLAYER" }
        val outcome = supabase.signUp(email, password, cleanCallsign).getOrElse { return Result.failure(it) }
        return when (outcome) {
            is com.example.data.remote.SignUpOutcome.NeedsEmailConfirmation ->
                Result.success(CloudSignUpResult.ConfirmationRequired(outcome.email))
            is com.example.data.remote.SignUpOutcome.SignedIn -> {
                val session = outcome.session
                sessionStore.saveCloudSession(session.userId, session.accessToken, session.refreshToken, session.email)
                val profile = UserProfile(
                    id = session.userId,
                    email = session.email,
                    displayName = callsign.trim().ifBlank { cleanCallsign },
                    callsign = cleanCallsign,
                    operatorCode = generateOperatorCode(),
                )
                val upsertRes = supabase.upsertProfile(session.accessToken, profile)
                dao.saveProfile(profile.toEntity())
                val warning = upsertRes.exceptionOrNull()?.let {
                    "Account created! Run supabase/schema.sql in Supabase to enable online room sync."
                }
                Result.success(CloudSignUpResult.SignedIn(profile, warning))
            }
        }
    }

    suspend fun enterLocalMode(callsign: String): UserProfile {
        val existingId = currentSession().userId
        val uid = if (!existingId.isNullOrBlank() && currentSession().isLocalMode) {
            existingId
        } else {
            "local-${UUID.randomUUID()}"
        }
        sessionStore.saveLocalSession(uid)
        val cached = dao.getProfile(uid)?.toDomain()
        val profile = cached?.copy(
            callsign = callsign.trim().uppercase().take(12).ifBlank { cached.callsign },
            displayName = callsign.trim().ifBlank { cached.displayName },
        ) ?: UserProfile(
            id = uid,
            displayName = callsign.trim().ifBlank { "Operator" },
            callsign = callsign.trim().uppercase().take(12).ifBlank { "SPECTRE" },
            operatorCode = generateOperatorCode(),
        )
        dao.saveProfile(profile.toEntity())
        return profile
    }

    suspend fun loadActiveProfile(): UserProfile? {
        val s = currentSession()
        val uid = s.userId ?: return null
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured) {
            supabase.fetchProfile(s.accessToken, uid).getOrNull()?.let { remote ->
                dao.saveProfile(remote.toEntity())
                return remote
            }
        }
        return dao.getProfile(uid)?.toDomain()
    }

    suspend fun updateProfile(profile: UserProfile): Result<UserProfile> {
        dao.saveProfile(profile.toEntity())
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured) {
            return supabase.upsertProfile(s.accessToken, profile).onSuccess {
                dao.saveProfile(it.toEntity())
            }
        }
        return Result.success(profile)
    }

    suspend fun signOut() {
        sessionStore.clear()
    }

    // ---- Friend Whitelist ----

    suspend fun fetchFriends(ownerId: String): List<FriendEntry> {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured) {
            supabase.fetchFriends(s.accessToken, ownerId).getOrNull()?.let { list ->
                list.forEach { dao.saveFriend(it.toEntity(ownerId)) }
                return list
            }
        }
        return dao.getFriends(ownerId).map { it.toDomain() }
    }

    suspend fun fetchIncomingRequests(myUid: String): List<FriendRequest> {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured) {
            return supabase.fetchIncomingFriendRequests(s.accessToken, myUid).getOrDefault(emptyList())
        }
        return emptyList()
    }

    suspend fun addFriendByCode(me: UserProfile, code: String, localCallsignFallback: String? = null): Result<String> {
        val clean = code.trim().uppercase()
        if (clean.length < 4) return Result.failure(IllegalArgumentException("Enter a valid operator code (e.g. HS-8K2P4)."))
        if (clean == me.operatorCode.uppercase()) {
            return Result.failure(IllegalArgumentException("That is your own operator code."))
        }
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured) {
            val found = supabase.findProfileByOperatorCode(s.accessToken, clean).getOrElse {
                return Result.failure(it)
            } ?: return Result.failure(IllegalStateException("No operator found with code $clean."))
            return supabase.sendFriendRequest(s.accessToken, me.id, me.callsign, found.id)
                .map { "Whitelist invite sent to ${found.callsign}." }
        }
        // Local whitelist entry so users can enroll & test friend tags in-person offline
        val entry = FriendEntry(
            userId = "friend-${clean.lowercase()}",
            callsign = localCallsignFallback?.trim()?.uppercase()?.take(12)?.ifBlank { null } ?: "ALLY-$clean",
            operatorCode = clean,
            emblemColorHex = "#2F80FF",
        )
        dao.saveFriend(entry.toEntity(me.id))
        return Result.success("${entry.callsign} added to local whitelist.")
    }

    suspend fun removeFriend(ownerId: String, friendId: String) {
        dao.deleteFriend(ownerId, friendId)
    }

    suspend fun acceptRequest(requestId: String): Result<Unit> {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured) {
            return supabase.acceptFriendRequest(s.accessToken, requestId)
        }
        return Result.success(Unit)
    }

    suspend fun declineRequest(requestId: String): Result<Unit> {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured) {
            return supabase.declineFriendRequest(s.accessToken, requestId)
        }
        return Result.success(Unit)
    }

    // ---- Saved Living-Room Arenas ----

    suspend fun fetchArenas(ownerId: String): List<ArenaPreset> {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured) {
            supabase.fetchArenas(s.accessToken, ownerId).getOrNull()?.let { list ->
                list.forEach { dao.saveArena(it.toEntity(ownerId)) }
                return list
            }
        }
        return dao.getArenas(ownerId).map { it.toDomain() }
    }

    suspend fun saveArena(ownerId: String, preset: ArenaPreset): Result<Unit> {
        dao.saveArena(preset.toEntity(ownerId))
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured) {
            return supabase.saveArenaPreset(s.accessToken, ownerId, preset)
        }
        return Result.success(Unit)
    }

    suspend fun deleteArena(id: String) {
        dao.deleteArena(id)
    }

    // ---- Multiplayer Room Sync ----

    private var cloudTablesAvailable: Boolean = true

    suspend fun createRoom(
        host: UserProfile,
        mode: GameMode,
        whitelistedFriends: List<FriendEntry>,
    ): Result<Pair<RoomSnapshot, String?>> {
        val roomId = UUID.randomUUID().toString()
        val allowed = (listOf(host.id) + whitelistedFriends.map { it.userId }).distinct()
        val room = RoomLobby(
            id = roomId,
            code = generateRoomCode(),
            hostUid = host.id,
            mode = mode,
            status = RoomStatus.LOBBY,
            allowedUids = allowed,
            memberUids = listOf(host.id),
        )
        val hostPlayer = RoomPlayer(
            roomId = roomId,
            userId = host.id,
            callsign = host.callsign,
            emblemColorHex = host.emblemColorHex,
            team = if (mode == GameMode.TEAM_BATTLE) Team.BLUE else Team.NONE,
            isReady = true,
            equippedWeapon = host.preferredWeapon,
        )
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured && cloudTablesAvailable) {
            val createdRes = supabase.createRoom(s.accessToken, room)
            if (createdRes.isSuccess) {
                val created = createdRes.getOrThrow()
                runCatching { supabase.upsertRoomPlayer(s.accessToken, hostPlayer) }
                return Result.success(RoomSnapshot(created, listOf(hostPlayer), emptyList(), emptyList(), emptyList()) to null)
            }
            val err = createdRes.exceptionOrNull()
            if (SupabaseApi.isSchemaMissingError(err)) {
                // Supabase Auth works, but SQL tables haven't been created yet.
                // Start the game locally instead of blocking the player!
                cloudTablesAvailable = false
                return Result.success(
                    RoomSnapshot(room, listOf(hostPlayer), emptyList(), emptyList(), emptyList()) to
                        "Playing locally — run supabase/schema.sql in Supabase SQL Editor to turn on online multiplayer."
                )
            }
            return Result.failure(err ?: IllegalStateException("Couldn't create room right now."))
        }
        val notice = if (!s.isLocalMode && !cloudTablesAvailable) {
            "Playing locally — run supabase/schema.sql in Supabase SQL Editor to turn on online multiplayer."
        } else null
        return Result.success(RoomSnapshot(room, listOf(hostPlayer), emptyList(), emptyList(), emptyList()) to notice)
    }

    suspend fun joinRoomByCode(user: UserProfile, code: String): Result<RoomSnapshot> {
        val s = currentSession()
        if (s.isLocalMode || s.accessToken.isNullOrBlank() || !isSupabaseConfigured) {
            return Result.failure(
                IllegalStateException("Joining a friend's room by code requires Supabase online sync. Tap 'Start a Game' to play locally right now!")
            )
        }
        val roomRes = supabase.joinRoomByCode(s.accessToken, code)
        val room = roomRes.getOrElse { err ->
            if (SupabaseApi.isSchemaMissingError(err)) {
                cloudTablesAvailable = false
                return Result.failure(
                    IllegalStateException("Online rooms aren't set up yet. Run supabase/schema.sql in your Supabase SQL Editor, or tap 'Start a Game' to play locally!")
                )
            }
            return Result.failure(err)
        }
        val mePlayer = RoomPlayer(
            roomId = room.id,
            userId = user.id,
            callsign = user.callsign,
            emblemColorHex = user.emblemColorHex,
            team = if (room.mode == GameMode.TEAM_BATTLE) Team.RED else Team.NONE,
            equippedWeapon = user.preferredWeapon,
        )
        runCatching { supabase.upsertRoomPlayer(s.accessToken, mePlayer) }
        return supabase.fetchRoomSnapshot(s.accessToken, room.id)
    }

    suspend fun syncRoomState(room: RoomLobby) {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured && cloudTablesAvailable) {
            runCatching { supabase.updateRoom(s.accessToken, room) }
        }
    }

    suspend fun syncPlayer(player: RoomPlayer) {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured && cloudTablesAvailable) {
            runCatching { supabase.upsertRoomPlayer(s.accessToken, player) }
        }
    }

    suspend fun syncTarget(target: VirtualTarget) {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured && cloudTablesAvailable) {
            runCatching { supabase.upsertTarget(s.accessToken, target) }
        }
    }

    suspend fun deleteTargetRemote(targetId: String) {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured && cloudTablesAvailable) {
            runCatching { supabase.deleteTarget(s.accessToken, targetId) }
        }
    }

    suspend fun syncLootDrop(drop: LootDrop) {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured && cloudTablesAvailable) {
            runCatching { supabase.upsertLootDrop(s.accessToken, drop) }
        }
    }

    suspend fun postEvent(event: MatchEvent) {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured && cloudTablesAvailable) {
            runCatching { supabase.postMatchEvent(s.accessToken, event) }
        }
    }

    suspend fun pollRoom(roomId: String): Result<RoomSnapshot>? {
        val s = currentSession()
        if (!s.isLocalMode && !s.accessToken.isNullOrBlank() && isSupabaseConfigured && cloudTablesAvailable) {
            return supabase.fetchRoomSnapshot(s.accessToken, roomId)
        }
        return null
    }
}
