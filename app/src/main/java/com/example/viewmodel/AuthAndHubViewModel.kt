package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ArenaPreset
import com.example.data.model.FriendEntry
import com.example.data.model.FriendRequest
import com.example.data.model.UserProfile
import com.example.data.model.WeaponSpec
import com.example.data.repository.GameRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HubUiState(
    val isBooting: Boolean = true,
    val isBusy: Boolean = false,
    val profile: UserProfile? = null,
    val isLocalMode: Boolean = false,
    val isSupabaseConfigured: Boolean = false,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val friends: List<FriendEntry> = emptyList(),
    val incomingRequests: List<FriendRequest> = emptyList(),
    val arenas: List<ArenaPreset> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class AuthAndHubViewModel(application: Application) : AndroidViewModel(application) {
    val repository = GameRepository(application)

    private val _state = MutableStateFlow(
        HubUiState(isSupabaseConfigured = repository.isSupabaseConfigured)
    )
    val state: StateFlow<HubUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val session = repository.currentSession()
            val profile = repository.loadActiveProfile()
            _state.update {
                it.copy(
                    isBooting = false,
                    profile = profile,
                    isLocalMode = session.isLocalMode,
                    soundEnabled = session.soundEnabled,
                    hapticsEnabled = session.hapticsEnabled,
                )
            }
            if (profile != null) {
                refreshSocialAndArenas(profile.id)
            }
        }
    }

    fun clearMessages() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun signInCloud(email: String, password: String) {
        if (email.isBlank() || password.length < 6) {
            _state.update { it.copy(errorMessage = "Enter a valid email and password (6+ characters).") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            repository.signInCloud(email, password).fold(
                onSuccess = { p ->
                    _state.update {
                        it.copy(isBusy = false, profile = p, isLocalMode = false, statusMessage = "Signed in as ${p.callsign}.")
                    }
                    refreshSocialAndArenas(p.id)
                },
                onFailure = { e ->
                    _state.update { it.copy(isBusy = false, errorMessage = e.message ?: "Sign-in failed.") }
                }
            )
        }
    }

    fun signUpCloud(email: String, password: String, callsign: String) {
        if (email.isBlank() || password.length < 6 || callsign.isBlank()) {
            _state.update { it.copy(errorMessage = "Fill in callsign, email, and 6+ character password.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            repository.signUpCloud(email, password, callsign).fold(
                onSuccess = { p ->
                    _state.update {
                        it.copy(isBusy = false, profile = p, isLocalMode = false, statusMessage = "Operator ${p.callsign} registered.")
                    }
                    refreshSocialAndArenas(p.id)
                },
                onFailure = { e ->
                    _state.update { it.copy(isBusy = false, errorMessage = e.message ?: "Registration failed.") }
                }
            )
        }
    }

    fun startLocalMode(callsign: String) {
        val name = callsign.trim().ifBlank { "SPECTRE" }
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            val profile = repository.enterLocalMode(name)
            _state.update {
                it.copy(
                    isBusy = false,
                    profile = profile,
                    isLocalMode = true,
                    statusMessage = "Local Operator ${profile.callsign} active.",
                )
            }
            refreshSocialAndArenas(profile.id)
        }
    }

    fun refreshSocialAndArenas(ownerId: String? = _state.value.profile?.id) {
        val uid = ownerId ?: return
        viewModelScope.launch {
            val friends = repository.fetchFriends(uid)
            val requests = repository.fetchIncomingRequests(uid)
            val arenas = repository.fetchArenas(uid)
            _state.update { it.copy(friends = friends, incomingRequests = requests, arenas = arenas) }
        }
    }

    fun updateProfile(callsign: String, colorHex: String, weapon: WeaponSpec) {
        val current = _state.value.profile ?: return
        val updated = current.copy(
            callsign = callsign.trim().uppercase().take(12).ifBlank { current.callsign },
            emblemColorHex = colorHex,
            preferredWeapon = weapon,
        )
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null) }
            repository.updateProfile(updated).fold(
                onSuccess = { p ->
                    _state.update { it.copy(isBusy = false, profile = p, statusMessage = "Operator profile saved.") }
                },
                onFailure = { e ->
                    _state.update { it.copy(isBusy = false, errorMessage = e.message ?: "Could not save profile.") }
                }
            )
        }
    }

    fun applyMatchStats(
        won: Boolean,
        kills: Int,
        targetsHit: Int,
        revives: Int,
        shotsFired: Int,
        shotsHit: Int,
        strangersBlocked: Int,
    ) {
        val p = _state.value.profile ?: return
        val updated = p.copy(
            matchesPlayed = p.matchesPlayed + 1,
            wins = p.wins + if (won) 1 else 0,
            eliminations = p.eliminations + kills,
            targetsHit = p.targetsHit + targetsHit,
            revives = p.revives + revives,
            shotsFired = p.shotsFired + shotsFired,
            shotsHit = p.shotsHit + shotsHit,
            strangerShotsBlocked = p.strangerShotsBlocked + strangersBlocked,
        )
        _state.update { it.copy(profile = updated) }
        viewModelScope.launch { repository.updateProfile(updated) }
    }

    fun addFriend(code: String, nickname: String? = null) {
        val me = _state.value.profile ?: return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            repository.addFriendByCode(me, code, nickname).fold(
                onSuccess = { msg ->
                    val friends = repository.fetchFriends(me.id)
                    _state.update { it.copy(isBusy = false, friends = friends, statusMessage = msg) }
                },
                onFailure = { e ->
                    _state.update { it.copy(isBusy = false, errorMessage = e.message ?: "Failed to add friend.") }
                }
            )
        }
    }

    fun removeFriend(friendId: String) {
        val me = _state.value.profile ?: return
        viewModelScope.launch {
            repository.removeFriend(me.id, friendId)
            val friends = repository.fetchFriends(me.id)
            _state.update { it.copy(friends = friends, statusMessage = "Removed from whitelist.") }
        }
    }

    fun acceptRequest(requestId: String) {
        viewModelScope.launch {
            repository.acceptRequest(requestId).fold(
                onSuccess = {
                    _state.update { it.copy(statusMessage = "Friend added to whitelist.") }
                    refreshSocialAndArenas()
                },
                onFailure = { e -> _state.update { it.copy(errorMessage = e.message) } }
            )
        }
    }

    fun declineRequest(requestId: String) {
        viewModelScope.launch {
            repository.declineRequest(requestId)
            refreshSocialAndArenas()
        }
    }

    fun saveArena(preset: ArenaPreset) {
        val uid = _state.value.profile?.id ?: return
        viewModelScope.launch {
            repository.saveArena(uid, preset)
            val arenas = repository.fetchArenas(uid)
            _state.update { it.copy(arenas = arenas, statusMessage = "Arena '${preset.name}' saved.") }
        }
    }

    fun deleteArena(id: String) {
        val uid = _state.value.profile?.id ?: return
        viewModelScope.launch {
            repository.deleteArena(id)
            val arenas = repository.fetchArenas(uid)
            _state.update { it.copy(arenas = arenas, statusMessage = "Arena deleted.") }
        }
    }

    fun toggleSound(enabled: Boolean) {
        _state.update { it.copy(soundEnabled = enabled) }
        viewModelScope.launch { repository.sessionStore.setPreferences(enabled, _state.value.hapticsEnabled) }
    }

    fun toggleHaptics(enabled: Boolean) {
        _state.update { it.copy(hapticsEnabled = enabled) }
        viewModelScope.launch { repository.sessionStore.setPreferences(_state.value.soundEnabled, enabled) }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
            _state.update {
                it.copy(profile = null, friends = emptyList(), incomingRequests = emptyList(), arenas = emptyList(), isLocalMode = false)
            }
        }
    }
}
