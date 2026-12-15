package com.localify.app.domain.bluetooth

/**
 * Menentukan apakah daftar output audio (nilai `AudioDeviceInfo.TYPE_*`) sudah memuat rute media Bluetooth.
 * `ACL_CONNECTED` datang sebelum profil A2DP/LE Audio siap; auto-play harus menunggu rute ini agar suara tidak
 * keluar dari speaker ponsel. Nilai ditulis eksplisit agar dapat diuji tanpa Android framework.
 */
object BluetoothAudioRoute {
    const val TYPE_BLUETOOTH_A2DP = 8   // AudioDeviceInfo.TYPE_BLUETOOTH_A2DP (API 23)
    const val TYPE_BLE_HEADSET = 26     // AudioDeviceInfo.TYPE_BLE_HEADSET (API 31)
    const val TYPE_BLE_SPEAKER = 27     // AudioDeviceInfo.TYPE_BLE_SPEAKER (API 31)

    private val MEDIA_TYPES = setOf(TYPE_BLUETOOTH_A2DP, TYPE_BLE_HEADSET, TYPE_BLE_SPEAKER)

    fun hasBluetoothMediaOutput(outputTypes: Collection<Int>): Boolean = outputTypes.any { it in MEDIA_TYPES }
}
