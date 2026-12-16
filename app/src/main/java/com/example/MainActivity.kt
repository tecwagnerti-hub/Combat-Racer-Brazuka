package com.example

import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.GameViewModel
import com.example.ui.screens.MainHubScreen
import com.example.ui.screens.RaceScreen
import com.example.ui.screens.SettingsDialog
import com.example.ui.theme.NitroBlurTheme

private const val ROUTE_HUB = "hub"
private const val ROUTE_RACE = "race"

class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureImmersiveLandscape()

        setContent {
            NitroBlurTheme {
                NitroBlurApp(viewModel = viewModel)
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (viewModel.handleExternalKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (viewModel.handleExternalMotionEvent(ev)) {
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun configureImmersiveLandscape() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun NitroBlurApp(viewModel: GameViewModel) {
    val navController = rememberNavController()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val eventProgress by viewModel.eventProgress.collectAsStateWithLifecycle()
    val raceConfig by viewModel.raceConfig.collectAsStateWithLifecycle()
    val raceSnapshot by viewModel.raceSnapshot.collectAsStateWithLifecycle()
    val connectedInput by viewModel.connectedInputStatus.collectAsStateWithLifecycle()

    var showSettings by remember { mutableStateOf(false) }

    NavHost(
        navController = navController,
        startDestination = ROUTE_HUB
    ) {
        composable(ROUTE_HUB) {
            MainHubScreen(
                profile = profile,
                selectedDifficulty = raceConfig.difficulty,
                eventProgress = eventProgress,
                onSelectCar = viewModel::selectCar,
                onSelectDifficulty = viewModel::updateDifficulty,
                onStartQuickRace = { trackId ->
                    viewModel.startQuickRace(trackId)
                    navController.navigate(ROUTE_RACE)
                },
                onOpenSettings = { showSettings = true }
            )
        }

        composable(ROUTE_RACE) {
            val sim = viewModel.getActiveSimulation()
            val snap = raceSnapshot
            if (sim != null && snap != null) {
                RaceScreen(
                    simulation = sim,
                    snapshot = snap,
                    onStepFrame = viewModel::stepSimulationFrame,
                    profile = profile,
                    connectedInput = connectedInput,
                    onP1Steer = viewModel::setP1Steer,
                    onP1Accelerate = viewModel::setP1Accelerate,
                    onP1BrakeDrift = viewModel::setP1BrakeDrift,
                    onP1FireForward = viewModel::triggerP1FireForward,
                    onP1FireBackward = viewModel::triggerP1FireBackward,
                    onP1SwapSlot = viewModel::triggerP1SwapSlot,
                    onP1DropSlot = viewModel::triggerP1DropSlot,
                    onSetPaused = viewModel::setPaused,
                    onToggleControlScheme = viewModel::setControlScheme,
                    onRecalibrateGyro = viewModel::recalibrateGyro,
                    onRestartRace = viewModel::restartRace,
                    onExitRace = {
                        viewModel.stopRace()
                        navController.popBackStack()
                    }
                )
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            profile = profile,
            connectedInput = connectedInput,
            onSetControlScheme = viewModel::setControlScheme,
            onSetGyroSensitivity = viewModel::setGyroSensitivity,
            onRecalibrateGyro = viewModel::recalibrateGyro,
            onToggleSound = viewModel::toggleSound,
            onToggleVibration = viewModel::toggleVibration,
            onToggleAutoAccel = viewModel::setAutoAccelerate,
            onDismiss = { showSettings = false }
        )
    }
}
