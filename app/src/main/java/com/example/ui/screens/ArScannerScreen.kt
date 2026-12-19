package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ar.VisualRecognitionAnalyzer
import com.example.data.model.DetectedPersonOverlay
import com.example.data.model.VisualSignature
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.SlateGlassStrong
import com.example.ui.theme.StrangerSlate
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MatchHudState

@Composable
fun ArScannerScreen(
    matchState: MatchHudState,
    onDetections: (List<DetectedPersonOverlay>) -> Unit,
    onQrScanned: (String) -> Unit,
    onEnrollPlayer: (String, VisualSignature) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var useFrontCamera by remember { mutableStateOf(false) }
    var selectedPlayerId by remember(matchState.players) {
        mutableStateOf(
            matchState.players.firstOrNull { !it.isScanned }?.userId
                ?: matchState.players.firstOrNull()?.userId
                ?: matchState.myUid
        )
    }

    val latestPlayers by rememberUpdatedState(matchState.players)
    val latestMyUid by rememberUpdatedState(matchState.myUid)
    val latestFront by rememberUpdatedState(useFrontCamera)

    val analyzer = remember {
        VisualRecognitionAnalyzer(
            enrolledPlayersProvider = { latestPlayers },
            currentUserIdProvider = { latestMyUid },
            scanQrEnabledProvider = { true },
            onDetections = onDetections,
            onQrCodeScanned = onQrScanned,
            isFrontCameraProvider = { latestFront },
        )
    }

    DisposableEffect(Unit) {
        onDispose { analyzer.release() }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "scanSweep")
    val sweepY by infiniteTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = 0.82f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Reverse),
        label = "sweepLine",
    )

    val primaryDetection = matchState.detections.firstOrNull()

    CameraPermissionGate { hasCam ->
        ArCameraPreview(
            hasCameraPermission = hasCam,
            useFrontCamera = useFrontCamera,
            analyzer = analyzer,
        )

        // Holographic Scan Sweep & Real ML Kit Bounding Boxes
        Canvas(modifier = Modifier.fillMaxSize()) {
            val yPos = size.height * sweepY
            drawLine(
                color = HoloCyan.copy(alpha = 0.65f),
                start = Offset(size.width * 0.12f, yPos),
                end = Offset(size.width * 0.88f, yPos),
                strokeWidth = 3f,
            )
            // Center framing reticle brackets
            val padX = size.width * 0.14f
            val padTop = size.height * 0.18f
            val padBot = size.height * 0.68f
            val tick = 28.dp.toPx()
            val frameColor = if (primaryDetection != null) AidEmerald else HoloCyan.copy(alpha = 0.65f)
            // TL
            drawLine(frameColor, Offset(padX, padTop), Offset(padX + tick, padTop), 4f)
            drawLine(frameColor, Offset(padX, padTop), Offset(padX, padTop + tick), 4f)
            // TR
            drawLine(frameColor, Offset(size.width - padX, padTop), Offset(size.width - padX - tick, padTop), 4f)
            drawLine(frameColor, Offset(size.width - padX, padTop), Offset(size.width - padX, padTop + tick), 4f)
            // BL
            drawLine(frameColor, Offset(padX, padBot), Offset(padX + tick, padBot), 4f)
            drawLine(frameColor, Offset(padX, padBot), Offset(padX, padBot - tick), 4f)
            // BR
            drawLine(frameColor, Offset(size.width - padX, padBot), Offset(size.width - padX - tick, padBot), 4f)
            drawLine(frameColor, Offset(size.width - padX, padBot), Offset(size.width - padX, padBot - tick), 4f)

            // Draw real ML Kit detections
            matchState.detections.forEach { d ->
                val l = d.leftNorm * size.width
                val t = d.topNorm * size.height
                val w = (d.rightNorm - d.leftNorm) * size.width
                val h = (d.bottomNorm - d.topNorm) * size.height
                val boxColor = if (d.isWhitelistedMatch) AidEmerald else StrangerSlate
                val stroke = if (d.isWhitelistedMatch) {
                    Stroke(width = 4f)
                } else {
                    Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
                }
                drawRect(boxColor, topLeft = Offset(l, t), size = Size(w, h), style = stroke)
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("scanner_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("ROSTER BIOMETRIC SCAN", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Text("ML Kit Face + Pose · Binds friend outfit & ratios", style = MaterialTheme.typography.labelSmall, color = HoloCyan)
            }
            IconButton(onClick = { useFrontCamera = !useFrontCamera }, modifier = Modifier.testTag("flip_camera_button")) {
                Icon(Icons.Default.Cameraswitch, contentDescription = "Switch camera", tint = HoloCyan)
            }
        }

        // Bottom Enrollment Control Sheet
        HoloPanel(
            accent = HoloCyan,
            backgroundColor = SlateGlassStrong,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(14.dp),
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HoloBadge(
                        label = when {
                            primaryDetection?.isWhitelistedMatch == true -> "MATCHED: ${primaryDetection.matchedCallsign}"
                            primaryDetection != null -> "SILHOUETTE LOCKED"
                            else -> "SEARCHING FOR PLAYER"
                        },
                        color = when {
                            primaryDetection?.isWhitelistedMatch == true -> AidEmerald
                            primaryDetection != null -> HoloCyan
                            else -> LootAmber
                        },
                        icon = Icons.Default.PersonSearch,
                    )
                    if (primaryDetection != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .background(Color(android.graphics.Color.parseColor(primaryDetection.signature.upperColorHex)), CircleShape)
                                    .border(1.dp, Color.White, CircleShape)
                            )
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .background(Color(android.graphics.Color.parseColor(primaryDetection.signature.lowerColorHex)), CircleShape)
                                    .border(1.dp, Color.White, CircleShape)
                            )
                            Text("OUTFIT", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                }

                if (!matchState.bannerMessage.isNullOrBlank()) {
                    Text(matchState.bannerMessage, style = MaterialTheme.typography.labelMedium, color = AidEmerald)
                }

                // Choose which whitelisted player to bind this scan to
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(matchState.players, key = { it.userId }) { p ->
                        val isSel = p.userId == selectedPlayerId
                        HoloPanel(
                            accent = if (isSel) HoloCyan else if (p.isScanned) AidEmerald else StrangerSlate,
                            onClick = { selectedPlayerId = p.userId },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (p.isScanned) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AidEmerald, modifier = Modifier.size(14.dp))
                                }
                                Text(p.callsign, style = MaterialTheme.typography.labelLarge, color = if (isSel) HoloCyan else TextPrimary)
                            }
                        }
                    }
                }

                HoloPrimaryButton(
                    text = if (primaryDetection != null) {
                        "Bind Live Scan To ${matchState.players.firstOrNull { it.userId == selectedPlayerId }?.callsign ?: "Player"}"
                    } else {
                        "Confirm Visual Tag (Center Frame)"
                    },
                    icon = Icons.Default.QrCodeScanner,
                    accent = if (primaryDetection != null) AidEmerald else HoloCyan,
                    onClick = {
                        val sig = primaryDetection?.signature ?: VisualSignature(
                            upperHue = 190f,
                            upperSat = 0.65f,
                            upperVal = 0.7f,
                            lowerHue = 220f,
                            lowerSat = 0.35f,
                            lowerVal = 0.35f,
                            upperColorHex = "#00E5FF",
                            lowerColorHex = "#1E293B",
                        )
                        onEnrollPlayer(selectedPlayerId, sig)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("enroll_player_button"),
                )
            }
        }
    }
}
