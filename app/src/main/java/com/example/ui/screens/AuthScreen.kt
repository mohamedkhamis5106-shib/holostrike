package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBackdrop
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.HoloSecondaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TeamRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.HubUiState

@Composable
fun AuthScreen(
    uiState: HubUiState,
    onSignInCloud: (String, String) -> Unit,
    onSignUpCloud: (String, String, String) -> Unit,
    onStartLocalMode: (String) -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Sign In, 1 = Register
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var callsign by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = HoloCyan,
        unfocusedBorderColor = SlateOutline,
        focusedLabelColor = HoloCyan,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = HoloCyan,
        focusedContainerColor = SlateCard.copy(alpha = 0.7f),
        unfocusedContainerColor = SlateCard.copy(alpha = 0.45f),
    )

    HoloBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Cinematic hero artwork banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_arena),
                    contentDescription = stringResource(R.string.cd_hero_arena),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.75f), ObsidianVoid),
                            )
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    HoloBadge(
                        label = if (uiState.isSupabaseConfigured) {
                            stringResource(R.string.cloud_status_connected)
                        } else {
                            stringResource(R.string.cloud_status_pending)
                        },
                        color = if (uiState.isSupabaseConfigured) AidEmerald else LootAmber,
                        icon = if (uiState.isSupabaseConfigured) Icons.Default.CloudDone else Icons.Default.CloudOff,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "HOLOSTRIKE AR",
                        style = MaterialTheme.typography.displayLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Living-room AR shooter · Whitelist verified · Loot & Revive",
                        style = MaterialTheme.typography.bodyMedium,
                        color = HoloCyan.copy(alpha = 0.9f),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Quick Local Play card so users can test AR immediately even before adding Supabase keys
                HoloPanel(accent = AidEmerald) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = AidEmerald, modifier = Modifier.size(18.dp))
                            Text(
                                text = "INSTANT AR OPERATOR ACCESS",
                                style = MaterialTheme.typography.titleLarge,
                                color = AidEmerald,
                            )
                        }
                        Text(
                            text = "Jump straight into living-room camera target placement, ML Kit player scanning, loot drops, and self-revive combat. Data saves locally via Room.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                        OutlinedTextField(
                            value = callsign,
                            onValueChange = { callsign = it.take(12) },
                            label = { Text("Operator Callsign") },
                            placeholder = { Text("SPECTRE") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("callsign_input"),
                        )
                        HoloPrimaryButton(
                            text = "Deploy Local Operator",
                            icon = Icons.Default.PlayArrow,
                            accent = AidEmerald,
                            isLoading = uiState.isBusy,
                            onClick = { onStartLocalMode(callsign.ifBlank { "SPECTRE" }) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("deploy_local_button"),
                        )
                    }
                }

                // Supabase Cloud Auth Panel
                HoloPanel(accent = HoloCyan) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = HoloCyan, modifier = Modifier.size(18.dp))
                            Text(
                                text = "SUPABASE CLOUD SYNC",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                            )
                        }

                        TabRow(
                            selectedTabIndex = selectedTab,
                            containerColor = Color.Transparent,
                            contentColor = HoloCyan,
                            indicator = { tabPositions ->
                                SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                    color = HoloCyan,
                                )
                            },
                        ) {
                            Tab(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                text = { Text("SIGN IN", style = MaterialTheme.typography.labelLarge) },
                            )
                            Tab(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                text = { Text("REGISTER", style = MaterialTheme.typography.labelLarge) },
                            )
                        }

                        if (!uiState.isSupabaseConfigured) {
                            Text(
                                text = "Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets (and run supabase/schema.sql) to enable cloud multiplayer sync.",
                                style = MaterialTheme.typography.labelMedium,
                                color = LootAmber,
                            )
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_input"),
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password (6+ chars)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("password_input"),
                        )

                        AnimatedVisibility(visible = uiState.errorMessage != null) {
                            Text(
                                text = uiState.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TeamRed,
                            )
                        }

                        if (selectedTab == 0) {
                            HoloSecondaryButton(
                                text = "Sign In With Supabase",
                                accent = HoloCyan,
                                enabled = !uiState.isBusy,
                                onClick = { onSignInCloud(email, password) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("supabase_signin_button"),
                            )
                        } else {
                            HoloSecondaryButton(
                                text = "Create Cloud Account",
                                accent = HoloCyan,
                                enabled = !uiState.isBusy,
                                onClick = { onSignUpCloud(email, password, callsign.ifBlank { "VANGUARD" }) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("supabase_signup_button"),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
