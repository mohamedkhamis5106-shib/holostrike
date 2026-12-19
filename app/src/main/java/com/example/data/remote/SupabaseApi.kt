package com.example.data.remote

import com.example.data.model.ArenaPreset
import com.example.data.model.ArenaTargetData
import com.example.data.model.FriendEntry
import com.example.data.model.FriendRequest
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
import com.example.data.model.RoomSnapshot
import com.example.data.model.RoomStatus
import com.example.data.model.TargetType
import com.example.data.model.Team
import com.example.data.model.UserProfile
import com.example.data.model.VirtualTarget
import com.example.data.model.VisualSignature
import com.example.data.model.WeaponSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
)

sealed interface SignUpOutcome {
    data class SignedIn(val session: SupabaseSession) : SignUpOutcome
    data class NeedsEmailConfirmation(val email: String) : SignUpOutcome
}

/**
 * Lightweight, zero-reflection OkHttp client for Supabase GoTrue Auth & PostgREST APIs.
 * Avoids heavy SDK version conflicts while enforcing real Bearer auth and RLS.
 */
class SupabaseApi {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun baseUrl() = SupabaseConfig.url
    private fun anonKey() = SupabaseConfig.anonKey

    private fun Request.Builder.supabaseHeaders(token: String? = null, prefer: String? = null): Request.Builder {
        header("apikey", anonKey())
        header("Content-Type", "application/json")
        if (!token.isNullOrBlank()) {
            header("Authorization", "Bearer $token")
        } else {
            header("Authorization", "Bearer ${anonKey()}")
        }
        if (prefer != null) {
            header("Prefer", prefer)
        }
        return this
    }

    private fun friendlyHttpError(code: Int, rawBody: String): String {
        val extracted = runCatching {
            val obj = JSONObject(rawBody)
            obj.optString("msg").ifBlank {
                obj.optString("message").ifBlank {
                    obj.optString("error_description").ifBlank {
                        obj.optString("error")
                    }
                }
            }
        }.getOrDefault(rawBody)
        val lower = extracted.lowercase()
        return when {
            lower.contains("already registered") || lower.contains("already exists") ->
                "An account with that email already exists. Try signing in instead!"
            lower.contains("invalid login credentials") || lower.contains("invalid_grant") ->
                "Email or password doesn't match. Please double-check and try again."
            lower.contains("email not confirmed") ->
                "Please confirm your email address first (check your inbox for the Supabase link)."
            lower.contains("rate limit") || code == 429 ->
                "Too many attempts right now. Please wait a minute and try again."
            lower.contains("password") && lower.contains("short") ->
                "Please choose a password with at least 6 characters."
            lower.contains("invalid") && lower.contains("email") ->
                "That doesn't look like a valid email address."
            lower.contains("invalid api key") || lower.contains("apikey") || code == 401 ->
                "Couldn't connect to Supabase — please check your SUPABASE_ANON_KEY secret."
            lower.contains("relation") && lower.contains("does not exist") ->
                "Account ready! Note: run supabase/schema.sql in Supabase SQL Editor to finish setting up game tables."
            extracted.isNotBlank() -> extracted
            else -> "Could not reach Supabase (error $code). Check your internet connection."
        }
    }

    private suspend fun executeJson(request: Request): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(friendlyHttpError(resp.code, body))
                }
                body
            }
        }.recoverCatching { e ->
            val msg = e.message.orEmpty()
            if (msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("Failed to connect", ignoreCase = true)
            ) {
                throw IllegalStateException("Couldn't reach your Supabase project. Double-check SUPABASE_URL and your internet connection.")
            }
            throw e
        }
    }

    suspend fun signUp(email: String, password: String, callsign: String): Result<SignUpOutcome> {
        val cleanEmail = email.trim()
        val payload = JSONObject()
            .put("email", cleanEmail)
            .put("password", password)
            .put("data", JSONObject().put("callsign", callsign.trim().uppercase().take(12)))
            .toString()
        val req = Request.Builder()
            .url("${baseUrl()}/auth/v1/signup")
            .supabaseHeaders()
            .post(payload.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).mapCatching { raw ->
            val obj = JSONObject(raw)
            // Detect duplicate email obfuscation response from Supabase (empty identities array)
            val userObj = obj.optJSONObject("user") ?: obj
            val identities = userObj.optJSONArray("identities")
            if (identities != null && identities.length() == 0 && obj.optString("access_token").isBlank()) {
                throw IllegalStateException("An account with that email already exists. Try signing in instead!")
            }
            val token = obj.optString("access_token")
            val refresh = obj.optString("refresh_token")
            val uid = userObj.optString("id")
            if (token.isNotBlank() && uid.isNotBlank()) {
                SignUpOutcome.SignedIn(
                    SupabaseSession(
                        accessToken = token,
                        refreshToken = refresh,
                        userId = uid,
                        email = userObj.optString("email", cleanEmail),
                    )
                )
            } else if (uid.isNotBlank()) {
                SignUpOutcome.NeedsEmailConfirmation(userObj.optString("email", cleanEmail))
            } else {
                throw IllegalStateException("Supabase didn't finish creating the account. Please try again.")
            }
        }
    }

    suspend fun signIn(email: String, password: String): Result<SupabaseSession> {
        val cleanEmail = email.trim()
        val payload = JSONObject()
            .put("email", cleanEmail)
            .put("password", password)
            .toString()
        val req = Request.Builder()
            .url("${baseUrl()}/auth/v1/token?grant_type=password")
            .supabaseHeaders()
            .post(payload.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).mapCatching { raw -> parseSession(raw, cleanEmail) }
    }

    private fun parseSession(raw: String, fallbackEmail: String): SupabaseSession {
        val obj = JSONObject(raw)
        val token = obj.optString("access_token")
        val refresh = obj.optString("refresh_token")
        val user = obj.optJSONObject("user")
            ?: throw IllegalStateException("Couldn't read your account session. Please try signing in again.")
        val uid = user.optString("id")
        if (uid.isBlank() || token.isBlank()) {
            throw IllegalStateException("Please confirm your email address before signing in.")
        }
        return SupabaseSession(
            accessToken = token,
            refreshToken = refresh,
            userId = uid,
            email = user.optString("email", fallbackEmail),
        )
    }

    suspend fun fetchProfile(token: String, userId: String): Result<UserProfile?> {
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/profiles?id=eq.$userId&select=*")
            .supabaseHeaders(token)
            .get()
            .build()
        return executeJson(req).map { raw ->
            val arr = JSONArray(raw)
            if (arr.length() == 0) null else parseProfile(arr.getJSONObject(0))
        }
    }

    suspend fun upsertProfile(token: String, profile: UserProfile): Result<UserProfile> {
        val ownedArr = JSONArray().apply { profile.ownedWeapons.distinct().forEach { put(it.name) } }
        val levelsObj = JSONObject().apply { profile.weaponLevels.forEach { (w, lvl) -> put(w.name, lvl) } }
        val body = JSONObject()
            .put("id", profile.id)
            .put("email", profile.email)
            .put("display_name", profile.displayName)
            .put("callsign", profile.callsign)
            .put("operator_code", profile.operatorCode)
            .put("emblem_color_hex", profile.emblemColorHex)
            .put("preferred_weapon", profile.preferredWeapon.name)
            .put("points", profile.points)
            .put("owned_weapons", ownedArr)
            .put("weapon_levels", levelsObj)
            .put("matches_played", profile.matchesPlayed)
            .put("wins", profile.wins)
            .put("eliminations", profile.eliminations)
            .put("targets_hit", profile.targetsHit)
            .put("revives", profile.revives)
            .put("shots_fired", profile.shotsFired)
            .put("shots_hit", profile.shotsHit)
            .put("stranger_shots_blocked", profile.strangerShotsBlocked)
            .toString()
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/profiles")
            .supabaseHeaders(token, prefer = "resolution=merge-duplicates,return=representation")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { raw ->
            val arr = JSONArray(raw)
            if (arr.length() > 0) parseProfile(arr.getJSONObject(0)) else profile
        }
    }

    suspend fun findProfileByOperatorCode(token: String, code: String): Result<UserProfile?> {
        val enc = URLEncoder.encode(code.trim().uppercase(), "UTF-8")
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/profiles?operator_code=eq.$enc&select=*")
            .supabaseHeaders(token)
            .get()
            .build()
        return executeJson(req).map { raw ->
            val arr = JSONArray(raw)
            if (arr.length() == 0) null else parseProfile(arr.getJSONObject(0))
        }
    }

    suspend fun sendFriendRequest(token: String, fromUid: String, fromCallsign: String, toUid: String): Result<Unit> {
        val body = JSONObject()
            .put("from_uid", fromUid)
            .put("from_callsign", fromCallsign)
            .put("to_uid", toUid)
            .put("status", "PENDING")
            .toString()
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/friend_requests")
            .supabaseHeaders(token, prefer = "return=minimal")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { }
    }

    suspend fun fetchIncomingFriendRequests(token: String, myUid: String): Result<List<FriendRequest>> {
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/friend_requests?to_uid=eq.$myUid&status=eq.PENDING&select=*")
            .supabaseHeaders(token)
            .get()
            .build()
        return executeJson(req).map { raw ->
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                FriendRequest(
                    id = o.getString("id"),
                    fromUid = o.getString("from_uid"),
                    fromCallsign = o.getString("from_callsign"),
                    toUid = o.getString("to_uid"),
                    status = o.optString("status", "PENDING"),
                )
            }
        }
    }

    suspend fun acceptFriendRequest(token: String, requestId: String): Result<Unit> {
        val body = JSONObject().put("p_request_id", requestId).toString()
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/rpc/accept_friend_request")
            .supabaseHeaders(token)
            .post(body.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { }
    }

    suspend fun declineFriendRequest(token: String, requestId: String): Result<Unit> {
        val body = JSONObject().put("status", "DECLINED").toString()
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/friend_requests?id=eq.$requestId")
            .supabaseHeaders(token)
            .patch(body.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { }
    }

    suspend fun fetchFriends(token: String, myUid: String): Result<List<FriendEntry>> {
        val relReq = Request.Builder()
            .url("${baseUrl()}/rest/v1/friendships?user_id=eq.$myUid&select=friend_id")
            .supabaseHeaders(token)
            .get()
            .build()
        val idsResult = executeJson(relReq).map { raw ->
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getJSONObject(it).getString("friend_id") }
        }
        val ids = idsResult.getOrElse { return Result.failure(it) }
        if (ids.isEmpty()) return Result.success(emptyList())
        val inClause = ids.joinToString(",")
        val profReq = Request.Builder()
            .url("${baseUrl()}/rest/v1/profiles?id=in.($inClause)&select=id,callsign,operator_code,emblem_color_hex")
            .supabaseHeaders(token)
            .get()
            .build()
        return executeJson(profReq).map { raw ->
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                FriendEntry(
                    userId = o.getString("id"),
                    callsign = o.getString("callsign"),
                    operatorCode = o.getString("operator_code"),
                    emblemColorHex = o.optString("emblem_color_hex", "#00E5FF"),
                )
            }
        }
    }

    suspend fun createRoom(token: String, room: RoomLobby): Result<RoomLobby> {
        val allowed = JSONArray().apply { room.allowedUids.forEach { put(it) } }
        val members = JSONArray().apply { room.memberUids.forEach { put(it) } }
        val body = JSONObject()
            .put("id", room.id)
            .put("code", room.code)
            .put("host_uid", room.hostUid)
            .put("mode", room.mode.name)
            .put("status", room.status.name)
            .put("allowed_uids", allowed)
            .put("member_uids", members)
            .put("score_limit", room.scoreLimit)
            .put("duration_seconds", room.durationSeconds)
            .put("loot_interval_seconds", room.lootIntervalSeconds)
            .put("current_wave", room.currentWave)
            .toString()
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/rooms")
            .supabaseHeaders(token, prefer = "return=representation")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { raw -> parseRoom(JSONArray(raw).getJSONObject(0)) }
    }

    suspend fun joinRoomByCode(token: String, code: String): Result<RoomLobby> {
        val body = JSONObject().put("p_code", code.trim().uppercase()).toString()
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/rpc/join_room_by_code")
            .supabaseHeaders(token)
            .post(body.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { raw -> parseRoom(JSONObject(raw)) }
    }

    suspend fun updateRoom(token: String, room: RoomLobby): Result<Unit> {
        val allowed = JSONArray().apply { room.allowedUids.forEach { put(it) } }
        val body = JSONObject()
            .put("mode", room.mode.name)
            .put("status", room.status.name)
            .put("allowed_uids", allowed)
            .put("current_wave", room.currentWave)
            .put("red_score", room.redScore)
            .put("blue_score", room.blueScore)
            .toString()
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/rooms?id=eq.${room.id}")
            .supabaseHeaders(token)
            .patch(body.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { }
    }

    suspend fun upsertRoomPlayer(token: String, player: RoomPlayer): Result<Unit> {
        val obj = JSONObject()
            .put("room_id", player.roomId)
            .put("user_id", player.userId)
            .put("callsign", player.callsign)
            .put("emblem_color_hex", player.emblemColorHex)
            .put("team", player.team.name)
            .put("is_ready", player.isReady)
            .put("is_scanned", player.isScanned)
            .put("hp", player.hp)
            .put("max_hp", player.maxHp)
            .put("shield", player.shield)
            .put("state", player.state.name)
            .put("aid_kits", player.aidKits)
            .put("equipped_weapon", player.equippedWeapon.name)
            .put("active_power_up", player.activePowerUp?.name ?: JSONObject.NULL)
            .put("kills", player.kills)
            .put("deaths", player.deaths)
            .put("target_hits", player.targetHits)
            .put("revives", player.revives)
            .put("score", player.score)
        if (player.visualSignature != null) {
            obj.put("visual_signature", signatureToJson(player.visualSignature))
        }
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/room_players")
            .supabaseHeaders(token, prefer = "resolution=merge-duplicates,return=minimal")
            .post(obj.toString().toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { }
    }

    suspend fun upsertTarget(token: String, target: VirtualTarget): Result<Unit> {
        val obj = JSONObject()
            .put("id", target.id)
            .put("room_id", target.roomId)
            .put("type", target.type.name)
            .put("furniture_tag", target.furnitureTag.name)
            .put("yaw_deg", target.yawDeg.toDouble())
            .put("pitch_deg", target.pitchDeg.toDouble())
            .put("distance_meters", target.distanceMeters.toDouble())
            .put("hp", target.hp)
            .put("max_hp", target.maxHp)
            .put("is_active", target.isActive)
            .put("points", target.points)
            .put("placed_by_uid", target.placedByUid)
            .put("wave_number", target.waveNumber)
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/room_targets")
            .supabaseHeaders(token, prefer = "resolution=merge-duplicates,return=minimal")
            .post(obj.toString().toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { }
    }

    suspend fun deleteTarget(token: String, targetId: String): Result<Unit> {
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/room_targets?id=eq.$targetId")
            .supabaseHeaders(token)
            .delete()
            .build()
        return executeJson(req).map { }
    }

    suspend fun upsertLootDrop(token: String, drop: LootDrop): Result<Unit> {
        val obj = JSONObject()
            .put("id", drop.id)
            .put("room_id", drop.roomId)
            .put("category", drop.category.name)
            .put("item_id", drop.itemId)
            .put("furniture_tag", drop.furnitureTag.name)
            .put("yaw_deg", drop.yawDeg.toDouble())
            .put("pitch_deg", drop.pitchDeg.toDouble())
            .put("distance_meters", drop.distanceMeters.toDouble())
            .put("is_claimed", drop.isClaimed)
            .put("claimed_by_uid", drop.claimedByUid ?: JSONObject.NULL)
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/loot_drops")
            .supabaseHeaders(token, prefer = "resolution=merge-duplicates,return=minimal")
            .post(obj.toString().toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { }
    }

    suspend fun postMatchEvent(token: String, event: MatchEvent): Result<Unit> {
        val obj = JSONObject()
            .put("room_id", event.roomId)
            .put("type", event.type.name)
            .put("actor_uid", event.actorUid)
            .put("target_uid", event.targetUid ?: JSONObject.NULL)
            .put("weapon_id", event.weaponId ?: JSONObject.NULL)
            .put("damage", event.damage)
            .put("message", event.message)
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/match_events")
            .supabaseHeaders(token, prefer = "return=minimal")
            .post(obj.toString().toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { }
    }

    suspend fun fetchRoomSnapshot(token: String, roomId: String): Result<RoomSnapshot> {
        val rReq = Request.Builder()
            .url("${baseUrl()}/rest/v1/rooms?id=eq.$roomId&select=*")
            .supabaseHeaders(token).get().build()
        val roomRaw = executeJson(rReq).getOrElse { return Result.failure(it) }
        val rArr = JSONArray(roomRaw)
        if (rArr.length() == 0) return Result.failure(IllegalStateException("Room not found"))
        val room = parseRoom(rArr.getJSONObject(0))

        val pReq = Request.Builder()
            .url("${baseUrl()}/rest/v1/room_players?room_id=eq.$roomId&select=*")
            .supabaseHeaders(token).get().build()
        val players = executeJson(pReq).map { raw ->
            val arr = JSONArray(raw)
            (0 until arr.length()).map { parseRoomPlayer(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        val tReq = Request.Builder()
            .url("${baseUrl()}/rest/v1/room_targets?room_id=eq.$roomId&select=*")
            .supabaseHeaders(token).get().build()
        val targets = executeJson(tReq).map { raw ->
            val arr = JSONArray(raw)
            (0 until arr.length()).map { parseTarget(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        val lReq = Request.Builder()
            .url("${baseUrl()}/rest/v1/loot_drops?room_id=eq.$roomId&select=*")
            .supabaseHeaders(token).get().build()
        val loot = executeJson(lReq).map { raw ->
            val arr = JSONArray(raw)
            (0 until arr.length()).map { parseLoot(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        val eReq = Request.Builder()
            .url("${baseUrl()}/rest/v1/match_events?room_id=eq.$roomId&order=created_at.desc&limit=25&select=*")
            .supabaseHeaders(token).get().build()
        val events = executeJson(eReq).map { raw ->
            val arr = JSONArray(raw)
            (0 until arr.length()).map { parseEvent(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        return Result.success(RoomSnapshot(room, players, targets, loot, events))
    }

    suspend fun saveArenaPreset(token: String, ownerId: String, preset: ArenaPreset): Result<Unit> {
        val targetsArr = JSONArray().apply {
            preset.targets.forEach { t ->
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
        val body = JSONObject()
            .put("id", preset.id)
            .put("owner_id", ownerId)
            .put("name", preset.name)
            .put("targets_json", targetsArr)
            .toString()
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/arenas")
            .supabaseHeaders(token, prefer = "resolution=merge-duplicates,return=minimal")
            .post(body.toRequestBody(jsonMedia))
            .build()
        return executeJson(req).map { }
    }

    suspend fun fetchArenas(token: String, ownerId: String): Result<List<ArenaPreset>> {
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/arenas?owner_id=eq.$ownerId&select=*")
            .supabaseHeaders(token).get().build()
        return executeJson(req).map { raw ->
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val tArr = o.optJSONArray("targets_json") ?: JSONArray()
                val targets = (0 until tArr.length()).mapNotNull { j ->
                    runCatching {
                        val to = tArr.getJSONObject(j)
                        ArenaTargetData(
                            type = TargetType.valueOf(to.getString("type")),
                            furnitureTag = FurnitureTag.valueOf(to.getString("furnitureTag")),
                            yawDeg = to.getDouble("yawDeg").toFloat(),
                            pitchDeg = to.getDouble("pitchDeg").toFloat(),
                            distanceMeters = to.optDouble("distanceMeters", 2.5).toFloat(),
                        )
                    }.getOrNull()
                }
                ArenaPreset(o.getString("id"), o.getString("name"), targets)
            }
        }
    }

    private fun parseProfile(o: JSONObject): UserProfile {
        val owned = o.optJSONArray("owned_weapons")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                runCatching { WeaponSpec.valueOf(arr.getString(i)) }.getOrNull()
            }
        }?.ifEmpty { null } ?: listOf(WeaponSpec.PULSE_PISTOL)
        val levels = o.optJSONObject("weapon_levels")?.let { lo ->
            val map = mutableMapOf<WeaponSpec, Int>()
            lo.keys().forEach { k ->
                runCatching { WeaponSpec.valueOf(k) }.getOrNull()?.let { w ->
                    map[w] = lo.optInt(k, 1).coerceIn(1, w.maxLevel)
                }
            }
            map
        }?.ifEmpty { null } ?: mapOf(WeaponSpec.PULSE_PISTOL to 1)
        return UserProfile(
            id = o.getString("id"),
            email = o.optString("email").takeIf { it.isNotBlank() },
            displayName = o.optString("display_name", "Player"),
            callsign = o.optString("callsign", "GHOST"),
            operatorCode = o.optString("operator_code", "HS-0000"),
            emblemColorHex = o.optString("emblem_color_hex", "#22D3EE"),
            preferredWeapon = runCatching { WeaponSpec.valueOf(o.optString("preferred_weapon")) }
                .getOrDefault(WeaponSpec.PULSE_PISTOL),
            points = o.optInt("points", 250),
            ownedWeapons = owned,
            weaponLevels = levels,
            matchesPlayed = o.optInt("matches_played"),
            wins = o.optInt("wins"),
            eliminations = o.optInt("eliminations"),
            targetsHit = o.optInt("targets_hit"),
            revives = o.optInt("revives"),
            shotsFired = o.optInt("shots_fired"),
            shotsHit = o.optInt("shots_hit"),
            strangerShotsBlocked = o.optInt("stranger_shots_blocked"),
        )
    }

    companion object {
        fun isSchemaMissingError(error: Throwable?): Boolean {
            val msg = error?.message?.lowercase().orEmpty()
            return msg.contains("schema cache") ||
                msg.contains("could not find the table") ||
                msg.contains("does not exist") ||
                msg.contains("pgrst205") ||
                msg.contains("run supabase/schema.sql")
        }
    }

    private fun parseRoom(o: JSONObject): RoomLobby {
        fun jsonArrayToList(key: String): List<String> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).map { a.getString(it) }
        }
        return RoomLobby(
            id = o.getString("id"),
            code = o.getString("code"),
            hostUid = o.getString("host_uid"),
            mode = runCatching { GameMode.valueOf(o.optString("mode")) }.getOrDefault(GameMode.FFA),
            status = runCatching { RoomStatus.valueOf(o.optString("status")) }.getOrDefault(RoomStatus.LOBBY),
            allowedUids = jsonArrayToList("allowed_uids"),
            memberUids = jsonArrayToList("member_uids"),
            scoreLimit = o.optInt("score_limit", 15),
            durationSeconds = o.optInt("duration_seconds", 180),
            lootIntervalSeconds = o.optInt("loot_interval_seconds", 22),
            currentWave = o.optInt("current_wave", 1),
            redScore = o.optInt("red_score", 0),
            blueScore = o.optInt("blue_score", 0),
        )
    }

    private fun parseRoomPlayer(o: JSONObject): RoomPlayer = RoomPlayer(
        roomId = o.getString("room_id"),
        userId = o.getString("user_id"),
        callsign = o.optString("callsign", "OPERATOR"),
        emblemColorHex = o.optString("emblem_color_hex", "#00E5FF"),
        team = runCatching { Team.valueOf(o.optString("team")) }.getOrDefault(Team.NONE),
        isReady = o.optBoolean("is_ready"),
        isScanned = o.optBoolean("is_scanned"),
        visualSignature = o.optJSONObject("visual_signature")?.let(::parseSignature),
        hp = o.optInt("hp", 100),
        maxHp = o.optInt("max_hp", 100),
        shield = o.optInt("shield", 0),
        state = runCatching { PlayerState.valueOf(o.optString("state")) }.getOrDefault(PlayerState.ALIVE),
        aidKits = o.optInt("aid_kits", 1),
        equippedWeapon = runCatching { WeaponSpec.valueOf(o.optString("equipped_weapon")) }
            .getOrDefault(WeaponSpec.PULSE_PISTOL),
        activePowerUp = o.optString("active_power_up").takeIf { it.isNotBlank() && it != "null" }?.let {
            runCatching { PowerUpSpec.valueOf(it) }.getOrNull()
        },
        kills = o.optInt("kills"),
        deaths = o.optInt("deaths"),
        targetHits = o.optInt("target_hits"),
        revives = o.optInt("revives"),
        score = o.optInt("score"),
    )

    private fun parseTarget(o: JSONObject): VirtualTarget = VirtualTarget(
        id = o.getString("id"),
        roomId = o.getString("room_id"),
        type = runCatching { TargetType.valueOf(o.optString("type")) }.getOrDefault(TargetType.DRONE),
        furnitureTag = runCatching { FurnitureTag.valueOf(o.optString("furniture_tag")) }.getOrDefault(FurnitureTag.SOFA),
        yawDeg = o.optDouble("yaw_deg").toFloat(),
        pitchDeg = o.optDouble("pitch_deg").toFloat(),
        distanceMeters = o.optDouble("distance_meters", 2.5).toFloat(),
        hp = o.optInt("hp", 60),
        maxHp = o.optInt("max_hp", 60),
        isActive = o.optBoolean("is_active", true),
        points = o.optInt("points", 100),
        placedByUid = o.optString("placed_by_uid"),
        waveNumber = o.optInt("wave_number", 1),
    )

    private fun parseLoot(o: JSONObject): LootDrop = LootDrop(
        id = o.getString("id"),
        roomId = o.getString("room_id"),
        category = runCatching { LootCategory.valueOf(o.optString("category")) }.getOrDefault(LootCategory.AID_KIT),
        itemId = o.optString("item_id", "MED_KIT"),
        furnitureTag = runCatching { FurnitureTag.valueOf(o.optString("furniture_tag")) }.getOrDefault(FurnitureTag.TABLE),
        yawDeg = o.optDouble("yaw_deg").toFloat(),
        pitchDeg = o.optDouble("pitch_deg").toFloat(),
        distanceMeters = o.optDouble("distance_meters", 2.2).toFloat(),
        isClaimed = o.optBoolean("is_claimed"),
        claimedByUid = o.optString("claimed_by_uid").takeIf { it.isNotBlank() && it != "null" },
    )

    private fun parseEvent(o: JSONObject): MatchEvent = MatchEvent(
        id = o.optString("id"),
        roomId = o.optString("room_id"),
        type = runCatching { MatchEventType.valueOf(o.optString("type")) }.getOrDefault(MatchEventType.HIT),
        actorUid = o.optString("actor_uid"),
        targetUid = o.optString("target_uid").takeIf { it.isNotBlank() && it != "null" },
        weaponId = o.optString("weapon_id").takeIf { it.isNotBlank() && it != "null" },
        damage = o.optInt("damage"),
        message = o.optString("message"),
    )

    private fun signatureToJson(s: VisualSignature): JSONObject = JSONObject()
        .put("upperHue", s.upperHue.toDouble())
        .put("upperSat", s.upperSat.toDouble())
        .put("upperVal", s.upperVal.toDouble())
        .put("lowerHue", s.lowerHue.toDouble())
        .put("lowerSat", s.lowerSat.toDouble())
        .put("lowerVal", s.lowerVal.toDouble())
        .put("upperColorHex", s.upperColorHex)
        .put("lowerColorHex", s.lowerColorHex)
        .put("faceAspectRatio", s.faceAspectRatio.toDouble())
        .put("shoulderToHeadRatio", s.shoulderToHeadRatio.toDouble())
        .put("signatureVersion", s.signatureVersion)

    private fun parseSignature(o: JSONObject): VisualSignature = VisualSignature(
        upperHue = o.optDouble("upperHue").toFloat(),
        upperSat = o.optDouble("upperSat").toFloat(),
        upperVal = o.optDouble("upperVal").toFloat(),
        lowerHue = o.optDouble("lowerHue").toFloat(),
        lowerSat = o.optDouble("lowerSat").toFloat(),
        lowerVal = o.optDouble("lowerVal").toFloat(),
        upperColorHex = o.optString("upperColorHex", "#00E5FF"),
        lowerColorHex = o.optString("lowerColorHex", "#1E293B"),
        faceAspectRatio = o.optDouble("faceAspectRatio", 0.78).toFloat(),
        shoulderToHeadRatio = o.optDouble("shoulderToHeadRatio", 2.1).toFloat(),
        signatureVersion = o.optInt("signatureVersion", 1),
    )
}
