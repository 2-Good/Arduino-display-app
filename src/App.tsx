import { Download, Pause, Play, Usb } from 'lucide-react';
import { useCallback, useEffect, useRef, useState } from 'react';
import { AndroidAppPreview, SIMULATED_PLAYERS } from './components/AndroidAppPreview';
import { ArduinoWiringGuide, BuildApkGuide } from './components/HardwareGuide';
import { OledCanvas, type OledDisplayMode } from './components/OledCanvas';
import { SourceExplorer } from './components/SourceExplorer';
import { downloadProjectBundleZip } from './data/projectFiles';

type StudioView = 'bridge' | 'source' | 'arduino' | 'build';

interface WebSerialPortLike {
  open(options: { baudRate: number }): Promise<void>;
  close(): Promise<void>;
  writable: WritableStream<Uint8Array> | null;
}

function buildProtocolLine(track: {
  title: string;
  artist: string;
  durationMs: number;
  positionMs: number;
  state: 'playing' | 'paused' | 'stopped';
  mode: OledDisplayMode;
}): string {
  if (track.state === 'stopped') {
    return JSON.stringify({ type: 'stop' });
  }
  return JSON.stringify({
    type: 'track',
    title: track.title.replace(/[\r\n\t]+/g, ' ').trim(),
    artist: track.artist.replace(/[\r\n\t]+/g, ' ').trim(),
    duration: Math.max(0, Math.round(track.durationMs)),
    position: Math.max(0, Math.round(track.positionMs)),
    state: track.state,
    mode: track.mode,
  });
}

export default function App() {
  const [view, setView] = useState<StudioView>('bridge');
  const [downloading, setDownloading] = useState(false);

  const [usbConnected, setUsbConnected] = useState(true);
  const [activePlayerIndex, setActivePlayerIndex] = useState(0);
  const [playState, setPlayState] = useState<'playing' | 'paused' | 'stopped'>('playing');
  const [positionMs, setPositionMs] = useState(84_000);
  const [oledMode, setOledMode] = useState<OledDisplayMode>('classic');

  const [webSerialSupported] = useState(() => typeof navigator !== 'undefined' && 'serial' in navigator);
  const [webSerialConnected, setWebSerialConnected] = useState(false);
  const [webSerialError, setWebSerialError] = useState<string | null>(null);
  const serialPortRef = useRef<WebSerialPortLike | null>(null);
  const serialWriterRef = useRef<WritableStreamDefaultWriter<Uint8Array> | null>(null);

  const activePlayer = SIMULATED_PLAYERS[activePlayerIndex];

  const sendSerialLine = useCallback(
    async (jsonLine: string) => {
      if (webSerialConnected && serialWriterRef.current) {
        try {
          const encoder = new TextEncoder();
          await serialWriterRef.current.write(encoder.encode(`${jsonLine}\n`));
        } catch {
          setWebSerialConnected(false);
          setWebSerialError('Physical USB serial write failed; device disconnected.');
        }
      }
    },
    [webSerialConnected]
  );

  useEffect(() => {
    if (playState !== 'playing') return;
    const timer = window.setInterval(() => {
      setPositionMs((prev) => {
        const next = prev + 250;
        return next >= activePlayer.durationMs ? 0 : next;
      });
    }, 250);
    return () => window.clearInterval(timer);
  }, [playState, activePlayer.durationMs]);

  const lastPacketKeyRef = useRef('');
  useEffect(() => {
    const emitIfNeeded = () => {
      const secBucket = Math.floor(positionMs / 1000);
      const key = `${playState}|${activePlayer.trackTitle}|${activePlayer.artist}|${oledMode}|${secBucket}`;
      if (key === lastPacketKeyRef.current) return;
      lastPacketKeyRef.current = key;

      const line = buildProtocolLine({
        title: activePlayer.trackTitle,
        artist: activePlayer.artist,
        durationMs: activePlayer.durationMs,
        positionMs,
        state: playState,
        mode: oledMode,
      });
      void sendSerialLine(line);
    };

    emitIfNeeded();
    const interval = window.setInterval(emitIfNeeded, 1000);
    return () => window.clearInterval(interval);
  }, [
    playState,
    activePlayer.trackTitle,
    activePlayer.artist,
    activePlayer.durationMs,
    oledMode,
    positionMs,
    sendSerialLine,
  ]);

  const handleDownloadZip = async () => {
    setDownloading(true);
    try {
      await downloadProjectBundleZip();
    } finally {
      setDownloading(false);
    }
  };

  const handleConnectWebSerial = async () => {
    setWebSerialError(null);
    const navSerial = (
      navigator as unknown as {
        serial?: { requestPort: () => Promise<WebSerialPortLike> };
      }
    ).serial;

    if (!navSerial) {
      setWebSerialError('Web Serial API requires Chrome or Edge on desktop.');
      return;
    }

    try {
      const port = await navSerial.requestPort();
      await port.open({ baudRate: 9600 });
      if (port.writable) {
        serialWriterRef.current = port.writable.getWriter();
      }
      serialPortRef.current = port;
      setWebSerialConnected(true);
      setUsbConnected(true);

      window.setTimeout(() => {
        const line = buildProtocolLine({
          title: activePlayer.trackTitle,
          artist: activePlayer.artist,
          durationMs: activePlayer.durationMs,
          positionMs,
          state: playState,
          mode: oledMode,
        });
        void sendSerialLine(line);
      }, 1900);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Unable to open USB serial port.';
      if (!msg.toLowerCase().includes('no port selected')) {
        setWebSerialError(msg);
      }
    }
  };

  const handleDisconnectWebSerial = async () => {
    try {
      if (serialWriterRef.current) {
        await serialWriterRef.current.close();
        serialWriterRef.current.releaseLock();
        serialWriterRef.current = null;
      }
      if (serialPortRef.current) {
        await serialPortRef.current.close();
        serialPortRef.current = null;
      }
    } catch {
      // Ignore close cleanup errors
    }
    setWebSerialConnected(false);
  };

  return (
    <div className="min-h-screen bg-[#050811] text-slate-100">
      <header className="sticky top-0 z-30 border-b border-slate-800/90 bg-[#050811]/95 backdrop-blur-sm">
        <div className="mx-auto flex max-w-[1240px] items-center justify-between gap-8 px-6 py-4">
          <button
            type="button"
            onClick={() => setView('bridge')}
            className="font-display text-lg font-bold tracking-tight text-slate-100 whitespace-nowrap shrink-0"
          >
            OLED Music Bridge
          </button>

          <nav className="hidden items-center gap-6 text-sm font-medium text-slate-400 md:flex">
            {(
              [
                ['bridge', 'Bridge Preview'],
                ['source', 'Source Explorer'],
                ['arduino', 'Arduino & Wiring'],
                ['build', 'Build APK'],
              ] as const
            ).map(([key, label]) => (
              <button
                key={key}
                type="button"
                onClick={() => setView(key)}
                className={`transition-colors whitespace-nowrap shrink-0 ${
                  view === key
                    ? 'text-cyan-400 underline decoration-cyan-400/70 underline-offset-8'
                    : 'hover:text-slate-100'
                }`}
              >
                {label}
              </button>
            ))}
          </nav>

          <div className="flex items-center gap-3 shrink-0">
            <button
              type="button"
              onClick={handleDownloadZip}
              disabled={downloading}
              className="flex items-center gap-2 rounded-lg bg-blue-600 px-4 py-2 text-xs font-medium text-white transition-colors hover:bg-blue-500 disabled:opacity-60 whitespace-nowrap shrink-0"
            >
              <Download className="h-3.5 w-3.5" />
              {downloading ? 'Packaging...' : 'Download Project (.zip)'}
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-[1240px] px-6 py-8">
        {view === 'bridge' && (
          <div className="grid grid-cols-1 items-start gap-8 lg:grid-cols-12">
            {/* Left: Clean Phone UI */}
            <div className="space-y-4 lg:col-span-5">
              <AndroidAppPreview
                usbConnected={usbConnected}
                activeTrack={{
                  title: activePlayer.trackTitle,
                  artist: activePlayer.artist,
                  durationMs: activePlayer.durationMs,
                  positionMs,
                  state: playState,
                  coverGradient: activePlayer.coverGradient,
                }}
                baudRate={9600}
              />

              <div className="mx-auto flex max-w-[400px] items-center justify-between gap-2 rounded-xl border border-slate-800 bg-[#0B1120] p-3">
                <button
                  type="button"
                  onClick={() => setPlayState((s) => (s === 'playing' ? 'paused' : 'playing'))}
                  className="flex items-center gap-1.5 rounded-lg bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-500"
                >
                  {playState === 'playing' ? (
                    <>
                      <Pause className="h-3.5 w-3.5" />
                      Pause
                    </>
                  ) : (
                    <>
                      <Play className="h-3.5 w-3.5" />
                      Play
                    </>
                  )}
                </button>

                <button
                  type="button"
                  onClick={() =>
                    setActivePlayerIndex((idx) => (idx + 1) % SIMULATED_PLAYERS.length)
                  }
                  className="rounded-lg border border-slate-700 px-3 py-1.5 text-xs text-slate-200 hover:bg-slate-800"
                >
                  Next Song
                </button>

                <button
                  type="button"
                  onClick={() => setUsbConnected((v) => !v)}
                  className="rounded-lg border border-slate-700 px-3 py-1.5 text-xs text-slate-200 hover:bg-slate-800"
                >
                  {usbConnected ? 'Unplug OTG' : 'Plug OTG'}
                </button>
              </div>
            </div>

            {/* Right: OLED Output & Plug-and-Play Explanation */}
            <div className="space-y-6 lg:col-span-7">
              <OledCanvas
                track={{
                  title: activePlayer.trackTitle,
                  artist: activePlayer.artist,
                  durationMs: activePlayer.durationMs,
                  positionMs,
                  state: playState,
                  usbConnected,
                  mode: oledMode,
                }}
                onSelectMode={setOledMode}
              />

              <div className="rounded-xl border border-slate-800 bg-[#0B1120] p-6">
                <h2 className="font-display text-base font-semibold text-slate-100">
                  How Plug-and-Play Works
                </h2>
                <ol className="mt-3 list-decimal space-y-2 pl-4 text-sm text-slate-300">
                  <li>
                    Upload the Arduino sketch once from the <strong>Arduino &amp; Wiring</strong> tab
                    and wire the 0.96&quot; OLED to <code className="text-cyan-300">5V, GND, A4, A5</code>.
                  </li>
                  <li>
                    Install the Android APK on your Realme Narzo N53 and allow{' '}
                    <strong>Notification Access</strong> once when prompted.
                  </li>
                  <li>
                    Whenever you play any music app and plug the Arduino via USB OTG, the app opens
                    automatically, connects at 9600 baud, and updates the OLED every second.
                  </li>
                </ol>
              </div>

              {webSerialSupported && (
                <div className="rounded-xl border border-slate-800 bg-[#0B1120] p-5">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div className="flex items-center gap-2.5">
                      <Usb
                        className={`h-5 w-5 ${
                          webSerialConnected ? 'text-emerald-400' : 'text-cyan-400'
                        }`}
                      />
                      <div>
                        <div className="text-sm font-semibold text-slate-100">
                          Test with Physical Arduino via Desktop USB
                        </div>
                        <div className="text-xs text-slate-400">
                          {webSerialConnected
                            ? 'Sending live song data at 9600 baud'
                            : 'Plug Arduino Uno R3 into your PC to test the OLED immediately'}
                        </div>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={
                        webSerialConnected ? handleDisconnectWebSerial : handleConnectWebSerial
                      }
                      className="rounded-lg border border-slate-700 px-3.5 py-2 text-xs font-medium text-slate-200 hover:bg-slate-800 whitespace-nowrap"
                    >
                      {webSerialConnected ? 'Disconnect' : 'Connect Arduino'}
                    </button>
                  </div>
                  {webSerialError && <p className="mt-2 text-xs text-red-400">{webSerialError}</p>}
                </div>
              )}
            </div>
          </div>
        )}

        {view === 'source' && <SourceExplorer />}
        {view === 'arduino' && <ArduinoWiringGuide />}
        {view === 'build' && <BuildApkGuide onDownloadZip={handleDownloadZip} />}
      </main>
    </div>
  );
}
