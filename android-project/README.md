# OLED Music Bridge

Native Android Kotlin application + Arduino Uno R3 SSD1306 receiver firmware for displaying active music playback from any third-party Android media player over USB OTG.

## Target Hardware & OS
- **Phone**: Realme Narzo N53 (Android 15) or any Android 8.0+ (API 26–35) phone with USB OTG Host support
- **Microcontroller**: Arduino Uno R3 (ATmega16U2 USB-to-Serial)
- **Display**: 0.96-inch 128×64 monochrome I2C OLED (SSD1306, `0x3C`)

## 1. Building the Android APK
1. Open the `android-project/` folder in **Android Studio Ladybug (2024.2+)** or newer.
2. Let Gradle sync (`compileSdk = 35`, `minSdk = 26`, Kotlin `2.0.21`, Jetpack Compose Material 3, `com.github.felHR85:UsbSerial:6.1.0` via JitPack).
3. Build a debug APK directly from Android Studio (**Build → Build Bundle(s) / APK(s) → Build APK(s)**) or via terminal:
   ```bash
   cd android-project
   gradle assembleDebug
   # Output: app/build/outputs/apk/debug/app-debug.apk
   ```
   *(If using the Gradle Wrapper in an environment with `gradle wrapper` initialized, run `./gradlew assembleDebug`.)*

## 2. Flashing the Arduino Uno R3
1. Open `arduino/oled_music_bridge/oled_music_bridge.ino` in the **Arduino IDE**.
2. Install libraries via **Tools → Manage Libraries**:
   - `Adafruit SSD1306`
   - `Adafruit GFX Library`
3. Wire the 0.96" OLED to Arduino Uno R3:
   - `VCC` → `5V` (or `3.3V` depending on module)
   - `GND` → `GND`
   - `SDA` → `A4`
   - `SCL` → `A5`
4. Select **Board: Arduino Uno** and upload the sketch.

## 3. Phone Setup (Realme Narzo N53 / Android 15)
1. Enable **OTG Connection** under *Settings → Additional Settings → OTG Connection*.
2. Install and open **OLED Music Bridge**.
3. Tap **Enable** on **Notification Listener Access**.
   - On Android 13–15 sideloaded APKs, if the toggle is greyed out, open *App Info → ⋮ (top right) → Allow restricted settings* first.
4. Connect the Arduino Uno R3 using a USB-C OTG adapter/cable and accept the USB permission dialog.
5. Start playing music in any third-party music app, or turn on **Sample Test Mode** under **Settings** to test immediately without a music player.

## 4. USB Serial Protocol (9600 baud, 8N1, newline-terminated JSON)
Track update:
```json
{"type":"track","title":"Song Title","artist":"Artist Name","duration":225000,"position":84000,"state":"playing"}
```
Stopped / dismissed:
```json
{"type":"stop"}
```
