import { Music } from 'lucide-react';

export interface SimulatedPlayerApp {
  packageName: string;
  appName: string;
  trackTitle: string;
  artist: string;
  album: string;
  durationMs: number;
  coverGradient: string;
}

export const SIMULATED_PLAYERS: SimulatedPlayerApp[] = [
  {
    packageName: 'in.krosbits.musicolet',
    appName: 'Musicolet',
    trackTitle: 'Midnight Telemetry',
    artist: 'Kavinsky & Neon Circuit',
    album: 'OutRun Sessions',
    durationMs: 225000,
    coverGradient: 'from-blue-600 via-sky-500 to-cyan-400',
  },
  {
    packageName: 'com.maxmpz.audioplayer',
    appName: 'Poweramp',
    trackTitle: '夜明けのシティライト (Tokyo FM Edit)',
    artist: 'Ryūichi Sakamoto',
    album: 'Analog Dreams',
    durationMs: 198000,
    coverGradient: 'from-indigo-600 via-blue-500 to-teal-400',
  },
  {
    packageName: 'org.videolan.vlc',
    appName: 'VLC for Android',
    trackTitle: 'Solaris Echo',
    artist: 'Ólafur Arnalds',
    album: 're:member',
    durationMs: 264000,
    coverGradient: 'from-slate-700 via-blue-700 to-cyan-500',
  },
];

interface AndroidAppPreviewProps {
  usbConnected: boolean;
  activeTrack: {
    title: string;
    artist: string;
    durationMs: number;
    positionMs: number;
    state: 'playing' | 'paused' | 'stopped';
    coverGradient: string;
  };
  baudRate: number;
}

export function AndroidAppPreview({
  usbConnected,
  activeTrack,
  baudRate,
}: AndroidAppPreviewProps) {
  const isPlaying = activeTrack.state === 'playing';
  const hasTrack = activeTrack.state !== 'stopped';
  const progressPct =
    activeTrack.durationMs > 0
      ? Math.min(100, Math.max(0, (activeTrack.positionMs / activeTrack.durationMs) * 100))
      : 0;

  return (
    <div className="mx-auto w-full max-w-[400px] rounded-[28px] border border-slate-800 bg-[#050811] p-4">
      <div className="flex items-center justify-between pb-4 text-[11px] font-mono text-slate-500">
        <span>OLED Music Bridge</span>
        <span>Realme Narzo N53</span>
      </div>

      {/* Main Card: Song & Artist Left, Proper Artwork Right, Glowing Moving Line Bottom */}
      <section className="rounded-2xl border border-slate-800 bg-gradient-to-b from-[#111A2E] to-[#0B1120] p-5">
        <div className="flex items-center justify-between gap-4">
          <div className="min-w-0 flex-1">
            <h3 className="truncate font-display text-lg font-bold text-slate-100">
              {hasTrack ? activeTrack.title : 'Play any song'}
            </h3>
            <p className="mt-1 truncate text-sm text-slate-400">
              {hasTrack ? activeTrack.artist : 'Waiting for music player'}
            </p>
          </div>

          <div
            className={`relative flex h-20 w-20 shrink-0 items-center justify-center overflow-hidden rounded-2xl border border-cyan-400/25 bg-gradient-to-br ${
              hasTrack ? activeTrack.coverGradient : 'from-slate-800 to-slate-900'
            }`}
          >
            <div className="absolute inset-0 bg-gradient-to-t from-black/35 via-transparent to-white/10" />
            <Music className="relative h-8 w-8 text-white/90" />
          </div>
        </div>

        {/* Glowing Moving Progress Line */}
        <div className="relative mt-5 h-1.5 w-full rounded-full bg-slate-800/90">
          <div
            className="relative h-full rounded-full bg-gradient-to-r from-blue-600 to-cyan-400 transition-all duration-300"
            style={{
              width: `${progressPct}%`,
              boxShadow: isPlaying
                ? '0 0 12px rgba(0, 210, 255, 0.75)'
                : '0 0 6px rgba(0, 210, 255, 0.35)',
            }}
          >
            {progressPct > 0 && (
              <span
                className={`absolute -right-1.5 top-1/2 h-3 w-3 -translate-y-1/2 rounded-full bg-white ${
                  isPlaying ? 'shadow-[0_0_10px_#00D2FF]' : ''
                }`}
              />
            )}
          </div>
        </div>
      </section>

      <p
        className={`mt-4 px-1 text-xs ${
          usbConnected ? 'text-emerald-400' : 'text-slate-500'
        }`}
      >
        {usbConnected
          ? `Arduino connected · sending live over USB (${baudRate} baud)`
          : 'Plug Arduino Uno via USB OTG to show on OLED'}
      </p>
    </div>
  );
}
