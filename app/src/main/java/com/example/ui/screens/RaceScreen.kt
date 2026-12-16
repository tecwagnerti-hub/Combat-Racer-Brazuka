package com.example.ui.screens

import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.db.PlayerProfileEntity
import com.example.game.engine.RaceSimulation
import com.example.game.hardware.ConnectedInputStatus
import com.example.game.model.ControlScheme
import com.example.game.model.RacePhase
import com.example.game.model.RaceSnapshot
import com.example.game.render.RaceGLRenderer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HorizonOrange
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.ShuntRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurboAmber
import kotlin.math.roundToInt

@Composable
fun RaceScreen(
    simulation: RaceSimulation,
    snapshot: RaceSnapshot,
    onStepFrame: (Float) -> RaceSnapshot?,
    profile: PlayerProfileEntity,
    connectedInput: ConnectedInputStatus = ConnectedInputStatus(),
    onP1Steer: (Float) -> Unit,
    onP1Accelerate: (Boolean) -> Unit,
    onP1BrakeDrift: (Boolean) -> Unit,
    onP1FireForward: () -> Unit,
    onP1FireBackward: () -> Unit,
    onP1SwapSlot: () -> Unit,
    onP1DropSlot: () -> Unit,
    onSetPaused: (Boolean) -> Unit,
    onToggleControlScheme: (ControlScheme) -> Unit,
    onRecalibrateGyro: () -> Unit,
    onRestartRace: () -> Unit,
    onExitRace: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controlScheme = ControlScheme.entries.firstOrNull { it.name == profile.controlScheme } ?: ControlScheme.BUTTONS

    val renderer = remember(simulation) {
        RaceGLRenderer(simulation.track, simulation.spline, onStepFrame).also {
            it.updateSnapshot(snapshot)
        }
    }

    val glView = remember(renderer) {
        var appliedW = 0
        var appliedH = 0
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                val vw = right - left
                val vh = bottom - top
                if (vw > 0 && vh > 0 && (vw != appliedW || vh != appliedH)) {
                    appliedW = vw
                    appliedH = vh
                    val maxRenderWidth = 960
                    if (vw > maxRenderWidth) {
                        val scale = maxRenderWidth.toFloat() / vw.toFloat()
                        holder.setFixedSize(maxRenderWidth, (vh * scale).toInt().coerceAtLeast(360))
                    }
                }
            }
        }
    }

    DisposableEffect(glView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        glView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }

    BackHandler {
        if (snapshot.phase == RacePhase.FINISHED) {
            onExitRace()
        } else {
            onSetPaused(!snapshot.isPaused)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize()
        )

        SinglePlayerBlurHud(
            simulation = simulation,
            snapshot = snapshot,
            controlScheme = controlScheme,
            autoAccelerate = profile.autoAccelerate,
            connectedInput = connectedInput,
            onSteer = onP1Steer,
            onAccelerate = onP1Accelerate,
            onBrakeDrift = onP1BrakeDrift,
            onFireForward = onP1FireForward,
            onFireBackward = onP1FireBackward,
            onSwapSlot = onP1SwapSlot,
            onDropSlot = onP1DropSlot,
            onPause = { onSetPaused(true) }
        )

        if (snapshot.phase == RacePhase.COUNTDOWN) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.78f),
                    shape = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp),
                    border = BorderStroke(2.dp, NeonMagenta)
                ) {
                    Text(
                        text = if (snapshot.countdownSeconds > 0) "${snapshot.countdownSeconds}" else "VAI!",
                        style = MaterialTheme.typography.displayLarge,
                        color = if (snapshot.countdownSeconds == 1) ElectricCyan else TurboAmber,
                        modifier = Modifier.padding(horizontal = 36.dp, vertical = 18.dp)
                    )
                }
            }
        }

        if (snapshot.isPaused && snapshot.phase != RacePhase.FINISHED) {
            PauseOverlay(
                controlScheme = controlScheme,
                connectedInput = connectedInput,
                onResume = { onSetPaused(false) },
                onRestart = onRestartRace,
                onToggleControlScheme = onToggleControlScheme,
                onRecalibrateGyro = onRecalibrateGyro,
                onExitRace = onExitRace
            )
        }

        if (snapshot.phase == RacePhase.FINISHED) {
            RaceResultsOverlay(
                snapshot = snapshot,
                onRestart = onRestartRace,
                onExitToMenu = onExitRace
            )
        }
    }
}

@Composable
private fun SinglePlayerBlurHud(
    simulation: RaceSimulation,
    snapshot: RaceSnapshot,
    controlScheme: ControlScheme,
    autoAccelerate: Boolean,
    connectedInput: ConnectedInputStatus,
    onSteer: (Float) -> Unit,
    onAccelerate: (Boolean) -> Unit,
    onBrakeDrift: (Boolean) -> Unit,
    onFireForward: () -> Unit,
    onFireBackward: () -> Unit,
    onSwapSlot: () -> Unit,
    onDropSlot: () -> Unit,
    onPause: () -> Unit
) {
    val p1 = snapshot.racers.firstOrNull { it.playerNumber == 1 } ?: return
    val lockedName = snapshot.racers.getOrNull(p1.lockedTargetIndex)?.name

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.78f),
                        shape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
                        border = BorderStroke(1.5.dp, ElectricCyan)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text("${p1.rank}", style = MaterialTheme.typography.headlineLarge, color = TurboAmber)
                            Text("/12", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("VOLTA ${p1.lap}/${snapshot.track.laps}", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                Text("FÃS +${p1.fansEarned}", style = MaterialTheme.typography.labelSmall, color = NeonMagenta)
                            }
                        }
                    }

                    Surface(
                        color = ObsidianBg.copy(alpha = 0.78f),
                        shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
                        border = BorderStroke(1.dp, if (p1.shieldTimer > 0f) ShieldGreen else HorizonOrange)
                    ) {
                        Column(
                            modifier = Modifier
                                .width(135.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (p1.shieldTimer > 0f) "ESCUDO ATIVO" else "CHASSI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (p1.shieldTimer > 0f) ShieldGreen else TextSecondary
                                )
                                Text(
                                    text = "${((p1.health / p1.maxHealth) * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .background(Color(0xFF20283E), CutCornerShape(2.dp))
                            ) {
                                val hpFrac = (p1.health / p1.maxHealth).coerceIn(0f, 1f)
                                val hpColor = when {
                                    p1.shieldTimer > 0f -> ShieldGreen
                                    hpFrac > 0.45f -> ElectricCyan
                                    else -> ShuntRed
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(hpFrac)
                                        .fillMaxHeight()
                                        .background(hpColor, CutCornerShape(2.dp))
                                )
                            }
                        }
                    }
                }

                ActivePowerEffectsRow(racer = p1)

                connectedInput.summaryLabel?.let { activeLabel ->
                    Text(
                        text = "CONTROLE: ${activeLabel.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ShieldGreen,
                        modifier = Modifier
                            .background(ObsidianBg.copy(alpha = 0.65f), CutCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                snapshot.feedEvents.firstOrNull()?.let { ev ->
                    Text(
                        text = ev.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(ev.accentHex),
                        modifier = Modifier
                            .background(ObsidianBg.copy(alpha = 0.65f), CutCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            IncomingThreatBanner(
                threat = snapshot.p1Threat,
                lockedTargetName = lockedName
            )

            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.78f),
                    shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
                    border = BorderStroke(1.5.dp, if (p1.nitroTimer > 0f) ElectricCyan else NeonMagenta)
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${p1.speedKmh.roundToInt()}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (p1.nitroTimer > 0f) ElectricCyan else TextPrimary
                        )
                        Text("KM/H", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }

                TrackRadarMap(
                    samples = simulation.spline.samples,
                    racers = snapshot.racers
                )

                Surface(
                    color = ObsidianBg.copy(alpha = 0.78f),
                    shape = CutCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan)
                ) {
                    IconButton(
                        onClick = onPause,
                        modifier = Modifier.testTag("pause_race_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Pause,
                            contentDescription = stringResource(R.string.cd_pause_game),
                            tint = TextPrimary
                        )
                    }
                }
            }
        }

        if (p1.isWrecked) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Surface(
                    color = ShuntRed.copy(alpha = 0.85f),
                    shape = CutCornerShape(10.dp)
                ) {
                    Text(
                        text = "CARRO DESTRUÍDO! RETORNANDO...",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            if (controlScheme == ControlScheme.BUTTONS) {
                var leftHeld by remember { mutableStateOf(false) }
                var rightHeld by remember { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HoldTouchPad(
                        label = "◀ ESQ",
                        accent = ElectricCyan,
                        contentDesc = stringResource(R.string.cd_steer_left),
                        onHoldChanged = { held ->
                            leftHeld = held
                            onSteer((if (rightHeld) 1f else 0f) - (if (leftHeld) 1f else 0f))
                        }
                    )
                    HoldTouchPad(
                        label = "DIR ▶",
                        accent = ElectricCyan,
                        contentDesc = stringResource(R.string.cd_steer_right),
                        onHoldChanged = { held ->
                            rightHeld = held
                            onSteer((if (rightHeld) 1f else 0f) - (if (leftHeld) 1f else 0f))
                        }
                    )
                }
            } else {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.72f),
                    shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
                    border = BorderStroke(1.dp, ElectricCyan)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text("GIROSCÓPIO ATIVO", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                        Text("Incline o aparelho para virar", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!autoAccelerate) {
                    HoldTouchPad(
                        label = "ACEL",
                        accent = ShieldGreen,
                        contentDesc = "Acelerar",
                        onHoldChanged = onAccelerate
                    )
                }

                HoldTouchPad(
                    label = "FREIO",
                    accent = TurboAmber,
                    contentDesc = stringResource(R.string.cd_drift_brake),
                    onHoldChanged = onBrakeDrift
                )

                BlurPowerUpBar(
                    racer = p1,
                    compact = false,
                    onFireForward = onFireForward,
                    onFireBackward = onFireBackward,
                    onSwapSlot = onSwapSlot,
                    onDropSlot = onDropSlot
                )
            }
        }
    }
}
