package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBackdrop
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.HoloSecondaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.TeamRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MatchHudState

@Composable
fun AfterActionScreen(
    matchState: MatchHudState,
    onRecordStatsOnce: () -> Unit,
    onRematch: () -> Unit,
    onOpenArmory: () -> Unit,
    onReturnHome: () -> Unit,
) {
    BackHandler(onBack = onReturnHome)
    LaunchedEffect(matchState.matchSummaryRecorded) {
        if (!matchState.matchSummaryRecorded) {
            onRecordStatsOnce()
        }
    }

    val bannerColor = if (matchState.didWin) AidEmerald else LootAmber
    val sorted = matchState.players.sortedByDescending { it.score }
    val me = matchState.me
    val acc = if (matchState.shotsFired == 0) 0 else ((matchState.shotsHit.toFloat() / matchState.shotsFired) * 100f).toInt()

    HoloBackdrop(accent = bannerColor) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HoloPanel(
                accent = bannerColor,
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = bannerColor)
                    Text(
                        text = if (matchState.didWin) "You Won!" else "Great Match!",
                        style = MaterialTheme.typography.displayLarge,
                        color = bannerColor,
                    )
                    Text(
                        text = "${matchState.room?.mode?.label ?: "Match"} · Summary",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            }

            // Points Earned Reward Card
            HoloPanel(
                accent = LootAmber,
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "+${matchState.pointsEarned} Points Earned!",
                            style = MaterialTheme.typography.headlineMedium,
                            color = LootAmber,
                        )
                        Text(
                            text = "Upgrade your weapon or unlock a new blaster",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    HoloSecondaryButton(
                        text = "Armory",
                        icon = Icons.Default.Storefront,
                        accent = LootAmber,
                        onClick = onOpenArmory,
                        modifier = Modifier.testTag("after_action_armory_button"),
                    )
                }
            }

            // Personal Telemetry Summary
            HoloPanel(
                accent = HoloCyan,
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SummaryMetric("Score", "${me?.score ?: 0}", HoloCyan)
                    SummaryMetric("Targets", "${me?.targetHits ?: 0}", LootAmber)
                    SummaryMetric("Accuracy", "$acc%", AidEmerald)
                    SummaryMetric("Ignored", "${matchState.strangersBlocked}", TeamRed)
                }
            }

            LazyColumn(
                modifier = Modifier.widthIn(max = 600.dp).weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(sorted, key = { _, p -> p.userId }) { idx, p ->
                    HoloPanel(accent = if (idx == 0) LootAmber else HoloCyan) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                HoloBadge("#${idx + 1}", if (idx == 0) LootAmber else HoloCyan)
                                Column {
                                    Text(p.callsign, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                    Text("${p.kills} elim · ${p.targetHits} targets · ${p.revives} revives", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                            Text("${p.score}", style = MaterialTheme.typography.headlineMedium, color = HoloCyan)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HoloPrimaryButton(
                    text = "Rematch",
                    icon = Icons.Default.Replay,
                    accent = AidEmerald,
                    onClick = onRematch,
                    modifier = Modifier.weight(1f).testTag("rematch_button"),
                )
                HoloSecondaryButton(
                    text = "Home",
                    icon = Icons.Default.Home,
                    onClick = onReturnHome,
                    modifier = Modifier.weight(1f).testTag("return_home_button"),
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
