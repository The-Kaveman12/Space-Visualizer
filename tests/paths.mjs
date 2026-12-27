// What the engine receives on a real phone: short windows of samples, rounded the way each listening mode rounds them.
import { readFileSync } from 'node:fs'; import vm from 'node:vm'; import { RATE } from './songs.mjs';
const page = process.env.PAGE || new URL('../index.html', import.meta.url);
export const { Engine, Stage, Bands, matchTaps, ClickSetup, Memory, Pack, plan } = vm.runInThisContext(readFileSync(page, 'utf8').match(/<script id="engine">([\s\S]*?)<\/script>/)[1] + ';({ Engine, Stage, Bands, matchTaps, ClickSetup, Memory, Pack, plan })');
const win = (x, end) => { const n = 1024, w = new Float32Array(n), s = end - n; for (let i = Math.max(0, -s); i < n; i++) w[i] = x[s + i] ?? 0; return w; };
const rounded = (x, end, volume) => win(x, end).map(v => Math.trunc(v * volume * 128) / 128);
// Very low volume: Android scales each 20 ms piece to its own peak, and the app rebuilds the ups and downs from a level
// meter that covers about half a second. Mirrors DirectWorker in AudioTap.java.
const peaks = new WeakMap(), B = 960;
function boosted(x, end, volume){
  let P = peaks.get(x); if (!P) { P = new Float32Array(Math.ceil(x.length / B)); for (let i = 0; i < x.length; i++) P[i / B | 0] = Math.max(P[i / B | 0], Math.abs(x[i])); peaks.set(x, P); }
  const w = win(x, end), s = end - 1024; let top = 1e-6; for (let i = 0; i < 1024; i++) { w[i] = Math.trunc(w[i] / Math.max(1e-5, P[Math.max(0, (s + i) / B | 0)] || 0) * 127); top = Math.max(top, Math.abs(w[i])); }
  const k = end / B | 0; let level = 0; for (let j = Math.max(0, k - 25); j < k; j++) level = Math.max(level, P[j]);
  return w.map(v => v / top * level);
}
export const PATHS = {
  'capture': { gate: -84, frame: (x, e) => Bands(win(x, e), RATE) },
  'direct, full volume': { gate: -76, frame: (x, e) => Bands(rounded(x, e, 1), RATE) },
  'direct, almost muted': { gate: -76, target: .7,   // Android throws detail away here, so less is expected
    frame: (x, e) => Bands(boosted(x, e), RATE) },
  'direct, 20% volume': { gate: -76, frame: (x, e) => Bands(rounded(x, e, .1), RATE) },
};
