package com.oledmusicbridge.app

import android.app.Application
import com.oledmusicbridge.app.bridge.BridgeCoordinator
import com.oledmusicbridge.app.data.SettingsRepository
import com.oledmusicbridge.app.usb.UsbSerialBridgeManager

class OledBridgeApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var usbSerialBridgeManager: UsbSerialBridgeManager
        private set

    lateinit var bridgeCoordinator: BridgeCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        usbSerialBridgeManager = UsbSerialBridgeManager(this)
        bridgeCoordinator = BridgeCoordinator(
            context = this,
            settingsRepository = settingsRepository,
            usbManager = usbSerialBridgeManager
        )
    }
}
