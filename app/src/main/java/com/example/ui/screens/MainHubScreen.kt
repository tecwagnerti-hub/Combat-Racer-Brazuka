package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.EventProgressEntity
import com.example.data.db.PlayerProfileEntity
import com.example.game.model.AiDifficulty
import com.example.game.model.ControlScheme
import com.example.game.model.GameCatalog
import com.example.game.render.GarageCarPreviewGLView
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HorizonOrange
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurboAmber

@Composable
fun MainHubScreen(
    profile: PlayerProfileEntity,
    selectedDifficulty: AiDifficulty,
    eventProgress: Map<String, EventProgressEntity>,
    onSelectCar: (carId: String, liveryIndex: Int) -> Unit,
    onSelectDifficulty: (AiDifficulty) -> Unit,
    onStartQuickRace: (trackId: String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val selectedCar = GameCatalog.carById(profile.selectedCarId)
    var selectedTrackId by remember { mutableStateOf(GameCatalog.tracks.first().id) }
    val controlLabel = ControlScheme.entries.firstOrNull { it.name == profile.controlScheme }?.label
        ?: ControlScheme.BUTTONS.label

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_lobby),
            contentDescription = stringResource(R.string.cd_hero_banner),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            ObsidianBg.copy(alpha = 0.94f),
                            ObsidianBg.copy(alpha = 0.78f),
                            ObsidianBg.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(width = 6.dp, height = 32.dp)
                            .background(Brush.verticalGradient(listOf(NeonMagenta, ElectricCyan)))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "NITROBLUR HORIZON",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "CORRIDA RÁPIDA • 2 CARROS BLUR EDITION",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HubBadge(Icons.Filled.Bolt, "FÃS", "${profile.totalFans}", NeonMagenta)
                    HubBadge(Icons.Filled.Star, "LUZES", "${profile.totalLights}", TurboAmber)
                    Surface(
                        color = ObsidianCard.copy(alpha = 0.88f),
                        shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .clickable(onClick = onOpenSettings)
                            .testTag("open_settings_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = "Configurações", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(controlLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Focused Split: Left 3D Car Selector (2 Hero Cars) | Right Quick Race Setup
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left: 3D Turntable + 2 Cars Toggle + Livery Swatches
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.86f),
                    shape = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp),
                    border = BorderStroke(1.5.dp, selectedCar.category.accentColor.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // 2 Hero Car Switcher Tabs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GameCatalog.cars.forEach { car ->
                                val active = car.id == selectedCar.id
                                val shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)
                                Surface(
                                    color = if (active) car.category.accentColor else ObsidianCard,
                                    shape = shape,
                                    border = BorderStroke(1.dp, car.category.accentColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(shape)
                                        .clickable { onSelectCar(car.id, 0) }
                                        .testTag("select_car_${car.id}")
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Text(
                                            text = car.category.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) ObsidianBg else car.category.accentColor
                                        )
                                        Text(
                                            text = car.name.uppercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (active) ObsidianBg else TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Live 3D Turntable View
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(vertical = 4.dp)
                        ) {
                            GarageCarPreviewGLView(
                                carSpec = selectedCar,
                                liveryIndex = profile.selectedLiveryIndex,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        // Liveries + Compact Stats
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                selectedCar.liveries.forEachIndexed { idx, pair ->
                                    val active = idx == (profile.selectedLiveryIndex % selectedCar.liveries.size)
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable { onSelectCar(selectedCar.id, idx) }
                                            .testTag("livery_swatch_$idx")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color(pair.first))
                                                .border(
                                                    width = if (active) 3.dp else 1.dp,
                                                    color = if (active) TextPrimary else Color(pair.second),
                                                    shape = CircleShape
                                                )
                                        )
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                StatChip("VEL", "${selectedCar.speed}", ElectricCyan)
                                StatChip("ACEL", "${selectedCar.acceleration}", TurboAmber)
                                StatChip("CURV", "${selectedCar.handling}", NeonMagenta)
                                StatChip("BLIND", "${selectedCar.armor}", HorizonOrange)
                            }
                        }
                    }
                }

                // Right: Track Picker (2 tracks) + Difficulty + Launch CTA
                Surface(
                    color = ObsidianCard.copy(alpha = 0.90f),
                    shape = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp),
                    border = BorderStroke(1.5.dp, ElectricCyan.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("ESCOLHA O CIRCUITO", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                            GameCatalog.tracks.forEach { track ->
                                val active = track.id == selectedTrackId
                                val prog = eventProgress["quick_${track.id}"]
                                val shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)
                                Surface(
                                    color = if (active) ObsidianSurface else ObsidianBg.copy(alpha = 0.75f),
                                    shape = shape,
                                    border = BorderStroke(
                                        width = if (active) 2.dp else 1.dp,
                                        color = if (active) ElectricCyan else Color(0xFF2B3654)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(shape)
                                        .clickable { selectedTrackId = track.id }
                                        .testTag("track_card_${track.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Image(
                                            painter = painterResource(track.bannerRes),
                                            contentDescription = track.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 86.dp, height = 52.dp)
                                                .clip(CutCornerShape(6.dp))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(track.name.uppercase(), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                            Text(
                                                text = "${track.country} • ${track.laps} voltas" +
                                                    (prog?.let { " • Melhor: #${it.bestRank}" } ?: ""),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (prog != null) TurboAmber else TextSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            Text("DIFICULDADE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AiDifficulty.entries.forEach { diff ->
                                    val active = diff == selectedDifficulty
                                    val shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp)
                                    Surface(
                                        color = if (active) NeonMagenta else ObsidianBg,
                                        shape = shape,
                                        border = BorderStroke(1.dp, NeonMagenta),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(shape)
                                            .clickable { onSelectDifficulty(diff) }
                                            .testTag("difficulty_${diff.name}")
                                    ) {
                                        Text(
                                            text = diff.label.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextPrimary,
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = { onStartQuickRace(selectedTrackId) },
                            shape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("start_quick_race_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("LARGAR • CORRIDA RÁPIDA", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

@Composable
private fun HubBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: Color
) {
    Surface(
        color = ObsidianCard.copy(alpha = 0.85f),
        shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(value, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            }
        }
    }
}

@Composable
fun MiniStatBar(label: String, value: Int, color: Color) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text("$value", style = MaterialTheme.typography.labelSmall, color = color)
        }
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(ObsidianBg, CutCornerShape(2.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((value / 100f).coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .background(color, CutCornerShape(2.dp))
            )
        }
    }
}
