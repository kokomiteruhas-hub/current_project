package com.localify.app

import com.localify.app.domain.bluetooth.BluetoothAudioRoute
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothAudioRouteTest {
    private val builtinSpeaker = 2 // AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
    private val bluetoothSco = 7   // AudioDeviceInfo.TYPE_BLUETOOTH_SCO (panggilan, bukan media)

    @Test fun empty_isNotReady() = assertFalse(BluetoothAudioRoute.hasBluetoothMediaOutput(emptyList()))

    @Test fun speakerOnly_isNotReady() = assertFalse(BluetoothAudioRoute.hasBluetoothMediaOutput(listOf(builtinSpeaker)))

    @Test fun scoOnly_isNotReady() = assertFalse(BluetoothAudioRoute.hasBluetoothMediaOutput(listOf(builtinSpeaker, bluetoothSco)))

    @Test fun a2dp_isReady() = assertTrue(
        BluetoothAudioRoute.hasBluetoothMediaOutput(listOf(builtinSpeaker, BluetoothAudioRoute.TYPE_BLUETOOTH_A2DP))
    )

    @Test fun leAudio_isReady() {
        assertTrue(BluetoothAudioRoute.hasBluetoothMediaOutput(listOf(BluetoothAudioRoute.TYPE_BLE_HEADSET)))
        assertTrue(BluetoothAudioRoute.hasBluetoothMediaOutput(listOf(BluetoothAudioRoute.TYPE_BLE_SPEAKER)))
    }
}
