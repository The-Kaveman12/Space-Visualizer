// Headphone setup: do the app's clicks and a person's taps give the right delay, whatever the real one is?
import { RATE } from './songs.mjs'; import { PATHS, ClickSetup } from './paths.mjs';
const LEN = 22, x = new Float32Array(LEN * RATE), P = 1.2; let bad = 0, seed = 5; const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647, bell = () => (rnd() + rnd() + rnd() + rnd() - 2) * 1.0;
for (let k = 0; k * P + .5 < LEN - .3; k++) for (let i = 0; i < .16 * RATE; i++) { const t = i / RATE; x[Math.round((k * P + .5) * RATE) + i] = .45 * (Math.sin(2 * Math.PI * 95 * t) * Math.exp(-28 * t) + .6 * Math.sin(2 * Math.PI * 1800 * t) * Math.exp(-180 * t)); }
console.log('listening                 real delay   measured   error');
for (const path of ['direct, full volume', 'direct, 20% volume', 'direct, almost muted', 'capture']) for (const real of [-.2, 0, .1, .25, .42, .52, .65]) {
  const S = new ClickSetup(), taps = []; for (let k = 3; k < 14; k++) taps.push(k * P + .5 + real + bell() * .035); if (real === .25) taps[4] += .3;   // one slip
  let r = null, n = 0; for (let t = .05; t < LEN - 1; t += .01) { if (t > 6 && t < 6.35 && path === 'capture') continue; S.hear(t, PATHS[path].frame(x, Math.round(t * RATE))); while (taps.length && taps[0] <= t) { S.tap(taps.shift()); r = S.result(); if (r?.steady) { n = S.taps.length; taps.length = 0; } } }
  const e = r ? r.delay - real : 9, ok = r?.steady && Math.abs(e) < .03; if (!ok) bad++;
  console.log(`${path.padEnd(24)} ${String(Math.round(real * 1000)).padStart(6)} ms  ${r ? String(Math.round(r.delay * 1000)).padStart(6) : '  none'} ms  ${r ? String(Math.round(e * 1000)).padStart(4) : ''} ms after ${n} taps ${ok ? '' : '  <-- FAIL'}`);
}
console.log(bad ? `\n${bad} failed` : '\nAll passed'); process.exitCode = bad ? 1 : 0;
