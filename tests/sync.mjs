// Scores the music engine against songs with known beats and drops.  Run: node tests/sync.mjs
import { songs, RATE } from './songs.mjs'; import { PATHS, Engine, Stage, matchTaps } from './paths.mjs';
const med = a => a.length ? [...a].sort((x, y) => x - y)[a.length >> 1] : NaN, ms = x => Number.isNaN(x) ? '  - ' : String(Math.round(x * 1000)).padStart(4);
const near = (list, t, w = .07) => list.some(x => Math.abs(x - t) < w); let failed = 0;   // bass swelling back after a kick counts as "false" here, so a few are expected
for (const [path, P] of Object.entries(PATHS)) {
  if (process.env.P && !path.includes(process.env.P)) continue;
  console.log(`\n${path}\n${'song'.padEnd(34)}kicks found  false  lag ms | snares  false | drops found  false  lag ms | tempo      beat error ms`);
  for (const s of songs()) {
    const E = new Engine(P.gate), got = { kick: [], snare: [], hat: [], drop: [] }, beatErr = [], tempo = [];
    for (let t = .02, k = 0; t < s.len - .2; t += k++ % 3 ? .010 : .012) {
      const f = E.push(t, P.frame(s.x, Math.round(t * RATE)));
      for (const e of f.events) got[e.type].push({ seen: t, t: e.t });
      if (E.tempo.sure > .6 && s.drops.length) { const T = E.tempo; tempo.push(60 / T.period); const e = T.next / (s.b / 2); beatErr.push((e - Math.round(e)) * s.b / 2); }
    }
    const seen = got.kick.map(k => k.seen), hit = s.kicks.filter(k => seen.some(x => x - k > -.01 && x - k < .08));
    const truth = [...s.kicks, ...s.lows, ...s.snares], wrong = seen.filter(x => !near(truth, x - .02)).length;
    const lag = med(s.kicks.map(k => seen.find(x => x > k - .01 && x < k + .08)).map((x, i) => x - s.kicks[i]).filter(x => x === x));
    if (process.env.V && wrong) console.log(s.name, 'false:', seen.filter(x => !near(truth, x - .02)).slice(0, 14).map(x => { const b = s.kicks.filter(k => k < x).pop(); return x.toFixed(2) + ' (+' + ((x - b) * 1000 | 0) + 'ms)'; }).join(' '));
    const dl = s.drops.map(d => got.drop.find(x => Math.abs(x.seen - d) < .4)).filter(Boolean), extra = got.drop.length - dl.length;
    const sn = got.snare.map(k => k.seen), sh = s.snares.filter(k => k < s.len - 1 && sn.some(x => x - k > -.01 && x - k < .08)).length, sw = sn.filter(x => !near([...s.snares, ...s.kicks], x - .02)).length;
    const recall = s.kicks.length ? hit.length / s.kicks.length : 1;
    if (recall < (P.target ?? .9) || dl.length < s.drops.length || extra || wrong > seen.length * .2) { failed++; s.bad = '  <--'; }
    console.log(s.name.padEnd(34) + `${String(hit.length).padStart(4)}/${String(s.kicks.length).padEnd(5)}${String(wrong).padStart(6)}   ${ms(lag)}   | ${String(sh).padStart(3)}/${String(s.snares.filter(x => x < s.len - 1).length).padEnd(4)} ${String(sw).padStart(3)}  | ${dl.length}/${s.drops.length}        ${String(extra).padStart(4)}   ${ms(med(dl.map((x, i) => x.seen - s.drops[i])))}   | ${(med(tempo) || 0).toFixed(1).padStart(5)}/${s.bpm}  ${ms(med(beatErr))}${s.bad || ''}${extra ? ' extra at ' + got.drop.map(x => x.seen.toFixed(1)) : ''}`);
  }
}

// End to end: when does the picture move, compared with when the listener hears the kick?
console.log('\nPicture against ear (negative = picture early)\nsetup                                        kicks shown  typical  worst 10%');
const SCREEN = .04, s = songs()[0];
for (const [label, ear, delay, taps] of [['phone speaker, direct', 0, -SCREEN], ['Bluetooth 120 ms late, tapped', .12, null, 1], ['Android overcorrects by 150 ms, tapped', -.15, null, 1], ['Bluetooth 250 ms late, untouched (before)', .25, -SCREEN], ['Bluetooth 250 ms late, tapped', .25, null, 1], ['Bluetooth 330 ms late, tapped', .33, null, 1], ['Bluetooth capture, 180 ms reported', .18, .18 - SCREEN]]) {
  const P = PATHS['direct, full volume'], G = new Stage(P.gate), shown = []; let D = delay ?? -SCREEN, tapped = [];
  for (let t = .02, i = 0; t < s.len - .5; t += 1 / 60, i++) {
    for (const u of [t - .008, t]) G.hear(u, P.frame(s.x, Math.round(u * RATE)));
    if (taps && delay === null && t > 8 && !tapped.length) { tapped = s.kicks.slice(4, 12).map((k, j) => k + ear + [.02, -.03, .01, .03, -.02, 0, .015, -.01][j]); const d = matchTaps(tapped, G.onsets, .08); D = d - SCREEN; console.log(`  (tapping along measured ${Math.round(d * 1000)} ms)`); }
    G.tick(t, D); if (G.hits.kick && t > 9) shown.push(t + SCREEN);
  }
  const err = s.kicks.filter(k => k > 9.5 && k < s.len - 1.5).map(k => shown.map(x => x - k - ear).reduce((a, b) => Math.abs(b) < Math.abs(a) ? b : a, 9)), ok = err.filter(e => Math.abs(e) < .1), worst = ok.map(Math.abs).sort((a, b) => a - b)[ok.length * .9 | 0];
  if (!/before/.test(label) && (ok.length < err.length * .9 || Math.abs(med(ok)) > .035)) failed++;
  console.log(`${label.padEnd(45)}${ok.length}/${err.length}       ${ms(med(ok))} ms  ${ms(worst)} ms`);
}
// Every song through the phone speaker: are the pulses on screen real, and does the drop land on the drop?
console.log('\nOn screen, phone speaker            kicks shown  typical  stray pulses   drop on screen');
for (const s of songs()) {
  const P = PATHS['direct, full volume'], G = new Stage(P.gate), shown = [], drops = [];
  for (let t = .02; t < s.len - .3; t += 1 / 60) { for (const u of [t - .008, t]) G.hear(u, P.frame(s.x, Math.round(u * RATE))); G.tick(t, -SCREEN); if (G.hits.kick) shown.push(t + SCREEN); if (G.hits.drop) drops.push(t + SCREEN); }
  const K = s.kicks.filter(k => k > 1 && k < s.len - 1), err = K.map(k => shown.map(x => x - k).reduce((a, b) => Math.abs(b) < Math.abs(a) ? b : a, 9)).filter(e => Math.abs(e) < .1), real = [...s.kicks, ...s.lows, ...s.snares], stray = shown.filter(x => x > 1 && !near(real, x - .02, .085)).length;
  const late = s.drops.map(d => drops.map(x => x - d).find(x => Math.abs(x) < .4));
  if (err.length < K.length * .9 || stray > shown.length * .15 || late.some(x => !(Math.abs(x) < .12)) || drops.length !== s.drops.length) { failed++; console.log('below target:'); }
  console.log(`${s.name.padEnd(36)}${String(err.length).padStart(3)}/${String(K.length).padEnd(4)}   ${ms(med(err))} ms   ${String(stray).padStart(3)} of ${String(shown.length).padEnd(4)}    ${late.map(x => ms(x) + ' ms').join() || '   (none)'}`);
}
console.log(failed ? `\n${failed} below target` : '\nAll on target'); process.exitCode = failed ? 1 : 0;
