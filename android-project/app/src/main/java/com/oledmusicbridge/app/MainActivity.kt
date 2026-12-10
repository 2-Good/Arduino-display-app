package com.oledmusicbridge.app

import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.oledmusicbridge.app.ui.OledBridgeApp
import com.oledmusicbridge.app.ui.theme.OledMusicBridgeTheme
import com.oledmusicbridge.app.ui.viewmodel.BridgeViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: BridgeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleUsbLaunchIntent(intent)
        setContent {
            OledMusicBridgeTheme {
                OledBridgeApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.refreshPermissionsAndUsb(this)
        handleUsbLaunchIntent(intent)
    }

    private fun handleUsbLaunchIntent(intent: Intent?) {
        if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.connectUsb()
        }
    }
}
