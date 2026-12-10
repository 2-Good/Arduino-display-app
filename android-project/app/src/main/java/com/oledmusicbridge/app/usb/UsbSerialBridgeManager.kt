package com.oledmusicbridge.app.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.felhr.usbserial.UsbSerialDevice
import com.felhr.usbserial.UsbSerialInterface
import com.oledmusicbridge.app.model.UsbConnectionState
import com.oledmusicbridge.app.model.UsbDeviceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class UsbSerialBridgeManager(private val context: Context) {

    companion object {
        const val ACTION_USB_PERMISSION = "com.oledmusicbridge.app.USB_PERMISSION"
        private const val UNO_BOOTLOADER_SETTLE_MS = 1850L
    }

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    private val _connectionState = MutableStateFlow<UsbConnectionState>(UsbConnectionState.Disconnected)
    val connectionState: StateFlow<UsbConnectionState> = _connectionState.asStateFlow()

    private val _deviceReadyEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val deviceReadyEvents: SharedFlow<Unit> = _deviceReadyEvents.asSharedFlow()

    private var activeUsbDevice: UsbDevice? = null
    private var usbConnection: UsbDeviceConnection? = null
    private var serialPort: UsbSerialDevice? = null
    private var currentBaudRate: Int = 9600
    private var autoReconnectEnabled: Boolean = true
    private var reconnectJob: Job? = null
    private var isRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                ACTION_USB_PERMISSION -> {
                    val device = extractUsbDevice(intent)
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (granted && device != null) {
                        connectToDevice(device, currentBaudRate)
                    } else if (device != null) {
                        _connectionState.value = UsbConnectionState.DeviceDetected(
                            device = toUsbDeviceInfo(device),
                            hasPermission = false
                        )
                    } else {
                        scanConnectedDevices()
                    }
                }

                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = extractUsbDevice(intent)
                    if (device != null && isSupportedSerialDevice(device)) {
                        handleDeviceAttached(device)
                    } else {
                        scanConnectedDevices()
                    }
                }

                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val detached = extractUsbDevice(intent)
                    if (detached == null || detached.deviceId == activeUsbDevice?.deviceId) {
                        disconnect(userInitiated = false)
                        scanConnectedDevices()
                    }
                }
            }
        }
    }

    fun start(initialBaudRate: Int, autoReconnect: Boolean) {
        currentBaudRate = initialBaudRate
        autoReconnectEnabled = autoReconnect
        if (!isRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_USB_PERMISSION)
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
            ContextCompat.registerReceiver(
                context,
                usbReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            isRegistered = true
        }
        scanConnectedDevices()
    }

    fun updateConfig(baudRate: Int, autoReconnect: Boolean) {
        val baudChanged = baudRate != currentBaudRate
        currentBaudRate = baudRate
        autoReconnectEnabled = autoReconnect

        val currentState = _connectionState.value
        if (baudChanged && currentState is UsbConnectionState.Connected) {
            scope.launch {
                writeMutex.withLock {
                    try {
                        serialPort?.setBaudRate(baudRate)
                        _connectionState.value = currentState.copy(baudRate = baudRate)
                    } catch (e: Exception) {
                        _connectionState.value = UsbConnectionState.Error(
                            message = "Failed to change baud rate: ${e.message ?: "USB error"}",
                            device = currentState.device
                        )
                    }
                }
            }
        }
    }

    fun scanConnectedDevices() {
        val manager = usbManager
        if (manager == null) {
            _connectionState.value = UsbConnectionState.Error("USB Host service unavailable on this device.")
            return
        }

        val current = _connectionState.value
        val activeId = activeUsbDevice?.deviceId
        if (current is UsbConnectionState.Connected && activeId != null) {
            val stillPresent = manager.deviceList.values.any { it.deviceId == activeId }
            if (stillPresent) return
            disconnect(userInitiated = false)
        }

        val candidate = findBestSupportedDevice(manager.deviceList.values)
        if (candidate == null) {
            _connectionState.value = UsbConnectionState.Disconnected
            return
        }

        val hasPerm = manager.hasPermission(candidate)
        _connectionState.value = UsbConnectionState.DeviceDetected(
            device = toUsbDeviceInfo(candidate),
            hasPermission = hasPerm
        )

        if (autoReconnectEnabled && hasPerm) {
            connectToDevice(candidate, currentBaudRate)
        }
    }

    fun requestConnect() {
        val manager = usbManager ?: run {
            _connectionState.value = UsbConnectionState.Error("USB Host API is not available.")
            return
        }

        val candidate = findBestSupportedDevice(manager.deviceList.values)
        if (candidate == null) {
            _connectionState.value = UsbConnectionState.Disconnected
            return
        }

        if (manager.hasPermission(candidate)) {
            connectToDevice(candidate, currentBaudRate)
        } else {
            val intent = Intent(ACTION_USB_PERMISSION).apply {
                setPackage(context.packageName)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, 0, intent, flags)
            _connectionState.value = UsbConnectionState.DeviceDetected(
                device = toUsbDeviceInfo(candidate),
                hasPermission = false
            )
            manager.requestPermission(candidate, pendingIntent)
        }
    }

    private fun handleDeviceAttached(device: UsbDevice) {
        val manager = usbManager ?: return
        val hasPerm = manager.hasPermission(device)
        _connectionState.value = UsbConnectionState.DeviceDetected(
            device = toUsbDeviceInfo(device),
            hasPermission = hasPerm
        )
        if (autoReconnectEnabled) {
            if (hasPerm) {
                connectToDevice(device, currentBaudRate)
            } else {
                requestConnect()
            }
        }
    }

    private fun connectToDevice(device: UsbDevice, baudRate: Int) {
        val manager = usbManager ?: return
        val info = toUsbDeviceInfo(device)
        _connectionState.value = UsbConnectionState.Connecting(info)

        scope.launch {
            writeMutex.withLock {
                closeSerialHandlesOnly()
                try {
                    val connection = manager.openDevice(device)
                    if (connection == null) {
                        _connectionState.value = UsbConnectionState.Error(
                            message = "Could not open USB connection. Check OTG cable and permissions.",
                            device = info
                        )
                        return@withLock
                    }

                    val serial = UsbSerialDevice.createUsbSerialDevice(device, connection)
                    if (serial == null || !serial.open()) {
                        connection.close()
                        _connectionState.value = UsbConnectionState.Error(
                            message = "Unsupported USB serial interface or busy port.",
                            device = info
                        )
                        scheduleAutoReconnectIfEnabled()
                        return@withLock
                    }

                    serial.setBaudRate(baudRate)
                    serial.setDataBits(UsbSerialInterface.DATA_BITS_8)
                    serial.setStopBits(UsbSerialInterface.STOP_BITS_1)
                    serial.setParity(UsbSerialInterface.PARITY_NONE)
                    serial.setFlowControl(UsbSerialInterface.FLOW_CONTROL_OFF)
                    serial.setDTR(true)
                    serial.setRTS(true)
                    serial.read {
                        // Drain incoming Arduino serial debug/ack lines so RX buffer never stalls
                    }

                    activeUsbDevice = device
                    usbConnection = connection
                    serialPort = serial
                    _connectionState.value = UsbConnectionState.Connected(info, baudRate)
                } catch (e: Exception) {
                    closeSerialHandlesOnly()
                    _connectionState.value = UsbConnectionState.Error(
                        message = e.message ?: "Unexpected USB initialization error",
                        device = info
                    )
                    scheduleAutoReconnectIfEnabled()
                    return@withLock
                }
            }

            // Wait for Arduino Uno R3 ATmega16U2 DTR auto-reset bootloader to finish, then trigger sync
            delay(UNO_BOOTLOADER_SETTLE_MS)
            if (_connectionState.value is UsbConnectionState.Connected) {
                _deviceReadyEvents.tryEmit(Unit)
            }
        }
    }

    suspend fun writeLine(line: String): Boolean {
        val payload = if (line.endsWith("\n")) line else "$line\n"
        val bytes = payload.toByteArray(Charsets.UTF_8)

        return writeMutex.withLock {
            val port = serialPort ?: return@withLock false
            if (_connectionState.value !is UsbConnectionState.Connected) return@withLock false
            try {
                port.write(bytes)
                true
            } catch (e: Exception) {
                val deviceInfo = activeUsbDevice?.let { toUsbDeviceInfo(it) }
                closeSerialHandlesOnly()
                _connectionState.value = UsbConnectionState.Error(
                    message = "USB cable disconnected during write (${e.message ?: "I/O error"}).",
                    device = deviceInfo
                )
                scheduleAutoReconnectIfEnabled()
                false
            }
        }
    }

    fun disconnect(userInitiated: Boolean = true) {
        if (userInitiated) {
            reconnectJob?.cancel()
        }
        scope.launch {
            writeMutex.withLock {
                closeSerialHandlesOnly()
                activeUsbDevice = null
                if (userInitiated) {
                    val manager = usbManager
                    val candidate = manager?.let { findBestSupportedDevice(it.deviceList.values) }
                    if (candidate != null) {
                        _connectionState.value = UsbConnectionState.DeviceDetected(
                            device = toUsbDeviceInfo(candidate),
                            hasPermission = manager.hasPermission(candidate)
                        )
                    } else {
                        _connectionState.value = UsbConnectionState.Disconnected
                    }
                } else {
                    _connectionState.value = UsbConnectionState.Disconnected
                }
            }
        }
    }

    fun release() {
        reconnectJob?.cancel()
        if (isRegistered) {
            try {
                context.unregisterReceiver(usbReceiver)
            } catch (_: Exception) {
            }
            isRegistered = false
        }
        closeSerialHandlesOnly()
        activeUsbDevice = null
    }

    private fun closeSerialHandlesOnly() {
        try {
            serialPort?.close()
        } catch (_: Exception) {
        }
        serialPort = null
        try {
            usbConnection?.close()
        } catch (_: Exception) {
        }
        usbConnection = null
    }

    private fun scheduleAutoReconnectIfEnabled() {
        if (!autoReconnectEnabled) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(2500L)
            if (_connectionState.value !is UsbConnectionState.Connected) {
                scanConnectedDevices()
            }
        }
    }

    private fun findBestSupportedDevice(devices: Collection<UsbDevice>): UsbDevice? {
        return devices
            .filter { isSupportedSerialDevice(it) }
            .sortedByDescending { isArduinoUnoR3(it) }
            .firstOrNull()
    }

    private fun isSupportedSerialDevice(device: UsbDevice): Boolean {
        return isArduinoUnoR3(device) || UsbSerialDevice.isSupported(device)
    }

    private fun isArduinoUnoR3(device: UsbDevice): Boolean {
        val vid = device.vendorId
        val pid = device.productId
        return (vid == 0x2341 || vid == 0x2A03) &&
            (pid == 0x0043 || pid == 0x0001 || pid == 0x0243 || pid == 0x0010)
    }

    private fun toUsbDeviceInfo(device: UsbDevice): UsbDeviceInfo {
        val isUno = isArduinoUnoR3(device)
        val driver = when {
            isUno -> "ATmega16U2 CDC-ACM"
            device.vendorId == 0x1A86 -> "CH340 Serial"
            device.vendorId == 0x10C4 -> "CP210x UART"
            device.vendorId == 0x0403 -> "FTDI Serial"
            else -> "USB Serial CDC"
        }
        val mfg = try {
            device.manufacturerName ?: if (isUno) "Arduino LLC" else "USB Serial Device"
        } catch (_: SecurityException) {
            if (isUno) "Arduino LLC" else "USB Serial Device"
        }
        val product = try {
            device.productName ?: if (isUno) "Arduino Uno R3" else "USB OTG Serial Adapter"
        } catch (_: SecurityException) {
            if (isUno) "Arduino Uno R3" else "USB OTG Serial Adapter"
        }
        val serial = try {
            device.serialNumber ?: "N/A"
        } catch (_: SecurityException) {
            "Permission required"
        }

        return UsbDeviceInfo(
            deviceId = device.deviceId,
            deviceName = device.deviceName,
            vendorId = device.vendorId,
            productId = device.productId,
            manufacturerName = mfg,
            productName = product,
            serialNumber = serial,
            driverLabel = driver,
            isArduinoUnoR3 = isUno
        )
    }

    private fun extractUsbDevice(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }
}
