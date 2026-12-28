/* Omurga ve Üst Perde için ortak durum, çalma motoru, yönlendirme, menüler. İçerik: ../ortak/icerik.js */
const I = window.ICERIK, $ = (q, k = document) => k.querySelector(q), $$ = (q, k = document) => [...k.querySelectorAll(q)];
const esc = s => String(s == null ? '' : s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
const S_ = id => I.sarki(id), sinir = (v, a, b) => Math.max(a, Math.min(b, v));

/* ---- renk: kapağın çok koyu tonu ve okunur vurgu ---- */
const TON = ['#0F1738', '#0B2A27', '#26180A', '#2C0A1B', '#0B1E2C', '#1C1230', '#2A161B', '#1A2412'], TON2 = ['#1A2450', '#123A36', '#35230F', '#3D1127', '#102838', '#291B44', '#3A2027', '#263419'], VUR = ['#A9B8FF', '#7FD2C2', '#FFB246', '#FF86B0', '#FFA58A', '#C4ABF5', '#F0B2B8', '#C6DC72'];
function filtreRenk(hex, f) {
  if (!f) return hex; let c = [1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16) / 255);
  for (const [, ad, v] of f.matchAll(/([\w-]+)\(([-\d.]+)/g)) {
    const [r, g, b] = c, n = +v; let m;
    if (ad === 'brightness') { c = c.map(x => x * n); continue }
    if (ad === 'hue-rotate') { const a = n * Math.PI / 180, C = Math.cos(a), S = Math.sin(a); m = [.213 + C * .787 - S * .213, .715 - C * .715 - S * .715, .072 - C * .072 + S * .928, .213 - C * .213 + S * .143, .715 + C * .285 + S * .14, .072 - C * .072 - S * .283, .213 - C * .213 - S * .787, .715 - C * .715 + S * .715, .072 + C * .928 + S * .072] }
    else m = [.213 + .787 * n, .715 - .715 * n, .072 - .072 * n, .213 - .213 * n, .715 + .285 * n, .072 - .072 * n, .213 - .213 * n, .715 - .715 * n, .072 + .928 * n];
    c = [m[0] * r + m[1] * g + m[2] * b, m[3] * r + m[4] * g + m[5] * b, m[6] * r + m[7] * g + m[8] * b].map(x => sinir(x, 0, 1));
  }
  return '#' + c.map(x => Math.round(sinir(x, 0, 1) * 255).toString(16).padStart(2, '0')).join('');
}
const renkler = k => ({ ton: filtreRenk(TON[k.k], k.filtre), ton2: filtreRenk(TON2[k.k], k.filtre), vur: filtreRenk(VUR[k.k], k.filtre.replace(/brightness\([^)]*\)/, '')) });
/* kapak resmi: b > 120 ise keskin kopya */
const kap = (k, b, r = 4, x = '') => k ? `<img class="kap" src="${b > 120 ? '../ortak-a/kapak/k' + k.k + '.png' : k.dosya}" width="${b}" height="${b}" style="border-radius:${r}px;${k.filtre ? 'filter:' + k.filtre + ';' : ''}${x}" alt="" draggable="false">` : `<span class="kapyok" style="width:${b}px;height:${b}px;border-radius:${r}px">${ic('folder', Math.round(b * .55))}</span>`;
const kolaj = (ks, b, r = 10) => { const u = [...new Map(ks.map(k => [k.k + k.filtre, k])).values()]; if (u.length < 4) return kap(ks[0], b, r); return `<span class="kolaj" style="width:${b}px;height:${b}px;border-radius:${r}px">${u.slice(0, 4).map(k => kap(k, b / 2, 0)).join('')}</span>` };

/* ---- durum ---- */
const SY_ = () => I.sayfalar;
const D = {
  calan: I.calan.sarki, konum: I.calan.konum, caliyor: true, ses: I.calan.ses, sessiz: false, karistir: 'sirayla', sonKaris: 'akilli', tekrar: 'kapali', kaynak: I.calan.kaynak, elle: I.sira.elle.slice(), liste: I.sira.liste.slice(), yigin: [], kalanSure: true,
  begeni: new Set(I.sarkilar.filter(s => s.begeni).map(s => s.id)), calma: new Set(I.sarkilar.filter(s => !s.calma).map(s => s.id)), silinen: new Set(), secim: new Set(), secSon: null, sirala: {}, ceviri: true, sozKayma: 0,
  eq: I.ekolayzir.hazir.find(h => h.id === I.ekolayzir.secili).kazanc.slice(), eqAcik: true, eqHazir: 'akustik', ind: { inen: I.indirmeler.inen.map(x => Object.assign({}, x)), sirada: I.indirmeler.sirada.slice(), inemeyen: I.indirmeler.inemeyen.slice(), biten: I.indirmeler.biten.slice(), durdu: false }, suz: {}, dj: null, arama: SY_().ara.sonlar.liste.slice(), takip: new Set(I.sanatcilar.filter(a => a.takip).map(a => a.ad)), efekt: [], oda: null, odaYer: [.42, .62], odaEtki: 80, djGecis: 'her', esit: 'normal', zengin: false, hiz: 1, kulaklik: true, uyku: null, cikis: 0, ayar: {}, sec: {}, ara: '', sozGorunum: 'akan', liste_: I.listeler.map(l => Object.assign({}, l, { sarkilar: l.sarkilar.slice() }))
};
const cal_ = () => S_(D.calan), sira_ = () => D.elle.concat(D.liste), yok = id => D.silinen.has(id);
const KARIS = I.secenek.karistir.liste, SY = I.sayfalar;
function karistirDiz(ids) {
  const r = ids.slice(), rnd = {}; r.forEach((i, n) => rnd[i] = Math.abs(Math.sin((n + 1) * 91.7 + ids.length) * 9973) % 1); const k = D.karistir;
  r.sort((a, b) => { const x = S_(a), y = S_(b); if (k === 'kesfet') return x.calinma + rnd[a] * 12 - y.calinma - rnd[b] * 12; if (k === 'sevdiklerin') return (y.calinma + y.begeni * 30 + rnd[b] * 20) - (x.calinma + x.begeni * 30 + rnd[a] * 20); if (k === 'yeniler') return x.eklendiGun + rnd[a] * 9 - y.eklendiGun - rnd[b] * 9; return rnd[a] - rnd[b] });
  if (k === 'akilli') for (let i = 1; i < r.length; i++)if (S_(r[i]).sanatci === S_(r[i - 1]).sanatci) { const j = r.findIndex((x, n) => n > i && S_(x).sanatci !== S_(r[i - 1]).sanatci); if (j > 0) r.splice(i, 0, r.splice(j, 1)[0]) }
  return r;
}
/* tasarım kancaları: T.oynatici() yeni şarkı ya da durum, T.tik() zaman, T.sayfa() sayfayı yeniden çiz */
const T = { oynatici() { }, tik() { }, sayfa() { }, sarkiDegisti() { } };
const O = {
  cal(ids, id, kaynak) { ids = ids.filter(x => !yok(x)); id = id || ids[0]; const s = S_(id); if (!s) return; if (s.bozuk) return bildir(I.doldur(I.sorunlar.dosyaYok, { ad: '“' + s.ad + '”' })); D.yigin.push(D.calan); D.calan = id; D.konum = 0; D.caliyor = true; if (kaynak) D.kaynak = kaynak; D.asil = ids.slice(); const i = ids.indexOf(id); D.liste = D.karistir === 'sirayla' ? ids.slice(i + 1) : karistirDiz(ids.filter(x => x !== id)); D.liste = D.liste.filter(x => !D.calma.has(x)); degisti() },
  tek(id) { O.cal([id], id, S_(id).album) },
  basla() { D.caliyor = !D.caliyor; oynaticiYenile() },
  sonra(oto) { if (oto && D.tekrar === 'tek') { D.konum = 0; return degisti() } let n = D.elle.shift() || D.liste.shift(); if (!n) { if (D.tekrar === 'liste' && D.asil) { D.liste = D.asil.slice(); n = D.liste.shift() } else { D.konum = 0; D.caliyor = !oto && D.caliyor && false; oynaticiYenile(); return bildir(I.sira.bos) } } D.yigin.push(D.calan); D.calan = n; D.konum = 0; degisti() },
  once() { if (D.konum > 4 || !D.yigin.length) { D.konum = 0; return oynaticiYenile() } D.liste.unshift(D.calan); D.calan = D.yigin.pop(); D.konum = 0; degisti() },
  git(sn) { D.konum = sinir(sn, 0, cal_().sure - .2); T.tik(true) },
  ses(v) { D.ses = Math.round(sinir(v, 0, 100)); D.sessiz = D.ses === 0; sesYenile() },
  begen(id) { const v = !D.begeni.has(id); v ? D.begeni.add(id) : D.begeni.delete(id); $$(`[data-begen="${id}"]`).forEach(b => begenCiz(b, v)); return v },
  siraya(ids) { D.elle.push(...ids); siraYenile(); bildir(ids.length > 1 ? ids.length + ' şarkı sıraya eklendi' : '“' + S_(ids[0]).ad + '” sıraya eklendi') },
  atla(i) { const h = sira_(); const n = h[i]; D.yigin.push(D.calan); if (i < D.elle.length) D.elle.splice(0, i + 1); else { D.liste.splice(0, i - D.elle.length + 1); } D.calan = n; D.konum = 0; D.caliyor = true; degisti() },
  karis(k) { D.karistir = k; if (k !== 'sirayla') { D.sonKaris = k; D.liste = karistirDiz(D.liste) } else if (D.asil) { const kal = new Set(D.liste); D.liste = D.asil.filter(x => kal.has(x)) } oynaticiYenile(); siraYenile(); }
};
function degisti() { D.dalgaYol = null; tema(); T.sarkiDegisti(); oynaticiYenile(); siraYenile(); $$('.tb tr, .sat').forEach(e => { }); $$('[data-id]').forEach(e => e.classList.toggle('calan', e.dataset.id === D.calan)) }
function oynaticiYenile() { T.oynatici(); T.tik(true); $$('[data-a="basla"]').forEach(b => { b.innerHTML = ic(D.caliyor ? 'pause' : 'play', +b.dataset.b || 24); b.title = (D.caliyor ? 'Duraklat' : 'Çal') + '  (Boşluk)'; b.setAttribute('aria-label', D.caliyor ? 'Duraklat' : 'Çal') }); $$('[data-a="karis"]').forEach(b => { b.classList.toggle('on', D.karistir !== 'sirayla'); b.title = 'Karıştır: ' + KARIS.find(k => k[0] === D.karistir)[1] }); $$('[data-a="tekrar"]').forEach(b => { b.classList.toggle('on', D.tekrar !== 'kapali'); b.dataset.tek = D.tekrar === 'tek' ? '1' : ''; b.title = { kapali: 'Yinele: kapalı', liste: 'Yinele: liste', tek: 'Yinele: tek şarkı' }[D.tekrar] }) }
function sesYenile() { const v = D.sessiz ? 0 : D.ses; $$('.kay.ses').forEach(k => k.style.setProperty('--p', v + '%')); $$('[data-a="sessiz"]').forEach(b => { b.innerHTML = ic(v ? 'vol' : 'mute', +b.dataset.b || 20); b.title = v ? 'Ses ' + v : 'Ses kapalı' }) }
function siraYenile() { if (T.sira) T.sira(); if (typeof R !== 'undefined' && R.ad === 'sira') T.sayfa(true) }
function tema() { const r = renkler(cal_().kapak), e = document.documentElement.style; e.setProperty('--ton', r.ton); e.setProperty('--ton2', r.ton2); e.setProperty('--ac', r.vur) }
/* zaman: gerçek saniye, saniyede on kez */
let sonT = performance.now();
setInterval(() => { const t = performance.now(), d = (t - sonT) / 1000; sonT = t; if (D.caliyor) { D.konum += Math.min(d, 1) * D.hiz; if (D.konum >= cal_().sure) return O.sonra(true); T.tik(false) } if (D.uyku && D.uyku.sn != null && D.caliyor) { D.uyku.sn -= d; if (D.uyku.sn <= 0) { D.uyku = null; D.caliyor = false; oynaticiYenile(); bildir('Uyku zamanlayıcı doldu, müzik durdu') } } }, 100);

/* ---- yönlendirme ---- */
const R = { ad: 'ana', arg: '', onceki: 'ana' };
const git = (yol) => { if (location.hash.slice(1) === yol) return T.sayfa(); location.hash = yol };
function cozumle() { const h = decodeURIComponent(location.hash.slice(1)) || 'ana', i = h.indexOf('/'); if (R.ad !== 'calan' && R.ad !== 'kucuk' && R.ad !== 'tepsi') R.onceki = (R.ad + (R.arg ? '/' + R.arg : '')); R.ad = i < 0 ? h : h.slice(0, i); R.arg = i < 0 ? '' : h.slice(i + 1); D.secim.clear(); D.secSon = null; kapatHepsi(); T.git() }
let adim_ = 0; const geriGit = () => { if (adim_ > 0) { adim_ -= 2; history.back() } else if (R.ad !== 'ana') { adim_ = -1; git('ana') } };
addEventListener('hashchange', () => { adim_++; cozumle() });

/* ---- eylemler: data-a="ad" data-v="değer" ---- */
const E = {
  basla() { O.basla() }, sonra() { O.sonra() }, once() { O.once() }, geri() { geriGit() },
  karis(b, v, e) { if (D.karistir === 'sirayla') O.karis(D.sonKaris); else O.karis('sirayla'); bildir('Karıştırma: ' + KARIS.find(k => k[0] === D.karistir)[1]) },
  karisMenu(b) { acilir(b, KARIS.map(k => `<button class="mi ${D.karistir === k[0] ? 'on' : ''}" data-a="karisSec" data-v="${k[0]}"><span class="mt">${k[1]}<small>${k[2]}</small></span>${D.karistir === k[0] ? ic('check', 18) : ''}</button>`).join(''), 320) },
  karisSec(b, v) { O.karis(v); kapatHepsi() },
  tekrar() { D.tekrar = { kapali: 'liste', liste: 'tek', tek: 'kapali' }[D.tekrar]; oynaticiYenile(); bildir({ kapali: 'Yineleme kapalı', liste: 'Liste yinelenecek', tek: 'Bu şarkı yinelenecek' }[D.tekrar]) },
  sessiz() { D.sessiz = !D.sessiz; sesYenile() }, sureTuru() { D.kalanSure = !D.kalanSure; T.tik(true) },
  begen(b) { const v = O.begen(b.dataset.begen); if (R.ad === 'begendiklerim' && !v) T.sayfa(true) },
  cal(b, v) { const [t, id] = v.split(':'); const L = listeBul(t, id); O.cal(L.ids, null, L.ad) }, karisikCal(b, v) { const [t, id] = v.split(':'), L = listeBul(t, id); if (D.karistir === 'sirayla') D.karistir = D.sonKaris; O.cal(L.ids, L.ids[Math.floor(L.ids.length * .37)], L.ad) },
  calTek(b, v) { const ids = tabloIds(b); O.cal(ids.includes(v) ? ids : [v], v, sayfaKaynak()) },
  siraya(b, v) { O.siraya(v ? [v] : [...D.secim]) }, menu(b, v) { const r = b.getBoundingClientRect(); D.secim.has(v) || sec([v]); sagTik([...D.secim], r.right - 8, r.bottom + 4, b) },
  secCal() { const l = [...D.secim]; O.cal(l, l[0], 'Seçtiklerin') }, secSira() { O.siraya([...D.secim]); sec([]) }, secListe(b) { listeyeEkle([...D.secim], b) }, secBirak() { sec([]) },
  atla(b, v) { O.atla(+v) }, siradanCikar(b, v) { const i = +v, esk = [D.elle.slice(), D.liste.slice()]; i < D.elle.length ? D.elle.splice(i, 1) : D.liste.splice(i - D.elle.length, 1); siraYenile(); bildir(I.sira.degisti, () => { [D.elle, D.liste] = esk; siraYenile() }) },
  sirayiKaydet() { yeniListe(D.kaynak + ' sırası', [D.calan, ...sira_()]); bildir('“' + D.kaynak + ' sırası” listesi hazır') },
  ceviri(b) { D.ceviri = !D.ceviri; T.oynatici(); T.sozYenile && T.sozYenile(true) }, sutun(b, v) { const [t, s] = v.split(':'), o = D.sirala[t] || {}; D.sirala[t] = { s, ters: o.s === s ? !o.ters : false }; T.sayfa(true) },
  kapat() { kapatHepsi() }, yeniListe() { listeAdi('Yeni liste', '', ad => { const l = yeniListe(ad, []); git('liste/' + l.id) }) },
  arti(b) { acilir(b, artiMenu(), 264) }, tg(b, v) { const y = b.getAttribute('aria-checked') !== 'true'; b.setAttribute('aria-checked', y); b.classList.toggle('on', y); if (v) { D.ayar[v] = y; if (E['tg_' + v]) E['tg_' + v](y) } },
  seg(b, v) { const g = b.closest('.sg'); $$('button', g).forEach(x => { x.classList.toggle('on', x === b); x.setAttribute('aria-pressed', x === b) }); const n = g.dataset.n; if (n) { D.ayar[n] = b.dataset.v; if (E['seg_' + n]) E['seg_' + n](b.dataset.v, b) } }
};
const artiMenu = () => [['shuffle', 'Hepsini karıştır', 'data-a="karisikCal" data-v="hepsi:"'], ['inf', 'Mix yap', 'data-git="mix-yap"'], ['map', 'Müzik haritası', 'data-git="harita"'], ['dl', 'Listeni getir', 'data-git="listeni-getir"'], ['user', 'Birlikte dinle', 'data-git="birlikte"'], ['share', 'Yakındakiyle paylaş', 'data-git="paylas"'], 0, ['plus', 'Yeni liste', 'data-a="yeniListe"']].map(m => m ? `<button class="mi" ${m[2]}>${ic(m[0], 18)}<span class="mt">${m[1]}</span></button>` : '<hr>').join('');
function listeBul(t, id) { const ek = { hepsi: () => ({ ids: I.sarkilar.map(s => s.id), ad: 'Bütün şarkılar' }), album: () => ({ ids: I.album(id).sarkilar, ad: I.album(id).ad }), sanatci: () => ({ ids: I.sanatci(id).sarkilar, ad: I.sanatci(id).ad }), liste: () => ({ ids: listeAl(id).sarkilar, ad: listeAl(id).ad }), begen: () => ({ ids: begeniler(), ad: 'Beğendiklerim' }), akilli: () => { const a = I.akilliListeler.find(x => x.id === id); return { ids: a.sarkilar, ad: a.ad } }, klasor: () => { const k = I.klasorler[+id]; return { ids: k.sarkilar, ad: k.ad } }, karisim: () => { const k = I.karisim(id); return { ids: k.sarkilar, ad: k.ad } }, hazir: () => { const h = I.hazirListeler.find(x => x.id === id); return { ids: h.sarkilar, ad: h.ad } }, kesif: () => { const k = SY.ana.raflar.find(r => r.id === 'kesfet').ogeler.find(x => x.id === id); return { ids: k.sarkilar, ad: k.ad } }, ids: () => ({ ids: id.split(','), ad: document.title.split(' · ')[0] }) }; return ek[t]() }
const listeAl = id => D.liste_.find(l => l.id === id) || D.liste_[0], begeniler = () => I.sarkilar.filter(s => D.begeni.has(s.id) && !yok(s.id)).sort((a, b) => a.eklendiGun - b.eklendiGun).map(s => s.id);
function yeniListe(ad, ids) { const l = { id: 'y' + (D.liste_.length + 1) + ids.length, ad, cesit: 'Liste', sarkilar: ids.slice(), adet: ids.length, sureYazi: I.uzunSure(I.toplamSure(ids)), kapak: ids[0] ? S_(ids[0]).kapak : I.kapak(5), kolaj: ids.slice(0, 4).map(x => S_(x).kapak), guncelleme: 'Bugün güncellendi', mix: false }; D.liste_.unshift(l); T.gezinti && T.gezinti(); return l }
const sayfaKaynak = () => document.title.split(' · ')[0];

addEventListener('click', e => {
  const g = e.target.closest('[data-git]'); const a = e.target.closest('[data-a]');
  if (a && (!g || g.contains(a))) { const f = E[a.dataset.a]; if (!f) { console.error('eylem yok', a.dataset.a); return } if (a.matches('[aria-disabled="true"]')) return; e.stopPropagation(); return f(a, a.dataset.v, e) }
  if (g) { kapatHepsi(); return git(g.dataset.git) }
  const s = e.target.closest('.sat[data-id]'); if (s && !s.hasAttribute('data-secmez')) return satirSec(s, e);
  if (!e.target.closest('.acilir,.pencere')) { kapatHepsi(); if (!e.target.closest('button,input,.kay') && D.secim.size) sec([]) }
}, true);
addEventListener('dblclick', e => { const s = e.target.closest('.sat[data-id]'); if (s && !e.target.closest('button')) { const ids = tabloIds(s); O.cal(ids, s.dataset.id, sayfaKaynak()); sec([]) } });

/* ---- seçim ---- */
const tabloIds = el => { const t = el.closest('[data-tablo]') || document; const ids = $$('.sat[data-id]', t).map(x => x.dataset.id); return [...new Set(ids)] };
function sec(ids) { D.secim = new Set(ids); $$('.sat[data-id]').forEach(s => { const v = D.secim.has(s.dataset.id); s.classList.toggle('sec', v); s.setAttribute('aria-selected', v) }); const n = D.secim.size, c = $('#secimcubuk'); if (c) { c.classList.toggle('acik', n > 1); if (n > 1) $('b', c).textContent = n + ' seçili' } }
function satirSec(s, e) { const id = s.dataset.id, ids = tabloIds(s); if (e.shiftKey && D.secSon) { const a = ids.indexOf(D.secSon), b = ids.indexOf(id); return sec(ids.slice(Math.min(a, b), Math.max(a, b) + 1)) } D.secSon = id; if (e.ctrlKey || e.metaKey || D.cokSec) { const n = new Set(D.secim); n.has(id) ? n.delete(id) : n.add(id); return sec([...n]) } sec([id]); s.focus({ preventScroll: true }) }

/* ---- açılırlar, menü, pencere, bildirim ---- */
let odakGeri = null;
function kapatHepsi() { $$('.acilir').forEach(x => x.remove()); const p = $('.pencere'); if (p) p.remove(); if (odakGeri && document.contains(odakGeri)) odakGeri.focus({ preventScroll: true }); odakGeri = null }
function yerlestir(m, x, y, ust) { document.body.append(m); const r = m.getBoundingClientRect(); if (x + r.width > innerWidth - 8) x = innerWidth - 8 - r.width; if (y + r.height > innerHeight - 8) y = ust != null ? Math.max(8, ust - r.height - 6) : Math.max(8, innerHeight - 8 - r.height); m.style.left = Math.max(8, x) + 'px'; m.style.top = Math.max(8, y) + 'px'; m.classList.add('gor') }
function acilir(b, html, w = 260, sinif = '') { const var_ = $('.acilir'), r = b.getBoundingClientRect(); kapatHepsi(); if (var_ && var_.dataset.k === (b.dataset.a || '') + b.dataset.v) return; const m = document.createElement('div'); m.className = 'acilir ' + sinif; m.dataset.k = (b.dataset.a || '') + b.dataset.v; m.style.width = Math.min(w, innerWidth - 16) + 'px'; m.innerHTML = html; odakGeri = document.contains(b) ? b : null; yerlestir(m, Math.min(r.left, r.right - Math.min(w, r.right - 8) + (r.left < innerWidth / 2 ? w : 0)), r.bottom + 6, r.top); const f = $('button,input', m); f && f.focus({ preventScroll: true }); return m }
const MIK = { cal: 'play', siraya: 'queue', mix: 'inf', listeye: 'list', begen: 'heart', covers: 'search', listeden: 'minus', sanatci: 'artist', album: 'album', klasor: 'folder', sec: 'check', calma: 'no', duzenle: 'edit', bilgi: 'info', kopyala: 'copy', kapak: 'cover', sil: 'trash', indir: 'dl', youtube: 'globe', dj: 'dj', efekt: 'fx', ses: 'eq', plak: 'deck', hepsiSiraya: 'queue', ara: 'search', calana: 'pin', sirala: 'sort', kopya: 'copy', paylas: 'share', ad: 'edit', karisik: 'shuffle', karistir: 'shuffle', mixyap: 'inf', harita: 'map', getir: 'dl', birlikte: 'user', yeni: 'plus' };
function menuCiz(l, w, x, y, geri, sus = () => false) { kapatHepsi(); const m = document.createElement('div'); m.className = 'acilir menu'; m.setAttribute('role', 'menu'); m.style.width = w + 'px'; m.innerHTML = l.map(z => z[0] === '-' ? '<hr>' : `<button class="mi" role="menuitem" ${sus(z[0]) ? 'aria-disabled="true"' : ''} data-a="m_${z[0]}">${ic(MIK[z[0]] || 'info', 18)}<span class="mt">${z[1]}</span>${z[2] ? `<kbd>${z[2]}</kbd>` : ''}</button>`).join(''); odakGeri = geri; yerlestir(m, x, y, y); const b = $('button:not([aria-disabled=true])', m); b && b.focus({ preventScroll: true }) }
function sagTik(ids, x, y, geri) {
  const s = S_(ids[0]), lis = R.ad === 'liste' || R.ad === 'liste-mix'; let l;
  if (ids.length > 1) l = I.menuler.secim.satirlar.filter(z => z[0] !== 'listeden' || lis).concat([['-'], ['kopyala', 'Adlarını kopyala', 'Ctrl+C'], ['sil', 'Bilgisayardan sil']]);
  else l = (s.cevrimici ? I.menuler.cevrimici : I.menuler.sarki).filter(z => z[0] !== 'listeden' || lis).map(z => z[0] === 'begen' && D.begeni.has(s.id) ? ['begen', 'Beğeniyi kaldır', 'L'] : z[0] === 'calma' && D.calma.has(s.id) ? ['calma', 'Yeniden sıraya girebilsin'] : z[0] === 'indir' && indDurum(s.id) ? ['indir', { iniyor: 'İndiriliyor', var: 'Bilgisayarında var' }[indDurum(s.id)]] : z);
  menuCiz(l, 280, x, y, geri, k => (k === 'album' && !s.albumId) || (k === 'indir' && indDurum(s.id))); D.menuIds = ids;
}
const indDurum = id => D.ind.biten.includes(id) ? 'var' : D.ind.sirada.includes(id) || D.ind.inen.some(x => x.sarki === id) ? 'iniyor' : '';
function indir(ids) { const f = () => { const y = ids.filter(i => !indDurum(i)); D.ind.sirada.push(...y); D.indNot = true; bildir(y.length ? I.bildirim.indirmeye : I.bildirim.zatenSirada); T.gezinti && T.gezinti(); T.sayfa(true) }; if (D.indNot) return f(); const n = I.iletisim.indirmeNotu; pencere(n.baslik, `<p>${n.metin}</p>`, [[n.hayir], [n.evet, () => { setTimeout(f) }]]) }
E.indir = (b, v) => indir([v]);
Object.assign(E, {
  m_cal() { const i = D.menuIds; const t = $(`.sat[data-id="${i[0]}"]`); O.cal(i.length > 1 || !t ? i : tabloIds(t), i[0], sayfaKaynak()); kapatHepsi() }, m_siraya() { O.siraya(D.menuIds); kapatHepsi() }, m_mix() { git('mix-yap/' + D.menuIds.join(',')) }, m_covers() { git('covers/' + D.menuIds[0]) }, m_begen() { const v = O.begen(D.menuIds[0]); kapatHepsi(); bildir(v ? I.bildirim.begenildi : I.bildirim.begeniKalkti); if (R.ad === 'begendiklerim') T.sayfa(true) }, m_klasor() { const s = S_(D.menuIds[0]); kapatHepsi(); bildir('Dosya Gezgini’nde açılacak: ' + s.klasor) }, m_indir() { const i = D.menuIds; kapatHepsi(); indir(i) }, m_youtube() { kapatHepsi(); bildir('Tarayıcıda açılacak (örnekte ağ yok)') }, m_dj() { git('dj') }, m_efekt() { git('ses') }, m_ses() { git('ses') }, m_plak() { git('plak') }, m_sec() { E.m_cok() }, m_sanatci() { git('sanatci/' + S_(D.menuIds[0]).sanatci) }, m_album() { git('album/' + S_(D.menuIds[0]).albumId) },
  m_listeye(b) { const i = D.menuIds; listeyeEkle(i, b) }, m_listeden() { const l = listeAl(R.arg), esk = l.sarkilar.slice(), i = new Set(D.menuIds); l.sarkilar = l.sarkilar.filter(x => !i.has(x)); kapatHepsi(); T.sayfa(true); bildir(i.size > 1 ? i.size + ' şarkı listeden çıkarıldı' : 'Listeden çıkarıldı', () => { l.sarkilar = esk; T.sayfa(true) }) },
  m_duzenle() { duzenle(D.menuIds[0]) }, m_bilgi() { bilgi(D.menuIds[0]) }, m_kopyala() { const t = D.menuIds.map(I.kopyaMetni).join('\n'); try { navigator.clipboard && navigator.clipboard.writeText(t).catch(() => { }) } catch (e) { } kapatHepsi(); bildir(I.bildirim.kopyalandi) }, m_kapak() { kapatHepsi(); bildir('Kapak Resimler klasörüne kaydedilecek (örnekte kaydedilmez)') },
  m_calma() { const i = D.menuIds[0], v = D.calma.has(i); D.menuIds.forEach(x => v ? D.calma.delete(x) : D.calma.add(x)); kapatHepsi(); T.sayfa(true); bildir(v ? 'Yeniden kendiliğinden çalabilir' : 'Artık kendiliğinden çalmaz; sen tıklarsan çalar') }, m_cok() { D.cokSec = !D.cokSec; kapatHepsi(); bildir(D.cokSec ? 'Birden çok seçiyorsun; satırlara tıkla' : 'Tek seçim') },
  m_sil() { const i = D.menuIds.slice(); pencere('Bilgisayardan silinsin mi?', `<p>${i.length > 1 ? i.length + ' şarkının dosyası' : '“' + esc(S_(i[0]).ad) + '” dosyası'} Geri Dönüşüm Kutusu’na taşınır.</p><p class="yol">${esc(S_(i[0]).klasor + '\\' + S_(i[0]).dosya)}</p>`, [['Vazgeç'], ['Sil', () => { i.forEach(x => D.silinen.add(x)); D.liste = D.liste.filter(x => !yok(x)); D.elle = D.elle.filter(x => !yok(x)); T.sayfa(true); siraYenile(); bildir(i.length > 1 ? i.length + ' şarkı silindi' : 'Silindi', () => { i.forEach(x => D.silinen.delete(x)); T.sayfa(true) }) }, 'tehlike']]) },
  listeSec(b, v) { const l = listeAl(v), n = D.ekle.filter(x => !l.sarkilar.includes(x)); l.sarkilar.push(...n); kapatHepsi(); sec([]); T.gezinti && T.gezinti(); bildir(n.length ? '“' + kisalt(l.ad) + '” listesine eklendi' : 'Zaten bu listede') }, listeYeni() { const e = D.ekle; listeAdi('Yeni liste', '', ad => { yeniListe(ad, e); sec([]); bildir('“' + ad + '” listesi hazır') }) }
});
const kisalt = (s, n = 34) => s.length > n ? s.slice(0, n - 1).trim() + '…' : s;
function listeyeEkle(ids, b) { D.ekle = ids; const r = b.getBoundingClientRect(), g = document.contains(b) ? b : null; const h = `<div class="mbas">Listeye ekle</div><button class="mi" data-a="listeYeni">${ic('plus', 18)}<span class="mt">Yeni liste</span></button><hr>` + D.liste_.map(l => `<button class="mi" data-a="listeSec" data-v="${l.id}">${kap(l.kapak, 24, 4)}<span class="mt">${esc(l.ad)}</span><kbd>${l.sarkilar.length}</kbd></button>`).join(''); kapatHepsi(); const m = document.createElement('div'); m.className = 'acilir'; m.style.width = '288px'; m.innerHTML = h; odakGeri = document.contains(b) ? b : null; yerlestir(m, r.left, r.bottom + 6, r.top) }
function pencere(baslik, govde, dug, genis = 440) { kapatHepsi(); const p = document.createElement('div'); p.className = 'pencere'; p.innerHTML = `<div class="pk" role="dialog" aria-modal="true" aria-label="${esc(baslik)}" style="width:${genis}px"><h2>${esc(baslik)}</h2><div class="pg">${govde}</div><div class="pd"></div></div>`; dug.forEach(([t, f, c], i) => { const b = document.createElement('button'); b.className = 'dg ' + (c || (i === dug.length - 1 ? 'ana' : '')); b.textContent = t; b.dataset.a = 'pencereDg'; b.onclick = e => { e.stopPropagation(); if (f && f(p) === false) return; kapatHepsi() }; $('.pd', p).append(b) }); document.body.append(p); requestAnimationFrame(() => p.classList.add('gor')); const f = $('input', p) || $('.pd button:last-child', p); f.focus(); f.select && f.select(); return p }
E.pencereDg = () => { };
function bildir(t, geri) { const e = $('#bildir') || document.body.appendChild(Object.assign(document.createElement('div'), { id: 'bildir' })); e.setAttribute('role', 'status'); e.innerHTML = `<span>${esc(t)}</span>`; if (geri) { const b = document.createElement('button'); b.textContent = 'Geri al'; b.dataset.a = 'pencereDg'; b.onclick = ev => { ev.stopPropagation(); geri(); e.classList.remove('gor') }; e.append(b) } e.classList.add('gor'); clearTimeout(e.z); e.z = setTimeout(() => e.classList.remove('gor'), geri ? 6000 : 2800) }
const alan = (ad, v, id, ek = '') => `<label class="alan"><span>${ad}</span><input id="${id}" value="${esc(v)}" ${ek}></label>`;
function listeAdi(b, v, f) { pencere(b, alan('Ad', v, 'pad', 'placeholder="Liste adı"'), [['Vazgeç'], ['Tamam', p => { const a = $('#pad', p).value.trim(); if (!a) return false; setTimeout(() => f(a)) }]]) }
function duzenle(id) { const s = S_(id); pencere('Bilgileri düzenle', alan('Ad', s.ad, 'p1') + alan('Sanatçı', s.sanatci, 'p2') + alan('Albüm', s.album, 'p3') + '<p class="not">Yalnız bu uygulamada değişir, dosyaya dokunulmaz.</p>', [['Vazgeç'], ['Kaydet', p => { s.ad = $('#p1', p).value || s.ad; s.sanatci = $('#p2', p).value || s.sanatci; s.album = $('#p3', p).value || s.album; T.sayfa(true); T.oynatici(); bildir('Kaydedildi') }]]) }
function bilgi(id) { const s = S_(id), r = [['Sanatçı', s.sanatci], ['Süre', s.sureYazi]].concat(I.bilgi(id)); if (s.olcum) r.push(['Hız ve ton', s.olcum]); pencere(s.ad, `<div class="bilgi">${r.map(x => `<span>${x[0]}</span><span>${esc(x[1])}</span>`).join('')}</div><p class="not">${s.bicim.not}</p>`, [['Tamam']], 520) }

/* sağ tık */
addEventListener('contextmenu', e => { const s = e.target.closest('[data-id]'); if (s) { e.preventDefault(); const id = s.dataset.id; if (!D.secim.has(id)) sec([id]); return sagTik(D.secim.size ? [...D.secim] : [id], e.clientX, e.clientY, s) } const l = e.target.closest('[data-lid]'); if (l) { e.preventDefault(); return listeMenu(l.dataset.lid, e.clientX, e.clientY, l) } const sz = e.target.closest('[data-soz]'); if (sz) { e.preventDefault(); return sozMenu(+sz.dataset.soz, e.clientX, e.clientY, sz) } if (!e.target.closest('input')) e.preventDefault() });
function menuHtml(x, y, geri, satirlar, w = 248) { kapatHepsi(); const m = document.createElement('div'); m.className = 'acilir menu'; m.style.width = w + 'px'; m.innerHTML = satirlar.map(s => s ? `<button class="mi" data-a="${s[2]}" data-v="${s[3] || ''}">${ic(s[0], 18)}<span class="mt">${s[1]}</span></button>` : '<hr>').join(''); odakGeri = geri; yerlestir(m, x, y, y); $('button', m).focus({ preventScroll: true }) }
function listeMenu(id, x, y, g) { menuHtml(x, y, g, [['play', 'Çal', 'cal', 'liste:' + id], ['shuffle', 'Karışık çal', 'karisikCal', 'liste:' + id], 0, ['edit', 'Adını değiştir', 'l_ad', id], ['copy', 'Kopyasını oluştur', 'l_kopya', id], ['share', 'Şarkı adlarını paylaş', 'l_paylas', id], ['palette', 'Kapağını tasarla', 'l_kapak', id], 0, ['trash', 'Listeyi sil…', 'l_sil', id]]) }
Object.assign(E, { l_ad(b, v) { const l = listeAl(v); listeAdi('Adını değiştir', l.ad, a => { l.ad = a; T.sayfa(true); T.gezinti && T.gezinti() }) }, l_kopya(b, v) { const l = listeAl(v); yeniListe(l.ad + ' (kopya)', l.sarkilar); kapatHepsi(); T.sayfa(true); bildir('Kopyası oluşturuldu') }, l_paylas(b, v) { const l = listeAl(v); try { navigator.clipboard && navigator.clipboard.writeText(l.sarkilar.map(i => S_(i).sanatci + ' - ' + S_(i).ad).join('\n')).catch(() => { }) } catch (e) { } kapatHepsi(); bildir('Şarkı adları panoya kopyalandı') }, l_kapak(b, v) { git('kapak-tasarla/' + v) }, l_sil(b, v) { const l = listeAl(v), i = D.liste_.indexOf(l); pencere('Liste silinsin mi?', `<p>“${esc(l.ad)}” silinir. Şarkıların ve dosyaları yerinde kalır.</p>`, [['Vazgeç'], ['Sil', () => { D.liste_.splice(i, 1); git('listeler'); T.gezinti && T.gezinti(); T.sayfa(true); bildir('Liste silindi', () => { D.liste_.splice(i, 0, l); T.gezinti && T.gezinti(); T.sayfa(true) }) }, 'tehlike']]) }, listeMenu(b, v) { const r = b.getBoundingClientRect(); listeMenu(v, r.right - 240, r.bottom + 6, b) } });
function sozMenu(i, x, y, g) { D.sozI = i; menuHtml(x, y, g, [['play', 'Buradan çal', 'z_cal', i], ['copy', 'Satırı kopyala', 'z_kopya', i], ['edit', 'Bu satırın çevirisini düzelt', 'z_ceviri', i]], 280) }
Object.assign(E, { z_cal(b, v) { const l = I.sozler[D.calan].satirlar[+v]; kapatHepsi(); O.git(l.t + .05) }, z_kopya(b, v) { const l = I.sozler[D.calan].satirlar[+v]; try { navigator.clipboard && navigator.clipboard.writeText(l.metin).catch(() => { }) } catch (e) { } kapatHepsi(); bildir('Satır kopyalandı') }, z_ceviri(b, v) { const l = I.sozler[D.calan].satirlar[+v]; pencere('Çeviriyi düzelt', `<p>${esc(l.metin)}</p>` + alan('Türkçesi', l.ceviri, 'pz'), [['Vazgeç'], ['Kaydet', p => { l.ceviri = $('#pz', p).value; D.ceviri = true; I.sozler[D.calan].cevrili = true; T.sozYenile && T.sozYenile(true) }]]) } });

/* ---- klavye ---- */
addEventListener('keydown', e => {
  const yaz = e.target.matches('input,textarea,[contenteditable]'), ac = $('.acilir');
  if (e.key === 'Escape') { if (ac || $('.pencere')) return kapatHepsi(); if (D.secim.size) return sec([]); if (T.esc && T.esc()) return; if (yaz) e.target.blur(); return }
  if (ac && ['ArrowDown', 'ArrowUp'].includes(e.key) && !e.target.matches('[role=slider]')) { e.preventDefault(); const b = $$('button:not([aria-disabled=true])', ac), i = b.indexOf(document.activeElement); return b[(i + (e.key === 'ArrowDown' ? 1 : -1) + b.length) % b.length].focus() }
  if (e.ctrlKey && e.key.toLowerCase() === 'f') { e.preventDefault(); return araOdak() }
  if (yaz) return;
  const kay = e.target.closest('[role=slider]');
  if (kay && /^Arrow/.test(e.key) && !e.ctrlKey) { e.preventDefault(); return kayTus(kay, /Right|Up/.test(e.key) ? 1 : -1) }
  if (e.code === 'Space' && !e.target.matches('button')) { e.preventDefault(); return R.ad === 'kulak-testi' && E.duydum ? E.duydum() : O.basla() }
  if (e.ctrlKey) { const f = { n: () => E.yeniListe(), ArrowRight: () => O.sonra(), ArrowLeft: () => O.once(), ArrowUp: () => O.ses(D.ses + 5), ArrowDown: () => O.ses(D.ses - 5), a: () => { const t = $('[data-tablo] .sat[data-id]'); t && sec(tabloIds(t)) }, Enter: () => D.secim.size && O.siraya([...D.secim]), l: () => calanaGit() }[e.key]; if (f) { e.preventDefault(); f() } return }
  if (e.altKey && e.key === 'ArrowLeft') { e.preventDefault(); return geriGit() } if (e.altKey && e.key === 'ArrowRight') { e.preventDefault(); return history.forward() }
  if (e.altKey && /Arrow(Up|Down)/.test(e.key) && e.target.closest('[data-diz]')) { e.preventDefault(); return dizTus(e.target.closest('[data-diz]'), e.key === 'ArrowUp' ? -1 : 1) }
  if (e.key === 'F11') { e.preventDefault(); return git(R.ad === 'calan' ? R.onceki : 'calan') }
  const s = e.target.closest('.sat[data-id]');
  if (s) { if (e.key === 'ArrowDown' || e.key === 'ArrowUp') { e.preventDefault(); const l = $$('.sat[data-id]', s.closest('[data-tablo]')), n = l[l.indexOf(s) + (e.key === 'ArrowDown' ? 1 : -1)]; if (n) { n.focus(); if (e.shiftKey) { const x = new Set(D.secim); x.add(n.dataset.id); sec([...x]) } else { D.secSon = n.dataset.id; sec([n.dataset.id]) } } return } if (e.key === 'Enter') { e.preventDefault(); return O.cal(tabloIds(s), s.dataset.id, sayfaKaynak()) } if (e.key === 'F2') { e.preventDefault(); return duzenle(s.dataset.id) } if (e.key === 'Delete' && (R.ad === 'liste' || R.ad === 'liste-mix')) { D.menuIds = [...D.secim]; return E.m_listeden() } if (e.key === 'ContextMenu' || (e.shiftKey && e.key === 'F10')) { e.preventDefault(); const r = s.getBoundingClientRect(); return sagTik([...D.secim].length ? [...D.secim] : [s.dataset.id], r.left + 80, r.bottom, s) } if (e.key.length === 1 && /\S/.test(e.key)) { const l = $$('.sat[data-id]', s.closest('[data-tablo]')), n = l.find(x => S_(x.dataset.id).ad.toLocaleLowerCase('tr').startsWith(e.key.toLocaleLowerCase('tr'))); if (n) { n.focus(); sec([n.dataset.id]) } return } }
  if (e.altKey && e.key === 'Enter' && D.secim.size) return bilgi([...D.secim][0]); if (e.key.toLowerCase() === 'q') return git(R.ad === 'sira' ? R.onceki : 'sira'); if (e.key.toLowerCase() === 'l') { const v = O.begen([...D.secim][0] || D.calan); return bildir(v ? I.bildirim.begenildi : I.bildirim.begeniKalkti) } const at = +(D.ayar['ayar-oynatici:İleri ve geri atlama'] ?? 10) * (e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0); if (at) O.git(D.konum + at);
});
function araOdak() { const i = $('#ara'); if (i) { i.focus(); i.select() } else git('ara') }
function calanaGit() { const s = $(`.sat[data-id="${D.calan}"]`); s ? s.scrollIntoView({ block: 'center', behavior: 'smooth' }) : git('album/' + cal_().albumId) }

/* ---- kaydırıcılar: .kay[data-k] ---- */
const KAY = { konum: { oku: () => D.konum / cal_().sure * 100, yaz: v => O.git(v / 100 * cal_().sure), adim: 2 }, ses: { oku: () => D.ses, yaz: v => O.ses(v), adim: 5 } };
const kay = (k, p, ek = '', etiket = '') => `<div class="kay ${ek}" data-k="${k}" style="--p:${p}%" role="slider" tabindex="0" aria-label="${etiket || k}" aria-valuenow="${Math.round(p)}"><i></i></div>`;
function kayYaz(el, p) { p = sinir(p, 0, 100); el.style.setProperty('--p', p + '%'); el.setAttribute('aria-valuenow', Math.round(p)); const k = KAY[el.dataset.k]; if (k) k.yaz(p, el); else { D.ayar[el.dataset.k] = p; } }
function kayTus(el, y) { const k = KAY[el.dataset.k] || {}; const p = parseFloat(el.style.getPropertyValue('--p')) || 0; kayYaz(el, p + y * (k.adim || 4)) }
addEventListener('pointerdown', e => { const el = e.target.closest('.kay'); if (!el || e.button) return; e.preventDefault(); el.focus({ preventScroll: true }); const f = ev => { const r = el.getBoundingClientRect(); kayYaz(el, el.classList.contains('dik') ? (ev.clientY - r.top) / r.height * 100 : (ev.clientX - r.left) / r.width * 100) }; f(e); surukle(f) });
function surukle(f, son) { const b = () => { removeEventListener('pointermove', f); removeEventListener('pointerup', b); removeEventListener('pointercancel', b); son && son() }; addEventListener('pointermove', f); addEventListener('pointerup', b); addEventListener('pointercancel', b) }
addEventListener('wheel', e => { const s = e.target.closest('.sesb'); if (s) { e.preventDefault(); O.ses(D.ses - Math.sign(e.deltaY) * 4) } }, { passive: false });

/* ---- sürükleyip dizme: [data-diz] satırları; kap data-dizk="ad" → DIZ[ad](eskiSıra, yeniSıra) ---- */
const DIZ = {};
addEventListener('pointerdown', e => {
  const tut = e.target.closest('.tut'); if (!tut || e.button) return; e.preventDefault(); const s = tut.closest('[data-diz]'), kp = s.closest('[data-dizk]'), l = $$('[data-diz]', kp), i = l.indexOf(s), h = l[1] ? l[1].offsetTop - l[0].offsetTop : s.offsetHeight, y0 = e.clientY; let j = i; s.classList.add('surur');
  surukle(ev => { const d = ev.clientY - y0; j = sinir(i + Math.round(d / h), 0, l.length - 1); s.style.transform = `translateY(${d}px)`; l.forEach((x, n) => { if (x !== s) x.style.transform = n > i && n <= j ? `translateY(${-h}px)` : n < i && n >= j ? `translateY(${h}px)` : '' }) }, () => { l.forEach(x => x.style.transform = ''); s.classList.remove('surur'); if (i !== j) DIZ[kp.dataset.dizk](i, j) });
});
function dizTus(s, y) { const kp = s.closest('[data-dizk]'), l = $$('[data-diz]', kp), i = l.indexOf(s), j = sinir(i + y, 0, l.length - 1); if (i !== j) { DIZ[kp.dataset.dizk](i, j); setTimeout(() => { const n = $$('[data-dizk="' + kp.dataset.dizk + '"] [data-diz]')[j]; n && n.focus() }) } }
const tasi = (d, i, j) => { d.splice(j, 0, d.splice(i, 1)[0]); return d };
DIZ.sira = (i, j) => { const esk = [D.elle.slice(), D.liste.slice()], h = tasi(sira_(), i, j); let n = D.elle.length; if (i < n && j >= n) n--; else if (i >= n && j < n) n++; D.elle = h.slice(0, n); D.liste = h.slice(n); siraYenile(); bildir(I.sira.degisti, () => { [D.elle, D.liste] = esk; siraYenile() }) };
DIZ.liste = (i, j) => { const l = listeAl(R.arg); tasi(l.sarkilar, i, j); T.sayfa(true) };
E.nokta = () => { };
