// An hour of music, bad input, and the cost of listening.
import { songs, RATE } from './songs.mjs'; import { PATHS, Stage } from './paths.mjs';
const P = PATHS['capture'], x = songs()[0].x, len = x.length / RATE - .1, F = []; for (let t = .02; t < len; t += .01) F.push(P.frame(x, Math.round(t * RATE)));
let bad = 0; const say = (ok, what) => { if (!ok) bad++; console.log((ok ? 'ok   ' : 'FAIL ') + what); };
const finite = G => ['bass', 'mid', 'treb', 'level', 'tension', 'kick', 'glow', 'snare', 'hat', 'drop', 'rush'].every(k => Number.isFinite(G[k]) && G[k] >= 0 && G[k] <= 1.01) && G.spec.every(Number.isFinite);
{ const G = new Stage(-84); let kicks = 0, drops = 0, ok = true; const t0 = performance.now(); let n = 0;
  for (let t = 0; t < 3600; t += .02) { G.hear(t - .01, F[n++ % F.length]); G.hear(t, F[n++ % F.length]); G.tick(t, t % 600 < 300 ? -.04 : .2); if (G.hits.kick) kicks++; if (G.hits.drop) drops++; if (n % 500 < 2) ok &&= finite(G); }
  const cost = (performance.now() - t0) / 180000; say(ok && finite(G), `an hour of play stays sane (${kicks} kicks, ${drops} drops)`);
  say(drops >= 50 && drops <= 60, `drops repeat with the song: ${drops} in ${(3600 / len).toFixed(0)} plays`);
  const held = [G.frames, G.queue, G.kicks, G.onsets, G.engine.past, G.engine.low.hist, G.engine.snares, G.engine.highs].map(a => a.length); say(Math.max(...held) < 400, `nothing piles up (largest list ${Math.max(...held)})`); say(cost < 1.5, `listening costs ${cost.toFixed(3)} ms a frame here`); }
{ const G = new Stage(-84); const odd = [-Infinity, NaN, 0, 200, -1000]; for (let i = 0; i < 4000; i++) { const f = Float32Array.from(F[i % F.length]); if (i % 7 === 0) f.fill(odd[i % 5]); if (i % 11 === 0) f[i % 64] = NaN; G.hear(i * .01 - (i % 50 === 0 ? .5 : 0), f); G.tick(i * .01, 0); } for (let i = 0; i < 1500; i++) { G.hear(40 + i * .01, F[i]); G.tick(40 + i * .01, 0); } let k = 0; for (let i = 1500; i < 2500; i++) { G.hear(40 + i * .01, F[i % 1400]); G.tick(40 + i * .01, 0); if (G.hits.kick) k++; } say(finite(G) && k > 12, `recovers from broken input (${k} kicks in the next 10 s)`); }
{ const G = new Stage(-84); let back = 0; for (let i = 0; i < 1300; i++) { const f = Float32Array.from(F[i]); if (i > 300 && i < 360) for (let k = 0; k < 64; k++) f[k] = 0; G.hear(i * .01, f); G.tick(i * .01, 0); if (i > 370 && G.hits.kick && !back) back = i * .01 - 3.6; } say(back && back < 4.5, `hears the beat again ${back.toFixed(1)} s after a loud blast`); }
console.log(bad ? `\n${bad} failed` : '\nAll passed'); process.exitCode = bad ? 1 : 0;
