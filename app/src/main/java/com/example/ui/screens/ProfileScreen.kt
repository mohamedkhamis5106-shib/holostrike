package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ArenaPreset
import com.example.data.model.WeaponSpec
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.HoloSecondaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TeamBlue
import com.example.ui.theme.TeamRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.HubUiState

private val EmblemColors = listOf("#00E5FF", "#FF3B5C", "#2F80FF", "#FFB020", "#00E676")

@Composable
fun ProfileScreen(
    uiState: HubUiState,
    showArenasFocus: Boolean = false,
    onSaveProfile: (String, String, WeaponSpec) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onDeleteArena: (String) -> Unit,
    onLaunchArena: (ArenaPreset) -> Unit,
    onSignOut: () -> Unit,
) {
    val profile = uiState.profile ?: return
    var callsign by remember(profile.id, profile.callsign) { mutableStateOf(profile.callsign) }
    var colorHex by remember(profile.id, profile.emblemColorHex) { mutableStateOf(profile.emblemColorHex) }
    var selectedWeapon by remember(profile.id, profile.preferredWeapon) { mutableStateOf(profile.preferredWeapon) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (showArenasFocus) "Saved Room Layouts" else "Your Profile",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )

                if (showArenasFocus) {
                    if (uiState.arenas.isEmpty()) {
                        HoloPanel(accent = SlateOutline, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.TrackChanges, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(34.dp))
                                Text("No saved room layouts yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "Host a match, open Target Placer to pin virtual targets around your sofa, table, and walls, then save the preset here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                    } else {
                        uiState.arenas.forEach { preset ->
                            HoloPanel(accent = HoloCyan, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(preset.name.uppercase(), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                        Text("${preset.targets.size} furniture-anchored targets", style = MaterialTheme.typography.labelSmall, color = HoloCyan)
                                    }
                                    HoloSecondaryButton(text = "Load", onClick = { onLaunchArena(preset) })
                                    IconButton(onClick = { onDeleteArena(preset.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete arena", tint = TeamRed)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("LIFETIME COMBAT STATS", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                }

                // Combat Stats Grid
                HoloPanel(accent = HoloCyan) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatCell("Games", "${profile.matchesPlayed}", TextPrimary)
                            StatCell("Wins", "${profile.wins}", HoloCyan)
                            StatCell("Tags", "${profile.eliminations}", TeamRed)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatCell("Targets", "${profile.targetsHit}", LootAmber)
                            StatCell("Revives", "${profile.revives}", AidEmerald)
                            StatCell("Ignored", "${profile.strangerShotsBlocked}", TeamBlue)
                        }
                    }
                }

                if (!showArenasFocus) {
                    // Edit Operator Identity
                    HoloPanel(accent = Color(android.graphics.Color.parseColor(colorHex))) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Edit Profile", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            OutlinedTextField(
                                value = callsign,
                                onValueChange = { callsign = it.uppercase().take(12) },
                                label = { Text("Nickname") },
                                singleLine = true,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("profile_callsign_input"),
                            )
                            Text("Accent Color", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                EmblemColors.forEach { hex ->
                                    val c = Color(android.graphics.Color.parseColor(hex))
                                    val selected = hex == colorHex
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .clickable { colorHex = hex },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Box(
                                                Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                            )
                                        }
                                    }
                                }
                            }
                            Text("DEFAULT LOADOUT WEAPON", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(WeaponSpec.entries) { w ->
                                    val isSel = w == selectedWeapon
                                    Surface(
                                        onClick = { selectedWeapon = w },
                                        color = if (isSel) w.color.copy(alpha = 0.22f) else Color.Transparent,
                                        border = BorderStroke(1.dp, if (isSel) w.color else SlateOutline),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                            Text(w.label.uppercase(), style = MaterialTheme.typography.labelLarge, color = if (isSel) w.color else TextPrimary)
                                            Text("DMG ${w.damage} · MAG ${w.magSize}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        }
                                    }
                                }
                            }
                            HoloPrimaryButton(
                                text = "Save Profile",
                                icon = Icons.Default.Save,
                                isLoading = uiState.isBusy,
                                onClick = { onSaveProfile(callsign, colorHex, selectedWeapon) },
                                modifier = Modifier.fillMaxWidth().testTag("save_profile_button"),
                            )
                            if (!uiState.statusMessage.isNullOrBlank()) {
                                Text(uiState.statusMessage, style = MaterialTheme.typography.bodyMedium, color = AidEmerald)
                            }
                        }
                    }

                    // Audio / Haptics Settings
                    HoloPanel(accent = SlateOutline) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Sound & Vibration", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Sound Effects", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                                Switch(
                                    checked = uiState.soundEnabled,
                                    onCheckedChange = onToggleSound,
                                    colors = SwitchDefaults.colors(checkedTrackColor = HoloCyan),
                                )
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Haptic Feedback", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                                Switch(
                                    checked = uiState.hapticsEnabled,
                                    onCheckedChange = onToggleHaptics,
                                    colors = SwitchDefaults.colors(checkedTrackColor = HoloCyan),
                                )
                            }
                        }
                    }

                    HoloSecondaryButton(
                        text = "Sign Out",
                        icon = Icons.AutoMirrored.Filled.Logout,
                        accent = TeamRed,
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth().testTag("signout_button"),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
