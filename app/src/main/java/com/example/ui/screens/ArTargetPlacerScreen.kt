package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ar.SpatialSensorEngine
import com.example.data.model.FurnitureTag
import com.example.data.model.TargetType
import com.example.ui.theme.AidEmerald
import com.example.ui.theme.HoloBadge
import com.example.ui.theme.HoloCyan
import com.example.ui.theme.HoloPanel
import com.example.ui.theme.HoloPrimaryButton
import com.example.ui.theme.HoloSecondaryButton
import com.example.ui.theme.LootAmber
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateGlassStrong
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TeamRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MatchHudState

@Composable
fun ArTargetPlacerScreen(
    matchState: MatchHudState,
    onSelectTargetType: (TargetType) -> Unit,
    onSelectFurniture: (FurnitureTag) -> Unit,
    onPlaceTarget: (Float, Float) -> Unit,
    onRemoveTarget: (String) -> Unit,
    onSavePreset: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val sensorEngine = remember { SpatialSensorEngine(context) }
    val orientation by sensorEngine.state.collectAsStateWithLifecycle()
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("Living Room") }

    DisposableEffect(Unit) {
        sensorEngine.start()
        onDispose { sensorEngine.stop() }
    }

    CameraPermissionGate { hasCam ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        sensorEngine.addManualLookDelta(-dragAmount.x * 0.14f, dragAmount.y * 0.14f)
                    }
                },
        ) {
            ArCameraPreview(hasCameraPermission = hasCam)

            // Draw pinned holographic targets + center placement crosshair
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Subtle horizon grid line
                drawLine(
                    HoloCyan.copy(alpha = 0.25f),
                    Offset(0f, cy),
                    Offset(size.width, cy),
                    strokeWidth = 1f,
                )

                // Existing pinned targets in room space
                matchState.targets.forEach { t ->
                    val proj = SpatialSensorEngine.projectToViewport(
                        orientation.yawDeg, orientation.pitchDeg, t.yawDeg, t.pitchDeg
                    ) ?: return@forEach
                    val px = proj.first * size.width
                    val py = proj.second * size.height
                    val r = 26.dp.toPx()
                    val diamond = Path().apply {
                        moveTo(px, py - r)
                        lineTo(px + r, py)
                        lineTo(px, py + r)
                        lineTo(px - r, py)
                        close()
                    }
                    drawPath(diamond, t.type.color.copy(alpha = 0.24f))
                    drawPath(diamond, t.type.color, style = Stroke(width = 3.5f))
                    drawCircle(t.type.color, radius = 5f, center = Offset(px, py))
                }

                // Center placement reticle
                val cr = 22.dp.toPx()
                val selColor = matchState.selectedTargetType.color
                drawCircle(selColor.copy(alpha = 0.9f), radius = cr, center = Offset(cx, cy), style = Stroke(2.5f))
                drawLine(selColor, Offset(cx - cr - 10f, cy), Offset(cx - 6f, cy), 2.5f)
                drawLine(selColor, Offset(cx + 6f, cy), Offset(cx + cr + 10f, cy), 2.5f)
                drawLine(selColor, Offset(cx, cy - cr - 10f), Offset(cx, cy - 6f), 2.5f)
                drawLine(selColor, Offset(cx, cy + 6f), Offset(cx, cy + cr + 10f), 2.5f)
            }

            // Top HUD Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("placer_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = TextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("TARGET PLACER", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text(
                        text = String.format("HDG %.0f° · PITCH %.0f° · %d pinned", orientation.yawDeg, orientation.pitchDeg, matchState.targets.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = HoloCyan,
                    )
                }
                IconButton(onClick = { sensorEngine.recenter() }) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Recenter aim", tint = HoloCyan)
                }
                IconButton(onClick = { showSaveDialog = true }, modifier = Modifier.testTag("save_preset_button")) {
                    Icon(Icons.Default.Save, contentDescription = "Save arena preset", tint = LootAmber)
                }
            }

            // Bottom Target Controls
            HoloPanel(
                accent = matchState.selectedTargetType.color,
                backgroundColor = SlateGlassStrong,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(14.dp),
                contentPadding = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!orientation.hasHardwareSensor) {
                        HoloBadge("DRAG SCREEN TO AIM · NO GYRO DETECTED", LootAmber)
                    }
                    if (!matchState.bannerMessage.isNullOrBlank()) {
                        Text(matchState.bannerMessage, style = MaterialTheme.typography.labelMedium, color = AidEmerald)
                    }

                    // Target Type Chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TargetType.entries) { type ->
                            val sel = type == matchState.selectedTargetType
                            Surface(
                                onClick = { onSelectTargetType(type) },
                                color = if (sel) type.color.copy(alpha = 0.24f) else Color.Transparent,
                                border = BorderStroke(1.dp, if (sel) type.color else SlateOutline),
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(type.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = if (sel) type.color else TextPrimary)
                                    Text("${type.baseHp} HP · ${type.points}pt", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                        }
                    }

                    // Furniture Anchor Tags
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(FurnitureTag.entries) { tag ->
                            val sel = tag == matchState.selectedFurnitureTag
                            Surface(
                                onClick = { onSelectFurniture(tag) },
                                color = if (sel) HoloCyan.copy(alpha = 0.22f) else Color.Transparent,
                                border = BorderStroke(1.dp, if (sel) HoloCyan else SlateOutline),
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text(
                                    tag.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) HoloCyan else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    // Pinned targets quick delete strip
                    if (matchState.targets.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(matchState.targets, key = { it.id }) { t ->
                                Surface(
                                    onClick = { onRemoveTarget(t.id) },
                                    color = t.type.color.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, t.type.color.copy(alpha = 0.5f)),
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text("${t.furnitureTag.label} · ${t.type.label}", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                                        Icon(Icons.Default.Delete, contentDescription = "Delete target", tint = TeamRed, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HoloPrimaryButton(
                            text = "Pin Target",
                            icon = Icons.Default.AddLocationAlt,
                            accent = matchState.selectedTargetType.color,
                            onClick = { onPlaceTarget(orientation.yawDeg, orientation.pitchDeg) },
                            modifier = Modifier.weight(1f).testTag("pin_target_button"),
                        )
                        HoloSecondaryButton(
                            text = "Done",
                            onClick = onBack,
                            modifier = Modifier.testTag("placer_done_button"),
                        )
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = SlateCard,
            title = { Text("SAVE ROOM PRESET", style = MaterialTheme.typography.titleLarge, color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it.take(20) },
                    label = { Text("Arena Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                HoloPrimaryButton(
                    text = "Save",
                    onClick = {
                        showSaveDialog = false
                        onSavePreset(presetName)
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("CANCEL", color = TextSecondary) }
            },
        )
    }
}
