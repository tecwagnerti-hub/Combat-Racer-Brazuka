package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.PlayerProfileEntity
import com.example.game.hardware.ConnectedInputStatus
import com.example.game.model.ControlScheme
import com.example.game.model.PowerUpType
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurboAmber

@Composable
fun SettingsDialog(
    profile: PlayerProfileEntity,
    connectedInput: ConnectedInputStatus = ConnectedInputStatus(),
    onSetControlScheme: (ControlScheme) -> Unit,
    onSetGyroSensitivity: (Float) -> Unit,
    onRecalibrateGyro: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onToggleAutoAccel: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val activeControl = ControlScheme.entries.firstOrNull { it.name == profile.controlScheme } ?: ControlScheme.BUTTONS

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ObsidianSurface,
            shape = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp),
            border = BorderStroke(2.dp, ElectricCyan),
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .padding(16.dp)
        ) {
            LazyColumn(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("CONFIGURAÇÕES & POWER-UPS", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta, contentColor = TextPrimary),
                            shape = CutCornerShape(8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("FECHAR", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                item {
                    Text("MODO DE DIREÇÃO (HORIZONTAL)", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ControlScheme.entries.forEach { scheme ->
                            val selected = scheme == activeControl
                            Surface(
                                color = if (selected) ElectricCyan else ObsidianCard,
                                shape = CutCornerShape(8.dp),
                                border = BorderStroke(1.dp, ElectricCyan),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSetControlScheme(scheme) }
                                    .testTag("settings_control_${scheme.name}")
                            ) {
                                Text(
                                    text = scheme.label.uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) ObsidianBg else TextPrimary,
                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 12.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianCard, CutCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sensibilidade do Giroscópio: ${String.format("%.2f", profile.gyroSensitivity)}x", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Button(
                                onClick = onRecalibrateGyro,
                                shape = CutCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TurboAmber, contentColor = ObsidianBg),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("RECALIBRAR", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Slider(
                            value = profile.gyroSensitivity,
                            onValueChange = onSetGyroSensitivity,
                            valueRange = 0.6f..2.2f,
                            colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingSwitchCard(
                            label = "Aceleração Automática",
                            checked = profile.autoAccelerate,
                            onCheckedChange = onToggleAutoAccel,
                            modifier = Modifier.weight(1f)
                        )
                        SettingSwitchCard(
                            label = "Áudio Arcade",
                            checked = profile.soundEnabled,
                            onCheckedChange = onToggleSound,
                            modifier = Modifier.weight(1f)
                        )
                        SettingSwitchCard(
                            label = "Vibração Tátil",
                            checked = profile.vibrationEnabled,
                            onCheckedChange = onToggleVibration,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Surface(
                        color = ObsidianCard,
                        shape = CutCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (connectedInput.devices.isNotEmpty()) ShieldGreen else ElectricCyan.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (connectedInput.hasGamepad) Icons.Filled.Gamepad else Icons.Filled.Keyboard,
                                        contentDescription = null,
                                        tint = if (connectedInput.devices.isNotEmpty()) ShieldGreen else ElectricCyan
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("TECLADO & CONTROLES (PS3 / PS4 / X360)", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                                }
                                Text(
                                    text = connectedInput.summaryLabel?.let { "CONECTADO: $it" } ?: "PLUG & PLAY ATIVO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (connectedInput.devices.isNotEmpty()) ShieldGreen else TextSecondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("TECLADO", style = MaterialTheme.typography.labelSmall, color = TurboAmber)
                                    Text("• Virar: A / D ou ◀ / ▶", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("• Acelerar / Freio: W / S ou ▲ / ▼", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("• Disparar / Trás: Espaço / K (ou Ctrl)", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("• Trocar / Descartar / Pausa: Q • X • Esc", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("PS3 / PS4 / XBOX 360", style = MaterialTheme.typography.labelSmall, color = NeonMagenta)
                                    Text("• Virar: Analógico Esq. ou D-Pad", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("• Acelerar / Freio: R2 (RT) / L2 (LT) ou ✕ (A) / □ (X)", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("• Disparar / Trás: R1 (RB) ou ○ (B) / L1 (LB)", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                    Text("• Trocar / Descartar / Pausa: △ (Y) • Select • Start", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                }
                            }
                        }
                    }
                }

                item {
                    Text("ARSENAL DE 8 POWER-UPS (ESTILO BLUR)", style = MaterialTheme.typography.labelSmall, color = NeonMagenta)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PowerUpType.entries.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { p ->
                                    Surface(
                                        color = ObsidianCard,
                                        shape = CutCornerShape(8.dp),
                                        border = BorderStroke(1.dp, p.composeColor.copy(alpha = 0.65f)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .background(p.composeColor, CutCornerShape(4.dp))
                                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                            ) {
                                                Text(p.shortCode, style = MaterialTheme.typography.labelSmall, color = ObsidianBg)
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(p.title, style = MaterialTheme.typography.labelLarge, color = p.composeColor)
                                                Text(p.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                            }
                                        }
                                    }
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
private fun SettingSwitchCard(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianCard,
        shape = CutCornerShape(10.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
