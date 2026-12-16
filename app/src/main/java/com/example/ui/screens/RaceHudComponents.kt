package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.game.engine.TrackSample
import com.example.game.hardware.ConnectedInputStatus
import com.example.game.model.ControlScheme
import com.example.game.model.IncomingThreat
import com.example.game.model.PowerUpType
import com.example.game.model.RaceSnapshot
import com.example.game.model.RacerState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HorizonOrange
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.ShuntRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurboAmber
import kotlin.math.roundToInt

@Composable
fun HoldTouchPad(
    label: String,
    accent: Color,
    contentDesc: String,
    modifier: Modifier = Modifier,
    onHoldChanged: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val shape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 78.dp, height = 64.dp)
            .clip(shape)
            .background(if (pressed) accent.copy(alpha = 0.55f) else ObsidianBg.copy(alpha = 0.70f))
            .border(2.dp, if (pressed) TextPrimary else accent, shape)
            .semantics { contentDescription = contentDesc }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onHoldChanged(true)
                    waitForUpOrCancellation()
                    pressed = false
                    onHoldChanged(false)
                }
            }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (pressed) TextPrimary else accent
        )
    }
}

@Composable
fun BlurPowerUpBar(
    racer: RacerState,
    compact: Boolean = false,
    onFireForward: () -> Unit,
    onFireBackward: () -> Unit,
    onSwapSlot: () -> Unit,
    onDropSlot: () -> Unit
) {
    val activePower = racer.activePowerUp
    val fireColor = activePower?.composeColor ?: Color(0xFF475577)

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 3 Blur Power-Up Slots
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            racer.slots.forEachIndexed { idx, pType ->
                val isSelected = idx == racer.activeSlot
                val slotColor = pType?.composeColor ?: Color(0xFF3E4A6D)
                val slotSize = if (compact) 48.dp else 52.dp
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(slotSize)
                        .clip(CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp))
                        .background(
                            if (pType != null) slotColor.copy(alpha = if (isSelected) 0.48f else 0.18f)
                            else ObsidianBg.copy(alpha = 0.65f)
                        )
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) TextPrimary else slotColor,
                            shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp)
                        )
                        .clickable { onSwapSlot() }
                        .testTag("powerup_slot_$idx")
                ) {
                    if (pType != null) {
                        val charge = racer.slotCharges.getOrNull(idx)?.takeIf { it > 0 } ?: 1
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            PowerUpIconGlyph(
                                type = pType,
                                tint = TextPrimary,
                                modifier = Modifier.size(if (compact) 22.dp else 24.dp)
                            )
                            Text(
                                text = when {
                                    charge > 1 -> "${pType.shortCode}×$charge"
                                    pType.supportsReverse -> "${pType.shortCode} ◀▶"
                                    else -> pType.shortCode
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) TextPrimary else slotColor
                            )
                        }
                    } else {
                        Text(
                            text = "---",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            if (!compact) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.72f),
                    shape = CutCornerShape(8.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(onClick = onSwapSlot)
                        .testTag("swap_slot_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = "Trocar slot", tint = ElectricCyan)
                    }
                }
                Surface(
                    color = ObsidianBg.copy(alpha = 0.72f),
                    shape = CutCornerShape(8.dp),
                    border = BorderStroke(1.dp, ShuntRed.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(onClick = onDropSlot)
                        .testTag("drop_slot_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, contentDescription = "Descartar", tint = ShuntRed)
                    }
                }
            }
        }

        // Fire Forward & Optional Fire Backward
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!compact && activePower?.supportsReverse == true) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.85f),
                    shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
                    border = BorderStroke(2.dp, fireColor),
                    modifier = Modifier
                        .height(54.dp)
                        .clickable(onClick = onFireBackward)
                        .testTag("fire_backward_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Text("◀ TRÁS", style = MaterialTheme.typography.labelLarge, color = fireColor)
                    }
                }
            }

            Surface(
                color = if (activePower != null) fireColor.copy(alpha = 0.88f) else ObsidianBg.copy(alpha = 0.7f),
                shape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
                border = BorderStroke(2.dp, if (activePower != null) TextPrimary else Color(0xFF475577)),
                modifier = Modifier
                    .height(if (compact) 48.dp else 56.dp)
                    .clickable(enabled = activePower != null, onClick = onFireForward)
                    .testTag("fire_powerup_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = if (compact) 14.dp else 18.dp)
                ) {
                    if (activePower != null) {
                        PowerUpIconGlyph(
                            type = activePower,
                            tint = ObsidianBg,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    val activeCharge = racer.activeSlotCharge.takeIf { it > 0 } ?: 1
                    val buttonText = when {
                        activePower == null -> "VAZIO"
                        activeCharge > 1 -> "${activePower.title} ×$activeCharge"
                        else -> activePower.title
                    }
                    Text(
                        text = buttonText,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (activePower != null) ObsidianBg else TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun PowerUpIconGlyph(
    type: PowerUpType,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val sw = (minOf(w, h) * 0.11f).coerceAtLeast(2f)

        when (type) {
            PowerUpType.NITRO -> {
                // Double upward boost chevrons >>
                for (i in 0..1) {
                    val yOff = if (i == 0) -h * 0.12f else h * 0.22f
                    val path = Path().apply {
                        moveTo(cx - w * 0.30f, cy + yOff + h * 0.14f)
                        lineTo(cx, cy + yOff - h * 0.16f)
                        lineTo(cx + w * 0.30f, cy + yOff + h * 0.14f)
                    }
                    drawPath(path, color = tint, style = Stroke(width = sw, cap = StrokeCap.Round))
                }
            }
            PowerUpType.SHUNT -> {
                // Angled rocket missile
                val body = Path().apply {
                    moveTo(cx + w * 0.32f, cy - h * 0.32f)
                    lineTo(cx - w * 0.18f, cy + h * 0.32f)
                    lineTo(cx - w * 0.32f, cy + h * 0.18f)
                    close()
                }
                drawPath(body, color = tint)
                drawLine(tint, Offset(cx - w * 0.34f, cy + h * 0.02f), Offset(cx - w * 0.02f, cy + h * 0.34f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            PowerUpType.BARGE -> {
                // Radial center + 4 outward shock arrows
                drawCircle(tint, radius = minOf(w, h) * 0.14f, center = Offset(cx, cy))
                drawCircle(tint, radius = minOf(w, h) * 0.38f, center = Offset(cx, cy), style = Stroke(width = sw * 0.85f))
                drawLine(tint, Offset(cx - w * 0.42f, cy), Offset(cx + w * 0.42f, cy), strokeWidth = sw * 0.8f)
                drawLine(tint, Offset(cx, cy - h * 0.42f), Offset(cx, cy + h * 0.42f), strokeWidth = sw * 0.8f)
            }
            PowerUpType.BOLT -> {
                // 3 parallel plasma bolts
                val xs = floatArrayOf(-w * 0.27f, 0f, w * 0.27f)
                xs.forEach { ox ->
                    drawLine(
                        tint,
                        Offset(cx + ox, cy + h * 0.28f),
                        Offset(cx + ox, cy - h * 0.28f),
                        strokeWidth = sw,
                        cap = StrokeCap.Round
                    )
                    drawCircle(tint, radius = sw * 0.8f, center = Offset(cx + ox, cy - h * 0.30f))
                }
            }
            PowerUpType.SNOWBALL -> {
                // 6-pointed snowflake / snowball crystal
                drawCircle(tint, radius = minOf(w, h) * 0.17f, center = Offset(cx, cy))
                for (k in 0..2) {
                    val ang = k * (kotlin.math.PI / 3.0)
                    val dx = (kotlin.math.cos(ang) * w * 0.40f).toFloat()
                    val dy = (kotlin.math.sin(ang) * h * 0.40f).toFloat()
                    drawLine(tint, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), strokeWidth = sw * 0.85f, cap = StrokeCap.Round)
                }
            }
            PowerUpType.MINE -> {
                // Spiked hazard mine
                drawCircle(tint, radius = minOf(w, h) * 0.24f, center = Offset(cx, cy))
                for (k in 0..3) {
                    val ang = k * (kotlin.math.PI / 4.0)
                    val dx = (kotlin.math.cos(ang) * w * 0.40f).toFloat()
                    val dy = (kotlin.math.sin(ang) * h * 0.40f).toFloat()
                    drawLine(tint, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), strokeWidth = sw * 0.85f, cap = StrokeCap.Round)
                }
            }
            PowerUpType.SHIELD -> {
                // Heater shield crest
                val shield = Path().apply {
                    moveTo(cx - w * 0.32f, cy - h * 0.34f)
                    lineTo(cx + w * 0.32f, cy - h * 0.34f)
                    lineTo(cx + w * 0.28f, cy + h * 0.05f)
                    lineTo(cx, cy + h * 0.38f)
                    lineTo(cx - w * 0.28f, cy + h * 0.05f)
                    close()
                }
                drawPath(shield, color = tint, style = Stroke(width = sw))
            }
            PowerUpType.REPAIR -> {
                // Bold medic cross (+)
                drawLine(tint, Offset(cx, cy - h * 0.34f), Offset(cx, cy + h * 0.34f), strokeWidth = sw * 1.35f, cap = StrokeCap.Square)
                drawLine(tint, Offset(cx - w * 0.34f, cy), Offset(cx + w * 0.34f, cy), strokeWidth = sw * 1.35f, cap = StrokeCap.Square)
            }
        }
    }
}

@Composable
fun ActivePowerEffectsRow(racer: RacerState) {
    if (racer.nitroTimer <= 0f && racer.shieldTimer <= 0f && racer.stunTimer <= 0f && racer.invulnTimer <= 0f) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (racer.nitroTimer > 0f) {
            ActiveEffectPill(
                label = "NITRO ${(racer.nitroTimer).let { "%.1fs".format(it) }}",
                fraction = (racer.nitroTimer / 2.6f).coerceIn(0f, 1f),
                accent = PowerUpType.NITRO.composeColor
            )
        }
        if (racer.shieldTimer > 0f) {
            ActiveEffectPill(
                label = "ESCUDO ${(racer.shieldTimer).let { "%.1fs".format(it) }}",
                fraction = (racer.shieldTimer / 7.0f).coerceIn(0f, 1f),
                accent = PowerUpType.SHIELD.composeColor
            )
        }
        if (racer.invulnTimer > 0f) {
            ActiveEffectPill(
                label = "INTANGÍVEL ${(racer.invulnTimer).let { "%.1fs".format(it) }}",
                fraction = (racer.invulnTimer / 1.5f).coerceIn(0f, 1f),
                accent = ElectricCyan
            )
        }
        if (racer.stunTimer > 0f) {
            ActiveEffectPill(
                label = "CONGELADO",
                fraction = (racer.stunTimer / 2.2f).coerceIn(0f, 1f),
                accent = PowerUpType.SNOWBALL.composeColor
            )
        }
    }
}

@Composable
private fun ActiveEffectPill(
    label: String,
    fraction: Float,
    accent: Color
) {
    Surface(
        color = ObsidianBg.copy(alpha = 0.80f),
        shape = CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp),
        border = BorderStroke(1.dp, accent)
    ) {
        Column(
            modifier = Modifier
                .width(104.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = accent)
            Spacer(Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color(0xFF1F2740), CutCornerShape(2.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(accent, CutCornerShape(2.dp))
                )
            }
        }
    }
}

@Composable
fun TrackRadarMap(
    samples: List<TrackSample>,
    racers: List<RacerState>,
    modifier: Modifier = Modifier
) {
    if (samples.isEmpty()) return
    val bounds = remember(samples) {
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minZ = Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        samples.forEach { s ->
            if (s.x < minX) minX = s.x
            if (s.x > maxX) maxX = s.x
            if (s.z < minZ) minZ = s.z
            if (s.z > maxZ) maxZ = s.z
        }
        floatArrayOf(minX, maxX, minZ, maxZ)
    }

    val cachedPathState = remember(samples) {
        object {
            var width = -1f
            var height = -1f
            val path = Path()
        }
    }

    Surface(
        color = ObsidianBg.copy(alpha = 0.65f),
        shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
        modifier = modifier.size(108.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
        ) {
            val spanX = (bounds[1] - bounds[0]).coerceAtLeast(1f)
            val spanZ = (bounds[3] - bounds[2]).coerceAtLeast(1f)
            val scale = minOf(size.width / spanX, size.height / spanZ)
            val offX = (size.width - spanX * scale) * 0.5f
            val offY = (size.height - spanZ * scale) * 0.5f

            fun toPt(wx: Float, wz: Float): Offset = Offset(
                offX + (wx - bounds[0]) * scale,
                offY + (wz - bounds[2]) * scale
            )

            if (cachedPathState.width != size.width || cachedPathState.height != size.height) {
                cachedPathState.width = size.width
                cachedPathState.height = size.height
                cachedPathState.path.reset()
                samples.forEachIndexed { idx, s ->
                    val p = toPt(s.x, s.z)
                    if (idx == 0) cachedPathState.path.moveTo(p.x, p.y) else cachedPathState.path.lineTo(p.x, p.y)
                }
                cachedPathState.path.close()
            }
            drawPath(cachedPathState.path, color = Color(0xFF3E4F7A), style = Stroke(width = 4f))

            racers.forEach { r ->
                val p = toPt(r.x, r.z)
                val dotColor = when (r.playerNumber) {
                    1 -> ElectricCyan
                    2 -> NeonMagenta
                    else -> Color.White.copy(alpha = 0.75f)
                }
                val radius = if (r.isPlayer) 5.5f else 3f
                drawCircle(color = dotColor, radius = radius, center = p)
            }
        }
    }
}

@Composable
fun IncomingThreatBanner(
    threat: IncomingThreat?,
    lockedTargetName: String?
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (threat != null) {
            Surface(
                color = ShuntRed.copy(alpha = 0.88f),
                shape = CutCornerShape(8.dp),
                border = BorderStroke(1.5.dp, TextPrimary)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = TurboAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "ATAQUE RECEBIDO: ${threat.type.title} • ${threat.distanceMeters.roundToInt()}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary
                    )
                }
            }
        }
        if (lockedTargetName != null) {
            Spacer(Modifier.height(4.dp))
            Surface(
                color = ObsidianBg.copy(alpha = 0.78f),
                shape = CutCornerShape(6.dp),
                border = BorderStroke(1.dp, NeonMagenta)
            ) {
                Text(
                    text = "MIRA TRAVADA: $lockedTargetName",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonMagenta,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
fun PauseOverlay(
    controlScheme: ControlScheme,
    connectedInput: ConnectedInputStatus = ConnectedInputStatus(),
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onToggleControlScheme: (ControlScheme) -> Unit,
    onRecalibrateGyro: () -> Unit,
    onExitRace: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            shape = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp),
            border = BorderStroke(2.dp, ElectricCyan),
            modifier = Modifier.width(460.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("CORRIDA PAUSADA", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    connectedInput.summaryLabel?.let { label ->
                        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = ShieldGreen)
                    }
                }

                Text("CONTROLE EM PISTA", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ControlScheme.entries.forEach { scheme ->
                        val active = scheme == controlScheme
                        Surface(
                            color = if (active) ElectricCyan else ObsidianCard,
                            shape = CutCornerShape(8.dp),
                            border = BorderStroke(1.dp, ElectricCyan),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onToggleControlScheme(scheme) }
                        ) {
                            Text(
                                text = scheme.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) ObsidianBg else TextPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                Surface(
                    color = ObsidianCard,
                    shape = CutCornerShape(8.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "TECLADO: WASD/Setas • Espaço (Atacar) • K (Trás) • Q (Trocar) • X (Descartar)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "PS3/PS4/X360: Analógico/D-Pad • R2/✕ (Acel.) • L2/□ (Freio) • R1/○ (Atacar) • L1 (Trás) • △ (Trocar)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                if (controlScheme == ControlScheme.GYROSCOPE) {
                    Button(
                        onClick = onRecalibrateGyro,
                        shape = CutCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TurboAmber, contentColor = ObsidianBg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("RECALIBRAR GIROSCÓPIO", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Button(
                    onClick = onResume,
                    shape = CutCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldGreen, contentColor = ObsidianBg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("resume_race_button")
                ) {
                    Text("CONTINUAR CORRIDA", style = MaterialTheme.typography.labelLarge)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onRestart,
                        shape = CutCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HorizonOrange, contentColor = ObsidianBg),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("REINICIAR", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = onExitRace,
                        shape = CutCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ShuntRed, contentColor = TextPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("exit_race_button")
                    ) {
                        Text("SAIR", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun RaceResultsOverlay(
    snapshot: RaceSnapshot,
    onRestart: () -> Unit,
    onExitToMenu: () -> Unit
) {
    val sorted = snapshot.racers.sortedBy { it.rank }
    val p1 = snapshot.racers.firstOrNull { it.playerNumber == 1 }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ObsidianSurface,
            shape = CutCornerShape(topStart = 20.dp, bottomEnd = 20.dp),
            border = BorderStroke(2.dp, TurboAmber),
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .fillMaxHeight(0.86f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("RESULTADO FINAL • ${snapshot.track.name.uppercase()}", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        p1?.let {
                            Text(
                                text = "SUA POSIÇÃO: #${it.rank}/12 • +${it.fansEarned} FÃS • ${it.wrecksScored} NOCAUTES",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TurboAmber
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onRestart,
                            shape = CutCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("CORRER DE NOVO", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = onExitToMenu,
                            shape = CutCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta, contentColor = TextPrimary),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("finish_exit_button")
                        ) {
                            Text("MENU PRINCIPAL", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(sorted) { racer ->
                        val bg = when (racer.playerNumber) {
                            1 -> ElectricCyan.copy(alpha = 0.22f)
                            2 -> NeonMagenta.copy(alpha = 0.22f)
                            else -> ObsidianCard
                        }
                        Surface(
                            color = bg,
                            shape = CutCornerShape(6.dp),
                            border = BorderStroke(
                                width = if (racer.isPlayer) 1.5.dp else 0.5.dp,
                                color = if (racer.isPlayer) ElectricCyan else Color(0xFF2D3958)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "#${racer.rank}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (racer.rank <= 3) TurboAmber else TextSecondary,
                                        modifier = Modifier.width(42.dp)
                                    )
                                    Text(
                                        text = racer.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        modifier = Modifier.width(130.dp)
                                    )
                                    Text(
                                        text = "${racer.car.name} (${racer.car.category.code})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                                Text(
                                    text = "${racer.fansEarned} FÃS • ${racer.wrecksScored} KOs",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
