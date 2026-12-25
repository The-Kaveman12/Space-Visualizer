// Original test songs, drawn from scratch so that every kick, bass note and drop time is known exactly.
export const RATE = 48000;
let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647 * 2 - 1;
const hz = n => 440 * 2 ** ((n - 69) / 12);

export class Song {
  constructor(name, bpm, bars){ this.name = name; this.bpm = bpm; this.b = 60 / bpm; this.len = bars * 4 * this.b + 1; this.x = new Float32Array(Math.ceil(this.len * RATE)); this.kicks = []; this.lows = []; this.snares = []; this.drops = []; }
  add(t, d, f){ const s = Math.round(t * RATE), n = Math.min(this.x.length - s, d * RATE | 0); for (let i = 0; i < n; i++) this.x[s + i] += f(i / RATE); }
  kick(t, g = .8){ this.kicks.push(t); let ph = 0; this.add(t, .3, u => { ph += (48 + 130 * Math.exp(-u * 32)) / RATE; return g * (Math.sin(2 * Math.PI * ph) * Math.exp(-u * 11) + .12 * rnd() * Math.exp(-u * 300)) * Math.min(1, u * 900); }); }
  snare(t, g = .5){ this.snares.push(t); this.add(t, .22, u => g * (.7 * rnd() * Math.exp(-u * 20) + .5 * Math.sin(2 * Math.PI * 195 * u) * Math.exp(-u * 28))); }
  hat(t, g = .16){ let p = 0; this.add(t, .06, u => { const r = rnd(), y = r - p; p = r; return g * y * Math.exp(-u * 70); }); }
  bass(t, d, n, g = .35, wob = 0){ this.lows.push(t); if (wob) for (let k = 0; k / wob < d; k++) this.lows.push(t + k / wob, t + (k + .25) / wob, t + (k + .75) / wob); const f = hz(n); let lp = 0; this.add(t, d, u => { const saw = 2 * ((f * u) % 1) - 1, c = .05 + (wob ? .14 * (1 + Math.sin(2 * Math.PI * wob * u)) : .03); lp += (saw - lp) * c; return g * (lp + .6 * Math.sin(2 * Math.PI * f * u)) * Math.min(1, u * 200) * Math.min(1, (d - u) * 60); }); }
  pad(t, d, ns, g = .06){ for (const n of ns) for (const k of [.997, 1.003]) { const f = hz(n) * k; this.add(t, d, u => g * (2 * ((f * u) % 1) - 1) * Math.min(1, u * 3) * Math.min(1, (d - u) * 8) * .6); } }
  pluck(t, n, g = .15){ this.lows.push(t); const f = hz(n); this.add(t, .4, u => g * Math.sin(2 * Math.PI * f * u + 1.5 * Math.sin(4 * Math.PI * f * u) * Math.exp(-u * 9)) * Math.exp(-u * 8)); }
  riser(t, d, g = .22){ let lp = 0; this.add(t, d, u => { const k = u / d, r = rnd(); lp += (r - lp) * (.9 - .8 * k); return g * k * k * (r - lp) * 1.4 + g * .3 * k * Math.sin(2 * Math.PI * (300 * u + 900 * u * k)); }); }
  done(){ let m = 0; for (const v of this.x) m = Math.max(m, Math.abs(v)); for (let i = 0; i < this.x.length; i++) this.x[i] = Math.tanh(this.x[i] / m * 2.2) * .93; return this; }
}
export const chord = i => [[57, 60, 64], [53, 57, 60], [55, 60, 64], [55, 59, 62]][i & 3];

function dance(name, bpm, { sub = 33, swing = 0, gap = 0, half = false, brk = false, wob = 0, rumble = false }){
  const s = new Song(name, bpm, 32), b = s.b, bar = 4 * b;
  const groove = i => {
    const t = i * bar, S = b / 4;
    if (brk) { for (const k of [0, 10]) s.kick(t + k * S); for (const k of [4, 12]) s.snare(t + k * S); s.snare(t + 7 * S, .18); }
    else if (half) { s.kick(t); if (i & 1) s.kick(t + 7 * S); s.snare(t + 8 * S, .7); }
    else for (let k = 0; k < 4; k++) { s.kick(t + k * b); if (k & 1) s.snare(t + k * b, .4); }
    for (let k = 0; k < 8; k++) s.hat(t + k * b / 2 + (k & 1) * swing);
    const n = sub + [0, -4, 3, -2][i >> 1 & 3];
    if (half) s.bass(t, bar * .97, n, .45, wob); else if (rumble) for (let k = 0; k < 16; k++) { if (k & 3) s.bass(t + k * S, S * .9, n, .3); }
    else if (brk) { s.bass(t, b * 2.4, n, .45); s.bass(t + b * 2.5, b * 1.4, n + 3, .45); } else for (let k = 0; k < 4; k++) s.bass(t + (k + .5) * b, b * .45, n, .4);
    s.pad(t, bar, chord(i >> 1), .03);
  };
  for (let i = 0; i < 8; i++) groove(i);
  for (let i = 8; i < 16; i++) { s.pad(i * bar, bar, chord(i >> 1), .07); for (let k = 0; k < 8; k++) s.pluck((i * 4 + k / 2) * b, chord(i >> 1)[k % 3] + 12); }
  for (let i = 12; i < 16; i++) { const div = [1, 2, 4, 8][i - 12]; for (let k = 0; k < 4 * div; k++) { const t = i * bar + k * b / div; if (t < 16 * bar - gap * b) s.snare(t, .12 + .06 * (i - 12)); } }
  s.riser(12 * bar, 4 * bar - gap * b); if (gap) { const a = (16 * bar - gap * b) * RATE | 0, z = 16 * bar * RATE | 0; s.x.fill(0, a, z); }
  s.drops.push(16 * bar); for (let i = 16; i < 32; i++) groove(i);
  return s.done();
}
function trap(){
  const s = new Song('trap 150, long 808s', 150, 32), b = s.b, S = b / 4;
  for (let i = 0; i < 32; i++) { const t = i * 4 * b; s.pad(t, 4 * b, chord(i >> 1), .05); for (let k = 0; k < 8; k++) s.pluck(t + k * b / 2, chord(i)[k % 3] + 12, .1);
    if (i < 6) continue; if (i === 6) s.drops.push(t);
    for (const k of [0, 6, 11]) { s.kick(t + k * S, .6); s.bass(t + k * S, S * 4.5, 31 + (k === 11 ? 3 : 0), .5); } s.snare(t + 8 * S, .6); for (let k = 0; k < 16; k += k > 11 ? 1 : 2) s.hat(t + k * S); }
  return s.done();
}
function rock(){
  const s = new Song('rock 112, no drops', 112, 28), b = s.b;
  for (let i = 0; i < 28; i++) { const t = i * 4 * b, r = 40 + [0, 5, 3, 7][i & 3]; for (const k of [0, 1.5, 2]) s.kick(t + k * b); for (const k of [1, 3]) s.snare(t + k * b, .6); for (let k = 0; k < 8; k++) { s.hat(t + k * b / 2, .22); s.bass(t + k * b / 2, b * .45, r - 12, .3); s.pad(t + k * b / 2, b * .45, [r, r + 7, r + 12], .1); } }
  return s.done();
}
function ballad(){
  const s = new Song('piano ballad, no drums', 72, 16), b = s.b;
  for (let i = 0; i < 16; i++) for (let k = 0; k < 8; k++) { s.pluck((i * 4 + k / 2) * b, chord(i)[k % 3] + (k & 4 ? 12 : 0), .3); if (k === 0) { s.pluck(i * 4 * b, chord(i)[0] - 12, .4); s.lows.push(i * 4 * b); } }
  return s.done();
}
export const songs = () => { seed = 7; return [
  dance('house 124', 124, {}), dance('techno 132, rumbling bass', 132, { rumble: true, sub: 29 }), dance('drum and bass 174', 174, { brk: true, sub: 29 }),
  dance('dubstep 140, silence before drop', 140, { half: true, wob: 4.67, gap: 1, sub: 28 }), dance('funky house 118, swung', 118, { swing: .05, gap: .5 }), trap(), rock(), ballad()]; };
