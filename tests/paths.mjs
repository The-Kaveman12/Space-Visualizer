// What the engine receives on a real phone: short windows of samples, rounded the way each listening mode rounds them.
import { readFileSync } from 'node:fs'; import vm from 'node:vm'; import { RATE } from './songs.mjs';
const page = process.env.PAGE || new URL('../index.html', import.meta.url);
export const { Engine, Stage, Bands, matchTaps } = vm.runInThisContext(readFileSync(page, 'utf8').match(/<script id="engine">([\s\S]*?)<\/script>/)[1] + ';({ Engine, Stage, Bands, matchTaps })');
const win = (x, end) => { const n = 1024, w = new Float32Array(n), s = end - n; for (let i = Math.max(0, -s); i < n; i++) w[i] = x[s + i] ?? 0; return w; };
const rounded = (x, end, volume) => win(x, end).map(v => Math.trunc(v * volume * 128) / 128);
export const PATHS = {
  'capture': { gate: -84, frame: (x, e) => Bands(win(x, e), RATE) },
  'direct, full volume': { gate: -76, frame: (x, e) => Bands(rounded(x, e, 1), RATE) },
  'direct, 20% volume': { gate: -76, frame: (x, e) => Bands(rounded(x, e, .1), RATE) },
};
