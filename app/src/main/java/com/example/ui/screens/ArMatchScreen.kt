package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ar.SpatialSensorEngine
import com.example.ar.TacticalFeedback
import com.example.ar.VisualRecognitionAnalyzer
import com.example.data.model.DetectedPersonOverlay
import com.example.data.model.GameMode
import com.example.data.model.PlayerState
import com.example.data.model.WeaponSpec
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateGlassStrong
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.StrangerSlate
import com.example.ui.theme.TeamBlue
import com.example.ui.theme.TeamRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MatchHudState
import kotlin.math.hypot

@Composable
fun ArMatchScreen(
    matchState: MatchHudState,
    soundEnabled: Boolean,
    hapticsEnabled: Boolean,
    onDetections: (List<DetectedPersonOverlay>) -> Unit,
    onFire: (Float, Float, TacticalFeedback) -> Unit,
    onReload: (TacticalFeedback) -> Unit,
    onSwitchWeapon: (WeaponSpec) -> Unit,
    onClaimLoot: (String, TacticalFeedback) -> Unit,
    onUseAidKit: (TacticalFeedback) -> Unit,
    onFinishMatch: () -> Unit,
) {
    BackHandler(onBack = onFinishMatch)
    val context = LocalContext.current
    val sensorEngine = remember { SpatialSensorEngine(context) }
    val orientation by sensorEngine.state.collectAsStateWithLifecycle()
    val feedback = remember { TacticalFeedback(context) }

    val latestPlayers by rememberUpdatedState(matchState.players)
    val latestMyUid by rememberUpdatedState(matchState.myUid)

    val analyzer = remember {
        VisualRecognitionAnalyzer(
            enrolledPlayersProvider = { latestPlayers },
            currentUserIdProvider = { latestMyUid },
            scanQrEnabledProvider = { false },
            onDetections = onDetections,
            onQrCodeScanned = {},
        )
    }

    DisposableEffect(Unit) {
        sensorEngine.start()
        onDispose {
            sensorEngine.stop()
            analyzer.release()
            feedback.release()
        }
    }

    val room = matchState.room ?: return
    val me = matchState.me
    val now = System.currentTimeMillis()
    val showHitmarker = now - matchState.hitmarkerMillis < 260L
    val showBlocked = now - matchState.blockedFlashMillis < 380L
    val showMuzzle = now - matchState.muzzleFlashMillis < 120L

    val inf = rememberInfiniteTransition(label = "lootPulse")
    val pulse by inf.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse",
    )

    // Find any loot drop currently near the center crosshair
    val aimedLoot = matchState.activeLoot
        .map { d ->
            val dx = SpatialSensorEngine.angleDelta(orientation.yawDeg, d.yawDeg)
            val dy = d.pitchDeg - orientation.pitchDeg
            d to hypot(dx.toDouble(), dy.toDouble()).toFloat()
        }
        .filter { it.second <= 26f }
        .minByOrNull { it.second }
        ?.first

    val mm = matchState.timeRemainingSec / 60
    val ss = matchState.timeRemainingSec % 60

    CameraPermissionGate { hasCam ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        sensorEngine.addManualLookDelta(-dragAmount.x * 0.16f, dragAmount.y * 0.16f)
                    }
                },
        ) {
            ArCameraPreview(hasCameraPermission = hasCam, analyzer = analyzer)

            // Main Holographic Optics Layer
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Muzzle glow pulse
                if (showMuzzle) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(matchState.currentWeapon.color.copy(alpha = 0.32f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = 180.dp.toPx(),
                        ),
                        center = Offset(cx, cy),
                        radius = 180.dp.toPx(),
                    )
                }

                // 1. Draw furniture-anchored virtual targets
                matchState.activeTargets.forEach { t ->
                    val proj = SpatialSensorEngine.projectToViewport(
                        orientation.yawDeg, orientation.pitchDeg, t.yawDeg, t.pitchDeg
                    ) ?: return@forEach
                    val px = proj.first * size.width
                    val py = proj.second * size.height
                    val r = 28.dp.toPx()

                    // Outer diamond hologram
                    val diamond = Path().apply {
                        moveTo(px, py - r)
                        lineTo(px + r, py)
                        lineTo(px, py + r)
                        lineTo(px - r, py)
                        close()
                    }
                    drawPath(diamond, t.type.color.copy(alpha = 0.25f))
                    drawPath(diamond, t.type.color, style = Stroke(width = 4f))
                    drawCircle(t.type.color, radius = 6f, center = Offset(px, py))

                    // Health bar above target
                    val bw = 48.dp.toPx()
                    val bh = 5.dp.toPx()
                    val frac = (t.hp.toFloat() / t.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
                    drawRect(ObsidianVoid.copy(alpha = 0.8f), Offset(px - bw / 2f, py - r - 12.dp.toPx()), Size(bw, bh))
                    drawRect(t.type.color, Offset(px - bw / 2f, py - r - 12.dp.toPx()), Size(bw * frac, bh))
                }

                // 2. Draw pulsing loot drop beacons
                matchState.activeLoot.forEach { drop ->
                    val proj = SpatialSensorEngine.projectToViewport(
                        orientation.yawDeg, orientation.pitchDeg, drop.yawDeg, drop.pitchDeg
                    ) ?: return@forEach
                    val px = proj.first * size.width
                    val py = proj.second * size.height
                    val baseR = 20.dp.toPx()
                    drawCircle(drop.category.color.copy(alpha = 0.35f), radius = baseR * pulse, center = Offset(px, py), style = Stroke(3f))
                    drawRect(drop.category.color.copy(alpha = 0.28f), Offset(px - baseR / 1.5f, py - baseR / 1.5f), Size(baseR * 1.33f, baseR * 1.33f))
                    drawRect(drop.category.color, Offset(px - baseR / 1.5f, py - baseR / 1.5f), Size(baseR * 1.33f, baseR * 1.33f), style = Stroke(3f))
                }

                // 3. Draw live ML Kit detections (Matched friends vs Ignored strangers!)
                matchState.detections.forEach { d ->
                    val l = d.leftNorm * size.width
                    val t = d.topNorm * size.height
                    val w = (d.rightNorm - d.leftNorm) * size.width
                    val h = (d.bottomNorm - d.topNorm) * size.height
                    if (d.isWhitelistedMatch) {
                        val boxColor = if (room.mode == GameMode.TEAM_BATTLE) d.matchedTeam.color else HoloCyan
                        drawRect(boxColor, Offset(l, t), Size(w, h), style = Stroke(width = 4.5f))
                        val frac = (d.matchedHp.toFloat() / d.matchedMaxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
                        drawRect(ObsidianVoid.copy(alpha = 0.8f), Offset(l, t - 12f), Size(w, 7f))
                        drawRect(boxColor, Offset(l, t - 12f), Size(w * frac, 7f))
                    } else {
                        // Dashed muted slate frame showing unregistered bystander is IGNORED
                        drawRect(
                            StrangerSlate,
                            Offset(l, t),
                            Size(w, h),
                            style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))),
                        )
                    }
                }

                // 4. Tactical center crosshair
                val wColor = if (showBlocked) StrangerSlate else matchState.currentWeapon.color
                val spread = (if (showMuzzle) 26.dp.toPx() else 18.dp.toPx()) * matchState.currentWeapon.reticleSpread
                val tick = 10.dp.toPx()
                drawCircle(wColor.copy(alpha = 0.45f), radius = 3.dp.toPx(), center = Offset(cx, cy))
                drawLine(wColor, Offset(cx - spread - tick, cy), Offset(cx - spread, cy), 3.5f)
                drawLine(wColor, Offset(cx + spread, cy), Offset(cx + spread + tick, cy), 3.5f)
                drawLine(wColor, Offset(cx, cy - spread - tick), Offset(cx, cy - spread), 3.5f)
                drawLine(wColor, Offset(cx, cy + spread), Offset(cx, cy + spread + tick), 3.5f)

                // Hitmarker X flash
                if (showHitmarker) {
                    val hc = if (matchState.hitmarkerIsCrit) LootAmber else TeamRed
                    val r1 = 8.dp.toPx()
                    val r2 = 20.dp.toPx()
                    drawLine(hc, Offset(cx - r2, cy - r2), Offset(cx - r1, cy - r1), 5f)
                    drawLine(hc, Offset(cx + r1, cy - r1), Offset(cx + r2, cy - r2), 5f)
                    drawLine(hc, Offset(cx - r2, cy + r2), Offset(cx - r1, cy + r1), 5f)
                    drawLine(hc, Offset(cx + r1, cy + r1), Offset(cx + r2, cy + r2), 5f)
                }
            }

            // Floating labels for visible detections (Callsign vs UNREGISTERED · IGNORED)
            if (matchState.detections.any { !it.isWhitelistedMatch }) {
                HoloBadge(
                    label = stringResource(R.string.stranger_ignored_tag),
                    color = StrangerSlate,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .safeDrawingPadding()
                        .padding(top = 74.dp),
                )
            }

            // Top Match Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HoloPanel(accent = room.mode.badgeColor, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = String.format("%02d:%02d", mm, ss),
                                style = MaterialTheme.typography.titleLarge,
                                color = if (matchState.timeRemainingSec < 20) TeamRed else TextPrimary,
                            )
                            if (room.mode == GameMode.COOP_WAVE) {
                                HoloBadge("W${room.currentWave}", AidEmerald)
                            } else if (room.mode == GameMode.TEAM_BATTLE) {
                                HoloBadge("BLU ${room.blueScore}", TeamBlue)
                                HoloBadge("RED ${room.redScore}", TeamRed)
                            } else {
                                HoloBadge("PTS ${me?.score ?: 0}", HoloCyan)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = { sensorEngine.recenter() }) {
                            Icon(Icons.Default.MyLocation, contentDescription = "Recenter aim", tint = HoloCyan)
                        }
                        IconButton(onClick = onFinishMatch, modifier = Modifier.testTag("end_match_button")) {
                            Icon(Icons.Default.Close, contentDescription = "End match", tint = TeamRed)
                        }
                    }
                }

                // Compact live status / banner
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        HoloBadge(
                            label = "${matchState.activeTargets.size} TARGETS · ${matchState.activeLoot.size} LOOT",
                            color = LootAmber,
                        )
                        HoloBadge(
                            label = "+${matchState.pointsEarned} PTS",
                            color = AidEmerald,
                        )
                    }
                    matchState.activePowerUp?.let { p ->
                        HoloBadge(p.shortLabel, p.color)
                    }
                }

                AnimatedVisibility(visible = !matchState.bannerMessage.isNullOrBlank()) {
                    HoloPanel(
                        accent = if (showBlocked) StrangerSlate else HoloCyan,
                        backgroundColor = SlateGlassStrong,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = matchState.bannerMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                        )
                    }
                }
            }

            // Contextual Collect Loot Drop Pill when aiming near a beacon (or fallback quick-loot)
            val lootPrompt = aimedLoot ?: matchState.activeLoot.firstOrNull()
            if (lootPrompt != null && me?.state == PlayerState.ALIVE) {
                Surface(
                    onClick = { onClaimLoot(lootPrompt.id, feedback) },
                    color = SlateGlassStrong,
                    border = BorderStroke(1.5.dp, lootPrompt.category.color),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .safeDrawingPadding()
                        .padding(bottom = 176.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("pickup_loot_button"),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Inventory2, contentDescription = stringResource(R.string.cd_pickup_loot), tint = lootPrompt.category.color, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (aimedLoot != null) "COLLECT ${lootPrompt.displayName.uppercase()}" else "DROP AT ${lootPrompt.furnitureTag.label}: ${lootPrompt.displayName.uppercase()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = lootPrompt.category.color,
                        )
                    }
                }
            }

            // Bottom Combat HUD
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Unlocked Weapons Switcher Row
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matchState.unlockedWeapons, key = { it.name }) { w ->
                        val active = w == matchState.currentWeapon
                        Surface(
                            onClick = { onSwitchWeapon(w) },
                            color = if (active) w.color.copy(alpha = 0.28f) else SlateGlassStrong,
                            border = BorderStroke(1.dp, if (active) w.color else SlateOutline),
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(
                                text = "${w.label.uppercase()} · LV${matchState.levelOf(w)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) w.color else TextSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                // Vital Bar + Reload + Aid-Kit + Tap-To-Fire Trigger
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Left: HP / Shield / Ammo Telemetry
                    HoloPanel(
                        accent = matchState.currentWeapon.color,
                        backgroundColor = SlateGlassStrong,
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "HP ${me?.hp ?: 100}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if ((me?.hp ?: 100) < 35) TeamRed else AidEmerald,
                                )
                                if ((me?.shield ?: 0) > 0) {
                                    Text("SHD ${me?.shield}", style = MaterialTheme.typography.labelLarge, color = TeamBlue)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { ((me?.hp ?: 100) / 100f).coerceIn(0f, 1f) },
                                color = if ((me?.hp ?: 100) < 35) TeamRed else AidEmerald,
                                trackColor = ObsidianVoid,
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val curMaxMag = matchState.currentWeapon.magSizeAtLevel(matchState.levelOf(matchState.currentWeapon))
                                Text(
                                    text = if (matchState.isReloading) "RELOADING..." else "${matchState.ammoInMag} / $curMaxMag",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = if (matchState.ammoInMag <= 2) LootAmber else TextPrimary,
                                )
                                Row {
                                    IconButton(
                                        onClick = { onReload(feedback) },
                                        modifier = Modifier.testTag("reload_button"),
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.cd_reload), tint = HoloCyan)
                                    }
                                    IconButton(
                                        onClick = { onUseAidKit(feedback) },
                                        modifier = Modifier.testTag("use_aidkit_button"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Default.MedicalServices,
                                                contentDescription = stringResource(R.string.cd_revive),
                                                tint = if ((me?.aidKits ?: 0) > 0) AidEmerald else StrangerSlate,
                                            )
                                            Text(
                                                text = "${me?.aidKits ?: 0}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextPrimary,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .background(ObsidianVoid, CircleShape)
                                                    .padding(horizontal = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    // Right: Tactile Tap-to-Fire Trigger
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        matchState.currentWeapon.color.copy(alpha = 0.85f),
                                        matchState.currentWeapon.color.copy(alpha = 0.35f),
                                    )
                                )
                            )
                            .border(3.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                            .clickable { onFire(orientation.yawDeg, orientation.pitchDeg, feedback) }
                            .testTag("fire_trigger_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "FIRE",
                            style = MaterialTheme.typography.titleLarge,
                            color = ObsidianVoid,
                        )
                    }
                }
            }

            // Downed & Self-Revive Overlay
            if (me?.state == PlayerState.DOWNED) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TeamRed.copy(alpha = 0.34f)),
                    contentAlignment = Alignment.Center,
                ) {
                    HoloPanel(accent = TeamRed, backgroundColor = SlateGlassStrong) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Text("You're Down!", style = MaterialTheme.typography.headlineLarge, color = TeamRed)
                            Text("Respawn in ${matchState.reviveCountdownSec}s", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            if (matchState.reviveProgress > 0f) {
                                CircularProgressIndicator(
                                    progress = { matchState.reviveProgress },
                                    color = AidEmerald,
                                    strokeWidth = 6.dp,
                                    modifier = Modifier.size(64.dp),
                                )
                            }
                            if (me.aidKits > 0) {
                                HoloPrimaryButton(
                                    text = "Self-Revive (${me.aidKits} Aid-Kit)",
                                    icon = Icons.Default.MedicalServices,
                                    accent = AidEmerald,
                                    onClick = { onUseAidKit(feedback) },
                                    modifier = Modifier.testTag("self_revive_button"),
                                )
                            } else {
                                Text("No aid-kits left · Respawning soon", style = MaterialTheme.typography.bodyMedium, color = LootAmber)
                            }
                        }
                    }
                }
            }
        }
    }
}
