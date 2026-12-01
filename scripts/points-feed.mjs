// Builds www/points.json from Wahapedia's data export (Warhammer 40,000, 11th edition).
// Runs on GitHub Actions once a week and before every web deploy. No dependencies.
import { writeFile } from 'node:fs/promises';

const BASE = 'https://wahapedia.ru/wh40k11ed/';
const HEADERS = { 'User-Agent': 'Servo points feed (https://github.com/dzingariello/servo)' };

async function csv(name) {
  const r = await fetch(BASE + name, { headers: HEADERS });
  if (!r.ok) throw new Error(`${name}: HTTP ${r.status}`);
  const lines = (await r.text()).replace(/^﻿/, '').split(/\r?\n/).filter(l => l.trim());
  const head = lines[0].split('|').map(h => h.trim());
  console.log(`${name}: ${lines.length - 1} rows · columns: ${head.join(', ')}`);
  return lines.slice(1).map(l => { const c = l.split('|'); return Object.fromEntries(head.map((h, i) => [h, (c[i] || '').trim()])); });
}
const col = (row, ...names) => { for (const n of names) if (row[n] !== undefined && row[n] !== '') return row[n]; return ''; };
const clean = s => s.replace(/<[^>]+>/g, '').replace(/&amp;/g, '&').replace(/&#39;|&rsquo;|’/g, "'").replace(/\s+/g, ' ').trim();

const [factions, sheets, costs, last] = await Promise.all([
  csv('Factions.csv'), csv('Datasheets.csv'), csv('Datasheets_models_cost.csv'), csv('Last_update.csv').catch(() => []),
]);

const slug = {};
for (const f of factions) {
  const link = col(f, 'link', 'Link');
  const m = /\/factions\/([^/]+)/.exec(link);
  slug[col(f, 'id', 'ID')] = m ? m[1] : clean(col(f, 'name')).toLowerCase().replace(/[^a-z0-9]+/g, '-');
}
const tiers = {};
for (const c of costs) {
  const id = col(c, 'datasheet_id'), desc = clean(col(c, 'description', 'line_description')), pts = parseInt(col(c, 'cost', 'Cost'), 10);
  const n = /(\d+)\s*models?/i.exec(desc), line = parseInt(col(c, 'line'), 10) || 0;
  if (!id || !n || !Number.isFinite(pts)) continue;
  (tiers[id] ||= []).push([+n[1], pts, line]);
}
// Some datasheets list a second cost table further down; the first one is the standard cost.
const firstTable = t => { const seen = new Map(); for (const [n, p] of t.slice().sort((a, b) => a[2] - b[2])) if (!seen.has(n)) seen.set(n, [n, p]); return [...seen.values()].sort((a, b) => a[0] - b[0]); };
const out = {};
let count = 0;
for (const d of sheets) {
  const id = col(d, 'id', 'ID'), t = tiers[id];
  if (!t || col(d, 'virtual') === 'true') continue;
  const name = clean(col(d, 'name'));
  const entry = { f: slug[col(d, 'faction_id')] || '', u: col(d, 'link'), t: firstTable(t) };
  (out[name] ||= []).push(entry); count++;
}
if (count < 200) throw new Error(`Only ${count} datasheets with points; refusing to publish.`);
const updated = clean(col(last[0] || {}, 'last_update')) || new Date().toISOString().slice(0, 10);
await writeFile('www/points.json', JSON.stringify({ updated, ver: `${updated} · v2`, generated: new Date().toISOString(), source: 'Wahapedia data export, Warhammer 40,000 11th edition', count, sheets: out }));
console.log(`Wrote ${count} datasheets (${Object.keys(out).length} names), Wahapedia update ${updated}.`);
