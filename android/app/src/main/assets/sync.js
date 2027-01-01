/* ---------------- SYNC between devices ----------------
   One JSON file (state.json) and the photos in the user's PRIVATE GitHub repo. Three-way merge: S.sync.base is what both
   sides had last time, so a tick, an un-tick and a delete on either device all carry over, and minutes add up.
   Never synced: blocked apps, limits, parachutes, screen time, laptop PIN, the GitHub key. The Gemini key is encrypted with the GitHub key. */
const SYNC_REPO = 'ndsarode17-ctrl/gate-tracker-data';
const SYNC_SETTINGS = ['startDate','targetMin','beeExam','semStart','prepStart','examStart','examEnd','nextTerm','timetable','collegeTT','collegeTT2','remindersOn','remindMorning','remindRevision','remindCheckin','remindSummary','focusLen','breakLen','parachutesPerWeek','studyUrl'];
const SYNC_KEYS = ['days','topics','photos','photoNotes','noteTopics','deadlines','reminders','bee','overrides'];
/* Counters: in the repo each device has its own numbers (day.cnt[device]), so minutes from both add up and sending
   the same thing twice can't count it twice. On the device, focusMin etc. stay the totals. */
const COUNTERS = ['focusMin','pomos','topicsToday'];
function cntOut(x) {
  const me = devId(), others = Object.entries(x.cnt || {}).filter(([k]) => k !== me).map(e => e[1]), own = {};
  for (const k of COUNTERS) { const n = (+x[k] || 0) - others.reduce((a, o) => a + (+o[k] || 0), 0); if (n > 0) own[k] = n; }
  for (const k in x.bySubject || {}) { const n = (+x.bySubject[k] || 0) - others.reduce((a, o) => a + (+(o.s || {})[k] || 0), 0); if (n > 0) (own.s = own.s || {})[k] = n; }
  x.cnt = Object.assign({}, x.cnt); if (Object.keys(own).length) x.cnt[me] = own; else delete x.cnt[me];
  if (!Object.keys(x.cnt).length) delete x.cnt;
  for (const k of COUNTERS) delete x[k]; delete x.bySubject;
}
function cntIn(x) {
  for (const o of Object.values(x.cnt || {})) { for (const k of COUNTERS) if (o[k]) x[k] = (x[k] || 0) + o[k]; for (const k in o.s || {}) { x.bySubject = x.bySubject || {}; x.bySubject[k] = (x.bySubject[k] || 0) + o.s[k]; } }
}
let syncBusy = false, syncTimer = null, syncErr = '', syncAgain = false;
const syncOn = () => !!(typeof S === 'object' && S && S.settings && S.settings.syncKey);
function devId() { const s = S.settings; if (!s.devId) s.devId = Math.random().toString(36).slice(2, 8); return s.devId; }
const clone = x => x === undefined ? undefined : JSON.parse(JSON.stringify(x));
const isObj = x => x && typeof x === 'object' && !Array.isArray(x);
function stable(x) { if (Array.isArray(x)) return '[' + x.map(stable).join(',') + ']'; if (isObj(x)) return '{' + Object.keys(x).filter(k => x[k] !== undefined).sort().map(k => JSON.stringify(k) + ':' + stable(x[k])).join(',') + '}'; return JSON.stringify(x === undefined ? null : x); }
const same = (a, b) => a === undefined || b === undefined ? a === b : stable(a) === stable(b);
const byId = a => Object.fromEntries((a || []).filter(x => x && x.id).map(x => [x.id, x]));
const doneCount = t => (t.reviews || []).filter(r => r.done).length;

/* B = last common version, L = this device, R = repo */
let joining = false;   // first sync of a device that already has data: no common version yet
function merge3(B, L, R, key, path) {
  if (path === 0) joining = B === undefined;
  if (same(L, R)) return clone(L);
  if (B !== undefined || path !== 0) { if (same(L, B)) return clone(R); if (same(R, B)) return clone(L); }
  if (key === 'unlocked') { const rank = { undefined:0, free:1, skip:2, bee:3, photos:4, code:5 }; return (rank[L] || 0) >= (rank[R] || 0) ? L : R; }
  if (L === undefined) return clone(R); if (R === undefined) return clone(L);      // changed on one side, deleted on the other: keep the change
  if (Array.isArray(L) && Array.isArray(R) && [...L, ...R].every(x => x && x.id)) {
    const b = byId(B), l = byId(L), r = byId(R), out = [];
    for (const id of new Set([...R.map(x => x.id), ...L.map(x => x.id)])) { const m = merge3(b[id], l[id], r[id], 'item', 1); if (m !== undefined) out.push(m); }
    return out;
  }
  if (key === 'maths' && isObj(L) && isObj(R)) return clone((+L.score || 0) >= (+R.score || 0) ? L : R);
  if (key === 'item' && L.reviews && R.reviews) return clone(doneCount(L) >= doneCount(R) ? L : R);
  if (key === 'item' && L.parts && R.parts) {   // a topic page: take the sources of both devices, merge its text again if they differ
    const id = a => Object.fromEntries(((a || {}).parts || []).map(p => [p.n, p])), b = id(B), l = id(L), r = id(R), parts = [];
    for (const n of new Set([...R.parts, ...L.parts].map(p => p.n))) { const m = merge3(b[n], l[n], r[n], 'part', 1); if (m !== undefined) parts.push(m); }
    const pick = k => clone(B && same(L[k], B[k]) ? R[k] : L[k]), out = clone(same(parts, R.parts) ? R : L); for (const k of ['title','subject','unit','other']) { out[k] = pick(k); if (out[k] === undefined) delete out[k]; }
    if (same(parts, L.parts) && same(parts, R.parts)) return Object.assign(clone(L.status === 'ok' ? L : R), { title:out.title, subject:out.subject, unit:out.unit });
    if (!parts.length) return undefined; out.parts = parts; if (!same(parts, L.parts) && !same(parts, R.parts)) ntSettle(out); return out;
  }
  if (key === 'item' && L.status && R.status && L.status !== R.status) return clone(L.status === 'done' ? L : R.status === 'done' ? R : L);
  if (isObj(L) && isObj(R)) {
    const out = {}, b = isObj(B) ? B : {};
    for (const k of new Set([...Object.keys(L), ...Object.keys(R)])) { const m = merge3(b[k], L[k], R[k], k, 1); if (m !== undefined) out[k] = m; }
    return out;
  }
  if (key === 'lectureMin' || key === 'lectureLaptop') return Math.max(+L || 0, +R || 0);
  return joining ? clone(R) : clone(L);   // both changed the same value: this device's newer edit; when joining, the repo's
}
/* what leaves the device: no local file paths, calendar ids or this device's own minutes */
function syncOut() {
  const d = { v:1 };
  for (const k of SYNC_KEYS) d[k] = clone(S[k] || (['days','bee','overrides'].includes(k) ? {} : []));
  for (const x in d.days) { cntOut(d.days[x]); delete d.days[x].lectureMin; if (!Object.keys(d.days[x]).length) delete d.days[x]; }
  d.photos = d.photos.map(p => { const name = p.name || String(p.url || '').split('/').pop(); delete p.url; p.name = name; return p; }).filter(p => /^[\w.-]+\.jpg$/.test(p.name));
  for (const x of d.deadlines) delete x.cal;
  d.settings = {}; for (const k of SYNC_SETTINGS) if (S.settings[k] !== undefined) d.settings[k] = clone(S.settings[k]);
  return d;
}
function dedupe(list) {   // both devices add the same CCE dates on first start
  const seen = {}; return list.filter(x => { const k = [x.type, x.subject, x.due, x.what].join('|'); if (seen[k]) { if (x.done) seen[k].done = true; return false; } seen[k] = x; return true; });
}
function syncIn(m) {
  const url = {}, cal = byId(S.deadlines), min = {};
  for (const p of S.photos) url[p.name || String(p.url || '').split('/').pop()] = p.url;
  for (const d in S.days) if (S.days[d].lectureMin) min[d] = S.days[d].lectureMin;
  const oldNames = Object.keys(url);
  for (const k of SYNC_KEYS) S[k] = clone(m[k]);
  for (const d in S.days) cntIn(S.days[d]);
  for (const d in min) { S.days[d] = S.days[d] || {}; S.days[d].lectureMin = min[d]; }
  for (const p of S.photos) if (url[p.name]) p.url = url[p.name];
  for (const n of oldNames) if (!S.photos.some(p => p.name === n) && A && A.deletePhoto) A.deletePhoto(url[n]);
  const left = byId(S.deadlines), twin = x => S.deadlines.find(y => y.type === x.type && y.due === x.due && y.what === x.what && y.subject === x.subject && !(cal[y.id] || {}).cal && !y.cal);
  for (const x of S.deadlines) if ((cal[x.id] || {}).cal) x.cal = cal[x.id].cal;
  for (const id in cal) if (!left[id] && cal[id].cal) { const t = twin(cal[id]); if (t) t.cal = cal[id].cal; else if (A && A.deleteEvent) { try { A.deleteEvent(cal[id].cal); } catch(e) {} } }
  for (const k of SYNC_SETTINGS) if (m.settings[k] !== undefined) S.settings[k] = clone(m.settings[k]);
}
/* ---- GitHub */
const utf8b64 = s => { const b = new TextEncoder().encode(s); let o = ''; for (let i = 0; i < b.length; i += 8192) o += String.fromCharCode(...b.subarray(i, i + 8192)); return btoa(o); };
const b64utf8 = b => new TextDecoder().decode(Uint8Array.from(atob(b.replace(/\s/g, '')), c => c.charCodeAt(0)));
async function gh(method, path, body) {
  const ctl = new AbortController(), t = setTimeout(() => ctl.abort(), 45000);
  try {
    const r = await fetch('https://api.github.com/repos/' + SYNC_REPO + path, { method, signal:ctl.signal, cache:'no-store', headers:{ Authorization:'Bearer ' + S.settings.syncKey, Accept:'application/vnd.github+json' }, body: body ? JSON.stringify(body) : undefined });
    return { code:r.status, j: await r.json().catch(() => ({})) };
  } finally { clearTimeout(t); }
}
async function ghFile(path) {
  const r = await gh('GET', '/contents/' + path); if (r.code !== 200) return { code:r.code };
  if (r.j.content) return { code:200, sha:r.j.sha, b64:r.j.content };
  const b = await gh('GET', '/git/blobs/' + r.j.sha); return { code:b.code, sha:r.j.sha, b64:(b.j || {}).content };   // files over 1 MB
}
/* ---- the Gemini key, encrypted with a key made from the GitHub key */
async function sealKey(salt) { const k = await crypto.subtle.importKey('raw', new TextEncoder().encode(S.settings.syncKey), 'PBKDF2', false, ['deriveKey']); return crypto.subtle.deriveKey({ name:'PBKDF2', hash:'SHA-256', salt, iterations:100000 }, k, { name:'AES-GCM', length:256 }, false, ['encrypt','decrypt']); }
const hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join(''), unhex = h => Uint8Array.from(h.match(/../g).map(x => parseInt(x, 16)));
async function seal(txt) { if (!txt || !window.crypto || !crypto.subtle) return null; const salt = crypto.getRandomValues(new Uint8Array(16)), iv = crypto.getRandomValues(new Uint8Array(12)); return { s:hex(salt), i:hex(iv), d:hex(await crypto.subtle.encrypt({ name:'AES-GCM', iv }, await sealKey(salt), new TextEncoder().encode(txt))) }; }
async function unseal(o) { try { return new TextDecoder().decode(await crypto.subtle.decrypt({ name:'AES-GCM', iv:unhex(o.i) }, await sealKey(unhex(o.s)), unhex(o.d))); } catch(e) { return ''; } }

function syncSoon() { if (!syncOn() || syncBusy) { if (syncBusy) syncAgain = true; return; } clearTimeout(syncTimer); syncTimer = setTimeout(syncNow, 15000); }
async function syncNow(manual) {
  if (!syncOn() || syncBusy) return false; if (!isOnline()) { if (manual) toast('No internet'); return false; }
  syncBusy = true; syncAgain = false; clearTimeout(syncTimer); syncErr = ''; let ok = false, changed = false;
  try {
    S.sync = S.sync || {};
    for (let tries = 0; tries < 4 && !ok; tries++) {
      const f = await ghFile('state.json');
      if (![200, 404].includes(f.code)) throw f.code;
      if (f.code === 404 && tries === 0) { const r = await gh('GET', ''); if (r.code !== 200) throw r.code; if (!r.j.private) throw 'public'; }   // never write into a public repo
      const R = f.code === 200 ? JSON.parse(b64utf8(f.b64)) : null;
      let extra = R && R.gem, body;
      if (!S.settings.geminiKey && extra) { const k = await unseal(extra); if (k) { S.settings.geminiKey = k; changed = true; } }
      else if (S.settings.geminiKey && (!extra || (S.sync.gemOf || '') !== S.settings.geminiKey)) { const k = extra ? await unseal(extra) : ''; if (k !== S.settings.geminiKey) extra = await seal(S.settings.geminiKey) || extra; }
      if (S.settings.geminiKey) S.sync.gemOf = S.settings.geminiKey;
      // from here to save() nothing waits, so no tap can be lost
      const L = syncOut(); let M = L;
      if (R) { const rr = clone(R); delete rr.gem; M = merge3(S.sync.base, L, rr, 'root', 0); M.deadlines = dedupe(M.deadlines || []); { const nn = {}; M.topics = (M.topics || []).filter(t => !t.note || !nn[t.note] && (nn[t.note] = 1)); } for (const k of SYNC_KEYS) if (M[k] === undefined) M[k] = ['days','bee','overrides'].includes(k) ? {} : [];
        if (!same(M, L)) { syncIn(M); changed = true; } S.sync.base = rr; }
      M = syncOut(); body = Object.assign(clone(M), extra ? { gem:extra } : {});
      saveRaw();
      if (R && same(body, R)) { ok = true; break; }
      const w = await gh('PUT', '/contents/state.json', { message:'sync from ' + ((A && A.deviceName && A.deviceName()) || 'device'), content:utf8b64(JSON.stringify(body)), sha:f.sha });
      if ([200, 201].includes(w.code)) { S.sync.base = M; ok = true; } else if (![409, 422].includes(w.code)) throw w.code;
    }
    if (!ok) throw 'busy';
    await syncPhotos(); S.sync.at = Date.now(); saveRaw();
  } catch(e) { syncErr = e === 401 ? 'The GitHub key is wrong or expired. Paste a new one.' : e === 403 || e === 404 ? 'This key can\'t open the sync repo. Give it access to gate-tracker-data with Contents: Read and write.' : e === 'public' ? 'The sync repo is public, so nothing was sent. Make it private first.' : e === 'busy' ? 'Both devices were saving. It will try again.' : 'Could not reach GitHub. It will try again.'; }
  syncBusy = false;
  if (changed) { beeUnlock(); saveRaw(); if (A && A.rescheduleReminders) A.rescheduleReminders(); if (!$('#sheet').classList.contains('show') && !/^(INPUT|TEXTAREA|SELECT)$/.test((document.activeElement || {}).tagName || '')) render(); }
  const box = $('#syncBox'); if (box && tab === 'settings') box.innerHTML = syncCard();
  if (manual) toast(ok ? 'Synced' : syncErr); if (syncAgain) syncSoon();
  return ok;
}
// save without starting another sync
function saveRaw() { const b = syncBusy; syncBusy = true; const a = syncAgain; save(true); syncAgain = a; syncBusy = b; }
/* photos: one file each, never changed after upload */
async function syncPhotos() {
  const up = S.sync.up = S.sync.up || {}; let list = null;
  for (const p of S.photos.slice()) {
    if (!p.name) p.name = String(p.url || '').split('/').pop(); if (!/^[\w.-]+\.jpg$/.test(p.name)) continue;
    if (p.url && up[p.name]) continue;
    if (p.url) { const b = A && A.photoBase64 ? A.photoBase64(p.url) : ''; if (!b) continue; const r = await gh('PUT', '/contents/photos/' + p.name, { message:'photo', content:b }); if ([200, 201, 422].includes(r.code)) up[p.name] = 1; else if (r.code === 401 || r.code === 403) throw r.code; }
    else { const f = await ghFile('photos/' + p.name); if (f.code === 200 && f.b64 && A && A.savePhoto) { const q = S.photos.find(x => x.id === p.id); if (q) { q.url = A.savePhoto(q.name, f.b64.replace(/\s/g, '')); up[q.name] = 1; } } }
  }
  for (const n of Object.keys(up)) if (!S.photos.some(p => p.name === n)) {   // deleted here or on the other device
    const r = await gh('GET', '/contents/photos/' + n); if (r.code === 200) await gh('DELETE', '/contents/photos/' + n, { message:'delete photo', sha:r.j.sha }); if ([200, 404].includes(r.code)) delete up[n]; }
}
function syncCard() {
  const at = (S.sync || {}).at, ago = at ? Math.round((Date.now() - at) / 60000) : 0;
  if (!syncOn()) return `<button class="item" onclick="A && A.openUrl('https://github.com/settings/personal-access-tokens/new')"><div class="tx"><b>1. Make a GitHub key</b><span>Repository access: only gate-tracker-data. Permissions: Contents, Read and write.</span></div>${IC.chev}</button>
    <div class="item" style="flex-direction:column;align-items:stretch;gap:10px"><div class="tx"><b>2. Paste it here</b><span>Same key on both devices. It stays on the device.</span></div>
    <input type="password" autocomplete="off" placeholder="github_pat_…" onchange="syncStart(this.value)"></div>`;
  return `<button class="item" onclick="syncNow(true)"><div class="ic ${syncErr ? 'red' : at ? 'done' : ''}">${syncErr ? IC.warn : at ? IC.check : ''}</div><div class="tx"><b>${syncBusy ? 'Syncing…' : 'Sync now'}</b><span>${syncErr ? esc(syncErr) : at ? `Last synced ${ago < 1 ? 'just now' : ago < 60 ? ago + ' min ago' : nice(ymd(new Date(at)))}` : 'Not synced yet'}</span></div></button>
    <button class="item" onclick="delete set().syncKey; syncErr=''; save(true); render()"><div class="tx"><b style="color:var(--red)">Turn off sync on this device</b><span>Your data stays on this device and in the repo</span></div></button>`;
}
function syncStart(k) { k = k.trim(); if (!/^(github_pat_|ghp_)\w{20,}$/.test(k)) return toast('That is not a GitHub key'); set().syncKey = k; syncErr = ''; saveRaw(); render(); syncNow(true); }
