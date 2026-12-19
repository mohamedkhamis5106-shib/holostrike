package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.WeaponSpec
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.HoloSecondaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TeamRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.HubUiState

@Composable
fun ArmoryScreen(
    uiState: HubUiState,
    onBuyWeapon: (WeaponSpec) -> Unit,
    onUpgradeWeapon: (WeaponSpec) -> Unit,
    onEquipWeapon: (WeaponSpec) -> Unit,
    onClearMessages: () -> Unit,
) {
    val profile = uiState.profile ?: return
    val unlockedCount = WeaponSpec.entries.count { profile.owns(it) }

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
                // Header & Spendable Points Balance Card
                HoloPanel(accent = LootAmber, cornerRadius = 22.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                            HoloBadge(
                                label = "$unlockedCount / ${WeaponSpec.entries.size} Unlocked",
                                color = HoloCyan,
                                icon = Icons.Default.AutoAwesome,
                            )
                            Text(
                                text = "Armory",
                                style = MaterialTheme.typography.displayLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Spend match points to buy new blasters or upgrade damage, ammo, and reload speed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                        Spacer(Modifier.size(12.dp))
                        HoloPanel(
                            accent = LootAmber,
                            cornerRadius = 18.dp,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${profile.points}",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = LootAmber,
                                )
                                Text(
                                    text = "POINTS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }

                // Feedback banners
                if (!uiState.statusMessage.isNullOrBlank()) {
                    HoloPanel(accent = AidEmerald, onClick = onClearMessages) {
                        Text(uiState.statusMessage, style = MaterialTheme.typography.bodyMedium, color = AidEmerald)
                    }
                }
                if (!uiState.errorMessage.isNullOrBlank()) {
                    HoloPanel(accent = TeamRed, onClick = onClearMessages) {
                        Text(uiState.errorMessage, style = MaterialTheme.typography.bodyMedium, color = TeamRed)
                    }
                }
            }
        }

        items(WeaponSpec.entries, key = { it.name }) { weapon ->
            val owned = profile.owns(weapon)
            val isEquipped = profile.preferredWeapon == weapon
            val level = profile.levelOf(weapon)
            val isMax = level >= weapon.maxLevel
            val upgradeCost = weapon.upgradeCostFor(level)

            val curDmg = weapon.damageAtLevel(level)
            val nextDmg = weapon.damageAtLevel((level + 1).coerceAtMost(weapon.maxLevel))
            val curMag = weapon.magSizeAtLevel(level)
            val nextMag = weapon.magSizeAtLevel((level + 1).coerceAtMost(weapon.maxLevel))
            val curReloadSec = weapon.reloadMsAtLevel(level) / 1000f
            val nextReloadSec = weapon.reloadMsAtLevel((level + 1).coerceAtMost(weapon.maxLevel)) / 1000f

            Box(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                HoloPanel(
                    accent = if (isEquipped) AidEmerald else if (owned) weapon.color else LootAmber,
                    cornerRadius = 20.dp,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Top Row: Name + Badges
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = weapon.label,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = if (owned) TextPrimary else TextSecondary,
                                    )
                                    HoloBadge(weapon.tag, weapon.color)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (owned) {
                                        HoloBadge(
                                            label = "Lv $level / ${weapon.maxLevel}",
                                            color = if (isMax) AidEmerald else HoloCyan,
                                            icon = if (isMax) Icons.Default.WorkspacePremium else Icons.Default.Upgrade,
                                        )
                                        if (isEquipped) {
                                            HoloBadge("Starter", AidEmerald, icon = Icons.Default.CheckCircle)
                                        }
                                    } else {
                                        HoloBadge("Locked · ${weapon.buyCost} pts", LootAmber, icon = Icons.Default.Lock)
                                    }
                                }
                            }
                        }

                        // Stat Bars
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            WeaponStatBar(
                                label = "Damage",
                                valueLabel = if (owned && !isMax) "$curDmg → $nextDmg" else "$curDmg",
                                fraction = (curDmg / 140f).coerceIn(0.08f, 1f),
                                color = weapon.color,
                                boostHint = owned && !isMax,
                            )
                            WeaponStatBar(
                                label = "Mag Size",
                                valueLabel = if (owned && !isMax) "$curMag → $nextMag" else "$curMag",
                                fraction = (curMag / 48f).coerceIn(0.08f, 1f),
                                color = HoloCyan,
                                boostHint = owned && !isMax,
                            )
                            WeaponStatBar(
                                label = "Reload",
                                valueLabel = if (owned && !isMax) {
                                    String.format("%.2fs → %.2fs", curReloadSec, nextReloadSec)
                                } else {
                                    String.format("%.2fs", curReloadSec)
                                },
                                fraction = (1f - ((curReloadSec - 0.5f) / 1.8f)).coerceIn(0.12f, 1f),
                                color = AidEmerald,
                                boostHint = owned && !isMax,
                            )
                        }

                        Spacer(Modifier.height(2.dp))

                        // Action Buttons
                        if (!owned) {
                            val canAfford = profile.points >= weapon.buyCost
                            HoloPrimaryButton(
                                text = if (canAfford) "Buy · ${weapon.buyCost} pts" else "Need ${weapon.buyCost - profile.points} more pts",
                                icon = if (canAfford) Icons.Default.ShoppingBag else Icons.Default.Lock,
                                accent = if (canAfford) LootAmber else TeamRed,
                                enabled = canAfford,
                                onClick = { onBuyWeapon(weapon) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("buy_weapon_${weapon.name.lowercase()}"),
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (isMax) {
                                    HoloSecondaryButton(
                                        text = "Max Level",
                                        icon = Icons.Default.WorkspacePremium,
                                        accent = AidEmerald,
                                        onClick = {},
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    val canUpgrade = profile.points >= upgradeCost
                                    HoloPrimaryButton(
                                        text = if (canUpgrade) "Upgrade · $upgradeCost" else "Need ${upgradeCost - profile.points} pts",
                                        icon = Icons.Default.Upgrade,
                                        accent = if (canUpgrade) LootAmber else TeamRed,
                                        enabled = canUpgrade,
                                        onClick = { onUpgradeWeapon(weapon) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("upgrade_weapon_${weapon.name.lowercase()}"),
                                    )
                                }
                                if (isEquipped) {
                                    HoloSecondaryButton(
                                        text = "Equipped",
                                        icon = Icons.Default.CheckCircle,
                                        accent = AidEmerald,
                                        onClick = {},
                                        modifier = Modifier.weight(0.85f),
                                    )
                                } else {
                                    HoloSecondaryButton(
                                        text = "Set Starter",
                                        onClick = { onEquipWeapon(weapon) },
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .testTag("equip_weapon_${weapon.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeaponStatBar(
    label: String,
    valueLabel: String,
    fraction: Float,
    color: Color,
    boostHint: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (boostHint) AidEmerald else TextPrimary,
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            color = color,
            trackColor = ObsidianVoid,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(ObsidianVoid),
        )
    }
}
