import { Check, Copy, Terminal } from 'lucide-react';
import { useMemo, useState } from 'react';
import { getAllProjectFiles } from '../data/projectFiles';

export function ArduinoWiringGuide() {
  const sketchFile = useMemo(
    () => getAllProjectFiles().find((f) => f.path.endsWith('.ino')),
    []
  );
  const [copied, setCopied] = useState(false);

  const handleCopySketch = async () => {
    if (!sketchFile) return;
    await navigator.clipboard.writeText(sketchFile.content);
    setCopied(true);
    window.setTimeout(() => setCopied(false), 1600);
  };

  return (
    <div className="space-y-6">
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-800 bg-[#0B1120] p-6">
          <h2 className="font-display text-lg font-semibold text-slate-100">
            Arduino Uno R3 + 0.96&quot; SSD1306 I2C Wiring
          </h2>
          <p className="mt-1 text-sm text-slate-400">
            Connect the four I2C OLED pins directly to the Arduino Uno R3 headers. Standard 0.96&quot;
            modules use I2C address <code className="text-cyan-300">0x3C</code>.
          </p>

          <table className="mt-4 w-full text-left text-sm">
            <thead>
              <tr className="border-b border-slate-800 text-xs text-slate-400">
                <th className="py-2 font-medium">OLED Pin</th>
                <th className="py-2 font-medium">Arduino Uno R3</th>
                <th className="py-2 font-medium">Function</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/70 font-mono text-xs">
              <tr>
                <td className="py-2.5 text-cyan-300">VCC</td>
                <td className="py-2.5 text-slate-100">5V (or 3.3V)</td>
                <td className="py-2.5 font-sans text-slate-400">Display power rail</td>
              </tr>
              <tr>
                <td className="py-2.5 text-cyan-300">GND</td>
                <td className="py-2.5 text-slate-100">GND</td>
                <td className="py-2.5 font-sans text-slate-400">Common ground</td>
              </tr>
              <tr>
                <td className="py-2.5 text-cyan-300">SDA</td>
                <td className="py-2.5 text-slate-100">A4</td>
                <td className="py-2.5 font-sans text-slate-400">Hardware I2C data</td>
              </tr>
              <tr>
                <td className="py-2.5 text-cyan-300">SCL</td>
                <td className="py-2.5 text-slate-100">A5</td>
                <td className="py-2.5 font-sans text-slate-400">Hardware I2C clock</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div className="rounded-xl border border-slate-800 bg-[#0B1120] p-6">
          <h2 className="font-display text-lg font-semibold text-slate-100">
            ATmega328P SRAM &amp; Serial Architecture
          </h2>
          <p className="mt-1 text-sm text-slate-400">
            The Arduino Uno R3 has 2,048 bytes of SRAM, half of which is consumed by the 128×64
            monochrome display buffer.
          </p>

          <dl className="mt-4 space-y-3 text-sm">
            <div className="flex items-baseline justify-between border-b border-slate-800/70 pb-2">
              <dt className="text-slate-300">SSD1306 Framebuffer (128×64 / 8)</dt>
              <dd className="font-mono text-xs text-cyan-300">1,024 bytes</dd>
            </div>
            <div className="flex items-baseline justify-between border-b border-slate-800/70 pb-2">
              <dt className="text-slate-300">Static JSON Line Buffer (rxBuffer)</dt>
              <dd className="font-mono text-xs text-cyan-300">280 bytes</dd>
            </div>
            <div className="flex items-baseline justify-between border-b border-slate-800/70 pb-2">
              <dt className="text-slate-300">Dynamic Heap Allocations</dt>
              <dd className="font-mono text-xs text-emerald-400">0 bytes (Zero String)</dd>
            </div>
            <div className="flex items-baseline justify-between">
              <dt className="text-slate-300">Bootloader DTR Reset Handling</dt>
              <dd className="font-mono text-xs text-slate-200">1,850 ms auto-sync</dd>
            </div>
          </dl>
        </div>
      </div>

      {sketchFile && (
        <div className="rounded-xl border border-slate-800 bg-[#0B1120]">
          <div className="flex items-center justify-between border-b border-slate-800 px-5 py-3.5">
            <div>
              <div className="font-mono text-xs font-semibold text-slate-100">{sketchFile.path}</div>
              <div className="text-xs text-slate-400">
                Requires Adafruit_SSD1306 &amp; Adafruit_GFX via Arduino Library Manager
              </div>
            </div>
            <button
              type="button"
              onClick={handleCopySketch}
              className="flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-medium text-white hover:bg-blue-500 whitespace-nowrap"
            >
              {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
              {copied ? 'Copied Sketch' : 'Copy Sketch'}
            </button>
          </div>
          <pre className="max-h-[460px] overflow-auto p-5 font-mono text-xs leading-relaxed text-slate-200">
            <code>{sketchFile.content}</code>
          </pre>
        </div>
      )}
    </div>
  );
}

export function BuildApkGuide({ onDownloadZip }: { onDownloadZip: () => void }) {
  return (
    <div className="space-y-6">
      <div className="rounded-xl border border-slate-800 bg-[#0B1120] p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="max-w-2xl">
            <h2 className="font-display text-lg font-semibold text-slate-100">
              Compiling the Installable Android APK
            </h2>
            <p className="mt-1.5 text-sm text-slate-300">
              This web preview environment runs Node.js without the Android SDK, JDK 17, or Gradle
              installed, so an APK binary cannot be compiled inside this browser sandbox. Download
              the complete Android Studio project archive below and build it locally in one step.
            </p>
          </div>
          <button
            type="button"
            onClick={onDownloadZip}
            className="rounded-lg bg-blue-600 px-4 py-2.5 text-xs font-medium text-white transition-colors hover:bg-blue-500 whitespace-nowrap shrink-0"
          >
            Download Project (.zip)
          </button>
        </div>

        <div className="mt-6 grid grid-cols-1 gap-6 md:grid-cols-2">
          <div className="space-y-3 rounded-xl border border-slate-800 bg-[#070B14] p-5">
            <div className="text-sm font-semibold text-slate-100">Option A · Android Studio</div>
            <ol className="list-decimal space-y-2 pl-4 text-sm text-slate-300">
              <li>Unzip <code className="text-cyan-300">oled-music-bridge-project.zip</code>.</li>
              <li>Open the <code className="text-cyan-300">android-project</code> folder in Android Studio Ladybug (2024.2+).</li>
              <li>Allow Gradle sync to fetch Compose BOM 2024.10.01 and <code className="text-cyan-300">felHR85:UsbSerial:6.1.0</code>.</li>
              <li>Select <strong>Build → Build Bundle(s) / APK(s) → Build APK(s)</strong>.</li>
            </ol>
          </div>

          <div className="space-y-3 rounded-xl border border-slate-800 bg-[#070B14] p-5">
            <div className="flex items-center gap-2 text-sm font-semibold text-slate-100">
              <Terminal className="h-4 w-4 text-cyan-400" />
              Option B · Command Line (JDK 17 + Android SDK)
            </div>
            <pre className="overflow-x-auto rounded-lg border border-slate-800 bg-[#050811] p-3 font-mono text-xs text-cyan-300">
{`cd android-project
gradle assembleDebug

# Install directly to Realme Narzo N53 via ADB:
adb install -r app/build/outputs/apk/debug/app-debug.apk`}
            </pre>
            <p className="text-xs text-slate-400">
              Compiled APK path: <code className="text-slate-200">app/build/outputs/apk/debug/app-debug.apk</code>
            </p>
          </div>
        </div>

        <div className="mt-4 rounded-xl border border-slate-800 bg-[#070B14] p-5">
          <div className="text-sm font-semibold text-slate-100">
            Option C · Build APK on GitHub Actions (No Local Android Studio Needed)
          </div>
          <p className="mt-1.5 text-sm text-slate-300">
            The downloadable ZIP already includes <code className="text-cyan-300">.github/workflows/build-apk.yml</code>.
            Unzip it into a new GitHub repository, push to <code className="text-cyan-300">main</code>, and open the{' '}
            <strong>Actions</strong> tab on GitHub to download the compiled <code className="text-cyan-300">oled-music-bridge-debug-apk</code> artifact directly to your phone.
          </p>
        </div>
      </div>

      <div className="rounded-xl border border-slate-800 bg-[#0B1120] p-6">
        <h3 className="font-display text-base font-semibold text-slate-100">
          Realme Narzo N53 (Android 15) Checklist
        </h3>
        <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-3">
          <div className="rounded-lg border border-slate-800/80 bg-[#070B14] p-4">
            <div className="text-xs font-semibold text-cyan-300">01. Enable OTG Connection</div>
            <p className="mt-1.5 text-xs leading-relaxed text-slate-300">
              Realme UI / ColorOS turns off USB OTG power automatically after inactivity. Turn it on
              under Settings → Additional Settings → OTG Connection before plugging the Uno R3.
            </p>
          </div>
          <div className="rounded-lg border border-slate-800/80 bg-[#070B14] p-4">
            <div className="text-xs font-semibold text-cyan-300">02. Allow Restricted Settings</div>
            <p className="mt-1.5 text-xs leading-relaxed text-slate-300">
              On Android 13–15, sideloaded APKs show Notification Access greyed out until you open
              App Info → three-dot menu → Allow restricted settings.
            </p>
          </div>
          <div className="rounded-lg border border-slate-800/80 bg-[#070B14] p-4">
            <div className="text-xs font-semibold text-cyan-300">03. Local Privacy Guarantee</div>
            <p className="mt-1.5 text-xs leading-relaxed text-slate-300">
              The Android app declares no INTERNET permission. All notification metadata stays in
              memory and leaves strictly as JSON lines over USB OTG.
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
