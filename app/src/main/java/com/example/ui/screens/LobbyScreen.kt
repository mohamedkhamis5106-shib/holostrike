package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GameMode
import com.example.data.model.Team
import com.example.data.model.UserProfile
import com.example.data.model.WeaponSpec
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBackdrop
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.HoloSecondaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TeamBlue
import com.example.ui.theme.TeamRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MatchHudState

@Composable
fun LobbyScreen(
    matchState: MatchHudState,
    profile: UserProfile,
    onBack: () -> Unit,
    onModeChange: (GameMode) -> Unit,
    onSwitchTeam: (String, Team) -> Unit,
    onToggleReady: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenTargetPlacer: () -> Unit,
    onOpenArmory: () -> Unit,
    onClearBanner: () -> Unit,
    onStartMatch: (WeaponSpec) -> Unit,
) {
    BackHandler(onBack = onBack)
    val room = matchState.room ?: return
    val ownedWeapons = profile.ownedWeapons.ifEmpty { listOf(WeaponSpec.PULSE_PISTOL) }
    var selectedStarter by remember(profile.preferredWeapon, ownedWeapons) {
        mutableStateOf(
            if (ownedWeapons.contains(profile.preferredWeapon)) profile.preferredWeapon else ownedWeapons.first()
        )
    }
    var showStarterPicker by remember { mutableStateOf(false) }

    HoloBackdrop(accent = room.mode.badgeColor) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("lobby_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = TextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Game Room", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("Friends only · Guests are kept out", style = MaterialTheme.typography.labelSmall, color = AidEmerald)
                }
                HoloBadge(room.code, HoloCyan)
            }

            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Non-blocking fallback or room status notice
                if (!matchState.bannerMessage.isNullOrBlank()) {
                    item {
                        HoloPanel(accent = LootAmber, onClick = onClearBanner) {
                            Text(
                                text = matchState.bannerMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LootAmber,
                            )
                        }
                    }
                }

                // Mode Selection
                item {
                    HoloPanel(accent = room.mode.badgeColor) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Game Mode", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                HoloBadge("Code: ${room.code}", HoloCyan, icon = Icons.Default.VerifiedUser)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GameMode.entries.forEach { m ->
                                    val selected = m == room.mode
                                    Surface(
                                        onClick = { if (matchState.isHost) onModeChange(m) },
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                                        color = if (selected) m.badgeColor.copy(alpha = 0.22f) else Color.Transparent,
                                        border = BorderStroke(1.dp, if (selected) m.badgeColor else SlateOutline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("lobby_mode_${m.name.lowercase()}"),
                                    ) {
                                        Box(Modifier.padding(vertical = 10.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = m.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) m.badgeColor else TextSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                            Text(room.mode.subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }

                // Pre-Match Prep Step Cards
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val scannedCount = matchState.players.count { it.isScanned }
                        HoloPanel(
                            accent = if (scannedCount > 0) AidEmerald else LootAmber,
                            onClick = onOpenScanner,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_scanner_button"),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(26.dp))
                                Text("1. Scan Friends", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("$scannedCount/${matchState.players.size} scanned", style = MaterialTheme.typography.labelSmall, color = if (scannedCount > 0) AidEmerald else LootAmber)
                            }
                        }
                        HoloPanel(
                            accent = if (matchState.targets.isNotEmpty()) AidEmerald else HoloCyan,
                            onClick = onOpenTargetPlacer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_placer_button"),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.TrackChanges, contentDescription = null, tint = LootAmber, modifier = Modifier.size(26.dp))
                                Text("2. Place Targets", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("${matchState.targets.size} placed in room", style = MaterialTheme.typography.labelSmall, color = if (matchState.targets.isNotEmpty()) AidEmerald else HoloCyan)
                            }
                        }
                    }
                }

                // Starting Weapon Summary Row
                item {
                    val lvl = profile.levelOf(selectedStarter)
                    HoloPanel(
                        accent = selectedStarter.color,
                        onClick = { showStarterPicker = true },
                        modifier = Modifier.fillMaxWidth().testTag("lobby_starter_weapon_card"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                                Text("3. Starting Weapon", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    text = "${selectedStarter.label} · Lv $lvl (${selectedStarter.damageAtLevel(lvl)} DMG · ${selectedStarter.magSizeAtLevel(lvl)} mag)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = selectedStarter.color,
                                )
                            }
                            HoloBadge("${profile.points} pts", LootAmber, icon = Icons.Default.Storefront)
                        }
                    }
                }

                // Roster Header
                item {
                    Text(
                        text = "Players (${matchState.players.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                }

                items(matchState.players, key = { it.userId }) { player ->
                    val accent = if (room.mode == GameMode.TEAM_BATTLE) player.team.color else HoloCyan
                    HoloPanel(accent = accent) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(40.dp).background(accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(player.callsign.take(2), style = MaterialTheme.typography.titleLarge, color = accent)
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(player.callsign, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                    if (player.userId == room.hostUid) {
                                        HoloBadge("HOST", LootAmber)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HoloBadge(
                                        label = if (player.isScanned) "SCAN OK" else "SCAN NEEDED",
                                        color = if (player.isScanned) AidEmerald else LootAmber,
                                        icon = if (player.isScanned) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    )
                                }
                            }
                            if (room.mode == GameMode.TEAM_BATTLE) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Surface(
                                        onClick = { onSwitchTeam(player.userId, Team.BLUE) },
                                        color = if (player.team == Team.BLUE) TeamBlue.copy(alpha = 0.35f) else Color.Transparent,
                                        border = BorderStroke(1.dp, TeamBlue),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Text("BLU", style = MaterialTheme.typography.labelSmall, color = TeamBlue, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                                    }
                                    Surface(
                                        onClick = { onSwitchTeam(player.userId, Team.RED) },
                                        color = if (player.team == Team.RED) TeamRed.copy(alpha = 0.35f) else Color.Transparent,
                                        border = BorderStroke(1.dp, TeamRed),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Text("RED", style = MaterialTheme.typography.labelSmall, color = TeamRed, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Launch Bar
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (matchState.isHost) {
                    HoloPrimaryButton(
                        text = if (matchState.targets.isEmpty()) "Choose Weapon & Start" else "Start Game!",
                        icon = Icons.Default.PlayArrow,
                        accent = AidEmerald,
                        onClick = { showStarterPicker = true },
                        modifier = Modifier.fillMaxWidth().testTag("launch_match_button"),
                    )
                } else {
                    HoloSecondaryButton(
                        text = if (matchState.me?.isReady == true) "Ready — Waiting for Host" else "I'm Ready",
                        onClick = onToggleReady,
                        modifier = Modifier.fillMaxWidth().testTag("toggle_ready_button"),
                    )
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }

    if (showStarterPicker) {
        AlertDialog(
            onDismissRequest = { showStarterPicker = false },
            containerColor = SlateCard,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Choose Your Starting Weapon",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Pick a weapon to drop in with. Earn points in every match to upgrade or unlock more in the Armory.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    ownedWeapons.forEach { w ->
                        val isPicked = w == selectedStarter
                        val lvl = profile.levelOf(w)
                        Surface(
                            onClick = { selectedStarter = w },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isPicked) w.color.copy(alpha = 0.22f) else Color.Transparent,
                            border = BorderStroke(1.5.dp, if (isPicked) w.color else SlateOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("starter_pick_${w.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${w.label} · Lv $lvl",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isPicked) w.color else TextPrimary,
                                    )
                                    Text(
                                        text = "${w.damageAtLevel(lvl)} DMG · ${w.magSizeAtLevel(lvl)} mag · ${String.format("%.1fs", w.reloadMsAtLevel(lvl) / 1000f)} reload",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                    )
                                }
                                if (isPicked) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = w.color)
                                }
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            showStarterPicker = false
                            onOpenArmory()
                        },
                        modifier = Modifier.testTag("lobby_open_armory_button"),
                    ) {
                        Icon(Icons.Default.Storefront, contentDescription = null, tint = LootAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Visit Armory (${profile.points} pts)", color = LootAmber)
                    }
                }
            },
            confirmButton = {
                HoloPrimaryButton(
                    text = "Drop Into Match!",
                    icon = Icons.Default.PlayArrow,
                    accent = AidEmerald,
                    onClick = {
                        showStarterPicker = false
                        onStartMatch(selectedStarter)
                    },
                    modifier = Modifier.testTag("confirm_starter_launch_button"),
                )
            },
            dismissButton = {
                TextButton(onClick = { showStarterPicker = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }
}
