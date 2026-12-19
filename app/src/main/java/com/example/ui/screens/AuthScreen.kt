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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.VisualTransformation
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
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Sign In, 1 = Create Account
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val fieldShape = RoundedCornerShape(14.dp)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = HoloCyan,
        unfocusedBorderColor = SlateOutline,
        focusedLabelColor = HoloCyan,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = HoloCyan,
        focusedContainerColor = SlateCard.copy(alpha = 0.8f),
        unfocusedContainerColor = SlateCard.copy(alpha = 0.55f),
    )

    HoloBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Welcoming hero header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(225.dp),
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
                                colors = listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.72f), ObsidianVoid),
                            )
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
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
                    Text(
                        text = "HoloStrike AR",
                        style = MaterialTheme.typography.displayLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Turn your living room into a friendly AR arena.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Friendly Cloud Account Card (with Nickname directly inside Create Account!)
                HoloPanel(accent = HoloCyan) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = if (selectedTab == 0) "Welcome back!" else "Create your account",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = "Save your profile, stats, and play online rooms with your added friends.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )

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
                                text = { Text("Sign In", style = MaterialTheme.typography.labelLarge) },
                            )
                            Tab(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                text = { Text("Create Account", style = MaterialTheme.typography.labelLarge) },
                            )
                        }

                        if (!uiState.isSupabaseConfigured) {
                            Surface(
                                color = LootAmber.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(
                                    text = "Cloud sync needs SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets. You can still play right away using Play Offline below!",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LootAmber,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        // Nickname input right inside the Create Account tab!
                        AnimatedVisibility(visible = selectedTab == 1) {
                            OutlinedTextField(
                                value = nickname,
                                onValueChange = { nickname = it.take(12) },
                                label = { Text("Your Nickname") },
                                placeholder = { Text("e.g. Alex, Nova, Ghost") },
                                singleLine = true,
                                shape = fieldShape,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_callsign_input"),
                            )
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email address") },
                            placeholder = { Text("you@example.com") },
                            singleLine = true,
                            shape = fieldShape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_input"),
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password (6+ characters)") },
                            singleLine = true,
                            shape = fieldShape,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showPassword) "Hide password" else "Show password",
                                        tint = TextSecondary,
                                    )
                                }
                            },
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("password_input"),
                        )

                        // Friendly Error Banner
                        AnimatedVisibility(visible = uiState.errorMessage != null) {
                            Surface(
                                color = TeamRed.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = TeamRed, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = uiState.errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TeamRed,
                                    )
                                }
                            }
                        }

                        // Friendly Success / Email Confirmation Banner
                        AnimatedVisibility(visible = uiState.statusMessage != null && uiState.errorMessage == null) {
                            Surface(
                                color = AidEmerald.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AidEmerald, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = uiState.statusMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AidEmerald,
                                    )
                                }
                            }
                        }

                        if (selectedTab == 0) {
                            HoloPrimaryButton(
                                text = "Sign In",
                                accent = HoloCyan,
                                isLoading = uiState.isBusy,
                                onClick = { onSignInCloud(email, password) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("supabase_signin_button"),
                            )
                        } else {
                            HoloPrimaryButton(
                                text = "Create Account",
                                accent = HoloCyan,
                                isLoading = uiState.isBusy,
                                onClick = { onSignUpCloud(email, password, nickname) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("supabase_signup_button"),
                            )
                        }
                    }
                }

                // Instant Play Offline Option
                HoloPanel(accent = AidEmerald) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Just want to try it?",
                            style = MaterialTheme.typography.titleLarge,
                            color = AidEmerald,
                        )
                        Text(
                            text = "Jump straight into your living room with no account needed. Everything saves safely on this phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                        OutlinedTextField(
                            value = nickname,
                            onValueChange = { nickname = it.take(12) },
                            label = { Text("Nickname (optional)") },
                            placeholder = { Text("Spectre") },
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("callsign_input"),
                        )
                        HoloSecondaryButton(
                            text = "Play Right Away (Offline)",
                            icon = Icons.Default.PlayArrow,
                            accent = AidEmerald,
                            enabled = !uiState.isBusy,
                            onClick = { onStartLocalMode(nickname.ifBlank { "SPECTRE" }) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("deploy_local_button"),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
