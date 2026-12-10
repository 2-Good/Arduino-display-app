package com.oledmusicbridge.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oledmusicbridge.app.model.UsbConnectionState
import com.oledmusicbridge.app.ui.components.CleanNowPlayingCard
import com.oledmusicbridge.app.ui.theme.BridgeColors
import com.oledmusicbridge.app.ui.viewmodel.BridgeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OledBridgeApp(viewModel: BridgeViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showMinimalSettings by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndUsb(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val openNotificationAccess = {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    Scaffold(
        containerColor = BridgeColors.VoidBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "OLED Music Bridge",
                        style = MaterialTheme.typography.titleMedium,
                        color = BridgeColors.TextPrimary
                    )
                },
                actions = {
                    IconButton(onClick = { showMinimalSettings = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "USB & App Settings",
                            tint = BridgeColors.TextSecondary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BridgeColors.VoidBlack
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BridgeColors.VoidBlack)
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // One clean minimal status bar: automatic USB OTG + notification access prompt only when needed
                if (!uiState.notificationPermissionGranted) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = BridgeColors.CardNavy,
                        border = BorderStroke(1.dp, BridgeColors.BorderNavy)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Allow Notification Access once to read songs",
                                style = MaterialTheme.typography.bodySmall,
                                color = BridgeColors.TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = openNotificationAccess,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BridgeColors.ElectricBlue,
                                    contentColor = Color.White
                                )
                            ) {
                                Text("Allow")
                            }
                        }
                    }
                }

                // Core UI: Song name + Artist on Left, Artwork on Right, Glowing Moving Progress Line at Bottom
                CleanNowPlayingCard(nowPlaying = uiState.nowPlaying)

                // Quiet single-line USB OTG status (auto-connects when plugged in)
                val usbLineText = when (val usb = uiState.usbState) {
                    is UsbConnectionState.Connected ->
                        "Arduino connected · sending live over USB (${usb.baudRate} baud)"
                    is UsbConnectionState.Connecting ->
                        "Connecting to Arduino..."
                    is UsbConnectionState.DeviceDetected ->
                        if (usb.hasPermission) "Arduino detected · connecting..."
                        else "Tap Grant USB once to start sending to display"
                    is UsbConnectionState.Error -> usb.message
                    UsbConnectionState.Disconnected ->
                        "Plug Arduino Uno via USB OTG to show on OLED"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = usbLineText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.usbState is UsbConnectionState.Connected) {
                            BridgeColors.EmeraldActive
                        } else {
                            BridgeColors.TextMuted
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.usbState is UsbConnectionState.DeviceDetected &&
                        !(uiState.usbState as UsbConnectionState.DeviceDetected).hasPermission
                    ) {
                        OutlinedButton(onClick = viewModel::connectUsb) {
                            Text("Grant USB")
                        }
                    }
                }
            }
        }
    }

    if (showMinimalSettings) {
        ModalBottomSheet(
            onDismissRequest = { showMinimalSettings = false },
            containerColor = BridgeColors.DeepNavy
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Bridge Settings",
                    style = MaterialTheme.typography.titleMedium,
                    color = BridgeColors.TextPrimary
                )
                Text(
                    text = "Plug Arduino Uno R3 via USB OTG and play music in any app. Baud rate defaults to 9600 to match the Arduino sketch.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BridgeColors.TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(9600, 115200).forEach { baud ->
                        val selected = uiState.settings.baudRate == baud
                        if (selected) {
                            Button(
                                onClick = { viewModel.setBaudRate(baud) },
                                colors = ButtonDefaults.buttonColors(containerColor = BridgeColors.ElectricBlue)
                            ) {
                                Text("$baud baud")
                            }
                        } else {
                            OutlinedButton(onClick = { viewModel.setBaudRate(baud) }) {
                                Text("$baud baud")
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = openNotificationAccess,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Notification Access Settings")
                }
            }
        }
    }
}
