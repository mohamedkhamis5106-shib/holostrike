package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.GameMode
import com.example.ui.screens.AfterActionScreen
import com.example.ui.screens.ArMatchScreen
import com.example.ui.screens.ArScannerScreen
import com.example.ui.screens.ArTargetPlacerScreen
import com.example.ui.screens.ArmoryScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.HomeHubScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.HoloBackdrop
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloStrikeTheme
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.ArMatchViewModel
import com.example.viewmodel.AuthAndHubViewModel

private enum class HubTab(val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Icons.Default.Home),
    ARMORY(R.string.nav_armory, Icons.Default.Storefront),
    ARENAS(R.string.nav_arena, Icons.Default.TrackChanges),
    FRIENDS(R.string.nav_friends, Icons.Default.Group),
    PROFILE(R.string.nav_profile, Icons.Default.Person),
}

private enum class ActiveScreen {
    HUB,
    LOBBY,
    SCANNER,
    PLACER,
    MATCH,
    AFTER_ACTION,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HoloStrikeTheme {
                HoloStrikeApp()
            }
        }
    }
}

@Composable
private fun HoloStrikeApp() {
    val hubVm: AuthAndHubViewModel = viewModel()
    val matchVm: ArMatchViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ArMatchViewModel(hubVm.repository) }
        }
    )

    val hubState by hubVm.state.collectAsStateWithLifecycle()
    val matchState by matchVm.state.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(HubTab.HOME) }
    var screen by remember { mutableStateOf(ActiveScreen.HUB) }

    if (hubState.isBooting) {
        HoloBackdrop {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = HoloCyan)
            }
        }
        return
    }

    val profile = hubState.profile
    if (profile == null) {
        AuthScreen(
            uiState = hubState,
            onSignInCloud = hubVm::signInCloud,
            onSignUpCloud = hubVm::signUpCloud,
            onStartLocalMode = hubVm::startLocalMode,
        )
        return
    }

    when (screen) {
        ActiveScreen.LOBBY -> LobbyScreen(
            matchState = matchState,
            profile = profile,
            onBack = {
                matchVm.leaveRoom()
                screen = ActiveScreen.HUB
            },
            onModeChange = matchVm::updateRoomMode,
            onSwitchTeam = matchVm::switchTeam,
            onToggleReady = matchVm::toggleReady,
            onOpenScanner = {
                matchVm.clearBanner()
                screen = ActiveScreen.SCANNER
            },
            onOpenTargetPlacer = {
                matchVm.clearBanner()
                screen = ActiveScreen.PLACER
            },
            onOpenArmory = {
                currentTab = HubTab.ARMORY
                screen = ActiveScreen.HUB
            },
            onClearBanner = matchVm::clearBanner,
            onStartMatch = { starter ->
                matchVm.startMatch(
                    starterWeapon = starter,
                    ownedWeapons = profile.ownedWeapons,
                    weaponLevels = profile.weaponLevels,
                )
                screen = ActiveScreen.MATCH
            },
        )

        ActiveScreen.SCANNER -> ArScannerScreen(
            matchState = matchState,
            onDetections = matchVm::updateDetections,
            onQrScanned = matchVm::onQrScanned,
            onEnrollPlayer = matchVm::enrollPlayerSignature,
            onBack = { screen = ActiveScreen.LOBBY },
        )

        ActiveScreen.PLACER -> ArTargetPlacerScreen(
            matchState = matchState,
            onSelectTargetType = matchVm::selectTargetType,
            onSelectFurniture = matchVm::selectFurnitureTag,
            onPlaceTarget = { yaw, pitch -> matchVm.placeTargetAtAim(yaw, pitch) },
            onRemoveTarget = matchVm::removeTarget,
            onSavePreset = { name ->
                matchVm.buildPresetFromCurrent(name)?.let { hubVm.saveArena(it) }
            },
            onBack = { screen = ActiveScreen.LOBBY },
        )

        ActiveScreen.MATCH -> ArMatchScreen(
            matchState = matchState,
            soundEnabled = hubState.soundEnabled,
            hapticsEnabled = hubState.hapticsEnabled,
            onDetections = matchVm::updateDetections,
            onFire = { yaw, pitch, fb ->
                matchVm.fireTrigger(yaw, pitch, fb, hubState.soundEnabled, hubState.hapticsEnabled)
            },
            onReload = { fb -> matchVm.reloadWeapon(fb, hubState.soundEnabled) },
            onSwitchWeapon = matchVm::switchWeapon,
            onClaimLoot = { id, fb ->
                matchVm.claimLootDrop(id, fb, hubState.soundEnabled, hubState.hapticsEnabled)
            },
            onUseAidKit = { fb ->
                matchVm.useAidKit(fb, hubState.soundEnabled, hubState.hapticsEnabled)
            },
            onFinishMatch = {
                matchVm.finishMatch()
                screen = ActiveScreen.AFTER_ACTION
            },
        )

        ActiveScreen.AFTER_ACTION -> AfterActionScreen(
            matchState = matchState,
            onRecordStatsOnce = {
                val me = matchState.me
                hubVm.applyMatchStats(
                    won = matchState.didWin,
                    kills = me?.kills ?: 0,
                    targetsHit = me?.targetHits ?: 0,
                    revives = me?.revives ?: 0,
                    shotsFired = matchState.shotsFired,
                    shotsHit = matchState.shotsHit,
                    strangersBlocked = matchState.strangersBlocked,
                    pointsEarned = matchState.pointsEarned,
                )
                matchVm.markSummaryRecorded()
            },
            onRematch = {
                matchVm.startMatch(
                    starterWeapon = profile.preferredWeapon,
                    ownedWeapons = profile.ownedWeapons,
                    weaponLevels = profile.weaponLevels,
                )
                screen = ActiveScreen.MATCH
            },
            onOpenArmory = {
                matchVm.leaveRoom()
                currentTab = HubTab.ARMORY
                screen = ActiveScreen.HUB
            },
            onReturnHome = {
                matchVm.leaveRoom()
                screen = ActiveScreen.HUB
            },
        )

        ActiveScreen.HUB -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            val hubContent: @Composable (Modifier) -> Unit = { mod ->
                Box(mod.fillMaxSize()) {
                    when (currentTab) {
                        HubTab.HOME -> HomeHubScreen(
                            uiState = hubState,
                            matchError = matchState.errorMessage,
                            onCreateRoom = { mode ->
                                matchVm.createRoom(profile, mode, hubState.friends) {
                                    screen = ActiveScreen.LOBBY
                                }
                            },
                            onJoinRoom = { code ->
                                matchVm.joinRoomByCode(profile, code) {
                                    screen = ActiveScreen.LOBBY
                                }
                            },
                            onOpenFriends = { currentTab = HubTab.FRIENDS },
                            onOpenArmory = { currentTab = HubTab.ARMORY },
                            onClearError = matchVm::clearBanner,
                        )
                        HubTab.ARMORY -> ArmoryScreen(
                            uiState = hubState,
                            onBuyWeapon = hubVm::buyWeapon,
                            onUpgradeWeapon = hubVm::upgradeWeapon,
                            onEquipWeapon = hubVm::equipWeapon,
                            onClearMessages = hubVm::clearMessages,
                        )
                        HubTab.ARENAS -> ProfileScreen(
                            uiState = hubState,
                            showArenasFocus = true,
                            onSaveProfile = hubVm::updateProfile,
                            onToggleSound = hubVm::toggleSound,
                            onToggleHaptics = hubVm::toggleHaptics,
                            onDeleteArena = hubVm::deleteArena,
                            onLaunchArena = { preset ->
                                matchVm.createRoom(profile, GameMode.COOP_WAVE, hubState.friends) {
                                    matchVm.loadArenaPreset(preset)
                                    screen = ActiveScreen.LOBBY
                                }
                            },
                            onSignOut = hubVm::signOut,
                        )
                        HubTab.FRIENDS -> FriendsScreen(
                            uiState = hubState,
                            onAddFriend = hubVm::addFriend,
                            onRemoveFriend = hubVm::removeFriend,
                            onAcceptRequest = hubVm::acceptRequest,
                            onDeclineRequest = hubVm::declineRequest,
                            onRefresh = { hubVm.refreshSocialAndArenas() },
                        )
                        HubTab.PROFILE -> ProfileScreen(
                            uiState = hubState,
                            showArenasFocus = false,
                            onSaveProfile = hubVm::updateProfile,
                            onToggleSound = hubVm::toggleSound,
                            onToggleHaptics = hubVm::toggleHaptics,
                            onDeleteArena = hubVm::deleteArena,
                            onLaunchArena = { preset ->
                                matchVm.createRoom(profile, GameMode.COOP_WAVE, hubState.friends) {
                                    matchVm.loadArenaPreset(preset)
                                    screen = ActiveScreen.LOBBY
                                }
                            },
                            onSignOut = hubVm::signOut,
                        )
                    }
                }
            }

            if (useRail) {
                HoloBackdrop {
                    Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                        NavigationRail(containerColor = ObsidianSurface) {
                            HubTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = ObsidianVoid,
                                        selectedTextColor = HoloCyan,
                                        indicatorColor = HoloCyan,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary,
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                )
                            }
                        }
                        hubContent(Modifier.weight(1f))
                    }
                }
            } else {
                HoloBackdrop {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            NavigationBar(
                                containerColor = ObsidianSurface,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                            ) {
                                HubTab.entries.forEach { tab ->
                                    NavigationBarItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = ObsidianVoid,
                                            selectedTextColor = HoloCyan,
                                            indicatorColor = HoloCyan,
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary,
                                        ),
                                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                    )
                                }
                            }
                        },
                    ) { innerPadding ->
                        hubContent(Modifier.padding(innerPadding))
                    }
                }
            }
        }
    }
}
