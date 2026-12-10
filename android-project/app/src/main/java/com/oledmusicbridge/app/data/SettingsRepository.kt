package com.oledmusicbridge.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.oledmusicbridge.app.model.BridgeSettings
import com.oledmusicbridge.app.model.OledDisplayMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bridgeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "oled_music_bridge_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BAUD_RATE = intPreferencesKey("baud_rate")
        val UPDATE_INTERVAL_MS = longPreferencesKey("update_interval_ms")
        val SELECTED_APP_PACKAGE = stringPreferencesKey("selected_app_package")
        val AUTO_CONNECT_USB = booleanPreferencesKey("auto_connect_usb")
        val OLED_MODE = stringPreferencesKey("oled_display_mode")
    }

    val settingsFlow: Flow<BridgeSettings> = context.bridgeDataStore.data.map { prefs ->
        val modeWire = prefs[Keys.OLED_MODE] ?: OledDisplayMode.SPECTRUM.wireValue
        val mode = OledDisplayMode.entries.firstOrNull { it.wireValue == modeWire }
            ?: OledDisplayMode.SPECTRUM

        BridgeSettings(
            baudRate = prefs[Keys.BAUD_RATE] ?: 9600,
            updateIntervalMs = (prefs[Keys.UPDATE_INTERVAL_MS] ?: 1000L).coerceIn(500L, 5000L),
            selectedAppPackage = prefs[Keys.SELECTED_APP_PACKAGE]?.takeIf { it.isNotBlank() },
            autoConnectUsb = prefs[Keys.AUTO_CONNECT_USB] ?: true,
            oledMode = mode
        )
    }

    suspend fun setBaudRate(baudRate: Int) {
        context.bridgeDataStore.edit { prefs ->
            prefs[Keys.BAUD_RATE] = baudRate
        }
    }

    suspend fun setUpdateIntervalMs(intervalMs: Long) {
        context.bridgeDataStore.edit { prefs ->
            prefs[Keys.UPDATE_INTERVAL_MS] = intervalMs.coerceIn(500L, 5000L)
        }
    }

    suspend fun setSelectedAppPackage(packageName: String?) {
        context.bridgeDataStore.edit { prefs ->
            if (packageName.isNullOrBlank()) {
                prefs.remove(Keys.SELECTED_APP_PACKAGE)
            } else {
                prefs[Keys.SELECTED_APP_PACKAGE] = packageName
            }
        }
    }

    suspend fun setAutoConnectUsb(enabled: Boolean) {
        context.bridgeDataStore.edit { prefs ->
            prefs[Keys.AUTO_CONNECT_USB] = enabled
        }
    }

    suspend fun setOledMode(mode: OledDisplayMode) {
        context.bridgeDataStore.edit { prefs ->
            prefs[Keys.OLED_MODE] = mode.wireValue
        }
    }
}
