package com.example

import android.view.InputDevice
import android.view.KeyEvent
import com.example.game.hardware.ExternalDeviceKind
import com.example.game.hardware.ExternalInputStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalInputTest {

    @Test
    fun deviceClassificationIdentifiesPs3Ps4Xbox360AndKeyboard() {
        val ps3 = ExternalInputStateMachine.classifyDevice(
            name = "Sony PLAYSTATION(R)3 Controller",
            vendorId = 0x054C,
            productId = 0x0268,
            sources = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK,
            hasKeyboardKeys = false
        )
        assertEquals(ExternalDeviceKind.PS3, ps3)

        val ps4 = ExternalInputStateMachine.classifyDevice(
            name = "Wireless Controller",
            vendorId = 0x054C,
            productId = 0x09CC,
            sources = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK,
            hasKeyboardKeys = false
        )
        assertEquals(ExternalDeviceKind.PS4, ps4)

        val x360 = ExternalInputStateMachine.classifyDevice(
            name = "Microsoft X-Box 360 pad",
            vendorId = 0x045E,
            productId = 0x028E,
            sources = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK,
            hasKeyboardKeys = false
        )
        assertEquals(ExternalDeviceKind.XBOX_360, x360)

        val kb = ExternalInputStateMachine.classifyDevice(
            name = "USB Keyboard",
            vendorId = 0x1234,
            productId = 0x5678,
            sources = InputDevice.SOURCE_KEYBOARD,
            hasKeyboardKeys = true
        )
        assertEquals(ExternalDeviceKind.KEYBOARD, kb)
    }

    @Test
    fun keyboardControlsSteerAccelerateFireAndSuppressKeyRepeat() {
        var forwardFires = 0
        var backwardFires = 0
        var swaps = 0
        var drops = 0
        var pauses = 0

        val sm = ExternalInputStateMachine(
            onFireForward = { forwardFires++ },
            onFireBackward = { backwardFires++ },
            onSwapSlot = { swaps++ },
            onDropSlot = { drops++ },
            onTogglePause = { pauses++ }
        )

        // Ignored outside race
        assertFalse(sm.handleKey(KeyEvent.KEYCODE_SPACE, isDown = true, repeatCount = 0, inRace = false, isPaused = false))
        assertEquals(0, forwardFires)

        // Steer A/D + W/S
        assertTrue(sm.handleKey(KeyEvent.KEYCODE_A, isDown = true, repeatCount = 0, inRace = true, isPaused = false))
        assertEquals(-1f, sm.currentSteer(), 0.001f)
        assertTrue(sm.handleKey(KeyEvent.KEYCODE_D, isDown = true, repeatCount = 0, inRace = true, isPaused = false))
        assertEquals(0f, sm.currentSteer(), 0.001f) // Both held cancel cleanly
        assertTrue(sm.handleKey(KeyEvent.KEYCODE_A, isDown = false, repeatCount = 0, inRace = true, isPaused = false))
        assertEquals(1f, sm.currentSteer(), 0.001f)

        assertTrue(sm.handleKey(KeyEvent.KEYCODE_W, isDown = true, repeatCount = 0, inRace = true, isPaused = false))
        assertTrue(sm.isAccelerating())
        assertTrue(sm.handleKey(KeyEvent.KEYCODE_S, isDown = true, repeatCount = 0, inRace = true, isPaused = false))
        assertTrue(sm.isBrakingOrDrifting())

        // Fire forward with repeatCount > 0 suppressed
        sm.handleKey(KeyEvent.KEYCODE_SPACE, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        sm.handleKey(KeyEvent.KEYCODE_SPACE, isDown = true, repeatCount = 1, inRace = true, isPaused = false)
        assertEquals(1, forwardFires)

        sm.handleKey(KeyEvent.KEYCODE_K, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        sm.handleKey(KeyEvent.KEYCODE_Q, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        sm.handleKey(KeyEvent.KEYCODE_X, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        sm.handleKey(KeyEvent.KEYCODE_ESCAPE, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        assertEquals(1, backwardFires)
        assertEquals(1, swaps)
        assertEquals(1, drops)
        assertEquals(1, pauses)

        // While paused, Esc resumes, while gameplay actions are ignored
        assertFalse(sm.handleKey(KeyEvent.KEYCODE_SPACE, isDown = true, repeatCount = 0, inRace = true, isPaused = true))
        assertEquals(1, forwardFires)
        assertTrue(sm.handleKey(KeyEvent.KEYCODE_ESCAPE, isDown = true, repeatCount = 0, inRace = true, isPaused = true))
        assertEquals(2, pauses)
    }

    @Test
    fun gamepadStickDeadzoneTriggersAndButtonsWorkAcrossPs3Ps4Xbox360() {
        var forwardFires = 0
        var backwardFires = 0
        var swaps = 0
        var drops = 0
        var pauses = 0

        val sm = ExternalInputStateMachine(
            onFireForward = { forwardFires++ },
            onFireBackward = { backwardFires++ },
            onSwapSlot = { swaps++ },
            onDropSlot = { drops++ },
            onTogglePause = { pauses++ }
        )

        // Small stick drift inside deadzone -> 0
        sm.handleMotion(rawStickX = 0.09f, rawHatX = 0f, rawHatY = 0f, rawRTrigger = 0f, rawLTrigger = 0f)
        assertEquals(0f, sm.currentSteer(), 0.001f)
        assertFalse(sm.isAccelerating())

        // Full analog right stick & RT gas
        sm.handleMotion(rawStickX = 1.0f, rawHatX = 0f, rawHatY = 0f, rawRTrigger = 0.85f, rawLTrigger = 0f)
        assertEquals(1.0f, sm.currentSteer(), 0.001f)
        assertTrue(sm.isAccelerating())
        assertFalse(sm.isBrakingOrDrifting())

        // D-Pad Hat left fallback when stick centered + LT brake
        sm.handleMotion(rawStickX = 0f, rawHatX = -1.0f, rawHatY = 0f, rawRTrigger = 0f, rawLTrigger = 0.70f)
        assertEquals(-1.0f, sm.currentSteer(), 0.001f)
        assertFalse(sm.isAccelerating())
        assertTrue(sm.isBrakingOrDrifting())

        // PS3 / PS4 digital R2 / L2 + R1 / L1 / Triangle(Y) / Select / Start
        sm.handleMotion(0f, 0f, 0f, 0f, 0f)
        sm.handleKey(KeyEvent.KEYCODE_BUTTON_R2, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        assertTrue(sm.isAccelerating())
        sm.handleKey(KeyEvent.KEYCODE_BUTTON_R1, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        sm.handleKey(KeyEvent.KEYCODE_BUTTON_L1, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        sm.handleKey(KeyEvent.KEYCODE_BUTTON_Y, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        sm.handleKey(KeyEvent.KEYCODE_BUTTON_SELECT, isDown = true, repeatCount = 0, inRace = true, isPaused = false)
        sm.handleKey(KeyEvent.KEYCODE_BUTTON_START, isDown = true, repeatCount = 0, inRace = true, isPaused = false)

        assertEquals(1, forwardFires)
        assertEquals(1, backwardFires)
        assertEquals(1, swaps)
        assertEquals(1, drops)
        assertEquals(1, pauses)
    }
}
