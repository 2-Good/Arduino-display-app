/*
 * OLED Music Bridge - Arduino Uno R3 Receiver Sketch
 * Target Hardware:
 *   - Arduino Uno R3 (ATmega328P + ATmega16U2 USB-to-Serial)
 *   - 0.96" 128x64 Monochrome I2C OLED (SSD1306, I2C address 0x3C)
 *
 * Wiring (Arduino Uno R3 -> SSD1306 OLED):
 *   - 5V (or 3.3V per module spec) -> VCC
 *   - GND                          -> GND
 *   - A4 (SDA)                     -> SDA
 *   - A5 (SCL)                     -> SCL
 *
 * Required Libraries (Arduino Library Manager):
 *   - Adafruit SSD1306 (by Adafruit)
 *   - Adafruit GFX Library (by Adafruit)
 *
 * Serial Protocol (9600 baud default, 8N1, newline-terminated JSON):
 *   {"type":"track","title":"Song Title","artist":"Artist Name","duration":225000,"position":84000,"state":"playing","mode":"spectrum"}\n
 *   {"type":"stop"}\n
 *
 * Display Modes ("mode" field, optional):
 *   - "spectrum" : Title, artist, 12-bar animated equalizer + timestamp + progress bar
 *   - "classic"  : Clean telemetry layout with large mm:ss readout
 *   - "stage"    : High-contrast inverted header + 2x bold scrolling title
 */

#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <stdlib.h>
#include <string.h>

#define SCREEN_WIDTH 128
#define SCREEN_HEIGHT 64
#define OLED_RESET -1
#define OLED_I2C_ADDR 0x3C

#define SERIAL_BAUD 9600
#define RX_BUFFER_SIZE 296
#define TITLE_MAX_LEN 96
#define ARTIST_MAX_LEN 64
#define USB_LINK_TIMEOUT_MS 8000UL
#define SCROLL_STEP_INTERVAL_MS 45UL
#define FRAME_REFRESH_MS 85UL

Adafruit_SSD1306 display(SCREEN_WIDTH, SCREEN_HEIGHT, &Wire, OLED_RESET);

enum PlayState : uint8_t {
  STATE_IDLE = 0,
  STATE_PLAYING = 1,
  STATE_PAUSED = 2
};

enum DisplayMode : uint8_t {
  MODE_SPECTRUM = 0,
  MODE_CLASSIC = 1,
  MODE_STAGE = 2
};

char rxBuffer[RX_BUFFER_SIZE];
uint16_t rxIndex = 0;

char trackTitle[TITLE_MAX_LEN + 1] = "OLED Music Bridge";
char trackArtist[ARTIST_MAX_LEN + 1] = "Ready for USB OTG";
unsigned long trackDurationMs = 0;
unsigned long trackPositionMs = 0;
PlayState playState = STATE_IDLE;
DisplayMode displayMode = MODE_SPECTRUM;

bool usbLinkActive = false;
unsigned long lastPacketMillis = 0;
unsigned long lastPositionSyncMillis = 0;
unsigned long lastFrameMillis = 0;
unsigned long lastScrollMillis = 0;
int16_t titleScrollPx = 0;
int16_t titlePauseTicks = 24;
uint8_t vizTick = 0;

static const uint8_t BAR_PATTERN[16] = {3, 6, 9, 11, 8, 5, 10, 12, 7, 4, 9, 11, 6, 8, 10, 4};

void sanitizeDisplayText(char* str) {
  char* src = str;
  char* dst = str;
  while (*src != '\0') {
    unsigned char c = (unsigned char)*src;
    if (c >= 0x20 && c <= 0x7E) {
      *dst++ = (char)c;
      src++;
    } else if ((c & 0xE0) == 0xC0 && src[1] != '\0') {
      *dst++ = '?';
      src += 2;
    } else if ((c & 0xF0) == 0xE0 && src[1] != '\0' && src[2] != '\0') {
      *dst++ = '?';
      src += 3;
    } else if ((c & 0xF8) == 0xF0 && src[1] != '\0' && src[2] != '\0' && src[3] != '\0') {
      *dst++ = '*';
      src += 4;
    } else {
      src++;
    }
  }
  *dst = '\0';
}

bool extractJsonString(const char* json, const char* key, char* out, size_t outSize) {
  if (outSize == 0) return false;
  char pattern[32];
  size_t kLen = strlen(key);
  if (kLen + 4 >= sizeof(pattern)) return false;
  pattern[0] = '"';
  memcpy(pattern + 1, key, kLen);
  pattern[kLen + 1] = '"';
  pattern[kLen + 2] = '\0';

  const char* found = strstr(json, pattern);
  if (!found) return false;

  const char* p = found + kLen + 2;
  while (*p == ' ' || *p == '\t') p++;
  if (*p != ':') return false;
  p++;
  while (*p == ' ' || *p == '\t') p++;
  if (*p != '"') return false;
  p++;

  size_t i = 0;
  while (*p != '\0' && *p != '"') {
    if (*p == '\\' && p[1] != '\0') {
      p++;
      char esc = *p;
      if (esc == 'u' && p[1] && p[2] && p[3] && p[4]) {
        char hex[5] = { p[1], p[2], p[3], p[4], '\0' };
        long code = strtol(hex, nullptr, 16);
        if (i + 1 < outSize) {
          out[i++] = (code >= 0x20 && code <= 0x7E) ? (char)code : '?';
        }
        p += 5;
        continue;
      } else if (esc == 'n' || esc == 'r' || esc == 't') {
        if (i + 1 < outSize) out[i++] = ' ';
      } else {
        if (i + 1 < outSize) out[i++] = esc;
      }
      p++;
    } else {
      if (i + 1 < outSize) {
        out[i++] = *p;
      }
      p++;
    }
  }
  out[i] = '\0';
  sanitizeDisplayText(out);
  return true;
}

bool extractJsonULong(const char* json, const char* key, unsigned long* outVal) {
  char pattern[32];
  size_t kLen = strlen(key);
  if (kLen + 4 >= sizeof(pattern)) return false;
  pattern[0] = '"';
  memcpy(pattern + 1, key, kLen);
  pattern[kLen + 1] = '"';
  pattern[kLen + 2] = '\0';

  const char* found = strstr(json, pattern);
  if (!found) return false;

  const char* p = found + kLen + 2;
  while (*p == ' ' || *p == '\t') p++;
  if (*p != ':') return false;
  p++;
  while (*p == ' ' || *p == '\t') p++;

  if (*p < '0' || *p > '9') return false;
  *outVal = strtoul(p, nullptr, 10);
  return true;
}

void processJsonLine(const char* line) {
  char typeBuf[16] = {0};
  if (!extractJsonString(line, "type", typeBuf, sizeof(typeBuf))) {
    return;
  }

  usbLinkActive = true;
  lastPacketMillis = millis();

  if (strcmp(typeBuf, "stop") == 0) {
    playState = STATE_IDLE;
    strncpy(trackTitle, "Playback Stopped", TITLE_MAX_LEN);
    trackTitle[TITLE_MAX_LEN] = '\0';
    strncpy(trackArtist, "Waiting for music...", ARTIST_MAX_LEN);
    trackArtist[ARTIST_MAX_LEN] = '\0';
    trackDurationMs = 0;
    trackPositionMs = 0;
    titleScrollPx = 0;
    titlePauseTicks = 24;
    return;
  }

  if (strcmp(typeBuf, "track") == 0) {
    char newTitle[TITLE_MAX_LEN + 1] = {0};
    char newArtist[ARTIST_MAX_LEN + 1] = {0};
    char stateBuf[16] = {0};
    char modeBuf[16] = {0};
    unsigned long newDuration = 0;
    unsigned long newPosition = 0;

    bool hasTitle = extractJsonString(line, "title", newTitle, sizeof(newTitle));
    bool hasArtist = extractJsonString(line, "artist", newArtist, sizeof(newArtist));
    extractJsonULong(line, "duration", &newDuration);
    extractJsonULong(line, "position", &newPosition);
    extractJsonString(line, "state", stateBuf, sizeof(stateBuf));

    if (extractJsonString(line, "mode", modeBuf, sizeof(modeBuf))) {
      if (strcmp(modeBuf, "classic") == 0) displayMode = MODE_CLASSIC;
      else if (strcmp(modeBuf, "stage") == 0) displayMode = MODE_STAGE;
      else displayMode = MODE_SPECTRUM;
    }

    bool titleChanged = hasTitle && strcmp(trackTitle, newTitle) != 0;
    if (hasTitle) {
      strncpy(trackTitle, newTitle, TITLE_MAX_LEN);
      trackTitle[TITLE_MAX_LEN] = '\0';
    }
    if (hasArtist) {
      strncpy(trackArtist, newArtist, ARTIST_MAX_LEN);
      trackArtist[ARTIST_MAX_LEN] = '\0';
    }

    if (titleChanged) {
      titleScrollPx = 0;
      titlePauseTicks = 24;
    }

    trackDurationMs = newDuration;
    trackPositionMs = (newDuration > 0 && newPosition > newDuration) ? newDuration : newPosition;
    lastPositionSyncMillis = millis();

    if (strcmp(stateBuf, "playing") == 0) {
      playState = STATE_PLAYING;
    } else if (strcmp(stateBuf, "paused") == 0) {
      playState = STATE_PAUSED;
    } else {
      playState = STATE_IDLE;
    }
  }
}

void formatMmSs(unsigned long ms, char* buf, size_t bufSize) {
  unsigned long totalSec = ms / 1000UL;
  unsigned long mins = totalSec / 60UL;
  unsigned long secs = totalSec % 60UL;
  snprintf(buf, bufSize, "%lu:%02lu", mins, secs);
}

void renderOledFrame() {
  display.clearDisplay();
  display.setTextWrap(false);

  unsigned long effectivePos = trackPositionMs;
  if (playState == STATE_PLAYING && usbLinkActive) {
    unsigned long elapsed = millis() - lastPositionSyncMillis;
    if (elapsed < 2500UL) {
      effectivePos += elapsed;
      if (trackDurationMs > 0 && effectivePos > trackDurationMs) {
        effectivePos = trackDurationMs;
      }
    }
  }

  char posStr[10];
  char durStr[10];
  formatMmSs(effectivePos, posStr, sizeof(posStr));
  if (trackDurationMs > 0) {
    formatMmSs(trackDurationMs, durStr, sizeof(durStr));
  } else {
    strncpy(durStr, "--:--", sizeof(durStr));
  }

  if (displayMode == MODE_STAGE) {
    // Inverted high-contrast header bar
    display.fillRect(0, 0, SCREEN_WIDTH, 11, SSD1306_WHITE);
    display.setTextSize(1);
    display.setTextColor(SSD1306_BLACK);
    display.setCursor(2, 2);
    display.print(usbLinkActive ? F("USB:OK") : F("USB:--"));
    display.setCursor(92, 2);
    if (playState == STATE_PLAYING) display.print(F("PLAY"));
    else if (playState == STATE_PAUSED) display.print(F("PAUSE"));
    else display.print(F("IDLE"));

    // Oversized 2x Bold Scrolling Song Title
    display.setTextColor(SSD1306_WHITE);
    display.setTextSize(2);
    int16_t bigWidthPx = (int16_t)strlen(trackTitle) * 12;
    if (bigWidthPx > 124) {
      display.setCursor(2 - (titleScrollPx * 2), 16);
      display.print(trackTitle);
      display.print(F("   "));
      display.print(trackTitle);
    } else {
      display.setCursor(2, 16);
      display.print(trackTitle);
    }

    // Artist & Time row
    display.setTextSize(1);
    char artistClipped[16];
    strncpy(artistClipped, trackArtist, 15);
    artistClipped[15] = '\0';
    display.setCursor(2, 38);
    display.print(artistClipped);
    display.setCursor(92, 38);
    display.print(posStr);
  } else {
    // Classic & Spectrum Top Bar
    display.setTextColor(SSD1306_WHITE);
    display.setTextSize(1);
    display.setCursor(0, 1);
    display.print(usbLinkActive ? F("USB:OK") : F("USB:--"));

    if (playState == STATE_PLAYING) {
      display.fillTriangle(80, 1, 80, 8, 86, 4, SSD1306_WHITE);
      display.setCursor(92, 1);
      display.print(F("PLAY"));
    } else if (playState == STATE_PAUSED) {
      display.fillRect(80, 1, 2, 7, SSD1306_WHITE);
      display.fillRect(84, 1, 2, 7, SSD1306_WHITE);
      display.setCursor(92, 1);
      display.print(F("PAUSE"));
    } else {
      display.fillRect(80, 2, 6, 6, SSD1306_WHITE);
      display.setCursor(92, 1);
      display.print(F("IDLE"));
    }

    display.drawFastHLine(0, 11, SCREEN_WIDTH, SSD1306_WHITE);

    int16_t titleWidthPx = (int16_t)strlen(trackTitle) * 6;
    if (titleWidthPx > 124) {
      display.setCursor(2 - titleScrollPx, 15);
      display.print(trackTitle);
      display.print(F("   "));
      display.print(trackTitle);
    } else {
      display.setCursor(2, 15);
      display.print(trackTitle);
    }

    char artistClipped[22];
    strncpy(artistClipped, trackArtist, 21);
    artistClipped[21] = '\0';
    display.setCursor(2, 28);
    display.print(artistClipped);

    if (displayMode == MODE_SPECTRUM) {
      // 12 monochrome spectrum bars (x: 2..62, baseline y: 52)
      for (uint8_t b = 0; b < 12; b++) {
        uint8_t h = (playState == STATE_PLAYING)
            ? BAR_PATTERN[(b + vizTick) & 0x0F]
            : 2;
        display.fillRect(2 + b * 5, 52 - h, 3, h, SSD1306_WHITE);
      }
      display.setCursor(90, 42);
      display.print(posStr);
    } else {
      display.setCursor(2, 42);
      display.print(posStr);
      display.setCursor(90, 42);
      display.print(durStr);
    }
  }

  // Progress Bar (y: 54..62)
  display.drawRoundRect(2, 54, 124, 8, 2, SSD1306_WHITE);
  if (trackDurationMs > 0 && effectivePos > 0) {
    uint16_t fillW = (uint16_t)((120UL * effectivePos) / trackDurationMs);
    if (fillW > 120) fillW = 120;
    if (fillW > 0) {
      display.fillRect(4, 56, fillW, 4, SSD1306_WHITE);
    }
  }

  display.display();
}

void setup() {
  Serial.begin(SERIAL_BAUD);

  if (!display.begin(SSD1306_SWITCHCAPVCC, OLED_I2C_ADDR)) {
    for (;;) {
      delay(500);
    }
  }

  display.clearDisplay();
  display.setTextSize(1);
  display.setTextColor(SSD1306_WHITE);
  display.setCursor(10, 20);
  display.println(F("OLED Music Bridge"));
  display.setCursor(10, 34);
  display.println(F("9600 baud USB Ready"));
  display.display();
  delay(800);
}

void loop() {
  unsigned long now = millis();

  while (Serial.available() > 0) {
    char c = (char)Serial.read();
    if (c == '\n') {
      rxBuffer[rxIndex] = '\0';
      if (rxIndex > 0) {
        processJsonLine(rxBuffer);
      }
      rxIndex = 0;
    } else if (c != '\r') {
      if (rxIndex < RX_BUFFER_SIZE - 1) {
        rxBuffer[rxIndex++] = c;
      } else {
        rxIndex = 0;
      }
    }
  }

  if (usbLinkActive && (now - lastPacketMillis) > USB_LINK_TIMEOUT_MS) {
    usbLinkActive = false;
    if (playState == STATE_PLAYING) {
      playState = STATE_PAUSED;
    }
  }

  if ((now - lastScrollMillis) >= SCROLL_STEP_INTERVAL_MS) {
    lastScrollMillis = now;
    int16_t titleWidthPx = (int16_t)strlen(trackTitle) * 6;
    bool needsScroll = (displayMode == MODE_STAGE) ? (titleWidthPx * 2 > 124) : (titleWidthPx > 124);
    if (needsScroll) {
      if (titlePauseTicks > 0) {
        titlePauseTicks--;
      } else {
        titleScrollPx++;
        int16_t cyclePx = titleWidthPx + 18;
        if (titleScrollPx >= cyclePx) {
          titleScrollPx = 0;
          titlePauseTicks = 20;
        }
      }
    } else {
      titleScrollPx = 0;
    }
  }

  if ((now - lastFrameMillis) >= FRAME_REFRESH_MS) {
    lastFrameMillis = now;
    vizTick = (vizTick + 1) & 0x0F;
    renderOledFrame();
  }
}
