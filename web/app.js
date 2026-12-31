/* Aux Fourneaux : site. Tout le texte venant des données passe par textContent (jamais innerHTML). */
'use strict';

// ---------- Outils ----------

const $ = (s, r = document) => r.querySelector(s);

/** Crée un élément : h('div', {class: 'x', onclick: f}, 'texte', autreElement). */
function h(tag, attrs, ...kids) {
  const e = document.createElement(tag);
  if (attrs) {
    for (const [k, v] of Object.entries(attrs)) {
      if (v === null || v === undefined || v === false) continue;
      if (k.startsWith('on')) e.addEventListener(k.slice(2), v);
      else if (k === 'class') e.className = v;
      else if (k === 'text') e.textContent = v;
      else if (k === 'style') e.style.cssText = v; // par le CSSOM : permis par la politique de sécurité (pas d'attribut style)
      else if (k === 'value') e.value = v;
      else if (k === 'checked') e.checked = !!v;
      else e.setAttribute(k, v === true ? '' : v);
    }
  }
  for (const k of kids.flat()) {
    if (k === null || k === undefined || k === false) continue;
    e.append(k instanceof Node ? k : document.createTextNode(String(k)));
  }
  return e;
}

const ICONS = {
  flame: 'M12 3c1 3 4 5 4 9a4 4 0 0 1-8 0c0-2 1-3 2-4 0 2 1 3 2 3 0-3-1-5 0-8z',
  book: 'M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2V5zM4 19a2 2 0 0 1 2-2h13',
  cart: 'M3 4h2l2.4 10.2a2 2 0 0 0 2 1.6h7.2a2 2 0 0 0 2-1.5L20 8H6.2M10 20h.01M17 20h.01',
  pot: 'M4 10h16v6a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4v-6zM2 10h20M9 6c0-1 1-1 1-2M14 6c0-1 1-1 1-2',
  settings: 'M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z',
  plus: 'M12 5v14M5 12h14',
  back: 'M15 18l-6-6 6-6',
  chev: 'M9 18l6-6-6-6',
  down: 'M6 9l6 6 6-6',
  search: 'M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM21 21l-4.3-4.3',
  play: 'M7 4l13 8-13 8V4z',
  pause: 'M9 5v14M15 5v14',
  close: 'M6 6l12 12M18 6L6 18',
  share: 'M18 8a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM6 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM18 22a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM8.6 13.5l6.8 4M15.4 6.5l-6.8 4',
  star: 'M12 3l2.8 5.7 6.2.9-4.5 4.4 1 6.2L12 17.3 6.5 20.2l1-6.2L3 9.6l6.2-.9L12 3z',
  timer: 'M12 22a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM12 10v4l2 2M9 2h6',
  sort: 'M3 6h18M6 12h12M10 18h4',
  edit: 'M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4 12.5-12.5z',
  therm: 'M14 14.8V4a2 2 0 0 0-4 0v10.8a4 4 0 1 0 4 0z',
  scale: 'M3 7h18M6 7l-3 7a3 3 0 0 0 6 0L6 7zM18 7l-3 7a3 3 0 0 0 6 0l-3-7zM12 3v18M8 21h8',
  swap: 'M7 7h13l-4-4M17 17H4l4 4',
  leaf: 'M11 20A7 7 0 0 1 4 13c0-6 7-10 16-10 0 9-4 16-10 16zM4 21c3-5 6-8 10-10',
  calendar: 'M4 6h16v15H4zM4 10h16M9 3v4M15 3v4',
  list: 'M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01',
  mic: 'M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3zM19 10v2a7 7 0 0 1-14 0v-2M12 19v3',
  logout: 'M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9',
  palette: 'M12 22a10 10 0 1 1 10-10c0 3-2 4-4 4h-2a2 2 0 0 0-1 3.7A2 2 0 0 1 12 22zM7.5 11h.01M10 7h.01M15 7h.01M17 11h.01',
  save: 'M5 3h11l3 3v15H5zM8 3v6h8M8 21v-7h8v7',
  info: 'M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20zM12 16v-4M12 8h.01',
  store: 'M3 9l1.5-5h15L21 9M3 9v11h18V9M3 9h18M9 20v-6h6v6',
  dice: 'M4 4h16v16H4zM8.5 8.5h.01M15.5 15.5h.01M15.5 8.5h.01M8.5 15.5h.01M12 12h.01',
};

/** Remplace le contenu d'un élément en ignorant les enfants vides (null, false). */
function fill(el, ...kids) { el.replaceChildren(...kids.flat().filter(k => k !== null && k !== undefined && k !== false)); return el; }

function icon(name, cls) {
  const s = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  s.setAttribute('viewBox', '0 0 24 24');
  s.setAttribute('class', 'i' + (cls ? ' ' + cls : ''));
  s.setAttribute('aria-hidden', 'true');
  const p = document.createElementNS('http://www.w3.org/2000/svg', 'path');
  p.setAttribute('d', ICONS[name] || '');
  s.append(p);
  return s;
}

function iconBtn(name, label, onclick, cls) {
  return h('button', { class: 'icon-btn' + (cls ? ' ' + cls : ''), type: 'button', 'aria-label': label, title: label, onclick }, icon(name));
}

const plural = (n, one, many) => n + ' ' + (n > 1 ? many : one);
const norm = s => (s || '').toLowerCase().normalize('NFD').replace(/\p{M}/gu, '').replace(/œ/g, 'oe');

let toastTimer = 0;
function toast(msg) {
  let t = $('.toast');
  if (!t) { t = h('div', { class: 'toast', role: 'status', 'aria-live': 'polite' }); document.body.append(t); }
  t.textContent = msg;
  t.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { t.hidden = true; }, 3200);
}

// ---------- Échanges avec le serveur ----------

const S = { data: null, ref: null, collapsed: JSON.parse(localStorage.getItem('af_collapsed') || '{}') };

async function api(method, path, body, raw) {
  const opt = { method, headers: { 'X-Fourneaux': '1' }, credentials: 'same-origin' };
  if (body !== undefined) {
    if (raw) opt.body = body;
    else { opt.body = JSON.stringify(body); opt.headers['Content-Type'] = 'application/json'; }
  }
  let r;
  try { r = await fetch(path, opt); } catch (e) { throw new Error('Serveur injoignable. Vérifiez la connexion (Tailscale).'); }
  if (r.status === 401 && path !== '/api/connexion') { S.data = null; showLogin(); throw new Error('Connexion nécessaire.'); }
  const ct = r.headers.get('Content-Type') || '';
  if (!ct.includes('json')) { if (!r.ok) throw new Error('Erreur ' + r.status); return r; }
  const j = await r.json();
  if (!r.ok) throw new Error(j.erreur || ('Erreur ' + r.status));
  if (j && j.recipes) S.data = j;
  return j;
}

/** Appel suivi d'un nouvel affichage ; les erreurs sont montrées dans un message. */
async function act(fn, after) {
  try { const r = await fn(); if (after) after(r); render(); return r; }
  catch (e) { toast(e.message); return null; }
}

const settings = () => S.data.settings;
const canEdit = () => !S.me || S.me.role !== 'lecture';
const isOwner = () => !!S.me && S.me.role === 'proprietaire';
const ROLES = { proprietaire: 'Propriétaire', membre: 'Sa propre cuisine', lecture: 'Regarde seulement' };
const opt = k => !!(S.data && S.data.settings.opts && S.data.settings.opts[k]);
async function saveSettings(patch) {
  const j = await api('PUT', '/api/reglages', patch);
  S.data.settings = j.settings;
  applyTheme();
  if (P.draft) applyPalette(P.draft);
}

// ---------- Quantités (affichage, comme l'appli) ----------

const WORD_UNITS = ['pincée', 'sachet', 'gousse', 'tranche', 'boîte', 'verre', 'tasse', 'brin', 'feuille', 'botte'];
const massF = u => ({ mg: 0.001, g: 1, kg: 1000 })[u] || 0;
const volF = u => ({ ml: 1, cl: 10, dl: 100, l: 1000 })[u] || 0;
const roundTo = (x, s) => Math.round(x / s) * s;
const measure = x => x >= 100 ? roundTo(x, 5) : x >= 10 ? Math.round(x) : Math.max(0.5, roundTo(x, 0.5));
function num(x) {
  if (Math.abs(x - Math.round(x)) < 1e-9) return String(Math.round(x));
  return String(+x.toFixed(2)).replace('.', ',');
}
function fraction(x) {
  const whole = Math.floor(x + 1e-9), rest = x - whole;
  const f = rest > 0.7 ? '¾' : rest > 0.4 ? '½' : rest > 0.1 ? '¼' : '';
  if (whole === 0) return f || '0';
  return f ? whole + ' ' + f : String(whole);
}
const usMass = g => g >= 453.6 ? num(Math.max(0.25, roundTo(g / 453.6, 0.25))) + ' lb'
  : (oz => num(oz >= 10 ? Math.round(oz) : Math.max(0.5, roundTo(oz, 0.5))) + ' oz')(g / 28.35);
function usVolume(ml) {
  if (ml < 15) return num(Math.max(0.25, roundTo(ml / 5, 0.25))) + ' c. à c.';
  if (ml < 60) return num(Math.max(0.5, roundTo(ml / 15, 0.5))) + ' c. à s.';
  const c = Math.max(0.25, roundTo(ml / 240, 0.25));
  return fraction(c) + (c > 1 ? ' tasses' : ' tasse');
}
function fmtQty(q, unit) {
  if (!(q > 0)) return '';
  const us = S.data && S.data.settings.us;
  const mf = massF(unit), vf = volF(unit);
  if (us && mf > 0 && q * mf >= 15) return usMass(q * mf);
  if (us && vf > 0) return usVolume(q * vf);
  if (mf > 0) {
    const g = q * mf;
    if (g >= 1000) return num(roundTo(g, 50) / 1000) + ' kg';
    if (g < 1) return num(Math.max(1, Math.round(g * 1000))) + ' mg';
    return num(measure(g)) + ' g';
  }
  if (vf > 0) {
    const ml = q * vf;
    if (ml >= 1000) return num(roundTo(ml, 50) / 1000) + ' l';
    if (unit !== 'ml') return num(measure(ml / 10)) + ' cl';
    return num(measure(ml)) + ' ml';
  }
  if (unit === 'c. à s.' || unit === 'c. à c.') return num(Math.max(0.5, roundTo(q, 0.5))) + ' ' + unit;
  const r = Math.max(0.5, Math.ceil(q * 2 - 1e-6) / 2);
  if (!unit) return num(r);
  return num(r) + ' ' + (WORD_UNITS.includes(unit) && r > 1 ? unit + 's' : unit);
}
function pluralName(name) {
  const sp = name.indexOf(' ');
  const w = sp < 0 ? name : name.slice(0, sp);
  if (!w || /[sxz]$/.test(w) || !/\p{L}$/u.test(w)) return name;
  return w + 's' + (sp < 0 ? '' : name.slice(sp));
}
/** [quantité affichée, nom] */
function ingParts(g) {
  const f = fmtQty(g.q, g.u);
  if (!f) return ['', g.n];
  const pieces = Math.max(0.5, Math.ceil(g.q * 2 - 1e-6) / 2);
  return [f, !g.u && pieces > 1 ? pluralName(g.n) : g.n];
}
const ingText = g => ingParts(g).filter(Boolean).join(' ');
/** Ligne non arrondie, pour l'éditeur. */
const rawIng = g => g.q > 0 ? num(Math.round(g.q * 1000) / 1000) + (g.u ? ' ' + g.u : '') + ' ' + g.n : g.n;
/** « 180 °C » → « 180 °C (355 °F) » en mesures américaines. */
function temps(text) {
  if (!S.data || !S.data.settings.us) return text;
  return text.replace(/(\d{2,3})\s*°\s*C\b/g, (m, c) => c + ' °C (' + Math.round((c * 9 / 5 + 32) / 5) * 5 + ' °F)');
}
function fmtMin(min) {
  if (!(min > 0)) return '';
  const hh = Math.floor(min / 60), m = min % 60;
  if (!hh) return m + ' min';
  return m ? hh + ' h ' + String(m).padStart(2, '0') : hh + ' h';
}
const total = r => (r.prep || 0) + (r.cook || 0) + (r.rest || 0);
const timeTag = r => total(r) > 0 ? fmtMin(total(r)) : r.estimate > 0 ? 'env. ' + fmtMin(r.estimate) : '';
function yieldText(n, unit) {
  let u = (unit || '').trim() || 'personnes';
  if (n <= 1) {
    const sp = u.indexOf(' ');
    let w = sp < 0 ? u : u.slice(0, sp); const rest = sp < 0 ? '' : u.slice(sp);
    if (w.endsWith('aux')) w = w.slice(0, -3) + 'al'; else if (w.endsWith('s') && w.length > 2) w = w.slice(0, -1);
    u = w + rest;
  }
  return n + ' ' + u;
}
const recipe = id => S.data.recipes.find(r => String(r.id) === String(id));
const photoUrl = r => r.photo ? '/' + r.photo : '';
const category = g => { const k = norm(g).trim(); return k.startsWith('entree') ? 'Entrées' : (k === 'plat' || k === 'plats') ? 'Plats' : k.startsWith('dessert') ? 'Desserts' : 'Autres'; };
const DAYS = ['Dimanche', 'Lundi', 'Mardi', 'Mercredi', 'Jeudi', 'Vendredi', 'Samedi'];
const fmtDate = ms => new Date(ms).toLocaleDateString('fr-BE', { day: 'numeric', month: 'long', year: 'numeric' });

// ---------- Thème ----------

const PALETTES = {
  clair: { bg: '#F4EDE3', card: '#FFFDF9', acc: '#1F4D3A', accLight: '#DCE8DF', txt: '#221C17', sub: '#6F665D', line: '#E3D9CC', onAcc: '#FFFFFF' },
  sombre: { bg: '#141A17', card: '#1E2622', acc: '#86C6A4', accLight: '#25382E', txt: '#EFE9E1', sub: '#A99F95', line: '#313C36', onAcc: '#0E1A13' },
};
const COLOR_ROLES = [
  ['bg', 'Fond'], ['card', 'Cartes et boutons clairs'], ['acc', 'Couleur principale (boutons, titres)'], ['accLight', 'Principale, version claire'],
  ['txt', 'Texte'], ['sub', 'Texte secondaire'], ['line', 'Filets et bordures'], ['onAcc', 'Texte sur la couleur principale'],
];
const darkQuery = window.matchMedia('(prefers-color-scheme: dark)');
function currentPalette() {
  const st = S.data ? S.data.settings : { theme: localStorage.getItem('af_theme') || 'auto' };
  if (st.theme === 'perso' && st.colors) return st.colors;
  if (st.theme === 'sombre' || (st.theme === 'auto' && darkQuery.matches)) return PALETTES.sombre;
  return PALETTES.clair;
}
function applyPalette(p) {
  const r = document.documentElement.style;
  const map = { bg: '--bg', card: '--card', acc: '--acc', accLight: '--acc-light', txt: '--txt', sub: '--sub', line: '--line', onAcc: '--on-acc' };
  for (const [k, v] of Object.entries(map)) r.setProperty(v, p[k]);
  const dark = luminance(p.bg) < 0.4;
  r.setProperty('color-scheme', dark ? 'dark' : 'light');
  const meta = $('meta[name=theme-color]'); if (meta) meta.content = p.acc;
}
function applyTheme() {
  applyPalette(currentPalette());
  if (S.data) localStorage.setItem('af_theme', S.data.settings.theme);
}
function luminance(hex) {
  const n = parseInt(hex.slice(1, 7), 16);
  return (0.2126 * (n >> 16 & 255) + 0.7152 * (n >> 8 & 255) + 0.0722 * (n & 255)) / 255;
}
darkQuery.addEventListener('change', applyTheme);

// ---------- Dialogues ----------

/** Ouvre une boîte de dialogue ; build(close) renvoie le contenu. */
function dialog(title, build) {
  const d = h('dialog', { 'aria-label': title });
  const close = () => { d.close(); };
  d.addEventListener('close', () => d.remove());
  d.append(h('div', { class: 'dlg' }, iconBtn('close', 'Fermer', close, 'close'), h('h2', { text: title }), build(close)));
  document.body.append(d);
  d.showModal();
  const first = d.querySelector('input, textarea, select');
  if (first) setTimeout(() => first.focus(), 30);
  return d;
}

function confirmBox(msg, yes, onYes, danger = true) {
  dialog(msg, close => h('div', { class: 'foot' },
    h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'),
    h('button', { class: 'btn primary' + (danger ? ' danger-fill' : ''), type: 'button', onclick: () => { close(); onYes(); } }, yes)));
}

function choices(title, items) {
  dialog(title, close => h('div', { class: 'btn-col' },
    items.filter(Boolean).map(([label, fn, primary]) => h('button', { class: 'btn block' + (primary ? ' primary' : ''), type: 'button', onclick: () => { close(); fn(); } }, label))));
}

function field(label, input) { return h('label', { class: 'field' }, h('span', { text: label }), input); }

// ---------- Minuteurs (dans le navigateur) ----------

const T = {
  list: JSON.parse(localStorage.getItem('af_timers') || '[]'),
  ringing: new Set(),
  audio: null,
  save() { localStorage.setItem('af_timers', JSON.stringify(this.list)); },
  unlockAudio() {
    try { if (!this.audio) this.audio = new (window.AudioContext || window.webkitAudioContext)(); if (this.audio.state === 'suspended') this.audio.resume(); } catch (e) { /* pas de son */ }
  },
  beep(times = 1, freq = 880) {
    if (!this.audio) return;
    const now = this.audio.currentTime;
    for (let i = 0; i < times; i++) {
      const o = this.audio.createOscillator(), g = this.audio.createGain();
      o.frequency.value = freq; o.type = 'sine';
      g.gain.setValueAtTime(0.0001, now + i * 0.45);
      g.gain.exponentialRampToValueAtTime(0.4, now + i * 0.45 + 0.02);
      g.gain.exponentialRampToValueAtTime(0.0001, now + i * 0.45 + 0.35);
      o.connect(g).connect(this.audio.destination);
      o.start(now + i * 0.45); o.stop(now + i * 0.45 + 0.4);
    }
  },
  notify(title, body) {
    try { if ('Notification' in window && Notification.permission === 'granted') new Notification(title, { body, icon: 'icone-192.png', tag: title + body }); } catch (e) { /* rien */ }
  },
  /** rid, step : recette (à soi) et étape d'où vient le minuteur ; le toucher y ramène. */
  start(label, secs, stirs = 0, rid = 0, step = 0) {
    this.unlockAudio();
    if ('Notification' in window && Notification.permission === 'default') Notification.requestPermission();
    const dur = secs * 1000;
    this.list.push({ id: Date.now(), label, end: Date.now() + dur, left: 0, dur, stirs, stirDone: 0, sid: Share.newId(), sig: '', maj: 0, known: false, rid, step });
    this.save();
    toast('Minuteur lancé : ' + label);
    tick(); render(); Share.soon();
  },
  nextStir(t) { return t.stirDone >= t.stirs || !t.dur ? 0 : t.end - t.dur + (t.stirDone + 1) * t.dur / (t.stirs + 1); },
  pause(id) { const t = this.list.find(x => x.id === id); if (t && !t.left) { t.left = Math.max(1000, t.end - Date.now()); this.save(); Share.soon(); } },
  resume(id) { const t = this.list.find(x => x.id === id); if (t && t.left) { t.end = Date.now() + t.left; t.left = 0; this.save(); Share.soon(); } },
  /** fromSite : arrêté sur le casque ou le téléphone, rien à retirer du site. */
  cancel(id, fromSite) {
    const t = this.list.find(x => x.id === id);
    if (t && t.sid && !fromSite) Share.closed(t.sid);
    this.list = this.list.filter(x => x.id !== id); this.ringing.delete(id); this.save();
  },
};

/**
 * Minuteurs partagés avec le casque et le téléphone (/api/minuteurs), toutes les 4 s tant que la page
 * est ouverte. Même logique que l'appli : chaque minuteur qui change est envoyé, ceux qu'on arrête sont
 * retirés, et ce qui change ailleurs est appliqué ici ; chacun sonne de son côté. Un minuteur arrêté
 * ailleurs répond 410 : il est retiré ici sans sonner. Les durées voyagent en relatif (« dans »).
 */
const Share = {
  gone: JSON.parse(localStorage.getItem('af_timers_gone') || '[]'),
  busy: false, again: false,
  newId() { const b = new Uint8Array(8); crypto.getRandomValues(b); return [...b].map(x => x.toString(16).padStart(2, '0')).join(''); },
  valid: id => typeof id === 'string' && /^[0-9a-z]{4,32}$/.test(id),
  state(t, now) { return t.left ? 'pause' : t.end <= now ? 'sonne' : 'tourne'; },
  sig(t) { const st = this.state(t, Date.now()); return t.label + '|' + Math.round(t.dur / 1000) + '|' + st + '|' + (st === 'pause' ? Math.round(t.left / 1000) : st === 'tourne' ? Math.round(t.end / 1000) : ''); },
  closed(sid) { if (this.valid(sid)) { this.gone.push(sid); localStorage.setItem('af_timers_gone', JSON.stringify(this.gone)); this.soon(); } },
  soon() { setTimeout(() => this.tick(), 0); },
  async call(method, path, body) {
    const o = { method, headers: { 'X-Fourneaux': '1' }, credentials: 'same-origin' };
    if (body) { o.body = JSON.stringify(body); o.headers['Content-Type'] = 'application/json'; }
    const r = await fetch(path, o);
    let j = null; try { j = await r.json(); } catch (e) { /* rien */ }
    return { status: r.status, j };
  },
  async tick() {
    if (!S.data || document.hidden) return;
    if (this.busy) { this.again = true; return; }
    this.busy = true;
    try { do { this.again = false; await this.exchange(); } while (this.again); }
    catch (e) { /* site injoignable : au tour suivant */ }
    finally { this.busy = false; }
  },
  async exchange() {
    let changed = false;
    const edit = canEdit();
    // 1. envoyer ce qui a changé ici
    for (const t of edit ? [...T.list] : []) {
      if (!this.valid(t.sid)) continue;
      const sig = this.sig(t);
      if (sig === t.sig) continue;
      const now = Date.now(), st = this.state(t, now);
      const r = await this.call('POST', '/api/minuteurs/' + t.sid, { nom: t.label, duree: Math.round(t.dur / 1000), etat: st,
        dans: st === 'tourne' ? Math.max(0, t.end - now) : 0, reste: st === 'pause' ? Math.round(t.left / 1000) : 0, source: 'site' });
      if (r.status === 410) { T.cancel(t.id, true); changed = true; continue; }
      if (r.status >= 500 || r.status === 401) return;
      t.sig = sig; t.known = true;
      if (r.j && r.j.maj > (t.maj || 0)) t.maj = r.j.maj;
      T.save();
    }
    // 2. retirer du site ce qu'on a arrêté ici
    if (edit) {
      for (const sid of [...this.gone]) {
        const r = await this.call('DELETE', '/api/minuteurs/' + sid);
        if (r.status >= 500 || r.status === 401) break;
        this.gone = this.gone.filter(x => x !== sid);
      }
      localStorage.setItem('af_timers_gone', JSON.stringify(this.gone));
    }
    // 3. relire le site
    const r = await this.call('GET', '/api/minuteurs');
    if (r.status !== 200 || !r.j || !Array.isArray(r.j.minuteurs)) return;
    const srvNow = r.j.maintenant || 0, now = Date.now();
    const remote = new Map();
    for (const m of r.j.minuteurs.slice(0, 30)) {
      if (!m || !this.valid(m.id) || !['tourne', 'pause', 'sonne'].includes(m.etat)) continue;
      const n = k => Math.max(0, Math.min(Number.isFinite(m[k]) ? m[k] : 0, k === 'dans' ? 86400000 : 86400));
      remote.set(m.id, { id: m.id, nom: String(m.nom || 'Minuteur').slice(0, 80), etat: m.etat, duree: n('duree'), dans: n('dans'), reste: n('reste'), maj: Number(m.maj) || 0 });
    }
    const apply = (t, m) => {
      t.label = m.nom; t.dur = m.duree * 1000;
      if (m.etat === 'pause') { t.left = Math.max(1000, m.reste * 1000); T.ringing.delete(t.id); }
      else if (m.etat === 'tourne' && m.dans > 0) { t.end = now + m.dans; t.left = 0; T.ringing.delete(t.id); }
      else { t.left = 0; t.end = Math.min(t.end || now, now); } // terminé là-bas : il sonne ici aussi
      t.maj = m.maj; t.known = true; t.sig = this.sig(t);
    };
    const here = new Set();
    for (const t of [...T.list]) {
      if (!this.valid(t.sid)) continue;
      here.add(t.sid);
      const m = remote.get(t.sid);
      if (!m) { if (t.known && t.sig === this.sig(t)) { T.cancel(t.id, true); changed = true; } } // arrêté ailleurs
      else if (m.maj > (t.maj || 0)) { apply(t, m); changed = true; }
    }
    for (const m of remote.values()) {
      if (here.has(m.id) || this.gone.includes(m.id)) continue;
      if (m.etat === 'sonne' && srvNow - m.maj > 10 * 60000) continue; // terminé depuis longtemps : pas de sonnerie
      const t = { id: Date.now() + Math.random(), label: m.nom, end: now, left: 0, dur: m.duree * 1000, stirs: 0, stirDone: 0, sid: m.id, sig: '', maj: 0, known: true };
      apply(t, m);
      T.list.push(t); changed = true;
    }
    if (changed) { T.save(); tick(); render(); }
  },
};
setInterval(() => Share.tick(), 4000);
const clock = ms => { const s = Math.ceil(ms / 1000); const p = n => String(n).padStart(2, '0'); return s >= 3600 ? `${Math.floor(s / 3600)}:${p(Math.floor(s / 60) % 60)}:${p(s % 60)}` : `${Math.floor(s / 60)}:${p(s % 60)}`; };

let ringTick = 0;
function tick() {
  const now = Date.now();
  let changed = false;
  for (const t of T.list) {
    if (t.left) continue;
    const st = T.nextStir(t);
    if (st && st <= now && st < t.end) {
      do t.stirDone++; while (T.nextStir(t) && T.nextStir(t) <= now);
      T.save(); T.beep(2, 660);
      T.notify('Remuez : ' + t.label, t.stirDone + ' sur ' + t.stirs);
      toast('Remuez : ' + t.label + ' (' + t.stirDone + ' sur ' + t.stirs + ')');
      changed = true;
    }
    if (t.end <= now && !T.ringing.has(t.id)) {
      T.ringing.add(t.id); changed = true;
      T.notify('Minuteur terminé', t.label);
    }
  }
  if (T.ringing.size && ++ringTick % 2 === 0) T.beep(3, 988);
  document.querySelectorAll('[data-timer]').forEach(el => {
    const t = T.list.find(x => String(x.id) === el.dataset.timer);
    if (!t) return;
    if (t.left) { el.textContent = 'En pause ' + clock(t.left); el.className = 'v paused'; }
    else if (t.end > now) { el.textContent = clock(t.end - now); el.className = 'v'; }
    else { el.textContent = 'Terminé'; el.className = 'v ring'; }
  });
  if (changed) render();
}
setInterval(tick, 1000);

function timersCard() {
  if (!T.list.length) return null;
  const now = Date.now();
  return h('div', { class: 'timers', role: 'region', 'aria-label': 'Minuteurs en cours' },
    h('div', { class: 'head', text: T.list.length > 1 ? 'Minuteurs (' + T.list.length + ')' : 'Minuteur' }),
    T.list.map(t => {
      const ring = T.ringing.has(t.id);
      return h('div', { class: 'timer-row' },
        t.rid && recipe(t.rid)
          ? h('button', { class: 'n', type: 'button', style: 'background:none;border:0;padding:0;text-align:left;font:inherit;color:inherit;cursor:pointer;min-height:44px',
              'aria-label': t.label + ', ouvrir la recette', onclick: () => startCook(t.rid, null, null, t.step) },
              t.label, t.stirs ? h('small', { text: 'remué ' + t.stirDone + ' sur ' + t.stirs }) : null)
          : h('div', { class: 'n' }, t.label, t.stirs ? h('small', { text: 'remué ' + t.stirDone + ' sur ' + t.stirs }) : null),
        h('span', { class: 'v', 'data-timer': t.id, text: t.left ? 'En pause ' + clock(t.left) : t.end > now ? clock(t.end - now) : 'Terminé' }),
        ring ? h('button', { class: 'btn primary', type: 'button', onclick: () => { T.cancel(t.id); render(); } }, 'Arrêter')
          : iconBtn(t.left ? 'play' : 'pause', t.left ? 'Reprendre ' + t.label : 'Mettre ' + t.label + ' en pause', () => { t.left ? T.resume(t.id) : T.pause(t.id); render(); }, 'filled'),
        ring ? null : iconBtn('close', 'Arrêter ' + t.label, () => { T.cancel(t.id); render(); }, 'filled'));
    }));
}

// ---------- Version (pastille, standard du projet) ----------

const V = { loaded: document.body.dataset.version, appli: document.body.dataset.appli, maj: document.body.dataset.maj, state: 'ok', next: 0, timer: 0 };
function majText() {
  if (!V.maj) return '';
  const d = new Date(V.maj); if (isNaN(d)) return '';
  const p = n => String(n).padStart(2, '0');
  return `${p(d.getDate())}/${p(d.getMonth() + 1)} ${p(d.getHours())}:${p(d.getMinutes())}`;
}
function renderBadge() {
  let b = $('.ver-badge');
  if (!S.data) { if (b) b.remove(); return; }
  if (!b) { b = h('div', { class: 'ver-badge', role: 'status' }); document.body.append(b); b.addEventListener('click', () => { if (V.state === 'ready') location.reload(); }); }
  const parts = ['v' + (V.appli || V.loaded)];
  const m = majText(); if (m) parts.push(m);
  const label = { ok: 'à jour', busy: V.next ? 'n° ' + V.next + ' en cours d\'installation' : 'serveur en redémarrage…', down: 'serveur en redémarrage…', ready: 'nouvelle version installée · recharger', dev: 'version de développement' }[V.state];
  parts.push(label);
  b.className = 'ver-badge ' + (V.state === 'down' ? 'busy' : V.state);
  b.replaceChildren(h('i', { class: 'dot' }), h('span', { text: parts.join(' · ') }));
  b.title = V.state === 'ready' ? 'Toucher pour recharger' : '';
}
async function checkVersion() {
  clearTimeout(V.timer);
  let delay = 180000;
  try {
    const r = await fetch('/api/etat', { credentials: 'same-origin' });
    const e = await r.json();
    if (V.loaded === 'dev' || !e.version) V.state = 'dev';
    else if (String(e.version) !== V.loaded && e.version > +V.loaded) V.state = 'ready';
    else if (e.suivante > e.version) { V.state = 'busy'; V.next = e.suivante; delay = 30000; }
    else V.state = 'ok';
  } catch (err) { V.state = 'down'; delay = 10000; }
  renderBadge();
  V.timer = setTimeout(checkVersion, delay);
}
document.addEventListener('visibilitychange', () => { if (!document.hidden) { checkVersion(); tick(); } });

// ---------- Navigation ----------

const TABS = [['', 'Accueil', 'flame'], ['recettes', 'Recettes', 'book'], ['courses', 'Courses', 'cart'], ['cuisine', 'Cuisine', 'pot']];
const HEAD = { '': 'Aux Fourneaux', recettes: 'Mes recettes', courses: 'Mes courses', cuisine: 'En cuisine' };

function route() {
  const raw = location.hash.replace(/^#\/?/, '');
  const [path, q] = raw.split('?');
  const parts = path.split('/').map(decodeURIComponent);
  return { parts, q: new URLSearchParams(q || '') };
}
const go = hash => { location.hash = hash; };
function tabOf(p) {
  if (['recettes', 'recette', 'modifier', 'partage'].includes(p[0])) return 'recettes';
  if (p[0] === 'courses') return 'courses';
  if (['cuisine', 'semaine', 'plats'].includes(p[0])) return p[0] === 'cuisine' ? 'cuisine' : 'cuisine';
  if (p[0] === 'avec') return '';
  return p[0] === 'reglages' ? 'reglages' : '';
}

/** Photo de profil (ou initiale) : entrée des réglages, comme NidPie. */
function avatar(size = 40, big) {
  const me = S.me || { name: 'Propriétaire' };
  const inner = me.photo ? h('img', { src: '/api/photo-compte/' + me.id + '?v=' + (S.photoV || 0), alt: '', style: `width:${size}px;height:${size}px;border-radius:50%;object-fit:cover` })
    : h('span', { style: `width:${size}px;height:${size}px;border-radius:50%;background:var(--acc);color:var(--on-acc);display:grid;place-items:center;font-weight:800;font-size:${Math.round(size * 0.42)}px`, text: (me.name || '?').trim()[0].toUpperCase() });
  if (big) return inner;
  return h('button', { class: 'icon-btn', type: 'button', 'aria-label': 'Réglages et compte (' + me.name + ')', title: me.name, onclick: () => go('#/reglages/compte') }, inner);
}

function shell(content, opts = {}) {
  const { parts } = route();
  const tab = tabOf(parts);
  const top = h('header', { class: 'top' },
    // toujours vers l'écran parent : l'historique du navigateur peut ramener hors du site (lien d'invitation, Messenger…)
    opts.back ? iconBtn('back', 'Retour', () => go(opts.back)) : null,
    h('div', { class: 'label', text: opts.label || HEAD[tab] || 'Aux Fourneaux' }),
    opts.actions || null,
    tab === 'reglages' ? null : avatar());
  const nav = h('nav', { class: 'nav', 'aria-label': 'Onglets' },
    TABS.slice(0, 2).map(([k, l, ic]) => h('a', { href: '#/' + k, class: tab === k ? 'on' : null, 'aria-current': tab === k ? 'page' : null }, icon(ic), l)),
    !canEdit() ? null : h('button', { class: 'plus', type: 'button', 'aria-label': tab === 'courses' ? 'Ajouter un article' : 'Nouvelle recette', title: tab === 'courses' ? 'Ajouter un article' : 'Nouvelle recette', onclick: () => {
      if (tab === 'courses') { const i = $('#list-input'); if (i) i.focus(); } else go('#/modifier/nouvelle');
    } }, icon('plus')),
    TABS.slice(2).map(([k, l, ic]) => h('a', { href: '#/' + k, class: tab === k ? 'on' : null, 'aria-current': tab === k ? 'page' : null }, icon(ic), l)));
  return h('div', { class: 'shell' }, top, nav, h('main', { id: 'main' }, content));
}

// ---------- Ce soir ----------

function pickState() { try { return JSON.parse(sessionStorage.getItem('af_pick') || 'null'); } catch (e) { return null; } }
function setPick(p) { sessionStorage.setItem('af_pick', JSON.stringify(p)); }

async function roll() {
  const cur = pickState();
  const seen = cur ? (cur.seen || []).concat(cur.name) : [];
  const j = await api('POST', '/api/plats/tirage', { exclude: seen });
  if (!j.dish) return;
  if (cur && j.dish.name === cur.name && S.data.dishes.length > 1) { setPick({ ...j.dish, seen: [] }); return roll(); }
  setPick({ ...j.dish, seen: seen.length >= S.data.dishes.length - 1 ? [] : seen });
}

function viewTonight() {
  const d = S.data;
  const box = h('div');
  box.append(timersCard() || '');
  const pick = pickState();
  const pickRecipe = pick && pick.recipe ? recipe(pick.recipe) : null;
  const hero = h('section', { class: 'hero', 'aria-label': 'Idée de repas' });
  if (!d.dishes.length) {
    hero.append(h('div', { class: 'dish', text: 'Qu\'est-ce qu\'on mange\u00a0?' }), h('div', { class: 'why', style: 'margin-top:12px', text: 'Ajoutez d\'abord vos plats habituels.' }),
      h('div', { class: 'btn-col' }, h('a', { class: 'btn primary big block', href: '#/plats' }, 'Ajouter mes plats')));
  } else if (!pick) {
    hero.append(h('div', { class: 'dish', text: 'Qu\'est-ce qu\'on mange\u00a0?' }),
      h('div', { class: 'why', text: 'Laissez le hasard choisir parmi vos ' + plural(d.dishes.length, 'plat habituel', 'plats habituels') + '.' }),
      h('div', { class: 'btn-col' }, h('button', { class: 'btn primary big block', type: 'button', onclick: () => act(roll) }, icon('dice'), 'Tirer au sort')));
  } else {
    hero.append(h('div', { class: 'label', text: 'Qu\'est-ce qu\'on mange\u00a0?' }), h('div', { class: 'dish', text: pick.name }),
      h('div', { class: 'why', text: pickRecipe ? timeTag(pickRecipe) || 'Recette liée' : 'Pas de recette liée à ce plat' }));
    const col = h('div', { class: 'btn-col' });
    if (pickRecipe) {
      col.append(h('button', { class: 'btn primary big block', type: 'button', onclick: () => startCook(pickRecipe.id) }, icon('flame'), 'Aux fourneaux'),
        h('a', { class: 'btn block', href: '#/recette/' + pickRecipe.id }, 'Voir la recette'));
    }
    if (canEdit()) col.append(h('button', { class: 'btn block' + (pickRecipe ? '' : ' primary'), type: 'button', onclick: () => act(async () => {
      await api('POST', '/api/plats/choisi', { name: pick.name });
      S.data = await api('GET', '/api/tout'); toast('Bon appétit ! « ' + pick.name + ' » ne sera pas re-proposé pendant 5 jours.');
    }) }, 'C\'est choisi'));
    col.append(h('button', { class: 'btn block', type: 'button', onclick: () => act(roll) }, 'Un autre'));
    hero.append(col);
  }
  box.append(hero);

  if (opt('ideas')) {
    // Cette semaine
    box.append(h('div', { class: 'section' }, h('h2', { text: 'Cette semaine' })));
    if (d.week.dishes.length) box.append(weekStrip());
    else box.append(rowLink('#/semaine', 'Composer le menu de la semaine', d.dishes.length ? '7 plats tirés au sort, puis les courses en un geste' : 'Ajoutez d\'abord quelques plats habituels', 'calendar'));
    // Avec ce que j'ai
    box.append(h('div', { class: 'section' }, h('h2', { text: 'Avec ce que j\'ai' })));
    const inp = h('input', { type: 'search', placeholder: 'Ce qu\'il reste : œufs, jambon…', 'aria-label': 'Ingrédients que j\'ai', value: settings().pantry || '' });
    const goWith = () => { const v = inp.value.trim(); saveSettings({ pantry: v }).catch(() => {}); go('#/avec?q=' + encodeURIComponent(v)); };
    inp.addEventListener('keydown', e => { if (e.key === 'Enter') goWith(); });
    box.append(h('div', { class: 'pantry' }, inp, h('button', { class: 'go', type: 'button', 'aria-label': 'Chercher les recettes', onclick: goWith }, icon('search'))));
    // À refaire
    if (opt('journal')) {
      const seen = new Set(); const rows = [];
      for (const e of [...d.journal].sort((a, b) => b.date - a.date)) {
        if (seen.size >= 3 || seen.has(e.recipe)) continue;
        const r = recipe(e.recipe); if (!r) continue;
        seen.add(e.recipe);
        rows.push(rowLink('#/recette/' + r.id, r.name, (e.stars ? '★'.repeat(e.stars) + '☆'.repeat(5 - e.stars) + '  ' : '') + (e.note || 'Faite récemment'), 'book'));
      }
      if (rows.length) box.append(h('div', { class: 'section' }, h('h2', { text: 'À refaire' })), ...rows);
    }
  }
  box.append(h('div', { class: 'section' }, h('h2', { text: 'Mes plats habituels' })),
    rowLink('#/plats', 'Mes plats habituels (' + d.dishes.length + ')', d.dishes.length ? 'La liste du tirage au sort' : 'Ajoutez les plats que vous faites souvent : le tirage au sort pioche dedans', 'list'));
  return shell(box);
}

function rowLink(href, title, sub, ic) {
  return h('a', { class: 'list-row', href },
    ic ? h('span', { class: 'tool-ic', style: 'color:var(--acc);display:grid;place-items:center' }, icon(ic)) : null,
    h('div', { class: 'grow' }, h('div', { class: 't', text: title }), sub ? h('div', { class: 's', text: sub }) : null),
    icon('chev', 'chev'));
}

function weekDays() {
  const w = S.data.week;
  const start = new Date(w.start || Date.now()); start.setHours(0, 0, 0, 0);
  return w.dishes.map((name, i) => { const dt = new Date(start); dt.setDate(start.getDate() + i); return { name, date: dt, i }; });
}

function weekStrip() {
  const today = new Date(); today.setHours(0, 0, 0, 0);
  return h('div', { class: 'week-strip' }, weekDays().map(x => h('button', {
    class: 'day' + (x.date.getTime() === today.getTime() ? ' today' : ''), type: 'button',
    'aria-label': DAYS[x.date.getDay()] + ' : ' + x.name, onclick: () => go('#/semaine'),
  }, h('b', { text: DAYS[x.date.getDay()].slice(0, 3) }), h('span', { text: x.name }))));
}

function viewWith(q) {
  const box = h('div');
  const inp = h('input', { type: 'search', value: q, placeholder: 'œufs, jambon, fromage…', 'aria-label': 'Ingrédients que j\'ai' });
  const res = h('div', { class: 'stack', style: 'margin-top:14px' });
  const run = async () => {
    const v = inp.value.trim();
    history.replaceState(null, '', '#/avec?q=' + encodeURIComponent(v));
    if (!v) { res.replaceChildren(h('p', { class: 'hint', text: 'Écrivez ce qu\'il vous reste, séparé par des virgules.' })); return; }
    try {
      const j = await api('GET', '/api/avec?q=' + encodeURIComponent(v));
      if (!j.matches.length) { res.replaceChildren(h('div', { class: 'empty', text: 'Aucune recette ne correspond. Il faut une recette qui utilise au moins un de ces ingrédients et à laquelle il manque 2 ingrédients au plus.' })); return; }
      res.replaceChildren(...j.matches.map(m => rowLink('#/recette/' + m.id, m.name, m.missing.length ? 'Il manque : ' + m.missing.join(', ') : 'Vous avez tout', 'book')));
    } catch (e) { res.replaceChildren(h('p', { class: 'err', text: e.message })); }
  };
  inp.addEventListener('keydown', e => { if (e.key === 'Enter') run(); });
  box.append(h('h1', { class: 'title', text: 'Avec ce que j\'ai' }),
    h('div', { class: 'pantry' }, inp, h('button', { class: 'go', type: 'button', 'aria-label': 'Chercher', onclick: run }, icon('search'))),
    h('p', { class: 'hint', text: 'Sel, poivre, eau et huile comptent comme toujours là.' }), res);
  setTimeout(run, 0);
  return shell(box, { back: '#/', label: 'Idées' });
}

// ---------- Recettes ----------

const SORTS = ['Ordre alphabétique (A → Z)', 'Dernière utilisation', 'Les plus utilisées', 'Ajout récent'];
let recipeQuery = '', groupFilter = null;

function sortedRecipes(list) {
  const mode = settings().recipeSort || 0;
  const coll = new Intl.Collator('fr', { sensitivity: 'base' });
  return [...list].sort((a, b) => (mode === 1 ? b.lastUsed - a.lastUsed : mode === 2 ? b.uses - a.uses : mode === 3 ? b.id - a.id : 0) || coll.compare(a.name, b.name));
}
function matches(r, query) {
  const q = norm(query).trim();
  if (!q) return true;
  return q.split(/\s+/).every(word => {
    const tagOnly = word.startsWith('#'); const w = tagOnly ? word.slice(1) : word;
    if (!w) return true;
    if (r.tags.some(t => norm(t).startsWith(w) || (!tagOnly && norm(t).includes(w)))) return true;
    if (tagOnly) return false;
    return norm(r.name).includes(w) || norm(r.group).includes(w) || r.ings.some(g => norm(g.n).includes(w));
  });
}

function recipeCard(r, kid) {
  return h('a', { class: 'rcard', href: kid ? '#/partage/' + kid + '/' + r.id : '#/recette/' + r.id },
    h('div', { class: 'ph' }, r.photo ? h('img', { src: kid ? sharedPhoto(r, kid) : photoUrl(r), alt: '', loading: 'lazy' }) : h('span', { class: 'letter', text: (r.name[0] || '?').toUpperCase() }),
      r.fav && !kid ? h('span', { class: 'fav', 'aria-label': 'Favori', text: '★' }) : null),
    h('div', { class: 'body' }, h('div', { class: 'name', text: r.name }), h('div', { class: 'time', text: timeTag(r) || ' ' })));
}

function viewRecipes() {
  const d = S.data;
  const box = h('div');
  const groups = [...new Set(d.recipes.map(r => r.group).filter(Boolean))].sort(new Intl.Collator('fr', { sensitivity: 'base' }).compare);
  const search = h('input', { type: 'search', placeholder: 'Nom, #tag, ingrédient', 'aria-label': 'Chercher une recette', value: recipeQuery });
  const listBox = h('div');
  const chips = h('div', { class: 'chips', role: 'group', 'aria-label': 'Groupes' });
  const drawChips = () => chips.replaceChildren(...[[null, 'Toutes'], ['★', '★ Favoris'], ...groups.map(g => [g, g])].map(([k, l]) =>
    h('button', { class: 'chip' + (groupFilter === k ? ' on' : ''), type: 'button', 'aria-pressed': String(groupFilter === k), onclick: () => { groupFilter = k; drawChips(); drawList(); } }, l)));
  const drawList = () => {
    let list = d.recipes.filter(r => matches(r, recipeQuery));
    if (groupFilter === '★') list = list.filter(r => r.fav);
    else if (groupFilter) list = list.filter(r => r.group === groupFilter);
    list = sortedRecipes(list);
    const out = [];
    if (!d.recipes.length) {
      out.push(h('div', { class: 'empty' }, h('p', { text: 'Aucune recette pour l\'instant.' }),
        h('div', { class: 'btn-row', style: 'max-width:520px;margin:0 auto' },
          h('button', { class: 'btn primary', type: 'button', onclick: importMenu }, 'Importer une recette'),
          h('a', { class: 'btn', href: '#/modifier/nouvelle' }, 'Écrire une recette'))));
    } else if (!list.length) {
      out.push(h('div', { class: 'empty', text: recipeQuery || groupFilter === '★' || !groupFilter ? 'Aucune recette ne correspond.' : 'Aucune recette dans « ' + groupFilter + ' » pour l\'instant.' }));
    } else if (recipeQuery || groupFilter) {
      out.push(h('div', { class: 'grid' }, list.map(recipeCard)));
    } else {
      // rangées par groupe, repliables
      const by = new Map();
      for (const r of list) { const g = r.group || ''; if (!by.has(g)) by.set(g, []); by.get(g).push(r); }
      const keys = [...by.keys()].sort((a, b) => (a === '') - (b === '') || a.localeCompare(b, 'fr'));
      for (const g of keys) {
        const closed = !!S.collapsed[g];
        out.push(h('button', { class: 'group-head' + (closed ? ' closed' : ''), type: 'button', 'aria-expanded': String(!closed), onclick: () => {
          S.collapsed[g] = !closed; localStorage.setItem('af_collapsed', JSON.stringify(S.collapsed)); drawList();
        } }, icon('down'), h('span', { text: g || 'Sans groupe' }), h('span', { class: 'count', text: '(' + by.get(g).length + ')' })));
        if (!closed) out.push(h('div', { class: 'grid' }, by.get(g).map(recipeCard)));
      }
    }
    if (d.recipes.length && canEdit()) out.push(h('div', { class: 'grid', style: 'margin-top:12px' }, h('button', { class: 'rcard add', type: 'button', onclick: importMenu }, '+ Importer une recette')));
    listBox.replaceChildren(...out);
  };
  search.addEventListener('input', () => { recipeQuery = search.value; drawList(); });
  const sortBtn = iconBtn('sort', 'Trier les recettes', () => dialog('Trier les recettes', close => h('div', { class: 'btn-col' },
    SORTS.map((l, i) => h('button', { class: 'btn block' + ((settings().recipeSort || 0) === i ? ' primary' : ''), type: 'button', onclick: () => { close(); act(() => saveSettings({ recipeSort: i })); } }, l)),
    h('div', { class: 'btn-row', style: 'margin-top:14px' },
      h('button', { class: 'btn', type: 'button', onclick: () => { S.collapsed = {}; groups.concat('').forEach(g => { S.collapsed[g] = true; }); localStorage.setItem('af_collapsed', JSON.stringify(S.collapsed)); close(); render(); } }, 'Tout replier'),
      h('button', { class: 'btn', type: 'button', onclick: () => { S.collapsed = {}; localStorage.setItem('af_collapsed', '{}'); close(); render(); } }, 'Tout déplier')))), 'filled');
  box.append(sharedStrip(), h('div', { class: 'searchbar' }, h('div', { class: 'box' }, icon('search'), search), sortBtn), chips, listBox);
  drawChips(); drawList();
  return shell(box);
}

// ---------- Cuisines partagées ----------

async function loadKitchens() {
  try { S.kitchens = await api('GET', '/api/cuisines'); } catch (e) { S.kitchens = { cuisines: [], partagee: false }; }
}
const sharedPhoto = (r, kid) => '/' + r.photo + '?cuisine=' + encodeURIComponent(kid);
const kitchenOf = kid => ((S.kitchens && S.kitchens.cuisines) || []).find(k => k.id === kid);

function personBadge(k, size) {
  return k.photo ? h('img', { src: '/api/photo-compte/' + k.photo + '?v=' + (S.photoV || 0), alt: '', style: `width:${size}px;height:${size}px;border-radius:50%;object-fit:cover;flex:none` })
    : h('span', { style: `width:${size}px;height:${size}px;border-radius:50%;background:var(--acc-light);color:var(--acc);display:grid;place-items:center;font-weight:800;flex:none`, text: (k.nom || '?')[0].toUpperCase() });
}

/** En tête des recettes : les cuisines que les autres partagent. */
function sharedStrip() {
  const list = (S.kitchens && S.kitchens.cuisines) || [];
  if (!list.length) return null;
  return h('div', { style: 'margin-bottom:14px' }, h('h2', { style: 'font-size:16px;margin-bottom:8px', text: 'Recettes partagées' }),
    h('div', { class: 'chips', role: 'list' }, list.map(k => h('a', { class: 'chip', role: 'listitem', href: '#/partage/' + k.id, style: 'display:inline-flex;align-items:center;gap:8px;text-decoration:none' }, personBadge(k, 24), k.nom))));
}

async function sharedData(kid, fresh) {
  S.other = S.other || {};
  if (!S.other[kid] || fresh) S.other[kid] = await api('GET', '/api/cuisine/' + encodeURIComponent(kid) + '/recettes');
  return S.other[kid];
}

/** Recettes d'une autre cuisine (lecture seule), avec recherche, rubriques et tri comme les siennes. */
let sharedQuery = '', sharedGroup = null, sharedKid = null;
function viewShared(kid) {
  if (sharedKid !== kid) { sharedKid = kid; sharedQuery = ''; sharedGroup = null; }
  const box = h('div', {}, h('p', { class: 'muted', text: 'Chargement…' }));
  sharedData(kid, true).then(o => {
    const all = o.recettes || [];
    const groups = [...new Set(all.map(r => r.group).filter(Boolean))].sort(new Intl.Collator('fr', { sensitivity: 'base' }).compare);
    const search = h('input', { type: 'search', placeholder: 'Nom, #tag, ingrédient', 'aria-label': 'Chercher une recette de ' + o.nom, value: sharedQuery });
    const chips = h('div', { class: 'chips', role: 'group', 'aria-label': 'Rubriques' });
    const listBox = h('div');
    const fold = g => 'p:' + kid + ':' + g; // repli propre à chaque cuisine partagée
    const drawChips = () => chips.replaceChildren(...[[null, 'Toutes'], ['★', '★ Ses favoris'], ...groups.map(g => [g, g])].map(([k, l]) =>
      h('button', { class: 'chip' + (sharedGroup === k ? ' on' : ''), type: 'button', 'aria-pressed': String(sharedGroup === k), onclick: () => { sharedGroup = k; drawChips(); drawList(); } }, l)));
    const drawList = () => {
      let list = all.filter(r => matches(r, sharedQuery));
      if (sharedGroup === '★') list = list.filter(r => r.fav);
      else if (sharedGroup) list = list.filter(r => r.group === sharedGroup);
      list = sortedRecipes(list);
      const card = r => recipeCard(r, kid);
      const out = [];
      if (!all.length) out.push(h('div', { class: 'empty', text: o.nom + ' n\'a pas encore de recette.' }));
      else if (!list.length) out.push(h('div', { class: 'empty', text: 'Aucune recette ne correspond.' }));
      else if (sharedQuery || sharedGroup) out.push(h('div', { class: 'grid' }, list.map(card)));
      else {
        const by = new Map();
        for (const r of list) { const g = r.group || ''; if (!by.has(g)) by.set(g, []); by.get(g).push(r); }
        const keys = [...by.keys()].sort((a, b) => (a === '') - (b === '') || a.localeCompare(b, 'fr'));
        for (const g of keys) {
          const closed = !!S.collapsed[fold(g)];
          out.push(h('button', { class: 'group-head' + (closed ? ' closed' : ''), type: 'button', 'aria-expanded': String(!closed), onclick: () => {
            S.collapsed[fold(g)] = !closed; localStorage.setItem('af_collapsed', JSON.stringify(S.collapsed)); drawList();
          } }, icon('down'), h('span', { text: g || 'Sans groupe' }), h('span', { class: 'count', text: '(' + by.get(g).length + ')' })));
          if (!closed) out.push(h('div', { class: 'grid' }, by.get(g).map(card)));
        }
      }
      listBox.replaceChildren(...out);
    };
    search.addEventListener('input', () => { sharedQuery = search.value; drawList(); });
    fill(box,
      h('div', { class: 'row', style: 'margin-bottom:14px;align-items:center' }, personBadge(kitchenOf(kid) || { nom: o.nom }, 48),
        h('div', { class: 'grow' }, h('h1', { style: 'font-size:24px', text: 'Recettes de ' + o.nom }),
          h('div', { class: 'muted small', text: plural(all.length, 'recette', 'recettes') + ' · touchez-en une pour la voir ou la copier' }))),
      h('div', { class: 'searchbar' }, h('div', { class: 'box' }, icon('search'), search)), chips, listBox);
    drawChips(); drawList();
  }).catch(e => fill(box, h('div', { class: 'empty', text: e.message })));
  return shell(box, { back: '#/recettes', label: 'Recettes partagées' });
}

/** Fiche d'une recette d'une autre cuisine, avec « Copier dans mes recettes ». */
function viewSharedRecipe(kid, rid) {
  const box = h('div', {}, h('p', { class: 'muted', text: 'Chargement…' }));
  sharedData(kid).then(o => {
    const r = o.recettes.find(x => String(x.id) === String(rid));
    if (!r) { fill(box, h('div', { class: 'empty', text: 'Cette recette n\'est plus partagée.' })); return; }
    const meta = h('div', { class: 'meta' });
    const addMeta = (l, v) => { if (v) meta.append(h('span', {}, l + ' ', h('b', { text: v }))); };
    addMeta('Préparation', fmtMin(r.prep)); addMeta('Cuisson', fmtMin(r.cook)); addMeta('Repos', fmtMin(r.rest));
    const cook = h('button', { class: 'btn primary big block', type: 'button', style: 'margin-bottom:10px', onclick: () => startCook(r.id, null, r) }, icon('flame'), 'Aux fourneaux');
    const copy = canEdit() ? h('button', { class: 'btn block', type: 'button', style: 'margin-bottom:14px', onclick: () => act(async () => {
      const j = await api('POST', '/api/cuisine/' + encodeURIComponent(kid) + '/copier', { id: r.id });
      S.data = await api('GET', '/api/tout');
      toast('« ' + j.name + ' » est copiée dans vos recettes.');
      go('#/recette/' + j.id);
    }) }, icon('plus'), 'Copier dans mes recettes') : null;
    fill(box,
      r.photo ? h('div', { class: 'recipe-hero' }, h('img', { src: sharedPhoto(r, kid), alt: '' })) : null,
      h('h1', { class: 'recipe-title', text: r.name }),
      h('p', { class: 'muted', style: 'margin:-6px 0 10px', text: 'Recette de ' + o.nom }),
      meta, cook, copy,
      h('div', { class: 'cols' },
        h('div', { class: 'card' }, h('h2', { style: 'font-size:20px', text: 'Ingrédients (' + yieldText(r.servings, r.unit) + ')' }),
          h('ul', { class: 'ings' }, r.ings.map(g => { const [q, nm] = ingParts(g); return h('li', {}, h('span', { class: 'q', text: q }), h('span', { text: nm })); }))),
        h('div', { class: 'stack' },
          h('div', { class: 'card' }, h('h2', { style: 'font-size:20px', text: 'Préparation' }),
            r.steps.length ? h('ol', { class: 'steps' }, r.steps.map(x => h('li', { text: temps(x) }))) : h('p', { class: 'muted', text: 'Pas d\'étapes.' })),
          r.notes ? h('div', { class: 'card' }, h('h2', { style: 'font-size:20px;margin-bottom:8px', text: 'Notes' }), h('div', { class: 'notes', text: temps(r.notes) })) : null)),
      r.video || r.source ? h('div', { class: 'btn-col', style: 'margin-top:16px' },
        r.video ? h('a', { class: 'btn block', href: r.video, target: '_blank', rel: 'noopener noreferrer' }, icon('play'), 'Voir la recette en vidéo') : null,
        r.source ? h('a', { class: 'btn block', href: r.source, target: '_blank', rel: 'noopener noreferrer' }, 'Ouvrir sur ' + r.source.replace(/^https?:\/\/(www\.)?/, '').split(/[/?#:]/)[0]) : null) : null);
  }).catch(e => fill(box, h('div', { class: 'empty', text: e.message })));
  return shell(box, { back: '#/partage/' + kid, label: 'Recette partagée' });
}

/** Réglage « Partager mes recettes ». */
function shareToggle() {
  if (!canEdit()) return null;
  const on = !!(S.kitchens && S.kitchens.partagee);
  return h('div', {}, h('div', { class: 'section' }, h('h2', { text: 'Partage' })),
    toggleRow('Partager mes recettes', 'Les autres comptes de la maison voient vos recettes et peuvent les copier chez eux. Vos courses, votre semaine et votre journal restent privés.', on,
      v => act(async () => { await api('PUT', '/api/cuisine/partage', { partage: v }); await loadKitchens(); }, () => toast(v ? 'Vos recettes sont partagées.' : 'Vos recettes ne sont plus partagées.'))));
}

// ---------- Import ----------

function importMenu() {
  choices('Importer une recette', [
    ['Depuis un lien (Marmiton…)', importLink, true],
    ['Coller la recette copiée', importText],
    ['Depuis une sauvegarde de l\'appli (.zip)', () => go('#/reglages/sauvegarde')],
  ]);
}

function importLink() {
  dialog('Importer depuis un lien', close => {
    const inp = h('input', { type: 'url', placeholder: 'https://www.marmiton.org/recettes/…', 'aria-label': 'Adresse de la recette' });
    const err = h('p', { class: 'err', role: 'alert' });
    const btn = h('button', { class: 'btn primary', type: 'submit' }, 'Importer');
    return h('form', { onsubmit: async e => {
      e.preventDefault(); err.textContent = ''; btn.disabled = true; btn.textContent = 'Lecture de la page…';
      try {
        const j = await api('POST', '/api/import/lien', { url: inp.value });
        close(); S.draft = j.draft; go('#/modifier/import');
      } catch (ex) { err.textContent = ex.message; btn.disabled = false; btn.textContent = 'Importer'; }
    } }, field('Adresse de la page', inp), h('p', { class: 'hint', text: 'Marmiton, 750g, Cuisine AZ, BBC Good Food… La plupart des sites de cuisine marchent.' }), err,
    h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'), btn));
  });
}

function importText() {
  dialog('Coller la recette', close => {
    const ta = h('textarea', { rows: 10, placeholder: 'Crêpes\nPour 20 crêpes\n\nIngrédients\n250 g farine\n4 œufs\n\nÉtapes\n1. Mélanger…', 'aria-label': 'Texte de la recette' });
    const err = h('p', { class: 'err', role: 'alert' });
    return h('form', { onsubmit: async e => {
      e.preventDefault(); err.textContent = '';
      try {
        const j = await api('POST', '/api/import/texte', { texte: ta.value });
        if (j.drafts.length === 1) { close(); S.draft = j.drafts[0]; go('#/modifier/import'); return; }
        const r = await api('POST', '/api/import/plusieurs', { drafts: j.drafts });
        close(); S.data = await api('GET', '/api/tout');
        toast(plural(r.added, 'recette ajoutée', 'recettes ajoutées') + (r.replaced ? ', ' + plural(r.replaced, 'mise à jour', 'mises à jour') : '') + '.');
        go('#/recettes');
      } catch (ex) { err.textContent = ex.message; }
    } }, ta, h('p', { class: 'hint', text: 'Première ligne : le nom. Puis « Ingrédients », « Étapes », « Notes ». Plusieurs recettes : séparez-les par une ligne =====.' }), err,
    h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'), h('button', { class: 'btn primary', type: 'submit' }, 'Lire la recette')));
  });
}

// ---------- Fiche recette ----------

const view = { servings: {}, mold: {} };

function shareText(r, ings) {
  const lines = [r.name, 'Pour : ' + yieldText(r.servings, r.unit)];
  if (r.group) lines.push('Groupe : ' + r.group);
  if (r.prep) lines.push('Préparation : ' + fmtMin(r.prep));
  if (r.cook) lines.push('Cuisson : ' + fmtMin(r.cook));
  if (r.rest) lines.push('Repos : ' + fmtMin(r.rest));
  if (r.tags.length) lines.push('Tags : ' + r.tags.join(', '));
  lines.push('', 'Ingrédients', ...(ings || r.ings).map(g => '- ' + ingText(g)), '', 'Étapes', ...r.steps.map((s, i) => (i + 1) + '. ' + s));
  if (r.notes) lines.push('', 'Notes', r.notes);
  if (r.video) lines.push('', 'Vidéo : ' + r.video);
  if (r.source) lines.push('', 'Source : ' + r.source);
  return lines.join('\n');
}

/**
 * Copie un texte. navigator.clipboard n'existe qu'en https : sur le site en http (Tailscale),
 * on sélectionne le texte dans une vraie zone de saisie (celle qu'on montre, si on la donne) et on
 * appelle execCommand('copy'). Sur téléphone, une zone invisible ou minuscule ne se sélectionne pas :
 * celle de secours a une taille normale, posée hors de l'écran (même méthode que clipboard.js).
 * Renvoie vrai seulement si le texte entier était bien sélectionné au moment de copier.
 */
async function copyText(text, field) {
  if (navigator.clipboard && window.isSecureContext) {
    try { await navigator.clipboard.writeText(text); return true; } catch (e) { /* on tente l'autre façon */ }
  }
  let t = field, temp = false;
  if (!t) {
    temp = true;
    t = document.createElement('textarea');
    t.value = text;
    t.setAttribute('readonly', '');
    t.style.cssText = 'position:absolute;left:-9999px;top:' + (window.pageYOffset || 0) + 'px;font-size:16px;border:0;padding:0;margin:0;width:20em;height:3em';
    document.body.append(t);
  }
  const ro = t.readOnly;
  t.readOnly = false; // certains téléphones refusent de sélectionner un champ en lecture seule
  t.focus();
  t.select();
  t.setSelectionRange(0, t.value.length);
  let ok = t.selectionStart === 0 && t.selectionEnd === t.value.length && t.value === text;
  try { ok = document.execCommand('copy') && ok; } catch (e) { ok = false; }
  t.readOnly = ro;
  if (temp) t.remove();
  else t.setSelectionRange(0, t.value.length); // le lien reste sélectionné : on peut aussi le copier à la main
  return ok;
}

async function share(title, text) {
  if (navigator.share) { try { await navigator.share({ title, text }); return; } catch (e) { if (e.name === 'AbortError') return; } }
  choices('Partager', [
    ['Copier le texte', async () => toast(await copyText(text) ? 'Texte copié.' : 'Copie impossible.'), true],
    ['Envoyer sur WhatsApp', () => window.open('https://wa.me/?text=' + encodeURIComponent(text), '_blank', 'noopener,noreferrer')],
  ]);
}

/** Ingrédients mis à l'échelle (portions choisies et moule). */
function scaledIngs(r) {
  const n = view.servings[r.id] || r.servings;
  const m = view.mold[r.id];
  const f = (n / (r.servings || 1)) * (m ? (m.to * m.to) / (m.from * m.from) : 1);
  return r.ings.map(g => ({ ...g, q: g.q * f }));
}

let touched = new Set();
function viewRecipe(id) {
  const r = recipe(id);
  if (!r) return shell(h('div', { class: 'empty', text: 'Cette recette n\'existe plus.' }), { back: '#/recettes' });
  if (!touched.has(r.id)) { touched.add(r.id); api('POST', '/api/recette/' + r.id + '/ouverte').catch(() => {}); }
  const n = view.servings[r.id] || r.servings;
  const ings = scaledIngs(r);
  const m = view.mold[r.id];
  const actions = h('div', { class: 'actions-bar' },
    iconBtn('share', 'Partager la recette', () => share(r.name, shareText(r, ings))),
    !canEdit() ? null : h('button', { class: 'icon-btn', type: 'button', 'aria-label': r.fav ? 'Retirer des favoris' : 'Ajouter aux favoris', title: r.fav ? 'Retirer des favoris' : 'Ajouter aux favoris', 'aria-pressed': String(r.fav),
      onclick: () => act(() => api('POST', '/api/recette/' + r.id + '/favori', { fav: !r.fav }), () => toast(r.fav ? 'Retirée des favoris' : 'Ajoutée aux favoris')) },
      (() => { const s = icon('star'); if (r.fav) s.style.fill = 'currentColor'; return s; })()));

  const meta = h('div', { class: 'meta' });
  const addMeta = (l, v) => { if (v) meta.append(h('span', {}, l + ' ', h('b', { text: v }))); };
  addMeta('Préparation', fmtMin(r.prep)); addMeta('Cuisson', fmtMin(r.cook)); addMeta('Repos', fmtMin(r.rest));
  if (total(r) > 0 && [r.prep, r.cook, r.rest].filter(Boolean).length > 1) addMeta('Total', fmtMin(total(r)));
  if (!total(r) && r.estimate) addMeta('Environ', fmtMin(r.estimate));

  const stepper = h('div', { class: 'stepper', role: 'group', 'aria-label': 'Quantité' },
    h('button', { type: 'button', 'aria-label': 'Moins', onclick: () => { view.servings[r.id] = Math.max(1, n - 1); render(); } }, '−'),
    h('output', { 'aria-live': 'polite', text: yieldText(n, r.unit) }),
    h('button', { type: 'button', 'aria-label': 'Plus', onclick: () => { view.servings[r.id] = Math.min(99, n + 1); render(); } }, '+'));

  const left = h('div', { class: 'card sticky' },
    h('div', { class: 'row wrap' }, h('h2', { class: 'grow', style: 'font-size:20px', text: 'Ingrédients' }), stepper),
    m ? h('p', { class: 'hint' }, 'Adapté à un moule de ' + m.to + ' cm (recette : ' + m.from + ' cm). ',
      h('a', { href: '#', onclick: e => { e.preventDefault(); delete view.mold[r.id]; render(); } }, 'Annuler l\'adaptation au moule')) : null,
    h('ul', { class: 'ings' }, ings.map(g => { const [q, nm] = ingParts(g); return h('li', {}, h('span', { class: 'q', text: q }), h('span', { text: nm })); })),
    h('div', { class: 'btn-col', style: 'margin-top:14px' },
      !canEdit() ? null : h('button', { class: 'btn block', type: 'button', onclick: () => act(async () => {
        const j = await api('POST', '/api/recette/' + r.id + '/courses', { ings });
        S.data.list = j.list; toast(plural(j.added, 'ingrédient ajouté', 'ingrédients ajoutés') + ' à la liste de courses.');
      }) }, icon('cart'), 'Ajouter à la liste de courses'),
      h('button', { class: 'btn block ghost', type: 'button', onclick: () => moldDialog(r) }, 'Adapter à mon moule'),
      h('button', { class: 'btn block ghost', type: 'button', onclick: () => divideDialog(scaledIngs(r)) }, 'Diviser la préparation'),
      !canEdit() ? null : drawButton(r)));

  const right = h('div', { class: 'stack' },
    h('div', { class: 'card' }, h('h2', { style: 'font-size:20px', text: 'Préparation' }),
      r.steps.length ? h('ol', { class: 'steps' }, r.steps.map(s => h('li', { text: temps(s) }))) : h('p', { class: 'muted', text: 'Pas encore d\'étapes.' })),
    r.notes ? h('div', { class: 'card' }, h('h2', { style: 'font-size:20px;margin-bottom:8px', text: 'Notes' }), h('div', { class: 'notes', text: temps(r.notes) })) : null,
    opt('journal') ? journalCard(r) : null,
    !canEdit() ? null : h('div', { class: 'btn-row no-print' },
      h('a', { class: 'btn', href: '#/modifier/' + r.id }, icon('edit'), 'Modifier'),
      h('button', { class: 'btn danger', type: 'button', onclick: () => confirmBox('Supprimer la recette « ' + r.name + ' » ?', 'Supprimer', () => act(() => api('DELETE', '/api/recette/' + r.id), () => { toast('Recette supprimée.'); go('#/recettes'); })) }, 'Supprimer')));

  const box = h('article', {},
    r.photo ? h('div', { class: 'recipe-hero' }, h('img', { src: photoUrl(r), alt: '' })) : null,
    h('h1', { class: 'recipe-title', text: r.name }),
    r.group || r.tags.length ? h('div', { class: 'tags' }, r.group ? h('span', { class: 'tag', text: r.group }) : null,
      r.tags.map(t => h('a', { class: 'tag', href: '#/recettes', onclick: () => { recipeQuery = '#' + t; groupFilter = null; } }, '#' + t))) : null,
    meta,
    h('button', { class: 'btn primary big block', type: 'button', style: 'margin-bottom:14px', onclick: () => startCook(r.id, n) }, icon('flame'), 'Aux fourneaux'),
    h('div', { class: 'cols' }, left, right),
    r.video || r.source ? h('div', { class: 'btn-col no-print', style: 'margin-top:16px' },
      r.video ? h('a', { class: 'btn block', href: r.video, target: '_blank', rel: 'noopener noreferrer' }, icon('play'), 'Voir la recette en vidéo') : null,
      r.source ? h('a', { class: 'btn block', href: r.source, target: '_blank', rel: 'noopener noreferrer' }, 'Ouvrir sur ' + r.source.replace(/^https?:\/\/(www\.)?/, '').split(/[/?#:]/)[0]) : null) : null);
  return shell(box, { back: '#/recettes', label: 'Recette', actions });
}

/**
 * « Diviser la préparation » : poids total ÷ nombre de parts. Le total est proposé d'après les
 * ingrédients en grammes et en litres (1 ml compté 1 g) ; on le corrige après avoir pesé.
 */
function divideDialog(ings) {
  const MASS = { mg: 0.001, g: 1, kg: 1000 }, VOL = { ml: 1, cl: 10, dl: 100, l: 1000 };
  let est = 0, skipped = 0;
  for (const g of ings) {
    const u = String(g.u || '').trim().toLowerCase();
    if (!(g.q > 0)) skipped++;
    else if (MASS[u]) est += g.q * MASS[u];
    else if (VOL[u]) est += g.q * VOL[u];
    else skipped++;
  }
  const num = v => { const x = parseFloat(String(v).replace(',', '.')); return Number.isFinite(x) ? x : 0; };
  const fmt = v => v >= 100 ? String(Math.round(v)) : String(Math.round(v * 10) / 10).replace('.', ',');
  dialog('Diviser la préparation', close => {
    const total = h('input', { type: 'text', inputmode: 'decimal', value: est > 0 ? String(Math.round(est)) : '', placeholder: 'Ex. : 540', 'aria-label': 'Poids total en grammes' });
    const parts = h('input', { type: 'text', inputmode: 'numeric', placeholder: 'Ex. : 6', 'aria-label': 'Nombre de parts' });
    const out = h('div', { role: 'status', style: 'font-size:28px;font-weight:800;color:var(--acc);text-align:center;min-height:44px;margin:14px 0 4px' });
    const upd = () => {
      const t = num(total.value), n = num(parts.value);
      out.textContent = t > 0 && t <= 1e6 && n >= 1 && n <= 1000 && n === Math.floor(n) ? fmt(t / n) + ' g par part' : '';
    };
    total.addEventListener('input', upd); parts.addEventListener('input', upd);
    setTimeout(() => parts.focus(), 50);
    return h('div', {},
      h('label', { class: 'field' }, h('span', { text: 'Poids total de la préparation (g)' }), total),
      h('p', { class: 'hint', text: est > 0 ? 'Calculé d\'après les ingrédients' + (skipped ? ', sans ceux comptés à la pièce ou à la cuillère' : '') + '. Pour être exact, pesez la préparation et corrigez.' : 'Pesez la préparation et indiquez son poids.' }),
      h('label', { class: 'field' }, h('span', { text: 'En combien de parts ?' }), parts),
      out,
      h('div', { class: 'foot' }, h('button', { class: 'btn primary', type: 'button', onclick: close }, 'Fermer')));
  });
}

function moldDialog(r) {
  dialog('Adapter à mon moule', close => {
    const from = h('input', { type: 'number', min: 5, max: 80, inputmode: 'numeric', placeholder: 'ex. : 24', value: localStorage.getItem('af_mold_from_' + r.id) || '' });
    const to = h('input', { type: 'number', min: 5, max: 80, inputmode: 'numeric', placeholder: 'ex. : 28', value: localStorage.getItem('af_mold_mine') || '' });
    const err = h('p', { class: 'err', role: 'alert' });
    return h('form', { onsubmit: e => {
      e.preventDefault();
      const a = +from.value, b = +to.value;
      if (!(a >= 5 && a <= 80 && b >= 5 && b <= 80)) { err.textContent = 'Donnez deux tailles entre 5 et 80 cm.'; return; }
      localStorage.setItem('af_mold_mine', b); localStorage.setItem('af_mold_from_' + r.id, a);
      view.mold[r.id] = { from: a, to: b }; close(); render();
    } }, h('p', { class: 'hint', text: 'Diamètre (moule rond) ou côté (moule carré), en cm.' }),
    h('div', { class: 'field-row' }, field('Moule de la recette', from), field('Mon moule', to)), err,
    h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'), h('button', { class: 'btn primary', type: 'submit' }, 'Adapter')));
  });
}

function journalCard(r) {
  const entries = S.data.journal.filter(e => e.recipe === r.id).sort((a, b) => b.date - a.date);
  return h('div', { class: 'card' },
    h('div', { class: 'row' }, h('h2', { class: 'grow', style: 'font-size:20px', text: 'Journal' }),
      canEdit() ? h('button', { class: 'btn', type: 'button', onclick: () => cookedDialog(r) }, 'J\'ai fait cette recette') : null),
    entries.length ? entries.map(e => h('div', { class: 'journal-row' },
      h('div', { class: 'grow' }, h('div', {}, h('b', { text: 'Faite le ' + fmtDate(e.date) }), e.stars ? h('span', { class: 'stars', text: '  ' + '★'.repeat(e.stars) + '☆'.repeat(5 - e.stars) }) : null),
        e.note ? h('div', { class: 'muted small', text: e.note }) : null),
      iconBtn('close', 'Effacer cette ligne du journal', () => confirmBox('Effacer cette ligne du journal ?', 'Effacer', () => act(async () => {
        const j = await api('POST', '/api/journal/effacer', { recipe: e.recipe, date: e.date }); S.data.journal = j.journal;
      }))))) : h('p', { class: 'muted small', style: 'margin-top:8px', text: 'Notez quand vous la faites, avec une remarque pour la prochaine fois.' }));
}

function cookedDialog(r) {
  let stars = 0;
  dialog('J\'ai fait cette recette', close => {
    const pick = h('div', { class: 'star-pick', role: 'radiogroup', 'aria-label': 'Note' });
    const draw = () => pick.replaceChildren(...[1, 2, 3, 4, 5].map(i => h('button', { type: 'button', role: 'radio', 'aria-checked': String(stars === i), 'aria-label': plural(i, 'étoile', 'étoiles'), onclick: () => { stars = stars === i ? 0 : i; draw(); } }, i <= stars ? '★' : '☆')));
    draw();
    const note = h('input', { type: 'text', maxlength: 500, placeholder: 'ex. : moins de sel la prochaine fois' });
    return h('form', { onsubmit: e => { e.preventDefault(); close(); act(() => api('POST', '/api/recette/' + r.id + '/faite', { stars, note: note.value }), () => toast('Ajouté au journal.')); } },
      pick, field('Remarque', note),
      h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'), h('button', { class: 'btn primary', type: 'submit' }, 'Enregistrer')));
  });
}

// ---------- Modifier / nouvelle recette ----------

/** « marmiton.org/… » → « https://marmiton.org/… » ; vide si ce n'est pas un lien web. */
function fixUrl(v) {
  const u = (v || '').trim();
  if (!u) return '';
  if (/^https?:\/\//i.test(u)) return u;
  return /^[a-z0-9.-]+\.[a-z]{2,}(\/.*)?$/i.test(u) ? 'https://' + u : '';
}

function viewEdit(id) {
  let r, photoUrlImport = '';
  if (id === 'nouvelle') r = { id: 0, name: '', servings: 4, unit: 'personnes', group: '', tags: [], ings: [], steps: [], notes: '', source: '', video: '', prep: 0, cook: 0, rest: 0, photo: '' };
  else if (id === 'import') {
    const d = S.draft;
    if (!d) { go('#/recettes'); return h('div'); }
    r = { id: 0, name: d.name, servings: d.servings, unit: d.unit, group: d.group, tags: d.tags, lines: d.ings, steps: d.steps, notes: d.notes, source: d.source, video: d.video || '', prep: d.prep, cook: d.cook, rest: d.rest, photo: '' };
    photoUrlImport = d.image || '';
    const same = S.data.recipes.find(x => norm(x.name).trim() === norm(d.name).trim());
    if (same) r.replaceHint = same.id;
  } else {
    r = recipe(id);
    if (!r) return shell(h('div', { class: 'empty', text: 'Cette recette n\'existe plus.' }), { back: '#/recettes' });
  }
  const f = {
    name: h('input', { type: 'text', value: r.name, maxlength: 200, required: true }),
    servings: h('input', { type: 'number', min: 1, max: 99, value: r.servings, inputmode: 'numeric' }),
    unit: h('input', { type: 'text', value: r.unit, maxlength: 40, list: 'units' }),
    group: h('input', { type: 'text', value: r.group, maxlength: 60, list: 'groups' }),
    tags: h('input', { type: 'text', value: r.tags.join(', '), placeholder: 'rapide, levain…' }),
    prep: h('input', { type: 'number', min: 0, max: 100000, value: r.prep || '', inputmode: 'numeric', placeholder: 'min' }),
    cook: h('input', { type: 'number', min: 0, max: 100000, value: r.cook || '', inputmode: 'numeric', placeholder: 'min' }),
    rest: h('input', { type: 'number', min: 0, max: 100000, value: r.rest || '', inputmode: 'numeric', placeholder: 'min' }),
    ings: h('textarea', { rows: 8, placeholder: '200 g farine\n3 œufs\n1 pincée de sel', value: (r.lines || r.ings.map(rawIng)).join('\n') }),
    steps: h('textarea', { rows: 8, placeholder: 'Une étape par ligne', value: r.steps.join('\n') }),
    notes: h('textarea', { rows: 4, value: r.notes }),
    // type texte (et non url) : on accepte « marmiton.org/… » sans https, complété par fixUrl
    source: h('input', { type: 'text', inputmode: 'url', autocapitalize: 'off', spellcheck: 'false', value: r.source, placeholder: 'https://www.marmiton.org/…' }),
    video: h('input', { type: 'text', inputmode: 'url', autocapitalize: 'off', spellcheck: 'false', value: r.video || '', placeholder: 'https://www.youtube.com/…' }),
    photo: h('input', { type: 'file', accept: 'image/jpeg,image/png,image/webp,image/gif' }),
  };
  const groups = [...new Set(['Entrées', 'Plats', 'Desserts', ...S.data.recipes.map(x => x.group).filter(Boolean)])];
  const err = h('p', { class: 'err', role: 'alert' });
  let removePhoto = false;
  const photoBox = h('div');
  const drawPhoto = () => fill(photoBox,
    r.photo && !removePhoto ? h('div', { class: 'row', style: 'margin-bottom:8px' }, h('img', { src: photoUrl(r), alt: 'Photo actuelle', style: 'width:96px;height:72px;object-fit:cover;border-radius:12px' }),
      h('button', { class: 'btn', type: 'button', onclick: () => { removePhoto = true; drawPhoto(); } }, 'Retirer la photo')) : null,
    photoUrlImport ? h('p', { class: 'hint', text: 'La photo de la page sera ajoutée à l\'enregistrement.' }) : null,
    field(r.photo ? 'Changer la photo' : 'Ajouter une photo', f.photo));
  drawPhoto();
  const save = h('button', { class: 'btn primary big', type: 'submit' }, 'Enregistrer');
  const form = h('form', { class: 'card', onsubmit: async e => {
    e.preventDefault(); err.textContent = '';
    if (!f.name.value.trim()) { err.textContent = 'Donnez un nom à la recette.'; f.name.focus(); return; }
    const file = f.photo.files[0];
    if (file && file.size > 8 * 1024 * 1024) { err.textContent = 'Photo trop grosse (8 Mo au plus).'; return; }
    save.disabled = true; save.textContent = 'Enregistrement…';
    const body = {
      id: r.id, name: f.name.value, servings: +f.servings.value || 4, unit: f.unit.value, group: f.group.value,
      tags: f.tags.value.split(/[,;]/).map(x => x.trim()).filter(Boolean),
      prep: +f.prep.value || 0, cook: +f.cook.value || 0, rest: +f.rest.value || 0,
      lines: f.ings.value.split('\n').map(x => x.replace(/^\s*[-•·*–]\s*/, '').trim()).filter(Boolean),
      steps: f.steps.value.split('\n').map(x => x.replace(/^\s*(\d+\s*[.)]|[-•·*–])\s*/, '').trim()).filter(Boolean),
      notes: f.notes.value, source: fixUrl(f.source.value), video: fixUrl(f.video.value), photoUrl: photoUrlImport && !file ? photoUrlImport : '',
    };
    try {
      const j = await api('PUT', '/api/recette', body);
      const sid = j.saved;
      if (file) await api('PUT', '/api/photo/' + sid, file, true);
      else if (removePhoto) await api('DELETE', '/api/photo/' + sid);
      if (file || removePhoto) S.data = await api('GET', '/api/tout');
      if (j.photoError) toast('Recette enregistrée, mais la photo de la page n\'a pas pu être récupérée.'); else toast('Recette enregistrée.');
      S.draft = null;
      location.replace('#/recette/' + sid);
    } catch (ex) { err.textContent = ex.message; save.disabled = false; save.textContent = 'Enregistrer'; }
  } },
  r.replaceHint ? h('p', { class: 'hint' }, 'Une recette porte déjà ce nom. L\'enregistrer en crée une seconde ; pour remplacer l\'ancienne, supprimez-la ensuite.') : null,
  field('Nom', f.name),
  h('div', { class: 'field-row' }, field('Quantité', f.servings), field('Unité', f.unit)),
  h('div', { class: 'field-row' }, field('Groupe', f.group), field('Tags (séparés par des virgules)', f.tags)),
  h('div', { class: 'field-row' }, field('Préparation (min)', f.prep), field('Cuisson (min)', f.cook), field('Repos (min)', f.rest)),
  field('Ingrédients (un par ligne)', f.ings),
  field('Étapes (une par ligne)', f.steps),
  field('Notes', f.notes),
  field('Lien de la recette (Marmiton, site…)', f.source),
  field('Lien de la vidéo (YouTube, Instagram…)', f.video),
  photoBox, err,
  h('div', { class: 'btn-row' }, h('button', { class: 'btn', type: 'button', onclick: () => history.back() }, 'Annuler'), save),
  h('datalist', { id: 'groups' }, groups.map(g => h('option', { value: g }))),
  h('datalist', { id: 'units' }, ['personnes', 'parts', 'crêpes', 'pains', 'pièces', 'biscuits'].map(g => h('option', { value: g }))));
  return shell(h('div', {}, h('h1', { class: 'title', text: r.id ? 'Modifier la recette' : id === 'import' ? 'Recette importée' : 'Nouvelle recette' }), form), { back: '#/recettes', label: 'Recette' });
}

// ---------- Mode cuisine ----------

const C = { id: 0, page: 0, servings: 0, wake: null, rec: null, listening: false };

/** Recette du mode cuisine : la sienne, ou celle d'une cuisine partagée (C.shared). */
const cookRecipe = () => C.shared || recipe(C.id);

/** shared : recette d'une cuisine partagée, cuisinée sans la copier. */
function startCook(id, servings, shared, page = 0) {
  C.shared = shared || null;
  const r = C.shared || recipe(id); if (!r) return;
  if (C.el) stopCook(); // déjà en mode cuisine (minuteur touché pendant une autre recette)
  T.unlockAudio();
  C.id = r.id; C.page = Math.max(0, Math.min(page || 0, r.steps.length)); C.servings = servings || view.servings[r.id] || r.servings; C.checked = new Set();
  C.el = h('div', { class: 'cook', role: 'dialog', 'aria-modal': 'true', 'aria-label': 'Mode cuisine : ' + r.name });
  document.body.append(C.el);
  document.body.style.overflow = 'hidden';
  if (navigator.wakeLock) navigator.wakeLock.request('screen').then(w => { C.wake = w; }).catch(() => {});
  document.addEventListener('keydown', cookKeys);
  drawCook(0);
}

function stopCook() {
  if (!C.el) return;
  stopVoice();
  try { speechSynthesis.cancel(); } catch (e) { /* rien */ }
  if (C.wake) { C.wake.release().catch(() => {}); C.wake = null; }
  document.removeEventListener('keydown', cookKeys);
  C.el.remove(); C.el = null; document.body.style.overflow = '';
  render();
}

function cookKeys(e) {
  if (e.target.closest('input, textarea')) return;
  if (e.key === 'ArrowRight' || e.key === ' ' || e.key === 'PageDown') { e.preventDefault(); cookMove(1); }
  else if (e.key === 'ArrowLeft' || e.key === 'PageUp') { e.preventDefault(); cookMove(-1); }
  else if (e.key === 'Escape') stopCook();
}

function cookMove(dir) {
  const r = cookRecipe(); if (!r) return;
  const last = r.steps.length;
  // (journal : seulement pour ses propres recettes)
  if (dir > 0 && C.page >= last) { const own = !C.shared; stopCook(); toast('Bon appétit !'); if (own && opt('journal') && canEdit()) cookedDialog(r); return; }
  const p = Math.max(0, Math.min(last, C.page + dir));
  if (p === C.page) return;
  C.page = p; drawCook(dir);
}

function drawCook(dir) {
  const r = cookRecipe();
  if (!r || !C.el) return;
  const last = r.steps.length;
  const ings = scaledIngs({ ...r, servings: r.servings }).map(g => ({ ...g, q: g.q * C.servings / (view.servings[r.id] || r.servings) }));
  const inner = h('div', { class: 'inner' });
  if (C.page === 0) {
    fill(inner, h('div', { class: 'kicker', text: 'Mise en place, ' + yieldText(C.servings, r.unit) }),
      h('div', { class: 'checks' }, ings.map((g, i) => {
        const on = C.checked.has(i);
        const cb = h('input', { type: 'checkbox', checked: on, onchange: () => { cb.checked ? C.checked.add(i) : C.checked.delete(i); lab.className = cb.checked ? 'on' : ''; } });
        const lab = h('label', { class: on ? 'on' : '' }, cb, h('span', { text: ingText(g) }));
        return lab;
      })), !ings.length ? h('p', { class: 'muted', text: 'Pas d\'ingrédients notés.' }) : null);
  } else {
    const s = r.steps[C.page - 1];
    const mins = (r.stepTimes || [])[C.page - 1] || 0;
    inner.append(h('div', { class: 'kicker', text: 'Étape ' + C.page + ' sur ' + last }), h('div', { class: 'step-text', text: temps(s) }),
      h('div', { class: 'btn-row timer-btn' },
        mins ? h('button', { class: 'btn primary big', type: 'button', onclick: () => T.start(r.name + ', étape ' + C.page + ' (' + fmtMin(mins) + ')', mins * 60, 0, C.shared ? 0 : r.id, C.page) }, icon('timer'), 'Minuteur ' + fmtMin(mins)) : null,
        h('button', { class: 'btn big', type: 'button', onclick: () => freeTimer(r.name + ', étape ' + C.page, C.shared ? 0 : r.id, C.page) }, '+ Minuteur'),
        h('button', { class: 'btn big', type: 'button', 'aria-label': 'Diviser la préparation en parts', onclick: () => divideDialog(scaledIngs(r).map(g => ({ ...g, q: g.q * C.servings / (view.servings[r.id] || r.servings) }))) }, 'Diviser')));
    if (opt('read') && 'speechSynthesis' in window) say(s);
  }
  const page = h('div', { class: 'page' + (dir && opt('page') ? (dir > 0 ? ' turn-next' : ' turn-prev') : '') }, inner);
  let x0 = null;
  page.addEventListener('pointerdown', e => { x0 = e.clientX; });
  page.addEventListener('pointerup', e => { if (x0 !== null && Math.abs(e.clientX - x0) > 70) cookMove(e.clientX < x0 ? 1 : -1); x0 = null; });
  const voiceOk = opt('voice') && (window.SpeechRecognition || window.webkitSpeechRecognition);
  const bar = h('div', { class: 'bar' },
    iconBtn('close', 'Quitter le mode cuisine', stopCook),
    h('div', { class: 'label', text: r.name }),
    voiceOk ? h('button', { class: 'btn' + (C.listening ? ' primary' : ''), type: 'button', 'aria-pressed': String(C.listening), onclick: () => C.listening ? stopVoice(true) : startVoice() }, icon('mic'), 'À la voix') : null);
  const cookTimers = timersCard();
  const foot = h('div', { class: 'foot' },
    cookTimers ? h('div', { style: 'max-width:820px;margin:0 auto 10px' }, cookTimers) : null,
    h('div', { class: 'navs' },
      h('button', { class: 'btn big', type: 'button', disabled: C.page === 0, onclick: () => cookMove(-1) }, 'Précédent'),
      h('button', { class: 'btn primary big', type: 'button', onclick: () => cookMove(1) }, C.page === 0 ? 'Commencer' : C.page >= last ? 'Terminé' : 'Suivant')),
    h('div', { class: 'counter', 'aria-live': 'polite', text: C.page === 0 ? 'Mise en place' : 'Étape ' + C.page + ' / ' + last }));
  C.el.replaceChildren(bar, page, foot);
}

function freeTimer(label, rid = 0, step = 0) {
  dialog('Minuteur', close => {
    const m = h('input', { type: 'number', min: 1, max: 600, value: 10, inputmode: 'numeric' });
    return h('form', { onsubmit: e => { e.preventDefault(); const v = Math.round(+m.value); if (!(v >= 1 && v <= 600)) return; close(); T.start(label + ' (' + fmtMin(v) + ')', v * 60, 0, rid, step); } },
      field('Durée (minutes)', m), h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'), h('button', { class: 'btn primary', type: 'submit' }, 'Lancer')));
  });
}

function say(text) {
  try { speechSynthesis.cancel(); const u = new SpeechSynthesisUtterance(text); u.lang = 'fr-FR'; speechSynthesis.speak(u); } catch (e) { /* rien */ }
}

function startVoice() {
  const Rec = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!Rec) return;
  C.listening = true;
  const rec = new Rec();
  rec.lang = 'fr-FR'; rec.continuous = true; rec.interimResults = false;
  rec.onresult = e => {
    const t = norm(e.results[e.results.length - 1][0].transcript);
    const r = cookRecipe();
    if (/suivant|apres|ensuite/.test(t)) cookMove(1);
    else if (/precedent|retour|avant/.test(t)) cookMove(-1);
    else if (/repet/.test(t) && r && C.page > 0) say(r.steps[C.page - 1]);
    else if (/minuteur|chrono/.test(t) && r && C.page > 0) { const mi = (r.stepTimes || [])[C.page - 1]; if (mi) T.start(r.name + ', étape ' + C.page + ' (' + fmtMin(mi) + ')', mi * 60, 0, C.shared ? 0 : r.id, C.page); else toast('Pas de durée dans cette étape : touchez « + Minuteur ».'); }
  };
  rec.onerror = e => { if (e.error === 'not-allowed' || e.error === 'service-not-allowed') { toast('Sans accès au micro, la commande à la voix ne peut pas fonctionner.'); stopVoice(true); } };
  rec.onend = () => { if (C.listening && C.el) { try { rec.start(); } catch (e) { /* déjà lancé */ } } };
  try { rec.start(); C.rec = rec; toast('Dites « suivant », « précédent », « répète » ou « minuteur ».'); } catch (e) { C.listening = false; }
  drawCook(0);
}

function stopVoice(redraw) {
  C.listening = false;
  if (C.rec) { try { C.rec.stop(); } catch (e) { /* rien */ } C.rec = null; }
  if (redraw) drawCook(0);
}

// ---------- Courses ----------

function viewList() {
  const d = S.data;
  const box = h('div');
  const input = h('input', { id: 'list-input', type: 'text', placeholder: 'Ajouter un article (ex. : 1 l lait)', 'aria-label': 'Article à ajouter', autocomplete: 'off' });
  const add = () => {
    const v = input.value.trim(); if (!v) return;
    act(async () => { const j = await api('POST', '/api/courses/ajout', { lines: v.split(/\n|;/) }); S.data.list = j.list; }, () => { const i = $('#list-input'); if (i) i.focus(); });
  };
  input.addEventListener('keydown', e => { if (e.key === 'Enter') add(); });
  const shop = settings().shop || '';
  if (!canEdit()) box.append(h('p', { class: 'hint', text: 'Votre compte peut seulement regarder : la liste se met à jour toute seule.' }));
  box.append(canEdit() ? h('div', { class: 'add-line' }, input, h('button', { class: 'btn primary', type: 'button', onclick: add }, 'Ajouter')) : '',
    h('a', { class: 'btn block', style: 'margin:6px 0 4px', href: 'https://www.google.com/maps/search/?api=1&query=' + encodeURIComponent(shop || 'supermarché'), target: '_blank', rel: 'noopener noreferrer' },
      icon('store'), shop ? 'Trouver un magasin : ' + shop : 'Trouver un supermarché'));
  const todo = d.list.filter(i => !i.done), done = d.list.filter(i => i.done);
  if (!d.list.length) box.append(h('div', { class: 'empty', text: 'La liste est vide. Ajoutez un article, ou les ingrédients d\'une recette depuis sa fiche.' }));
  if (opt('aisles')) {
    for (const a of d.aisles) {
      const items = todo.filter(i => i.rayon === a);
      if (items.length) box.append(h('div', { class: 'aisle', text: a }), ...items.map(itemRow));
    }
  } else if (todo.length) box.append(h('div', { style: 'margin-top:14px' }, todo.map(itemRow)));
  if (done.length) box.append(h('div', { class: 'aisle', text: 'Dans le panier' }), ...done.map(itemRow));
  if (d.list.length) {
    const text = 'Liste de courses\n' + todo.map(i => '- ' + ingText(i)).join('\n');
    box.append(h('div', { class: 'btn-col', style: 'margin-top:18px' },
      h('button', { class: 'btn block', type: 'button', onclick: () => share('Liste de courses', text) }, icon('share'), 'Partager la liste'),
      !canEdit() ? null : h('div', { class: 'btn-row' },
        h('button', { class: 'btn', type: 'button', disabled: !done.length, onclick: () => act(async () => { const j = await api('POST', '/api/courses/vider', { tout: false }); S.data.list = j.list; }) }, 'Retirer les cochés'),
        h('button', { class: 'btn danger', type: 'button', onclick: () => confirmBox('Vider toute la liste de courses ?', 'Vider', () => act(async () => { const j = await api('POST', '/api/courses/vider', { tout: true }); S.data.list = j.list; })) }, 'Tout vider'))));
  }
  return shell(box);
}

function itemRow(it) {
  const [q, n] = ingParts(it);
  const check = () => act(async () => { const j = await api('POST', '/api/courses/' + it.id + '/cocher'); S.data.list = j.list; });
  const ro = !canEdit();
  return h('div', { class: 'item' + (it.done ? ' done' : '') },
    h('button', { class: 'box', type: 'button', role: 'checkbox', disabled: ro, 'aria-checked': String(it.done), 'aria-label': (it.done ? 'Décocher ' : 'Cocher ') + n, onclick: check }, it.done ? '✓' : ''),
    h('div', { class: 'txt', onclick: ro ? null : () => editItem(it) }, q ? h('b', { text: q + ' ' }) : null, n),
    ro ? null : iconBtn('edit', 'Modifier ' + n, () => editItem(it)));
}

function editItem(it) {
  dialog('Article', close => {
    const inp = h('input', { type: 'text', value: rawIng(it), maxlength: 300 });
    return h('form', { onsubmit: e => { e.preventDefault(); close(); act(async () => { const j = await api('PUT', '/api/courses/' + it.id, { line: inp.value }); S.data.list = j.list; }); } },
      field('Article', inp),
      h('div', { class: 'foot' },
        h('button', { class: 'btn danger', type: 'button', onclick: () => { close(); act(async () => { const j = await api('DELETE', '/api/courses/' + it.id); S.data.list = j.list; }); } }, 'Supprimer'),
        h('button', { class: 'btn primary', type: 'submit' }, 'Enregistrer')));
  });
}

// ---------- Cuisine ----------

function viewKitchen() {
  const tools = [
    ['#/cuisine/cuissons', 'Cuissons et minuteurs', 'Pâtes, riz, œufs, frites : un toucher lance le minuteur', 'timer'],
    ['#/cuisine/temperatures', 'Températures à cœur', 'Viandes, volaille, poissons, pains', 'therm'],
    ['#/cuisine/convertisseur', 'Convertisseur', 'Tasses, onces, °F, thermostat, moule', 'scale'],
    ['#/cuisine/remplacements', 'Remplacements', 'Il manque un ingrédient ?', 'swap'],
    ['#/cuisine/saison', 'De saison', 'Fruits et légumes du mois', 'leaf'],
    ['#/cuisine/astuces', 'Astuces', 'Blancs en neige, chocolat qui fige…', 'list'],
    ['#/semaine', 'Menu de la semaine', '7 jours, et les courses en un geste', 'calendar'],
    ['#/plats', 'Mes plats habituels', 'La liste du tirage au sort', 'list'],
  ];
  const box = h('div', {}, timersCard() || '',
    h('div', { class: 'tools' }, tools.map(([href, t, s, ic]) => h('a', { class: 'tool', href }, h('span', { class: 'ic' }, icon(ic)), h('div', {}, h('div', { class: 't', text: t }), h('div', { class: 's', text: s }))))));
  return shell(box);
}

async function ensureRef() { if (!S.ref) S.ref = await api('GET', '/api/reference'); return S.ref; }

function saveCookings(l) { return act(async () => { const j = await api('PUT', '/api/cuissons', l); S.data.cookings = j.cookings; }); }

function viewCookings() {
  const d = S.data;
  const box = h('div', {}, h('h1', { class: 'title', text: 'Cuissons et minuteurs' }), timersCard() || '',
    h('p', { class: 'hint', text: 'Touchez une cuisson pour lancer son minuteur. Le crayon pour la modifier ou la retirer.' }));
  d.cookings.forEach((k, i) => {
    box.append(h('div', { class: 'list-row cook-row', role: 'button', tabindex: 0, 'aria-label': 'Lancer ' + k.name + ', ' + k.min + ' min', onclick: e => {
      if (e.target.closest('.icon-btn')) return;
      T.start(k.name + ' (' + k.min + ' min)', k.min * 60, k.stirs || 0);
    }, onkeydown: e => { if (e.key === 'Enter') e.currentTarget.click(); } },
    h('div', { class: 'grow' }, h('div', { class: 't', text: k.name }), k.note ? h('div', { class: 's', text: k.note }) : null,
      k.stirs ? h('div', { class: 's', style: 'color:var(--acc)', text: 'Remuer ' + k.stirs + ' fois pendant la cuisson' }) : null),
    h('span', { class: 'min', text: k.min + ' min' }),
    iconBtn('edit', 'Modifier ' + k.name, () => choices(k.name, [['Modifier', () => cookingDialog(i), true], ['Retirer', () => confirmBox('Retirer « ' + k.name + ' » des cuissons ?', 'Retirer', () => saveCookings(d.cookings.filter((_, j) => j !== i)))]]))));
  });
  box.append(h('div', { class: 'btn-col', style: 'margin-top:14px' },
    h('button', { class: 'btn block', type: 'button', onclick: () => cookingDialog(-1) }, '+ Ajouter une cuisson'),
    h('button', { class: 'btn block', type: 'button', onclick: () => freeTimer('Minuteur') }, icon('timer'), 'Minuteur libre')));
  if ('Notification' in window && Notification.permission === 'denied') box.append(h('p', { class: 'hint', text: 'Les notifications sont bloquées pour ce site : le minuteur sonnera seulement si la page est ouverte.' }));
  else box.append(h('p', { class: 'hint', text: 'Les minuteurs du site sonnent tant que la page reste ouverte dans le navigateur.' }));
  return shell(box, { back: '#/cuisine' });
}

function cookingDialog(index) {
  const l = S.data.cookings, old = index >= 0 ? l[index] : null;
  dialog(old ? 'Modifier la cuisson' : 'Ajouter une cuisson', close => {
    const name = h('input', { type: 'text', value: old ? old.name : '', placeholder: 'ex. : Tagliatelles', maxlength: 80 });
    const min = h('input', { type: 'number', min: 1, max: 600, value: old ? old.min : '', placeholder: 'ex. : 8', inputmode: 'numeric' });
    const note = h('input', { type: 'text', value: old ? old.note : '', placeholder: 'ex. : feu coupé', maxlength: 200 });
    const stirs = h('input', { type: 'number', min: 0, max: 20, value: old && old.stirs ? old.stirs : '', placeholder: 'ex. : 3', inputmode: 'numeric' });
    const err = h('p', { class: 'err', role: 'alert' });
    return h('form', { onsubmit: e => {
      e.preventDefault();
      const n = name.value.trim(), m = Math.round(+min.value), st = Math.round(+stirs.value || 0);
      if (!n || !(m >= 1 && m <= 600)) { err.textContent = 'Donnez un nom et une durée entre 1 et 600 minutes.'; return; }
      if (st < 0 || st > 20) { err.textContent = 'Remuer : entre 0 et 20 fois.'; return; }
      const k = { name: n, min: m, note: note.value.trim(), stirs: st };
      const next = [...l]; if (old) next[index] = k; else next.push(k);
      close(); saveCookings(next);
    } }, field('Nom', name), field('Minutes', min), field('Remarque (facultatif)', note), field('Remuer combien de fois (facultatif)', stirs), err,
    h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'), h('button', { class: 'btn primary', type: 'submit' }, old ? 'Enregistrer' : 'Ajouter')));
  });
}

function refPage(title, build) {
  const box = h('div', {}, h('h1', { class: 'title', text: title }));
  const body = h('div', {}, h('p', { class: 'muted', text: 'Chargement…' }));
  box.append(body);
  ensureRef().then(ref => body.replaceChildren(build(ref))).catch(e => body.replaceChildren(h('p', { class: 'err', text: e.message })));
  return shell(box, { back: '#/cuisine' });
}

const viewTemps = () => refPage('Températures à cœur', ref => h('div', {},
  ref.temps.map(s => h('div', { class: 'card' }, h('h2', { style: 'font-size:18px;margin-bottom:6px', text: s.title }),
    h('table', { class: 'ref' }, h('tbody', {}, s.rows.map(([a, b]) => h('tr', {}, h('td', { text: a }), h('td', { text: temps(b) }))))))),
  h('p', { class: 'hint', style: 'margin-top:14px', text: ref.tempsNote })));

function viewSubs() {
  return refPage('Remplacements', ref => {
    const inp = h('input', { type: 'search', placeholder: 'Chercher : levure, beurre…', 'aria-label': 'Chercher un ingrédient' });
    const tb = h('tbody');
    const draw = () => tb.replaceChildren(...ref.subs.filter(([a, b]) => !inp.value || norm(a + ' ' + b).includes(norm(inp.value))).map(([a, b]) => h('tr', {}, h('td', {}, h('b', { text: a })), h('td', { text: b }))));
    inp.addEventListener('input', draw); draw();
    return h('div', {}, inp, h('div', { class: 'card', style: 'margin-top:12px' }, h('table', { class: 'ref wide' }, h('thead', {}, h('tr', {}, h('td', {}, h('span', { class: 'muted small', text: 'Il me manque' })), h('td', {}, h('span', { class: 'muted small', text: 'Je remplace par' })))), tb)));
  });
}

function viewTips() {
  return refPage('Astuces', ref => {
    const inp = h('input', { type: 'search', placeholder: 'Chercher : blancs, chocolat…', 'aria-label': 'Chercher une astuce' });
    const list = h('div', { style: 'margin-top:12px' });
    const draw = () => list.replaceChildren(...(ref.tips || []).filter(([a, b]) => !inp.value || norm(a + ' ' + b).includes(norm(inp.value))).map(([a, b]) => h('div', { class: 'card' }, h('h2', { style: 'font-size:17px;margin-bottom:4px', text: a }), h('p', { text: b }))));
    inp.addEventListener('input', draw); draw();
    return h('div', {}, inp, list);
  });
}

function viewSeason() {
  let month = new Date().getMonth();
  return refPage('De saison', ref => {
    const out = h('div');
    const draw = () => {
      const m = ref.season[month];
      out.replaceChildren(
        h('div', { class: 'chips', role: 'group', 'aria-label': 'Mois' }, ref.season.map((x, i) => h('button', { class: 'chip' + (i === month ? ' on' : ''), type: 'button', 'aria-pressed': String(i === month), onclick: () => { month = i; draw(); } }, x.month))),
        h('div', { class: 'card' }, h('h2', { style: 'font-size:18px;margin-bottom:6px', text: 'Légumes' }), h('p', { text: m.veg })),
        h('div', { class: 'card' }, h('h2', { style: 'font-size:18px;margin-bottom:6px', text: 'Fruits' }), h('p', { text: m.fruits })),
        h('p', { class: 'hint', text: 'Repères pour la Belgique.' }));
      setTimeout(() => { const on = out.querySelector('.chip.on'); if (on) on.parentElement.scrollLeft = on.offsetLeft - on.parentElement.clientWidth / 2 + on.offsetWidth / 2; }, 0);
    };
    draw();
    return out;
  });
}

function viewConvert() {
  return refPage('Convertisseur', ref => {
    const val = h('input', { type: 'text', inputmode: 'decimal', value: '1', 'aria-label': 'Valeur' });
    const unit = h('select', { 'aria-label': 'Unité' }, ref.units.map((u, i) => h('option', { value: i, text: u })));
    const kind = h('select', { 'aria-label': 'Ingrédient' }, ref.cupKinds.map((u, i) => h('option', { value: i, text: u })));
    const kindField = field('Ingrédient (pour les tasses)', kind);
    const out = h('div', { class: 'big-result', 'aria-live': 'polite' });
    let t = 0;
    const run = () => {
      kindField.hidden = unit.value !== '0';
      clearTimeout(t);
      t = setTimeout(async () => {
        const v = val.value.replace(',', '.');
        if (!v || isNaN(+v)) { out.textContent = ''; return; }
        try { const j = await api('GET', `/api/convertir?v=${encodeURIComponent(v)}&u=${unit.value}&k=${kind.value}`); out.textContent = '= ' + j.text; } catch (e) { out.textContent = ''; }
      }, 120);
    };
    [val, unit, kind].forEach(x => x.addEventListener('input', run));
    run();
    // moule
    const from = h('input', { type: 'number', min: 5, max: 80, inputmode: 'numeric', placeholder: 'ex. : 24' });
    const to = h('input', { type: 'number', min: 5, max: 80, inputmode: 'numeric', placeholder: 'ex. : 28' });
    const mres = h('div', { class: 'big-result', 'aria-live': 'polite' });
    const mold = () => { const a = +from.value, b = +to.value; mres.textContent = a >= 5 && b >= 5 && a <= 80 && b <= 80 ? '× ' + num(Math.round(b * b / (a * a) * 100) / 100) + ' pour toutes les quantités' : ''; };
    [from, to].forEach(x => x.addEventListener('input', mold));
    return h('div', {},
      h('div', { class: 'card' }, h('div', { class: 'field-row' }, field('Valeur', val), field('Unité', unit)), kindField, out),
      h('div', { class: 'section' }, h('h2', { text: 'Changer de moule' })),
      h('div', { class: 'card' }, h('p', { class: 'hint', style: 'margin-top:0', text: 'Diamètre (moule rond) ou côté (moule carré), en cm.' }),
        h('div', { class: 'field-row' }, field('Moule de la recette', from), field('Mon moule', to)), mres));
  });
}

// ---------- Menu de la semaine ----------

function viewWeek() {
  const d = S.data;
  const box = h('div', {}, h('h1', { class: 'title', text: 'Menu de la semaine' }));
  const compose = () => act(() => api('POST', '/api/semaine/composer', {}).then(j => { S.data.week = j.week; }));
  if (!d.dishes.length) {
    box.append(h('div', { class: 'empty' }, h('p', { text: 'Ajoutez d\'abord quelques plats habituels : le menu pioche dedans.' }), h('a', { class: 'btn primary', href: '#/plats' }, 'Ajouter mes plats')));
  } else if (!d.week.dishes.length) {
    box.append(h('div', { class: 'empty' }, h('p', { text: '7 plats tirés au sort parmi vos plats habituels, tous différents si possible.' }), h('button', { class: 'btn primary big', type: 'button', onclick: compose }, 'Composer le menu')));
  } else {
    box.append(h('p', { class: 'hint', text: 'Touchez un jour pour changer son plat ou voir la recette.' }));
    const today = new Date(); today.setHours(0, 0, 0, 0);
    for (const x of weekDays()) {
      const dish = d.dishes.find(y => y.name.toLowerCase() === x.name.toLowerCase());
      const rec = dish && dish.recipe ? recipe(dish.recipe) : null;
      box.append(h('button', { class: 'list-row', type: 'button', onclick: () => dayDialog(x, rec) },
        h('div', { style: 'width:92px;flex:none' }, h('div', { class: 't', style: x.date.getTime() === today.getTime() ? 'color:var(--acc)' : '', text: DAYS[x.date.getDay()] }), h('div', { class: 's', text: x.date.toLocaleDateString('fr-BE', { day: 'numeric', month: 'short' }) })),
        h('div', { class: 'grow' }, h('div', { class: 't', text: x.name }), h('div', { class: 's', text: rec ? timeTag(rec) || 'Recette liée' : 'Sans recette liée' })), icon('chev', 'chev')));
    }
    box.append(h('div', { class: 'btn-col', style: 'margin-top:16px' },
      h('button', { class: 'btn primary block', type: 'button', onclick: () => act(async () => {
        const j = await api('POST', '/api/semaine/courses'); S.data.list = j.list;
        toast(j.linked ? plural(j.added, 'ingrédient ajouté', 'ingrédients ajoutés') + ' (' + plural(j.linked, 'plat', 'plats') + ').' : 'Aucun plat du menu n\'est lié à une recette : rien à ajouter.');
      }) }, icon('cart'), 'Tout ajouter aux courses'),
      h('div', { class: 'btn-row' },
        h('button', { class: 'btn', type: 'button', onclick: () => confirmBox('Remplacer tout le menu par un nouveau tirage ?', 'Remplacer', compose, false) }, 'Nouveau menu'),
        h('button', { class: 'btn danger', type: 'button', onclick: () => confirmBox('Remettre le menu à zéro ?', 'Effacer', () => act(() => api('PUT', '/api/semaine', { start: 0, dishes: [] }).then(j => { S.data.week = j.week; }))) }, 'Remettre le menu à zéro'))));
  }
  return shell(box, { back: '#/cuisine' });
}

function dayDialog(x, rec) {
  const setDish = name => { const w = { ...S.data.week, dishes: [...S.data.week.dishes] }; w.dishes[x.i] = name; return act(() => api('PUT', '/api/semaine', w).then(j => { S.data.week = j.week; })); };
  choices(DAYS[x.date.getDay()] + ' : ' + x.name, [
    rec ? ['Voir la recette', () => go('#/recette/' + rec.id), true] : null,
    ['Tirer un autre plat', async () => { try { const j = await api('POST', '/api/plats/tirage', { exclude: S.data.week.dishes }); if (j.dish) setDish(j.dish.name); } catch (e) { toast(e.message); } }],
    ['Choisir le plat', () => dialog('Plat du jour', close => h('div', { class: 'btn-col' }, sortDishes([...S.data.dishes], 0).map(dd => h('button', { class: 'btn block', type: 'button', onclick: () => { close(); setDish(dd.name); } }, dd.name))))],
  ]);
}

// ---------- Plats habituels ----------

function sortDishes(l, mode) {
  const coll = new Intl.Collator('fr', { sensitivity: 'base' });
  return l.sort((a, b) => (mode === 1 ? b.last - a.last : mode === 2 ? a.last - b.last : 0) || coll.compare(a.name, b.name));
}
/** Le plat de cette recette est-il dans le tirage au sort ? (lié, ou même nom) */
function drawDish(r) { return S.data.dishes.find(x => x.recipe === r.id || norm(x.name).trim() === norm(r.name).trim()); }

/** Bouton de la fiche recette : ajouter au tirage au sort, ou l'en retirer. */
function drawButton(r) {
  const x = drawDish(r);
  return h('button', { class: 'btn block ghost', type: 'button', onclick: () => {
    if (x) confirmBox('Retirer « ' + x.name + ' » du tirage au sort ?', 'Retirer', () => saveDishes(S.data.dishes.filter(y => y !== x)).then(ok => ok && toast('Retiré du tirage au sort.')));
    else saveDishes([...S.data.dishes, { name: r.name, recipe: r.id, last: 0 }]).then(ok => ok && toast('Ajouté au tirage au sort.'));
  } }, x ? 'Retirer du tirage au sort' : 'Ajouter au tirage au sort');
}

/** Choisir une de mes recettes et l'ajouter au tirage au sort. */
function pickRecipeDish() {
  const free = S.data.recipes.filter(r => !drawDish(r));
  if (!free.length) { toast(S.data.recipes.length ? 'Toutes vos recettes sont déjà dans la liste.' : 'Aucune recette pour l\'instant.'); return; }
  dialog('Ajouter une de mes recettes', close => {
    const inp = h('input', { type: 'search', placeholder: 'Chercher', 'aria-label': 'Chercher une recette' });
    const list = h('div', { class: 'btn-col', style: 'margin-top:10px;max-height:50vh;overflow:auto' });
    const draw = () => list.replaceChildren(...sortedRecipes(free.filter(r => matches(r, inp.value))).slice(0, 80).map(r => h('button', { class: 'btn block', type: 'button', onclick: () => { close(); saveDishes([...S.data.dishes, { name: r.name, recipe: r.id, last: 0 }]); } }, r.name)));
    inp.addEventListener('input', draw); draw();
    return h('div', {}, inp, list);
  });
}

function saveDishes(l) { return act(async () => { const j = await api('PUT', '/api/plats', l); S.data.dishes = j.dishes; return true; }); }

function viewDishes() {
  const d = S.data;
  const mode = settings().dishSort || 0;
  const box = h('div', {}, h('h1', { class: 'title', text: 'Mes plats habituels' }),
    h('p', { class: 'hint', text: 'Le tirage au sort de l\'accueil et le menu de la semaine piochent dans cette liste. Un plat choisi n\'est pas re-proposé pendant 5 jours.' }));
  const addInp = h('input', { type: 'text', placeholder: 'Ex. : Spaghetti bolo', maxlength: 120, 'aria-label': 'Nouveau plat' });
  const add = () => {
    const n = addInp.value.trim(); if (!n) return;
    if (d.dishes.some(x => x.name.toLowerCase() === n.toLowerCase())) { toast('« ' + n + ' » est déjà dans la liste.'); return; }
    const same = d.recipes.find(r => norm(r.name).trim() === norm(n));
    saveDishes([...d.dishes, { name: n, recipe: same ? same.id : 0, last: 0 }]);
  };
  addInp.addEventListener('keydown', e => { if (e.key === 'Enter') add(); });
  box.append(h('div', { class: 'add-line' }, addInp, h('button', { class: 'btn primary', type: 'button', onclick: add }, 'Ajouter')));
  box.append(h('button', { class: 'btn block', type: 'button', style: 'margin-bottom:10px', onclick: pickRecipeDish }, 'Ajouter une de mes recettes'));
  const missing = d.recipes.filter(r => category(r.group) === 'Plats' && !d.dishes.some(x => x.recipe === r.id || x.name.toLowerCase() === r.name.toLowerCase()));
  if (missing.length) box.append(h('button', { class: 'btn block', type: 'button', style: 'margin-bottom:10px', onclick: () => saveDishes([...d.dishes, ...missing.map(r => ({ name: r.name, recipe: r.id, last: 0 }))]) }, 'Ajouter mes recettes de plats (' + missing.length + ')'));
  if (d.dishes.length) {
    box.append(h('div', { class: 'seg', role: 'group', 'aria-label': 'Tri', style: 'margin:6px 0 12px' }, ['A → Z', 'Choisis récemment', 'Pas faits depuis longtemps'].map((l, i) =>
      h('button', { class: mode === i ? 'on' : '', type: 'button', 'aria-pressed': String(mode === i), onclick: () => act(() => saveSettings({ dishSort: i })) }, l))));
    for (const x of sortDishes([...d.dishes], mode)) {
      const rec = x.recipe ? recipe(x.recipe) : null;
      const sub = (rec ? 'Recette : ' + rec.name : 'Sans recette liée') + (x.last ? ' · choisi le ' + new Date(x.last).toLocaleDateString('fr-BE', { day: 'numeric', month: 'short' }) : '');
      box.append(h('button', { class: 'list-row', type: 'button', onclick: () => dishMenu(x, rec) },
        h('div', { class: 'grow' }, h('div', { class: 't', text: x.name }), h('div', { class: 's', text: sub })), icon('chev', 'chev')));
    }
  } else box.append(h('div', { class: 'empty', text: 'Aucun plat pour l\'instant.' }));
  return shell(box, { back: '#/' });
}

function dishMenu(x, rec) {
  const others = S.data.dishes.filter(y => y !== x);
  const replace = nx => saveDishes(S.data.dishes.map(y => y.name === x.name ? nx : y));
  choices(x.name, [
    rec ? ['Voir la recette', () => go('#/recette/' + rec.id), true] : null,
    [rec ? 'Changer la recette liée' : 'Lier à une recette', () => {
      if (!S.data.recipes.length) { toast('Aucune recette pour l\'instant.'); return; }
      dialog('Recette pour « ' + x.name + ' »', close => {
        const inp = h('input', { type: 'search', placeholder: 'Chercher', 'aria-label': 'Chercher une recette' });
        const list = h('div', { class: 'btn-col', style: 'margin-top:10px;max-height:50vh;overflow:auto' });
        const draw = () => list.replaceChildren(...sortedRecipes(S.data.recipes.filter(r => matches(r, inp.value))).slice(0, 80).map(r => h('button', { class: 'btn block', type: 'button', onclick: () => { close(); replace({ ...x, recipe: r.id }); } }, r.name)));
        inp.addEventListener('input', draw); draw();
        return h('div', {}, inp, list);
      });
    }],
    rec ? ['Retirer le lien', () => replace({ ...x, recipe: 0 })] : null,
    ['Renommer', () => dialog('Renommer', close => {
      const inp = h('input', { type: 'text', value: x.name, maxlength: 120 });
      return h('form', { onsubmit: e => { e.preventDefault(); const n = inp.value.trim(); if (!n) return; if (others.some(y => y.name.toLowerCase() === n.toLowerCase())) { toast('Ce nom existe déjà.'); return; } close(); replace({ ...x, name: n }); } },
        field('Nom du plat', inp), h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'), h('button', { class: 'btn primary', type: 'submit' }, 'Enregistrer')));
    })],
    ['Retirer de la liste', () => confirmBox('Retirer « ' + x.name + ' » ?', 'Retirer', () => saveDishes(others))],
  ]);
}

// ---------- Réglages ----------

const SECTIONS = [['compte', 'Compte', 'logout'], ['mesures', 'Mesures', 'scale'], ['magasin', 'Magasin', 'store'], ['options', 'Options', 'list'], ['apparence', 'Apparence', 'palette'], ['sauvegarde', 'Sauvegarde', 'save'], ['apropos', 'À propos', 'info']];

function toggleRow(title, sub, checked, onchange) {
  const cb = h('input', { type: 'checkbox', checked, onchange: () => onchange(cb.checked), 'aria-label': title });
  return h('label', { class: 'toggle' }, h('div', { class: 'grow' }, h('b', { text: title }), sub ? h('span', { text: sub }) : null), h('span', { class: 'switch' }, cb, h('i')));
}

function viewSettings(sec) {
  const allowed = canEdit() ? SECTIONS : SECTIONS.filter(x => ['compte', 'sauvegarde', 'apropos'].includes(x[0]));
  sec = allowed.some(s => s[0] === sec) ? sec : allowed === SECTIONS ? 'options' : 'compte';
  const st = settings();
  const nav = h('nav', { 'aria-label': 'Rubriques' }, allowed.map(([k, l, ic]) => h('button', { class: k === sec ? 'on' : '', type: 'button', 'aria-current': k === sec ? 'page' : null, onclick: () => location.replace('#/reglages/' + k) }, icon(ic), l)));
  const body = h('div', { class: 'card' });
  const save = patch => act(() => saveSettings(patch));
  if (sec === 'compte') {
    body.append(...accountSection().filter(Boolean));
  } else if (sec === 'mesures') {
    body.append(h('h2', { style: 'font-size:20px;margin-bottom:8px', text: 'Mesures' }),
      h('div', { class: 'seg', role: 'group', 'aria-label': 'Système de mesure' },
        h('button', { class: st.us ? '' : 'on', type: 'button', 'aria-pressed': String(!st.us), onclick: () => save({ us: false }) }, 'Métrique (g, ml, °C)'),
        h('button', { class: st.us ? 'on' : '', type: 'button', 'aria-pressed': String(!!st.us), onclick: () => save({ us: true }) }, 'Américain (oz, tasses, °F)')),
      h('p', { class: 'hint', text: 'Les recettes restent enregistrées en métrique ; seul l\'affichage change.' }));
  } else if (sec === 'magasin') {
    const shop = h('input', { type: 'text', value: st.shop || '', placeholder: 'Ex. : Colruyt', maxlength: 80 });
    body.append(h('h2', { style: 'font-size:20px;margin-bottom:8px', text: 'Magasin' }),
      h('form', { onsubmit: e => { e.preventDefault(); save({ shop: shop.value.trim() }).then(() => toast('Magasin enregistré.')); } },
        field('Magasin habituel', shop), h('p', { class: 'hint', text: 'Le bouton des Courses cherche ce magasin dans Google Maps (sinon « supermarché »).' }),
        h('button', { class: 'btn primary', type: 'submit' }, 'Enregistrer')));
  } else if (sec === 'options') {
    const o = st.opts;
    const set = k => v => save({ opts: { [k]: v } });
    body.append(h('h2', { style: 'font-size:20px;margin-bottom:4px', text: 'Options' }), h('p', { class: 'hint', text: 'Communes à tous vos appareils connectés au site.' }),
      toggleRow('Effet de page qui tourne', 'En mode cuisine, quand on change d\'étape', o.page, set('page')),
      toggleRow('Commande à la voix', 'En mode cuisine : « suivant », « précédent », « répète », « minuteur » (Chrome, Edge)', o.voice, set('voice')),
      toggleRow('Lire les étapes à voix haute', 'En mode cuisine', o.read, set('read')),
      toggleRow('Courses rangées par rayon', 'Fruits et légumes, crèmerie, épicerie…', o.aisles, set('aisles')),
      toggleRow('Journal de cuisine', '« J\'ai fait cette recette » et « À refaire »', o.journal, set('journal')),
      toggleRow('Idées de repas', 'Menu de la semaine et « Avec ce que j\'ai » sur l\'accueil', o.ideas, set('ideas')));
  } else if (sec === 'apparence') {
    body.append(...appearance());
  } else if (sec === 'sauvegarde') {
    const file = h('input', { type: 'file', accept: '.zip,application/zip', 'aria-label': 'Fichier de sauvegarde' });
    const res = h('p', { class: 'hint', role: 'status' });
    body.append(h('h2', { style: 'font-size:20px;margin-bottom:8px', text: 'Sauvegarde' }),
      h('p', { class: 'muted', text: 'Même format que l\'appli (Paramètres > Sauvegarde) : recettes avec photos, plats habituels, cuissons et journal.' }),
      h('div', { class: 'section' }, h('h2', { text: 'Télécharger' })),
      h('a', { class: 'btn primary', href: '/api/sauvegarde', download: '' }, icon('save'), 'Télécharger la sauvegarde (.zip)'),
      h('p', { class: 'hint', text: 'Pour mettre les recettes du site dans l\'appli : envoyez ce fichier sur le téléphone, puis Paramètres > Sauvegarde > Restaurer.' }),
      ...(canEdit() ? [
      h('div', { class: 'section' }, h('h2', { text: 'Restaurer' })),
      h('p', { class: 'hint', text: 'Les recettes absentes du site sont ajoutées ; celles déjà présentes sont gardées telles quelles.' }),
      file, res,
      h('button', { class: 'btn', type: 'button', style: 'margin-top:10px', onclick: async () => {
        const f = file.files[0]; if (!f) { res.textContent = 'Choisissez d\'abord un fichier .zip.'; return; }
        res.textContent = 'Restauration…';
        try {
          const j = await api('POST', '/api/sauvegarde', f, true);
          S.data = await api('GET', '/api/tout');
          res.textContent = plural(j.added, 'recette ajoutée', 'recettes ajoutées') + ', ' + plural(j.kept, 'déjà présente', 'déjà présentes') + '.';
        } catch (e) { res.textContent = e.message; }
      } }, 'Restaurer ce fichier')] : []));
  } else {
    body.append(h('h2', { style: 'font-size:20px;margin-bottom:8px', text: 'À propos' }),
      h('p', {}, 'Aux Fourneaux, le site. Les mêmes recettes, courses, idées et outils que l\'appli, depuis n\'importe quel navigateur relié par Tailscale.'),
      h('table', { class: 'ref', style: 'margin-top:10px' }, h('tbody', {},
        h('tr', {}, h('td', { text: 'Site, construction n°' }), h('td', { text: V.loaded })),
        V.appli ? h('tr', {}, h('td', { text: 'Version de l\'appli' }), h('td', { text: V.appli })) : null,
        majText() ? h('tr', {}, h('td', { text: 'Mise à jour' }), h('td', { text: majText() })) : null,
        h('tr', {}, h('td', { text: 'Recettes' }), h('td', { text: String(S.data.recipes.length) })),
        h('tr', {}, h('td', { text: 'Plats habituels' }), h('td', { text: String(S.data.dishes.length) })))),
      h('p', { class: 'hint', text: 'Pas d\'équivalent web pour le mode mains libres (capteur de proximité du téléphone) et le widget de l\'écran d\'accueil.' }),
      h('button', { class: 'btn', type: 'button', onclick: () => location.reload() }, 'Recharger le site'));
  }
  setTimeout(() => { const on = nav.querySelector('.on'); if (on && nav.scrollWidth > nav.clientWidth) nav.scrollLeft = on.offsetLeft - 16; }, 0);
  return shell(h('div', {}, h('h1', { class: 'title', text: 'Réglages' }), h('div', { class: 'settings' }, nav, body)), { label: 'Réglages', back: '#/' });
}

// Couleurs en cours de réglage : appliquées en direct à tout le site tant qu'on reste sur la page Apparence.
const P = { draft: null, editing: null };
const samePalette = (a, b) => !!a && !!b && COLOR_ROLES.every(([k]) => (a[k] || '').toUpperCase() === (b[k] || '').toUpperCase());

function appearance() {
  const st = settings();
  if (!P.draft) P.draft = { ...(st.theme === 'perso' && st.colors ? st.colors : currentPalette()) };
  const draft = P.draft;
  const saved = st.palettes || [];
  const changed = !samePalette(draft, currentPalette());
  const out = [h('h2', { style: 'font-size:20px;margin-bottom:8px', text: 'Apparence' })];
  out.push(h('div', { class: 'seg', role: 'group', 'aria-label': 'Thème' }, [['auto', 'Comme l\'appareil'], ['clair', 'Clair'], ['sombre', 'Sombre'], ['perso', 'Mes couleurs']].map(([k, l]) =>
    h('button', { class: st.theme === k ? 'on' : '', type: 'button', 'aria-pressed': String(st.theme === k), onclick: () => { P.draft = null; P.editing = null; act(() => saveSettings(k === 'perso' ? { theme: k, colors: st.colors || draft } : { theme: k })); } }, l))));

  const status = h('p', { class: 'hint', role: 'status' });
  const drawStatus = () => {
    const live = !samePalette(draft, currentPalette());
    status.textContent = live ? 'Aperçu en direct sur tout le site. « Appliquer » pour garder ces couleurs, sinon elles disparaissent en quittant la page.'
      : P.editing ? 'Vous modifiez « ' + P.editing + ' ».' : 'Bougez une couleur : tout le site change en direct.';
  };
  const live = () => { applyPalette(draft); drawStatus(); };
  const rows = COLOR_ROLES.map(([k, l]) => {
    const pick = h('input', { type: 'color', value: draft[k].slice(0, 7), 'aria-label': l });
    const hex = h('input', { type: 'text', value: draft[k], maxlength: 9, 'aria-label': l + ' (code #)', spellcheck: 'false' });
    pick.addEventListener('input', () => { draft[k] = pick.value.toUpperCase() + (draft[k].length === 9 ? draft[k].slice(7) : ''); hex.value = draft[k]; live(); });
    hex.addEventListener('input', () => { if (/^#[0-9a-f]{6}([0-9a-f]{2})?$/i.test(hex.value)) { draft[k] = hex.value.toUpperCase(); pick.value = draft[k].slice(0, 7); live(); } });
    return h('div', { class: 'color-row' }, pick, h('div', { class: 'grow', text: l }), hex);
  });
  const setDraft = (colors, editing) => { P.draft = { ...colors }; P.editing = editing; render(); applyPalette(P.draft); };
  applyPalette(draft);
  drawStatus();

  const saveAs = () => dialog('Enregistrer ces couleurs', close => {
    const name = h('input', { type: 'text', maxlength: 40, placeholder: 'Ex. : Cuisine du dimanche', value: '' });
    const err = h('p', { class: 'err', role: 'alert' });
    return h('form', { onsubmit: e => {
      e.preventDefault(); const n = name.value.trim(); if (!n) { err.textContent = 'Donnez un nom.'; return; }
      const exists = saved.some(p => p.name.toLowerCase() === n.toLowerCase());
      if (!exists && saved.length >= 30) { err.textContent = '30 configurations au plus : supprimez-en une.'; return; }
      close();
      act(() => saveSettings({ palettes: [...saved.filter(p => p.name.toLowerCase() !== n.toLowerCase()), { name: n, colors: { ...draft } }] }), () => { P.editing = n; toast(exists ? '« ' + n + ' » remplacée.' : '« ' + n + ' » enregistrée.'); });
    } }, field('Nom de la configuration', name), err,
    h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'), h('button', { class: 'btn primary', type: 'submit' }, 'Enregistrer')));
  });
  const update = () => act(() => saveSettings({ palettes: saved.map(p => p.name === P.editing ? { name: p.name, colors: { ...draft } } : p) }), () => toast('« ' + P.editing + ' » mise à jour.'));

  out.push(h('div', { class: 'section' }, h('h2', { text: 'Mes couleurs' })), status, h('div', {}, rows),
    h('div', { class: 'btn-col', style: 'margin-top:12px' },
      h('button', { class: 'btn primary block', type: 'button', onclick: () => act(() => saveSettings({ theme: 'perso', colors: { ...draft } }), () => toast('Couleurs appliquées.')) }, 'Appliquer'),
      P.editing && saved.some(p => p.name === P.editing)
        ? h('div', { class: 'btn-row' }, h('button', { class: 'btn', type: 'button', onclick: update }, 'Mettre à jour « ' + P.editing + ' »'), h('button', { class: 'btn', type: 'button', onclick: saveAs }, 'Enregistrer sous…'))
        : h('button', { class: 'btn block', type: 'button', onclick: saveAs }, 'Enregistrer comme nouvelle configuration'),
      h('div', { class: 'btn-row' },
        h('button', { class: 'btn ghost', type: 'button', disabled: !changed, onclick: () => setDraft(currentPalette(), P.editing) }, 'Annuler les changements'),
        h('button', { class: 'btn ghost', type: 'button', onclick: () => setDraft(PALETTES.clair, null) }, 'Couleurs de base'),
        h('button', { class: 'btn ghost', type: 'button', onclick: () => setDraft(PALETTES.sombre, null) }, 'Base sombre'))));

  out.push(h('div', { class: 'section' }, h('h2', { text: 'Mes configurations' + (saved.length ? ' (' + saved.length + ')' : '') })));
  if (!saved.length) out.push(h('p', { class: 'hint', text: 'Aucune pour l\'instant. Réglez des couleurs puis « Enregistrer comme nouvelle configuration » : vous pouvez en garder plusieurs et passer de l\'une à l\'autre.' }));
  for (const p of saved) {
    const used = st.theme === 'perso' && samePalette(p.colors, st.colors);
    out.push(h('div', { class: 'list-row', style: 'cursor:default;flex-wrap:wrap' + (P.editing === p.name ? ';outline:2px solid var(--acc)' : '') },
      h('span', { class: 'swatches' }, ['bg', 'card', 'acc', 'accLight', 'txt'].map(k => h('i', { style: 'background:' + p.colors[k] }))),
      h('div', { class: 'grow' }, h('div', { class: 't', text: p.name }), used ? h('div', { class: 's', text: 'Utilisée en ce moment' }) : null),
      h('div', { class: 'row' },
        h('button', { class: 'btn' + (used ? '' : ' primary'), type: 'button', disabled: used, onclick: () => { P.draft = null; P.editing = p.name; act(() => saveSettings({ theme: 'perso', colors: p.colors }), () => toast('« ' + p.name + ' » appliquée.')); } }, used ? 'Utilisée' : 'Utiliser'),
        iconBtn('edit', 'Modifier ' + p.name, () => setDraft(p.colors, p.name)),
        iconBtn('close', 'Supprimer ' + p.name, () => confirmBox('Supprimer « ' + p.name + ' » ?', 'Supprimer', () => act(() => saveSettings({ palettes: saved.filter(x => x !== p) }), () => { if (P.editing === p.name) P.editing = null; }))))));
  }
  return out;
}

// ---------- Connexion ----------

function loginCard(...kids) {
  return h('div', { class: 'login' }, h('div', { class: 'card' }, h('img', { src: 'icone-192.png', alt: '' }), h('h1', { text: 'Aux Fourneaux' }), ...kids));
}

function showLogin(withCode) {
  const inv = (location.hash.match(/invitation=([0-9a-f]{48})/) || [])[1];
  if (inv) return showInvitation(inv);
  const err = h('p', { class: 'err', role: 'alert' });
  const btn = h('button', { class: 'btn primary big block', type: 'submit', style: 'margin-top:12px' }, 'Entrer');
  const name = h('input', { type: 'text', autocomplete: 'username', placeholder: 'Nom', 'aria-label': 'Nom', autocapitalize: 'words' });
  const pw = h('input', { type: 'password', autocomplete: 'current-password', placeholder: 'Mot de passe', 'aria-label': 'Mot de passe', style: 'margin-top:8px' });
  const code = h('input', { type: 'password', autocomplete: 'current-password', placeholder: 'Code d\'accès', 'aria-label': 'Code d\'accès' });
  const form = h('form', { onsubmit: async e => {
    e.preventDefault(); err.textContent = ''; btn.disabled = true;
    try { await api('POST', '/api/connexion', withCode ? { code: code.value } : { nom: name.value, mdp: pw.value }); await start(); }
    catch (ex) { err.textContent = ex.message; btn.disabled = false; }
  } }, h('p', { class: 'muted', text: 'Vos recettes, vos courses, vos idées de repas.' }),
  withCode ? code : h('div', {}, name, pw), err, btn,
  h('button', { class: 'btn ghost block', type: 'button', style: 'margin-top:6px', onclick: () => showLogin(!withCode) }, withCode ? 'Entrer avec mon nom' : 'Entrer avec le code d\'accès'));
  $('#app').replaceChildren(loginCard(form));
  renderBadge();
  setTimeout(() => (withCode ? code : name).focus(), 30);
}

async function showInvitation(token) {
  let info;
  try { info = await (await fetch('/api/invitation?jeton=' + token)).json(); } catch (e) { info = { erreur: 'Serveur injoignable.' }; }
  if (!info.valide) {
    $('#app').replaceChildren(loginCard(h('p', { class: 'err', text: info.erreur || 'Invitation inconnue, déjà utilisée ou expirée.' }),
      h('button', { class: 'btn block', type: 'button', onclick: () => { history.replaceState(null, '', '#/'); showLogin(); } }, 'Aller à la connexion')));
    return;
  }
  const name = h('input', { type: 'text', autocomplete: 'username', maxlength: 40, 'aria-label': 'Votre nom' });
  const pw = h('input', { type: 'password', autocomplete: 'new-password', 'aria-label': 'Mot de passe' });
  const pw2 = h('input', { type: 'password', autocomplete: 'new-password', 'aria-label': 'Mot de passe, encore' });
  const err = h('p', { class: 'err', role: 'alert' });
  const btn = h('button', { class: 'btn primary big block', type: 'submit', style: 'margin-top:8px' }, 'Créer mon compte');
  $('#app').replaceChildren(loginCard(h('form', { style: 'text-align:left', onsubmit: async e => {
    e.preventDefault(); err.textContent = '';
    if (pw.value !== pw2.value) { err.textContent = 'Les deux mots de passe ne sont pas les mêmes.'; return; }
    btn.disabled = true;
    try { await api('POST', '/api/inscription', { jeton: token, nom: name.value, mdp: pw.value }); history.replaceState(null, '', '#/'); await start(); toast('Bienvenue !'); }
    catch (ex) { err.textContent = ex.message; btn.disabled = false; }
  } }, h('p', { class: 'muted', style: 'text-align:center', text: 'Vous êtes invité sur Aux Fourneaux (' + (ROLES[info.role] || '').toLowerCase() + ').' }),
  field('Votre nom', name), field('Mot de passe (8 caractères au moins)', pw), field('Mot de passe, encore', pw2), err, btn)));
  setTimeout(() => name.focus(), 30);
}

/** Boutons « Ajouter / Changer la photo » et « Retirer » de la photo de profil. */
function photoButtons(me) {
  const file = h('input', { type: 'file', accept: 'image/jpeg,image/png,image/webp,image/gif', hidden: true, onchange: async () => {
    const f = file.files[0]; if (!f) return;
    if (f.size > 8 * 1024 * 1024) { toast('Photo trop grosse (8 Mo au plus).'); return; }
    act(async () => { S.me = await api('PUT', '/api/moi/photo', f, true); S.photoV = Date.now(); });
  } });
  return h('div', { class: 'row', style: 'margin-bottom:14px' }, h('button', { class: 'btn', type: 'button', onclick: () => file.click() }, me.photo ? 'Changer la photo' : 'Ajouter une photo'),
    me.photo ? h('button', { class: 'btn ghost', type: 'button', onclick: () => act(async () => { S.me = await api('DELETE', '/api/moi/photo'); S.photoV = Date.now(); }) }, 'Retirer') : null, file);
}

function accountSection() {
  const me = S.me;
  const out = [h('h2', { style: 'font-size:20px;margin-bottom:12px', text: 'Compte' })];
  const logout = h('button', { class: 'btn block', type: 'button', onclick: async () => { try { await api('POST', '/api/deconnexion', {}); } catch (e) { /* rien */ } S.data = null; S.me = null; showLogin(); } }, icon('logout'), 'Se déconnecter');
  if (!me.account) {
    // entré par le code d'accès
    out.push(h('div', { class: 'row', style: 'margin-bottom:10px' }, avatar(72, true), h('div', {}, h('b', { style: 'font-size:19px', text: 'Propriétaire' }), h('div', { class: 'muted small', text: 'Entré avec le code d\'accès' }))),
      photoButtons(me), shareToggle());
    if (!me.ownerAccountExists) {
      const n = h('input', { type: 'text', maxlength: 40, autocomplete: 'username' });
      const p1 = h('input', { type: 'password', autocomplete: 'new-password' });
      const err = h('p', { class: 'err', role: 'alert' });
      out.push(h('p', { class: 'muted', text: 'Créez votre compte de propriétaire : vous entrerez ensuite avec votre nom et votre mot de passe, et vous pourrez inviter vos proches.' }),
        h('form', { onsubmit: async e => { e.preventDefault(); err.textContent = '';
          try { await api('POST', '/api/moi/creer', { nom: n.value, mdp: p1.value }); S.me = await api('GET', '/api/moi'); toast('Compte créé.'); render(); } catch (ex) { err.textContent = ex.message; } } },
        field('Nom', n), field('Mot de passe (8 caractères au moins)', p1), err, h('button', { class: 'btn primary', type: 'submit' }, 'Créer mon compte')));
    } else out.push(h('p', { class: 'hint', text: 'Pour gérer votre profil, déconnectez-vous puis entrez avec votre nom et votre mot de passe.' }));
    out.push(h('div', { style: 'margin-top:14px' }, logout));
  } else {
    out.push(h('div', { class: 'row', style: 'margin-bottom:10px' }, avatar(72, true),
      h('div', { class: 'grow' }, h('b', { style: 'font-size:19px', text: me.name }), h('div', { class: 'muted small', text: ROLES[me.role] }))),
      photoButtons(me), shareToggle());
    const n = h('input', { type: 'text', value: me.name, maxlength: 40 });
    out.push(h('form', { onsubmit: e => { e.preventDefault(); act(async () => { S.me = await api('PUT', '/api/moi', { nom: n.value }); }, () => toast('Nom enregistré.')); } },
      field('Nom', n), h('button', { class: 'btn', type: 'submit' }, 'Enregistrer le nom')));
    const cur = h('input', { type: 'password', autocomplete: 'current-password' });
    const np = h('input', { type: 'password', autocomplete: 'new-password' });
    const perr = h('p', { class: 'err', role: 'alert' });
    out.push(h('div', { class: 'section' }, h('h2', { text: 'Mot de passe' })),
      h('form', { onsubmit: async e => { e.preventDefault(); perr.textContent = '';
        try { S.me = await api('PUT', '/api/moi', { actuel: cur.value, mdp: np.value }); cur.value = np.value = ''; toast('Mot de passe changé. Vos autres appareils devront se reconnecter.'); } catch (ex) { perr.textContent = ex.message; } } },
      field('Mot de passe actuel', cur), field('Nouveau mot de passe (8 caractères au moins)', np), perr, h('button', { class: 'btn', type: 'submit' }, 'Changer le mot de passe')),
      h('div', { class: 'btn-col', style: 'margin-top:18px' }, logout,
        h('button', { class: 'btn danger block', type: 'button', onclick: () => dialog('Supprimer mon compte', close => {
          const p = h('input', { type: 'password', autocomplete: 'current-password' });
          const e2 = h('p', { class: 'err', role: 'alert' });
          return h('form', { onsubmit: async e => { e.preventDefault();
            try { await api('DELETE', '/api/moi', { mdp: p.value }); close(); S.data = null; S.me = null; showLogin(); toast('Compte supprimé.'); } catch (ex) { e2.textContent = ex.message; } } },
          h('p', { class: 'muted', text: me.role === 'proprietaire' ? 'Votre compte et votre photo sont effacés. Vos recettes restent dans la cuisine principale (code d\'accès et appli).' : 'Votre compte, votre photo et toutes vos recettes sont effacés.' }), field('Votre mot de passe', p), e2,
          h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, 'Annuler'), h('button', { class: 'btn primary danger-fill', type: 'submit' }, 'Supprimer')));
        }) }, 'Supprimer mon compte')));
  }
  if (isOwner()) out.push(...accountsAdmin());
  out.push(h('div', { class: 'section' }, h('h2', { text: 'Appli Android' })),
    h('p', { class: 'hint', text: 'Dans l\'appli : Paramètres > Compte, avec l\'adresse Tailscale de ce site (100.x.y.z:18455 ou nom.ts.net:18455) et votre nom, ou le code d\'accès. Recettes, courses et le reste se mettent à jour tout seuls des deux côtés.' }),
    V.appli ? h('a', { class: 'btn', href: '/telecharger/Aux-Fourneaux.apk', download: '' }, 'Télécharger l\'appli ' + V.appli) : null);
  return out;
}

function accountsAdmin() {
  const box = h('div', {}, h('p', { class: 'muted small', text: 'Chargement…' }));
  const draw = async () => {
    try {
      const [c, i] = await Promise.all([api('GET', '/api/comptes'), api('GET', '/api/invitations')]);
      fill(box,
        c.comptes.length ? c.comptes.map(a => h('div', { class: 'list-row', style: 'cursor:default;flex-wrap:wrap;align-items:center' },
          a.photo ? h('img', { src: '/api/photo-compte/' + a.id + '?v=' + (S.photoV || 0), alt: '', style: 'width:40px;height:40px;border-radius:50%;object-fit:cover' })
            : h('span', { style: 'width:40px;height:40px;border-radius:50%;background:var(--acc-light);color:var(--acc);display:grid;place-items:center;font-weight:800', text: a.name[0].toUpperCase() }),
          h('div', { class: 'grow' }, h('div', { class: 't', text: a.name + (a.moi ? ' (vous)' : '') }), h('div', { class: 's', text: 'Depuis le ' + fmtDate(a.created) })),
          a.moi ? null : iconBtn('close', 'Retirer ' + a.name, () => confirmBox('Retirer le compte de ' + a.name + ' ? Ses recettes, ses courses et sa photo seront effacées.', 'Retirer', async () => { try { await api('DELETE', '/api/comptes/' + a.id); draw(); } catch (e) { toast(e.message); } })),
          (() => { const sel = h('select', { 'aria-label': 'Rôle de ' + a.name, style: 'flex-basis:100%;min-height:44px' }, Object.entries(ROLES).map(([k, l]) => h('option', { value: k, text: l })));
            sel.value = a.role;
            sel.addEventListener('change', async () => { try { await api('PUT', '/api/comptes/' + a.id, { role: sel.value }); toast('Rôle de ' + a.name + ' changé.'); if (a.moi) S.me = await api('GET', '/api/moi'); draw(); } catch (e) { toast(e.message); draw(); } });
            return sel; })())) : h('p', { class: 'hint', text: 'Aucun compte pour l\'instant.' }),
        i.invitations.length ? h('div', { class: 'section' }, h('h2', { style: 'font-size:16px', text: 'Invitations en attente' })) : null,
        i.invitations.map(x => h('div', { class: 'list-row', style: 'cursor:default' }, h('div', { class: 'grow' }, h('div', { class: 't', text: ROLES[x.role] }), h('div', { class: 's', text: 'Valable jusqu\'au ' + fmtDate(x.expires) })),
          iconBtn('close', 'Annuler cette invitation', async () => { await api('DELETE', '/api/invitations/' + x.id).catch(() => {}); draw(); }))));
    } catch (e) { fill(box, h('p', { class: 'err', text: e.message })); }
  };
  draw();
  const invite = role => act(async () => {
    const j = await api('POST', '/api/invitations', { role });
    const link = location.origin + '/#invitation=' + j.jeton;
    draw();
    const linkField = h('input', { type: 'text', value: link, readonly: true, onfocus: e => e.target.select(), 'aria-label': 'Lien' });
    dialog('Lien d\'invitation', close => h('div', {},
      h('p', { class: 'muted', text: 'À envoyer à la personne (valable 7 jours, une seule fois). Elle doit être sur votre Tailscale pour ouvrir le site.' }),
      linkField,
      h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: async () => toast(await copyText(link, linkField) ? 'Lien copié.' : 'Copie impossible : appuyez longuement sur le lien pour le copier.') }, 'Copier'),
        h('a', { class: 'btn', href: 'https://wa.me/?text=' + encodeURIComponent('Rejoins-moi sur Aux Fourneaux : ' + link), target: '_blank', rel: 'noopener noreferrer' }, 'WhatsApp'),
        h('button', { class: 'btn primary', type: 'button', onclick: () => { close(); share('Aux Fourneaux', 'Rejoins-moi sur Aux Fourneaux : ' + link); } }, 'Partager'))));
  });
  return [h('div', { class: 'section' }, h('h2', { text: 'Comptes de la maison' })), box,
    h('div', { class: 'btn-col', style: 'margin-top:10px' },
      h('button', { class: 'btn primary block', type: 'button', onclick: () => invite('membre') }, 'Inviter : avec sa propre cuisine'),
      h('button', { class: 'btn block', type: 'button', onclick: () => invite('lecture') }, 'Inviter : regarde seulement')),
    h('div', { class: 'section' }, h('h2', { text: 'Sessions' })),
    h('p', { class: 'hint', text: 'Déconnecte tous les autres navigateurs et téléphones connectés (sauf celui-ci). L\'appli reliée par le code d\'accès n\'est pas concernée : pour elle, changez le code sur le Zima.' }),
    h('button', { class: 'btn block', type: 'button', onclick: () => confirmBox('Déconnecter tous les autres appareils ?', 'Déconnecter', () => act(async () => {
      const j = await api('POST', '/api/sessions/fermer', {});
      toast(j.fermees ? plural(j.fermees, 'session fermée', 'sessions fermées') + '.' : 'Aucune autre session ouverte.');
    })) }, 'Déconnecter les autres appareils')];
}

// ---------- Affichage ----------

let lastHash = null;
function render() {
  if (!S.data) return;
  const { parts, q } = route();
  if (P.draft && !(parts[0] === 'reglages' && parts[1] === 'apparence')) { P.draft = null; P.editing = null; applyTheme(); }
  let v;
  switch (parts[0]) {
    case 'recettes': v = viewRecipes(); break;
    case 'recette': v = viewRecipe(parts[1]); break;
    case 'partage': v = parts[2] ? viewSharedRecipe(parts[1], parts[2]) : viewShared(parts[1]); break;
    case 'modifier': v = viewEdit(parts[1] || 'nouvelle'); break;
    case 'courses': v = viewList(); break;
    case 'cuisine':
      v = ({ cuissons: viewCookings, temperatures: viewTemps, convertisseur: viewConvert, remplacements: viewSubs, saison: viewSeason, astuces: viewTips }[parts[1]] || viewKitchen)(); break;
    case 'semaine': v = viewWeek(); break;
    case 'plats': v = viewDishes(); break;
    case 'avec': v = viewWith(q.get('q') || ''); break;
    case 'reglages': v = viewSettings(parts[1]); break;
    default: v = viewTonight();
  }
  // garder la position et le champ actif quand on redessine la même page
  const same = lastHash === location.hash;
  const y = window.scrollY;
  const active = document.activeElement && document.activeElement.id;
  $('#app').replaceChildren(v);
  if (same) window.scrollTo(0, y); else window.scrollTo(0, 0);
  if (active && $('#' + active)) $('#' + active).focus();
  lastHash = location.hash;
  document.title = 'Aux Fourneaux';
  renderBadge();
  if (C.el) drawCook(0);
}

window.addEventListener('hashchange', () => { if (C.el) stopCook(); render(); });

async function start() {
  const [d, me] = await Promise.all([api('GET', '/api/tout'), api('GET', '/api/moi')]);
  S.data = d; S.me = me;
  await loadKitchens();
  applyTheme();
  render();
  checkVersion();
  live();
}

/** Mise à jour en direct : toutes les 15 s (et au retour sur l'onglet), si quelque chose a changé ailleurs
 *  (téléphone, autre navigateur), on recharge les données, sauf pendant une saisie. */
let liveTimer = 0;
function busy() {
  const a = document.activeElement;
  return !!document.querySelector('dialog[open]') || route().parts[0] === 'modifier' || (a && /^(INPUT|TEXTAREA|SELECT)$/.test(a.tagName) && a.type !== 'checkbox');
}
async function live() {
  clearTimeout(liveTimer);
  liveTimer = setTimeout(live, 15000);
  if (!S.data || document.hidden || busy()) return;
  try {
    const r = await fetch('/api/rev', { credentials: 'same-origin' });
    if (!r.ok) return;
    const { rev } = await r.json();
    if (rev === S.data.rev) return;
    const d = await api('GET', '/api/tout');
    if (busy()) return;
    S.data = d;
    render();
  } catch (e) { /* hors ligne : on réessaiera */ }
}
document.addEventListener('visibilitychange', () => { if (!document.hidden && S.data) live(); });

(async function boot() {
  applyPalette(currentPalette());
  try {
    const e = await (await fetch('/api/etat', { credentials: 'same-origin' })).json();
    if (e.connecte && !/invitation=/.test(location.hash)) await start(); else showLogin();
  } catch (err) {
    $('#app').replaceChildren(h('div', { class: 'login' }, h('div', { class: 'card' }, h('h1', { text: 'Aux Fourneaux' }), h('p', { class: 'muted', text: 'Serveur injoignable. Vérifiez que Tailscale est allumé, puis rechargez la page.' }),
      h('button', { class: 'btn primary', type: 'button', onclick: () => location.reload() }, 'Recharger'))));
  }
})();
