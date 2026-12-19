package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GameMode
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.HoloSecondaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TeamBlue
import com.example.ui.theme.TeamRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.HubUiState

@Composable
fun HomeHubScreen(
    uiState: HubUiState,
    matchError: String?,
    onCreateRoom: (GameMode) -> Unit,
    onJoinRoom: (String) -> Unit,
    onOpenFriends: () -> Unit,
    onClearError: () -> Unit,
) {
    val profile = uiState.profile ?: return
    var showJoinDialog by remember { mutableStateOf(false) }
    var joinCode by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Hero Command Card
                HoloPanel(
                    accent = HoloCyan,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height(190.dp)) {
                        Image(
                            painter = painterResource(R.drawable.img_hero_arena),
                            contentDescription = stringResource(R.string.cd_hero_arena),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(ObsidianVoid.copy(alpha = 0.92f), ObsidianVoid.copy(alpha = 0.35f))
                                    )
                                ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HoloBadge(
                                label = if (!uiState.isLocalMode && uiState.isSupabaseConfigured) "SUPABASE LIVE" else "LOCAL OPS",
                                color = if (!uiState.isLocalMode && uiState.isSupabaseConfigured) AidEmerald else LootAmber,
                                icon = if (!uiState.isLocalMode && uiState.isSupabaseConfigured) Icons.Default.CloudDone else Icons.Default.Shield,
                            )
                            Text(
                                text = profile.callsign,
                                style = MaterialTheme.typography.displayLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = "ID: ${profile.operatorCode} · ${uiState.friends.size} Whitelisted Friends",
                                style = MaterialTheme.typography.labelMedium,
                                color = HoloCyan,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                HoloPrimaryButton(
                                    text = "Host Match",
                                    icon = Icons.Default.Add,
                                    onClick = { onCreateRoom(GameMode.FFA) },
                                    modifier = Modifier.testTag("host_match_button"),
                                )
                                HoloSecondaryButton(
                                    text = "Join Code",
                                    icon = Icons.Default.Login,
                                    onClick = { showJoinDialog = true },
                                    modifier = Modifier.testTag("join_room_button"),
                                )
                            }
                        }
                    }
                }

                // Error feedback banner if any
                if (!matchError.isNullOrBlank()) {
                    HoloPanel(accent = TeamRed, onClick = onClearError) {
                        Text(
                            text = matchError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TeamRed,
                        )
                    }
                }

                // Live Telemetry Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatChip("WINS", "${profile.wins}", HoloCyan, Modifier.weight(1f))
                    StatChip("ELIMS", "${profile.eliminations}", TeamRed, Modifier.weight(1f))
                    StatChip("ACC", "${profile.accuracyPercent}%", LootAmber, Modifier.weight(1f))
                    StatChip("REVIVES", "${profile.revives}", AidEmerald, Modifier.weight(1f))
                }

                // Game Mode Launchers
                Text(
                    text = "SELECT MATCH PROTOCOL",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )

                GameMode.entries.forEach { mode ->
                    val modeIcon = when (mode) {
                        GameMode.FFA -> Icons.Default.TrackChanges
                        GameMode.TEAM_BATTLE -> Icons.Default.Group
                        GameMode.COOP_WAVE -> Icons.Default.Shield
                    }
                    HoloPanel(
                        accent = mode.badgeColor,
                        onClick = { onCreateRoom(mode) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mode_card_${mode.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(mode.badgeColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(modeIcon, contentDescription = null, tint = mode.badgeColor, modifier = Modifier.size(26.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label.uppercase(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                            HoloBadge(label = "LAUNCH", color = mode.badgeColor)
                        }
                    }
                }

                // Loot & Scanner Feature Preview Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HoloPanel(
                        accent = LootAmber,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column {
                            Image(
                                painter = painterResource(R.drawable.img_loot_supply),
                                contentDescription = stringResource(R.string.cd_loot_supply),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(92.dp),
                            )
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.MedicalServices, contentDescription = null, tint = AidEmerald, modifier = Modifier.size(14.dp))
                                    Text("LOOT & REVIVE", style = MaterialTheme.typography.labelLarge, color = LootAmber)
                                }
                                Text("5 weapons, power-ups & self-revive kits", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                    HoloPanel(
                        accent = HoloCyan,
                        contentPadding = PaddingValues(0.dp),
                        onClick = onOpenFriends,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column {
                            Image(
                                painter = painterResource(R.drawable.img_player_scan),
                                contentDescription = stringResource(R.string.cd_player_scan),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(92.dp),
                            )
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(14.dp))
                                    Text("SAFE SCAN", style = MaterialTheme.typography.labelLarge, color = HoloCyan)
                                }
                                Text("ML Kit ignores non-whitelisted bystanders", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            containerColor = SlateCard,
            title = { Text("JOIN PRIVATE ROOM", style = MaterialTheme.typography.titleLarge, color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Only accounts on the host's friend whitelist can join this match room.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it.uppercase().take(6) },
                        label = { Text("6-Char Room Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("join_code_input"),
                    )
                }
            },
            confirmButton = {
                HoloPrimaryButton(
                    text = "Join",
                    onClick = {
                        showJoinDialog = false
                        onJoinRoom(joinCode)
                    },
                    modifier = Modifier.testTag("confirm_join_button"),
                )
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    HoloPanel(
        accent = color,
        contentPadding = PaddingValues(vertical = 10.dp, horizontal = 8.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = value, style = MaterialTheme.typography.headlineMedium, color = color)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}
