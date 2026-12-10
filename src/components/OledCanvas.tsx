import { useEffect, useRef, useState } from 'react';

export type OledDisplayMode = 'spectrum' | 'classic' | 'stage';

export interface SimTrackState {
  title: string;
  artist: string;
  durationMs: number;
  positionMs: number;
  state: 'playing' | 'paused' | 'stopped';
  usbConnected: boolean;
  mode: OledDisplayMode;
}

function formatMmSs(ms: number): string {
  const totalSec = Math.max(0, Math.floor(ms / 1000));
  const m = Math.floor(totalSec / 60);
  const s = totalSec % 60;
  return `${m}:${s.toString().padStart(2, '0')}`;
}

function asciiFallback(str: string): string {
  let out = '';
  for (const ch of str) {
    const code = ch.charCodeAt(0);
    if (code >= 0x20 && code <= 0x7e) {
      out += ch;
    } else {
      out += '?';
    }
  }
  return out;
}

const BAR_PATTERN = [3, 6, 9, 11, 8, 5, 10, 12, 7, 4, 9, 11, 6, 8, 10, 4];

export function OledCanvas({
  track,
  onSelectMode,
}: {
  track: SimTrackState;
  onSelectMode: (mode: OledDisplayMode) => void;
}) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [scrollPx, setScrollPx] = useState(0);
  const [vizTick, setVizTick] = useState(0);
  const pauseTicksRef = useRef(20);

  const displayTitle =
    track.state === 'stopped'
      ? 'Playback Stopped'
      : asciiFallback(track.title || 'Unknown Track');

  const displayArtist =
    track.state === 'stopped'
      ? 'Waiting for music...'
      : asciiFallback(track.artist || 'Unknown Artist');

  useEffect(() => {
    setScrollPx(0);
    pauseTicksRef.current = 20;
  }, [displayTitle, track.mode]);

  useEffect(() => {
    const vizTimer = window.setInterval(() => {
      setVizTick((t) => (t + 1) & 0x0f);
    }, 90);
    return () => window.clearInterval(vizTimer);
  }, []);

  useEffect(() => {
    const charWidthPx = track.mode === 'stage' ? 12 : 6;
    const titleWidthPx = displayTitle.length * charWidthPx;
    if (titleWidthPx <= 124) {
      setScrollPx(0);
      return;
    }

    const timer = window.setInterval(() => {
      if (pauseTicksRef.current > 0) {
        pauseTicksRef.current -= 1;
        return;
      }
      setScrollPx((prev) => {
        const cycle = displayTitle.length * 6 + 18;
        if (prev + 1 >= cycle) {
          pauseTicksRef.current = 18;
          return 0;
        }
        return prev + 1;
      });
    }, 45);

    return () => window.clearInterval(timer);
  }, [displayTitle, track.mode]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const S = 2;
    ctx.imageSmoothingEnabled = false;
    ctx.fillStyle = '#02060D';
    ctx.fillRect(0, 0, 128 * S, 64 * S);

    const ink = '#4BE8FF';
    const bg = '#02060D';
    ctx.fillStyle = ink;
    ctx.strokeStyle = ink;
    ctx.textBaseline = 'top';

    const posStr = formatMmSs(track.positionMs);
    const durStr = track.durationMs > 0 ? formatMmSs(track.durationMs) : '--:--';
    const usbLabel = track.usbConnected ? 'USB:OK' : 'USB:--';
    const stateLabel =
      track.state === 'playing' ? 'PLAY' : track.state === 'paused' ? 'PAUSE' : 'IDLE';

    if (track.mode === 'stage') {
      // Inverted header bar
      ctx.fillRect(0, 0, 128 * S, 11 * S);
      ctx.fillStyle = bg;
      ctx.font = `700 ${8 * S}px "JetBrains Mono", monospace`;
      ctx.fillText(usbLabel, 2 * S, 1.5 * S);
      ctx.fillText(stateLabel, 92 * S, 1.5 * S);

      // Oversized bold scrolling title
      ctx.fillStyle = ink;
      ctx.save();
      ctx.beginPath();
      ctx.rect(2 * S, 14 * S, 124 * S, 20 * S);
      ctx.clip();
      ctx.font = `700 ${15 * S}px "JetBrains Mono", monospace`;
      const bigWidthPx = displayTitle.length * 12;
      if (bigWidthPx > 124) {
        const textLine = `${displayTitle}   ${displayTitle}`;
        ctx.fillText(textLine, (2 - scrollPx * 2) * S, 16 * S);
      } else {
        ctx.fillText(displayTitle, 2 * S, 16 * S);
      }
      ctx.restore();

      ctx.font = `400 ${8 * S}px "JetBrains Mono", monospace`;
      ctx.fillText(displayArtist.slice(0, 15), 2 * S, 38 * S);
      ctx.fillText(posStr, 92 * S, 38 * S);
    } else {
      ctx.font = `600 ${8 * S}px "JetBrains Mono", monospace`;
      ctx.fillText(usbLabel, 1 * S, 1 * S);

      if (track.state === 'playing') {
        ctx.beginPath();
        ctx.moveTo(80 * S, 1 * S);
        ctx.lineTo(86 * S, 4.5 * S);
        ctx.lineTo(80 * S, 8 * S);
        ctx.closePath();
        ctx.fill();
        ctx.fillText('PLAY', 91 * S, 1 * S);
      } else if (track.state === 'paused') {
        ctx.fillRect(80 * S, 1 * S, 2 * S, 7 * S);
        ctx.fillRect(84 * S, 1 * S, 2 * S, 7 * S);
        ctx.fillText('PAUSE', 91 * S, 1 * S);
      } else {
        ctx.fillRect(80 * S, 2 * S, 6 * S, 6 * S);
        ctx.fillText('IDLE', 91 * S, 1 * S);
      }

      ctx.fillRect(0, 11 * S, 128 * S, 1 * S);

      ctx.save();
      ctx.beginPath();
      ctx.rect(2 * S, 13 * S, 124 * S, 12 * S);
      ctx.clip();
      ctx.font = `700 ${9 * S}px "JetBrains Mono", monospace`;
      const titleWidthPx = displayTitle.length * 6;
      if (titleWidthPx > 124) {
        const textLine = `${displayTitle}   ${displayTitle}`;
        ctx.fillText(textLine, (2 - scrollPx) * S, 15 * S);
      } else {
        ctx.fillText(displayTitle, 2 * S, 15 * S);
      }
      ctx.restore();

      ctx.font = `400 ${8 * S}px "JetBrains Mono", monospace`;
      ctx.fillText(displayArtist.slice(0, 21), 2 * S, 28 * S);

      if (track.mode === 'spectrum') {
        for (let b = 0; b < 12; b++) {
          const h = track.state === 'playing' ? BAR_PATTERN[(b + vizTick) & 0x0f] : 2;
          ctx.fillRect((2 + b * 5) * S, (52 - h) * S, 3 * S, h * S);
        }
        ctx.fillText(posStr, 92 * S, 42 * S);
      } else {
        ctx.fillText(posStr, 2 * S, 42 * S);
        ctx.fillText(durStr, 92 * S, 42 * S);
      }
    }

    // Progress bar (all modes)
    ctx.lineWidth = 1 * S;
    ctx.strokeRect(2.5 * S, 54.5 * S, 123 * S, 7 * S);
    if (track.durationMs > 0 && track.positionMs > 0) {
      const ratio = Math.min(1, Math.max(0, track.positionMs / track.durationMs));
      const fillW = Math.round(119 * ratio);
      if (fillW > 0) {
        ctx.fillRect(4.5 * S, 56.5 * S, fillW * S, 3 * S);
      }
    }
  }, [track, displayTitle, displayArtist, scrollPx, vizTick]);

  return (
    <div className="rounded-xl border border-slate-800 bg-[#070B14] p-4">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div>
          <div className="text-xs font-medium text-slate-200">SSD1306 128×64 I2C OLED</div>
          <div className="font-mono text-[11px] text-slate-400">0x3C · Monochrome · 3 Layouts</div>
        </div>
        <div className="flex items-center gap-1 rounded-lg border border-slate-800 bg-[#0B1120] p-1">
          {(
            [
              ['spectrum', 'Spectrum'],
              ['classic', 'Classic'],
              ['stage', 'Stage'],
            ] as const
          ).map(([modeKey, label]) => (
            <button
              key={modeKey}
              type="button"
              onClick={() => onSelectMode(modeKey)}
              className={`rounded-md px-2.5 py-1 text-xs font-medium transition-colors whitespace-nowrap ${
                track.mode === modeKey
                  ? 'bg-blue-600 text-white'
                  : 'text-slate-400 hover:text-slate-100'
              }`}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      <div className="rounded-lg border-2 border-[#1b2740] bg-[#02050B] p-2.5">
        <canvas
          ref={canvasRef}
          width={256}
          height={128}
          className="aspect-[2/1] w-full rounded bg-[#02060D]"
          aria-label="Simulated 128 by 64 monochrome OLED screen"
        />
      </div>
    </div>
  );
}
