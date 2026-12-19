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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ar.QrBadgeGenerator
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TeamRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.HubUiState

@Composable
fun FriendsScreen(
    uiState: HubUiState,
    onAddFriend: (String, String?) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onAcceptRequest: (String) -> Unit,
    onDeclineRequest: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val profile = uiState.profile ?: return
    var friendCode by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    val qrBitmap = remember(profile.operatorCode) {
        QrBadgeGenerator.generate("HOLOSTRIKE:${profile.operatorCode}:${profile.callsign}", 320)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = HoloCyan,
        unfocusedBorderColor = SlateOutline,
        focusedLabelColor = HoloCyan,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedContainerColor = SlateCard.copy(alpha = 0.65f),
        unfocusedContainerColor = SlateCard.copy(alpha = 0.45f),
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Your Friends", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Text("Only added friends can join your rooms and play", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.testTag("refresh_friends_button")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh friends", tint = HoloCyan)
                    }
                }

                // My Operator QR Badge Card
                HoloPanel(accent = HoloCyan) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.cd_qr_code),
                                modifier = Modifier.size(92.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            HoloBadge("Your Friend Code", HoloCyan, icon = Icons.Default.VerifiedUser)
                            Text(profile.callsign, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(profile.operatorCode, style = MaterialTheme.typography.headlineMedium, color = HoloCyan)
                            Text("Share this code or QR with friends", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                }

                // Add Friend Form
                HoloPanel(accent = AidEmerald) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Add a Friend", style = MaterialTheme.typography.titleLarge, color = AidEmerald)
                        OutlinedTextField(
                            value = friendCode,
                            onValueChange = { friendCode = it.uppercase().take(10) },
                            label = { Text("Friend Code (e.g. HS-8K2P4)") },
                            singleLine = true,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("friend_code_input"),
                        )
                        if (uiState.isLocalMode || !uiState.isSupabaseConfigured) {
                            OutlinedTextField(
                                value = nickname,
                                onValueChange = { nickname = it.take(12) },
                                label = { Text("Friend's Nickname") },
                                singleLine = true,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth().testTag("friend_name_input"),
                            )
                        }
                        HoloPrimaryButton(
                            text = if (uiState.isLocalMode || !uiState.isSupabaseConfigured) "Add Friend" else "Send Friend Invite",
                            icon = Icons.Default.PersonAdd,
                            accent = AidEmerald,
                            isLoading = uiState.isBusy,
                            onClick = {
                                onAddFriend(friendCode, nickname.ifBlank { null })
                                friendCode = ""
                                nickname = ""
                            },
                            modifier = Modifier.fillMaxWidth().testTag("add_friend_button"),
                        )
                        if (!uiState.statusMessage.isNullOrBlank()) {
                            Text(uiState.statusMessage, style = MaterialTheme.typography.bodyMedium, color = AidEmerald)
                        }
                        if (!uiState.errorMessage.isNullOrBlank()) {
                            Text(uiState.errorMessage, style = MaterialTheme.typography.bodyMedium, color = TeamRed)
                        }
                    }
                }

                // Incoming requests (Supabase Cloud)
                if (uiState.incomingRequests.isNotEmpty()) {
                    Text("Pending Invites", style = MaterialTheme.typography.titleLarge, color = LootAmber)
                    uiState.incomingRequests.forEach { req ->
                        HoloPanel(accent = LootAmber) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(req.fromCallsign, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                    Text("Wants to join your games", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                IconButton(onClick = { onAcceptRequest(req.id) }) {
                                    Icon(Icons.Default.Check, contentDescription = "Accept", tint = AidEmerald)
                                }
                                IconButton(onClick = { onDeclineRequest(req.id) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Decline", tint = TeamRed)
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Added Friends (${uiState.friends.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            }
        }

        if (uiState.friends.isEmpty()) {
            item {
                HoloPanel(
                    accent = SlateOutline,
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(32.dp))
                        Text("No friends added yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            "Add a friend's code above so they can join your living-room matches and get recognized by the camera.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }
        } else {
            items(uiState.friends, key = { it.userId }) { friend ->
                HoloPanel(
                    accent = HoloCyan,
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(42.dp).background(HoloCyan.copy(alpha = 0.16f), androidx.compose.foundation.shape.CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(friend.callsign.take(2), style = MaterialTheme.typography.titleLarge, color = HoloCyan)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(friend.callsign, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text("Code: ${friend.operatorCode} · Ready to play", style = MaterialTheme.typography.labelSmall, color = AidEmerald)
                        }
                        IconButton(onClick = { onRemoveFriend(friend.userId) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove friend", tint = TeamRed)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
