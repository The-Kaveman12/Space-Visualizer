// Awkward situations: subtle drops, human drumming, pauses, volume changes, song changes, silence and noise.
import { Song, chord, songs, RATE } from './songs.mjs'; import { PATHS, Stage } from './paths.mjs';
const P = PATHS['direct, full volume'], SCREEN = .04; let failed = 0;
function play(x, len, fix = v => v, delay = -SCREEN){
  const G = new Stage(P.gate), out = { kicks: [], drops: [], bpm: [], tension: [], G };
  for (let t = .02; t < len - .3; t += 1 / 60) {
    for (const u of [t - .008, t]) { const w = fix(x, u, G); G.hear(u, w === null ? new Float32Array(64).fill(-140) : P.frame(w, Math.round(u * RATE))); }
    G.tick(t, delay); if (G.hits.kick) out.kicks.push(t + SCREEN); if (G.hits.drop) out.drops.push(t + SCREEN); out.tension.push(G.tension);
  }
  return out;
}
const hits = (truth, got, w = .1) => truth.filter(k => got.some(x => Math.abs(x - k) < w)).length;
function check(name, ok, detail){ if (!ok) failed++; console.log(`${ok ? 'ok  ' : 'FAIL'} ${name.padEnd(52)} ${detail}`); }
const fmt = a => a.map(x => x.toFixed(1)).join(' ') || 'none';

function beat(s, i, o = {}){ const b = s.b, t = i * 4 * b, j = () => (o.human || 0) * (Math.sin(i * 7.3 + (j.n = (j.n || 0) + 1) * 2.7));
  for (const k of o.kicks || [0, 1, 2, 3]) s.kick(t + k * b + j(), o.kg || .8); for (const k of [1, 3]) s.snare(t + k * b + j(), .45); for (let k = 0; k < 8; k++) s.hat(t + k * b / 2 + j(), o.hat || .14);
  if (o.bass !== 0) for (let k = 0; k < 4; k++) s.bass(t + (k + .5) * b, b * .45, 33 + [0, -4, 3, -2][i & 3], o.bass || .35); s.pad(t, 4 * b, chord(i), o.pad || .04); }
{ // the bass never fully leaves: verse at lower energy, then a big chorus
  const s = new Song('', 128, 28); for (let i = 0; i < 28; i++) i < 14 ? beat(s, i, { kg: .35, bass: .12, hat: .05, pad: .02 }) : beat(s, i, { pad: .09, hat: .25, kg: .9, bass: .5 }); s.x = s.x.map(v => v * 1); s.done();
  const r = play(s.x, s.len), d = 14 * 4 * s.b; check('verse to big chorus, bass never cut', r.drops.length === 1 && Math.abs(r.drops[0] - d) < .15, `drop at ${d.toFixed(1)}, saw ${fmt(r.drops)}`); }
{ // the bass stays in the build and is only filtered
  const s = new Song('', 126, 28); for (let i = 0; i < 28; i++) { if (i < 8 || i >= 16) beat(s, i); else { for (let k = 0; k < 4; k++) s.kick((i * 4 + k) * s.b, .22); s.pad(i * 4 * s.b, 4 * s.b, chord(i), .08); } } s.riser(12 * 4 * s.b, 16 * s.b); s.done();
  const r = play(s.x, s.len), d = 64 * s.b; check('build with a quiet kick still going', r.drops.length === 1 && Math.abs(r.drops[0] - d) < .15, `drop at ${d.toFixed(1)}, saw ${fmt(r.drops)}`); }
{ // two drops, 20 s apart
  const s = new Song('', 140, 40); const on = i => i < 4 || (i >= 12 && i < 20) || i >= 28; for (let i = 0; i < 40; i++) on(i) ? beat(s, i) : (s.pad(i * 4 * s.b, 4 * s.b, chord(i), .07), i % 8 > 1 && s.riser(i * 4 * s.b, 4 * s.b, .08)); s.done();
  const r = play(s.x, s.len), d = [48 * s.b, 112 * s.b]; check('two drops in one song', hits(d, r.drops, .15) === 2 && r.drops.length === 2, `drops at ${fmt(d)}, saw ${fmt(r.drops)}`); }
{ const s = new Song('', 104, 24); for (let i = 0; i < 24; i++) beat(s, i, { human: .012, kicks: i & 1 ? [0, 1.75, 2.5] : [0, 2] }); s.done(); const K = s.kicks.filter(k => k > 1 && k < s.len - 1.5), r = play(s.x, s.len), h = hits(K, r.kicks);
  check('human drummer, loose timing', h >= K.length * .9 && !r.drops.length, `${h}/${K.length} kicks, drops ${fmt(r.drops)}`); }
{ const s = new Song('', 92, 22); for (let i = 0; i < 22; i++) { const t = i * 4 * s.b; for (const k of [0, .75, 2.5]) s.kick(t + k * s.b, .7); for (const k of [1, 3]) s.snare(t + k * s.b, .6); for (let k = 0; k < 8; k++) s.hat(t + (k / 2 + (k & 1) * .08) * s.b, .12); s.bass(t, 3.5 * s.b, 31, .4); for (let k = 0; k < 16; k++) s.pluck(t + (k / 4) * s.b, 62 + (k * 5 % 7), .22 * (k % 3 ? .6 : 1)); } s.done();
  const K = s.kicks.filter(k => k > 1 && k < s.len - 1.5), r = play(s.x, s.len), h = hits(K, r.kicks); check('hip-hop with busy vocals-like melody', h >= K.length * .85 && !r.drops.length, `${h}/${K.length} kicks, drops ${fmt(r.drops)}`); }
const house = songs()[0], K = (a, b) => house.kicks.filter(k => k > a && k < b);
{ const r = play(house.x, 15, (x, u) => u > 6 && u < 9 ? null : x); const h = hits(K(9.5, 14.5), r.kicks), quiet = r.kicks.filter(k => k > 6.35 && k < 8.95).length;
  check('pause for 3 s, then resume', h >= K(9.5, 14.5).length * .9 && quiet === 0 && !r.drops.length, `${h}/${K(9.5, 14.5).length} kicks after, ${quiet} pulses in the pause, drops ${fmt(r.drops)}`); }
{ let told = 0; const soft = house.x.map(v => v * .12); const r = play(house.x, 15, (x, u, G) => { if (u > 6 && told < 1) { told = 1; G.engine.relearn(); } if (u > 10 && told < 2) { told = 2; G.engine.relearn(); } return u > 6 && u < 10 ? soft : x; });
  const a = hits(K(7, 10), r.kicks), b = hits(K(11, 14.5), r.kicks); check('volume way down, then back up', a >= K(7, 10).length * .85 && b >= K(11, 14.5).length * .85 && !r.drops.length, `${a}/${K(7, 10).length} quiet, ${b}/${K(11, 14.5).length} loud, drops ${fmt(r.drops)}`); }
{ const all = songs(), dnb = all[2], x = Float32Array.from(house.x.slice(0, 26 * RATE)); x.set(dnb.x.slice(0, 13 * RATE), 13 * RATE); const T = dnb.kicks.filter(k => k > 1.5 && k < 11).map(k => k + 13), r = play(x, 25), h = hits(T, r.kicks);
  check('song changes with no gap (124 to 174 BPM)', h >= T.length * .85 && !r.drops.length, `${h}/${T.length} kicks in the new song, drops ${fmt(r.drops)}`); }
{ const r = play(new Float32Array(20 * RATE), 20); check('digital silence', !r.kicks.length && !r.drops.length, `${r.kicks.length} pulses`); }
{ let v = 0; const x = Float32Array.from({ length: 20 * RATE }, () => (v = (v * 16807 + 11) % 2147483647, v / 2147483647 - .5) * .3), r = play(x, 20); check('steady noise (no beat)', r.kicks.length <= 15 && !r.drops.length, `${r.kicks.length} pulses in 20 s, drops ${fmt(r.drops)}`); }
{ const x = new Float32Array(30 * RATE); for (let i = 0; i < x.length; i++) { const t = i / RATE; x[i] = .25 * Math.sin(2 * Math.PI * 130 * t) * (1 + .5 * Math.sin(t * 1.3)) + .2 * Math.sin(2 * Math.PI * 196 * t) * (1 + .5 * Math.sin(t * .9)); } const r = play(x, 30); check('slow ambient swells', r.kicks.length < 15 && !r.drops.length, `${r.kicks.length} pulses in 30 s, drops ${fmt(r.drops)}`); }
console.log(failed ? `\n${failed} failed` : '\nAll passed'); process.exitCode = failed ? 1 : 0;
