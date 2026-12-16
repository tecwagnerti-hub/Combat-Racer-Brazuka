package com.example.game.hardware

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sign

enum class ExternalDeviceKind(val label: String) {
    PS3("DualShock 3 (PS3)"),
    PS4("DualShock 4 (PS4)"),
    XBOX_360("Xbox 360"),
    GAMEPAD("Joystick"),
    KEYBOARD("Teclado")
}

data class ConnectedInputDevice(
    val id: Int,
    val name: String,
    val kind: ExternalDeviceKind
)

data class ConnectedInputStatus(
    val devices: List<ConnectedInputDevice> = emptyList(),
    val lastActiveKind: ExternalDeviceKind? = null
) {
    val hasGamepad: Boolean
        get() = devices.any { it.kind != ExternalDeviceKind.KEYBOARD }

    val hasKeyboard: Boolean
        get() = devices.any { it.kind == ExternalDeviceKind.KEYBOARD }

    val summaryLabel: String?
        get() = lastActiveKind?.label ?: devices.firstOrNull()?.kind?.label
}

/**
 * Pure, framework-independent state machine for keyboard & PS3 / PS4 / Xbox 360 controller inputs.
 */
class ExternalInputStateMachine(
    private val onFireForward: () -> Unit = {},
    private val onFireBackward: () -> Unit = {},
    private val onSwapSlot: () -> Unit = {},
    private val onDropSlot: () -> Unit = {},
    private val onTogglePause: () -> Unit = {}
) {
    // Digital keyboard holds
    private var keyLeft = false
    private var keyRight = false
    private var keyUp = false
    private var keyDown = false

    // Digital gamepad holds (PS3 / PS4 / X360)
    private var padDpadLeft = false
    private var padDpadRight = false
    private var padAccelerateBtn = false
    private var padBrakeBtn = false
    private var padR2Btn = false
    private var padL2Btn = false

    // Analog gamepad axes
    private var stickX = 0f
    private var hatX = 0f
    private var hatY = 0f
    private var rTrigger = 0f
    private var lTrigger = 0f

    fun reset() {
        keyLeft = false
        keyRight = false
        keyUp = false
        keyDown = false
        padDpadLeft = false
        padDpadRight = false
        padAccelerateBtn = false
        padBrakeBtn = false
        padR2Btn = false
        padL2Btn = false
        stickX = 0f
        hatX = 0f
        hatY = 0f
        rTrigger = 0f
        lTrigger = 0f
    }

    fun currentSteer(): Float {
        val kSteer = (if (keyRight) 1f else 0f) - (if (keyLeft) 1f else 0f)
        val dSteer = (if (padDpadRight) 1f else 0f) - (if (padDpadLeft) 1f else 0f)
        return when {
            abs(stickX) > 0.01f -> stickX.coerceIn(-1f, 1f)
            abs(hatX) > 0.25f -> hatX.coerceIn(-1f, 1f)
            dSteer != 0f -> dSteer
            else -> kSteer
        }
    }

    fun isAccelerating(): Boolean =
        keyUp || padAccelerateBtn || padR2Btn || rTrigger > 0.14f

    fun isBrakingOrDrifting(): Boolean =
        keyDown || padBrakeBtn || padL2Btn || lTrigger > 0.14f

    /**
     * Handles a KeyEvent. Returns true if the event belongs to racing/pause bindings and was consumed.
     */
    fun handleKey(
        keyCode: Int,
        isDown: Boolean,
        repeatCount: Int,
        inRace: Boolean,
        isPaused: Boolean
    ): Boolean {
        // Pause toggle works during race & while paused
        if (keyCode == KeyEvent.KEYCODE_BUTTON_START ||
            keyCode == KeyEvent.KEYCODE_MENU ||
            keyCode == KeyEvent.KEYCODE_P ||
            keyCode == KeyEvent.KEYCODE_ESCAPE
        ) {
            if (!inRace) return false
            if (isDown && repeatCount == 0) {
                onTogglePause()
            }
            return true
        }

        if (!inRace || isPaused) return false

        return when (keyCode) {
            // Steering: Keyboard A/D & Arrows + Gamepad D-Pad
            KeyEvent.KEYCODE_A -> {
                keyLeft = isDown; true
            }
            KeyEvent.KEYCODE_D -> {
                keyRight = isDown; true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                padDpadLeft = isDown; true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                padDpadRight = isDown; true
            }

            // Accelerate: Keyboard W / Up + Gamepad R2 / RT / A(✕)
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> {
                keyUp = isDown; true
            }
            KeyEvent.KEYCODE_BUTTON_A -> {
                padAccelerateBtn = isDown; true
            }
            KeyEvent.KEYCODE_BUTTON_R2 -> {
                padR2Btn = isDown; true
            }

            // Brake / Drift: Keyboard S / Down / Shift + Gamepad L2 / LT / X(□)
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> {
                keyDown = isDown; true
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                padBrakeBtn = isDown; true
            }
            KeyEvent.KEYCODE_BUTTON_L2 -> {
                padL2Btn = isDown; true
            }

            // Fire Forward: Space / Enter / J / F + Gamepad R1(RB) / B(○)
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_F,
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_B -> {
                if (isDown && repeatCount == 0) onFireForward()
                true
            }

            // Fire Backward: K / B / Ctrl + Gamepad L1(LB)
            KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_B,
            KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT,
            KeyEvent.KEYCODE_BUTTON_L1 -> {
                if (isDown && repeatCount == 0) onFireBackward()
                true
            }

            // Swap Slot: Q / E / Tab + Gamepad Y(△)
            KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (isDown && repeatCount == 0) onSwapSlot()
                true
            }

            // Drop Slot: X / Backspace / Del + Gamepad Select / R3
            KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_FORWARD_DEL,
            KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_THUMBR -> {
                if (isDown && repeatCount == 0) onDropSlot()
                true
            }

            else -> false
        }
    }

    fun handleMotion(
        rawStickX: Float,
        rawHatX: Float,
        rawHatY: Float,
        rawRTrigger: Float,
        rawLTrigger: Float,
        deadzone: Float = 0.14f
    ) {
        stickX = normalizeAxis(rawStickX, deadzone)
        hatX = if (abs(rawHatX) > 0.25f) sign(rawHatX) else 0f
        hatY = if (abs(rawHatY) > 0.25f) sign(rawHatY) else 0f
        rTrigger = rawRTrigger.coerceIn(0f, 1f)
        lTrigger = rawLTrigger.coerceIn(0f, 1f)
    }

    companion object {
        fun normalizeAxis(value: Float, deadzone: Float): Float {
            val mag = abs(value)
            if (mag <= deadzone) return 0f
            return sign(value) * ((mag - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
        }

        fun classifyDevice(name: String, vendorId: Int, productId: Int, sources: Int, hasKeyboardKeys: Boolean): ExternalDeviceKind? {
            val lower = name.lowercase()
            val isGamepad = (sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

            if (isGamepad) {
                return when {
                    // Sony PS3 DualShock 3 / SIXAXIS
                    (vendorId == 0x054C && productId == 0x0268) ||
                        lower.contains("playstation(r)3") ||
                        lower.contains("dualshock 3") ||
                        lower.contains("sixaxis") ||
                        lower.contains("ps3") -> ExternalDeviceKind.PS3

                    // Sony PS4 DualShock 4
                    (vendorId == 0x054C && (productId == 0x05C4 || productId == 0x09CC || productId == 0x0BA0)) ||
                        lower.contains("dualshock 4") ||
                        lower.contains("dualsense") ||
                        lower.contains("wireless controller") ||
                        lower.contains("ps4") -> ExternalDeviceKind.PS4

                    // Microsoft Xbox 360 / X-Input
                    (vendorId == 0x045E && (productId == 0x028E || productId == 0x02A1 || productId == 0x028F)) ||
                        lower.contains("xbox 360") ||
                        lower.contains("x-box 360") ||
                        lower.contains("xbox") ||
                        lower.contains("xinput") -> ExternalDeviceKind.XBOX_360

                    else -> ExternalDeviceKind.GAMEPAD
                }
            }

            if ((sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD && hasKeyboardKeys) {
                return ExternalDeviceKind.KEYBOARD
            }
            return null
        }
    }
}

class ExternalInputManager(
    context: Context,
    onFireForward: () -> Unit,
    onFireBackward: () -> Unit,
    onSwapSlot: () -> Unit,
    onDropSlot: () -> Unit,
    onTogglePause: () -> Unit
) : InputManager.InputDeviceListener {

    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    val state = ExternalInputStateMachine(
        onFireForward = onFireForward,
        onFireBackward = onFireBackward,
        onSwapSlot = onSwapSlot,
        onDropSlot = onDropSlot,
        onTogglePause = onTogglePause
    )

    private val _status = MutableStateFlow(ConnectedInputStatus())
    val status: StateFlow<ConnectedInputStatus> = _status.asStateFlow()

    init {
        inputManager.registerInputDeviceListener(this, null)
        refreshDevices()
    }

    fun resetHeldStates() {
        state.reset()
    }

    fun release() {
        inputManager.unregisterInputDeviceListener(this)
        state.reset()
    }

    override fun onInputDeviceAdded(deviceId: Int) = refreshDevices()
    override fun onInputDeviceRemoved(deviceId: Int) {
        state.reset()
        refreshDevices()
    }
    override fun onInputDeviceChanged(deviceId: Int) = refreshDevices()

    private fun refreshDevices() {
        val list = mutableListOf<ConnectedInputDevice>()
        for (id in InputDevice.getDeviceIds()) {
            val dev = InputDevice.getDevice(id) ?: continue
            if (dev.isVirtual) continue
            val hasKbKeys = dev.hasKeys(KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_SPACE).all { it }
            val kind = ExternalInputStateMachine.classifyDevice(
                name = dev.name ?: "",
                vendorId = dev.vendorId,
                productId = dev.productId,
                sources = dev.sources,
                hasKeyboardKeys = hasKbKeys
            ) ?: continue
            list.add(ConnectedInputDevice(id = id, name = dev.name ?: kind.label, kind = kind))
        }
        val prevLast = _status.value.lastActiveKind
        val stillPresent = prevLast != null && list.any { it.kind == prevLast }
        _status.value = ConnectedInputStatus(
            devices = list,
            lastActiveKind = if (stillPresent) prevLast else list.firstOrNull()?.kind
        )
    }

    fun onKeyEvent(event: KeyEvent, inRace: Boolean, isPaused: Boolean): Boolean {
        val isDown = event.action == KeyEvent.ACTION_DOWN
        val isUp = event.action == KeyEvent.ACTION_UP
        if (!isDown && !isUp) return false

        val handled = state.handleKey(
            keyCode = event.keyCode,
            isDown = isDown,
            repeatCount = event.repeatCount,
            inRace = inRace,
            isPaused = isPaused
        )
        if (handled && isDown) {
            markActiveDevice(event.device)
        }
        return handled
    }

    fun onGenericMotionEvent(event: MotionEvent, inRace: Boolean, isPaused: Boolean): Boolean {
        if (!inRace || isPaused) return false
        val isJoystick = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        if (!isJoystick || event.action != MotionEvent.ACTION_MOVE) return false

        val dev = event.device
        val xRange = dev?.getMotionRange(MotionEvent.AXIS_X, event.source)
        val deadzone = maxOf(0.14f, xRange?.flat ?: 0f)

        val stickX = getCenteredAxis(event, dev, MotionEvent.AXIS_X, deadzone)
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)

        val rTrig = maxOf(
            readTriggerAxis(event, dev, MotionEvent.AXIS_RTRIGGER),
            readTriggerAxis(event, dev, MotionEvent.AXIS_GAS)
        )
        val lTrig = maxOf(
            readTriggerAxis(event, dev, MotionEvent.AXIS_LTRIGGER),
            readTriggerAxis(event, dev, MotionEvent.AXIS_BRAKE)
        )

        state.handleMotion(
            rawStickX = stickX,
            rawHatX = hatX,
            rawHatY = hatY,
            rawRTrigger = rTrig,
            rawLTrigger = lTrig,
            deadzone = deadzone
        )
        if (abs(stickX) > 0.2f || abs(hatX) > 0.2f || rTrig > 0.2f || lTrig > 0.2f) {
            markActiveDevice(dev)
        }
        return true
    }

    private fun getCenteredAxis(event: MotionEvent, dev: InputDevice?, axis: Int, flat: Float): Float {
        val value = event.getAxisValue(axis)
        val range = dev?.getMotionRange(axis, event.source)
        val minFlat = if (range != null) maxOf(flat, range.flat) else flat
        return if (abs(value) > minFlat) value else 0f
    }

    private fun readTriggerAxis(event: MotionEvent, dev: InputDevice?, axis: Int): Float {
        val range = dev?.getMotionRange(axis, event.source) ?: return event.getAxisValue(axis).coerceIn(0f, 1f)
        val raw = event.getAxisValue(axis)
        // Some PS3/PS4 drivers report triggers in [-1..1] where -1 is released and +1 is full press
        return if (range.min < -0.5f && range.max > 0.5f) {
            ((raw - range.min) / (range.max - range.min)).coerceIn(0f, 1f)
        } else {
            raw.coerceIn(0f, 1f)
        }
    }

    private fun markActiveDevice(dev: InputDevice?) {
        if (dev == null || dev.isVirtual) return
        val hasKbKeys = dev.hasKeys(KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_SPACE).all { it }
        val kind = ExternalInputStateMachine.classifyDevice(
            name = dev.name ?: "",
            vendorId = dev.vendorId,
            productId = dev.productId,
            sources = dev.sources,
            hasKeyboardKeys = hasKbKeys
        ) ?: return
        if (_status.value.lastActiveKind != kind) {
            _status.value = _status.value.copy(lastActiveKind = kind)
        }
    }
}
