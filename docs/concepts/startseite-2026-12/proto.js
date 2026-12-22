// Klick-Entwürfe der Startseite. Keine App-Logik, nur zum Anschauen und für den Kindertest.
const REDUZIERT = matchMedia('(prefers-reduced-motion: reduce)');
const STERN = '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="#f0a818" stroke="#f0a818" stroke-width="2" stroke-linejoin="round" d="M12 2.8l2.8 6 6.500.8-4.800 4.500 1.200 6.500-5.700-3.200-5.700 3.200 1.200-6.500L2.700 9.600l6.500-.8z"/></svg>';
const KREISEL = '<svg viewBox="0 0 24 24" fill="none" stroke="#2a2018" stroke-width="2.600" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M19 12a7 7 0 1 1-2.200-5.100"/><path d="M19.500 3.500v4.500H15"/></svg>';
const RASTER = '<svg width="26" viewBox="0 0 24 24" fill="#f6ebcf" aria-hidden="true"><rect x="3" y="3" width="7.500" height="7.500" rx="1.800"/><rect x="13.500" y="3" width="7.500" height="7.500" rx="1.800"/><rect x="3" y="13.500" width="7.500" height="7.500" rx="1.800"/><rect x="13.500" y="13.500" width="7.500" height="7.500" rx="1.800"/></svg>';
const PUNKTE = '<svg width="22" viewBox="0 0 24 24" fill="#f6ebcf" aria-hidden="true"><circle cx="12" cy="5" r="2.200"/><circle cx="12" cy="12" r="2.200"/><circle cx="12" cy="19" r="2.200"/></svg>';
document.documentElement.style.setProperty('--korn', `url("data:image/svg+xml,${encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="180" height="180"><filter id="f"><feTurbulence type="fractalNoise" baseFrequency=".7" numOctaves="3"/><feColorMatrix values="0 0 0 0 .3 0 0 0 0 .2 0 0 0 0 .1 0 0 0 1.400 -.4"/></filter><rect width="180" height="180" filter="url(#f)"/></svg>')}")`);

const gruppe = n => n < 9 ? 1 : n < 19 ? 2 : n < 27 ? 3 : 4;
const laut = ([g, b]) => `<span class="lt"><span class="b">${b}</span><span class="g">${g}</span></span>`;
const tafel = (l, extra = '') => `<span class="pap n${l[1].length} t${gruppe(l[0])} ${extra}">${l[1].map(laut).join('')}</span>`;
const ansage = l => l[1].map(x => x[2].replace(' - ', ' ')).join(', ');
const zeichen = (l, z) => (z.fertig.has(l[0]) ? `<span class="mk">${STERN}</span>` : '') + (l[2] ? `<span class="rv">${KREISEL}</span>` : '');
const name = (l, z) => `aria-label="Lektion ${l[0]}: ${ansage(l)}${z.fertig.has(l[0]) ? ', geschafft' : ''}${z.jetzt === l[0] ? ', jetzt dran' : ''}"`;

// Abendlandschaft nach PathBackground: Himmel, Sterne, drei Hügel. laternen = wie viele, fern und klein.
let nr = 0;
function landschaft({ laternen = 2, hell = 1, tief = 0 } = {}) {
  const id = 'h' + nr++, r = i => { const x = Math.sin(i * 127.1 + 46) * 43758.5; return x - Math.floor(x); };
  const sterne = Array.from({ length: 54 }, (_, i) => `<circle cx="${(r(i) * 400).toFixed(1)}" cy="${(r(i + 90) * 470).toFixed(1)}" r="${(.6 + r(i + 40) * 1.1).toFixed(1)}" opacity="${(.2 + r(i + 7) * .5).toFixed(2)}"/>`).join('');
  const lat = [[52, 300, .62], [352, 214, .5], [318, 470, .7]].slice(0, laternen).map(([x, y, s]) => `<g transform="translate(${x} ${y}) scale(${s})" opacity=".75"><circle r="44" cy="14" fill="url(#${id}l)"/><path d="M-9 0h18l6 24q-15 7-30 0z" fill="#e9985a"/></g>`).join('');
  const baum = (x, y, s) => `<g transform="translate(${x} ${y}) scale(${s})" fill="#0e1b1f"><rect x="-3" y="-20" width="6" height="26"/><circle cy="-30" r="17"/><circle cx="-11" cy="-21" r="12"/><circle cx="10" cy="-20" r="11"/></g>`;
  return `<svg class="bg" viewBox="0 0 400 860" preserveAspectRatio="none" aria-hidden="true"><defs><linearGradient id="${id}" x2="0" y2="1"><stop stop-color="#1c1a42"/><stop offset=".4" stop-color="#342a60"/><stop offset=".62" stop-color="#7a4670"/><stop offset=".74" stop-color="#c47a5a"/><stop offset=".8" stop-color="#d99b69"/></linearGradient><radialGradient id="${id}l"><stop stop-color="#ffbe64" stop-opacity=".6"/><stop offset="1" stop-color="#ffbe64" stop-opacity="0"/></radialGradient></defs>
  <rect width="400" height="860" fill="url(#${id})"/><g fill="#f8f9f8">${sterne}</g>${lat}
  <g transform="translate(0 ${tief})"><path d="M0 652q110-52 220-26t180 14v260H0z" fill="#2b3f4f"/>${baum(40, 704, 1)}${baum(350, 690, .9)}<path d="M0 716q120-34 230-6t170-18v240H0z" fill="#1d3035"/>${baum(306, 760, 1.1)}${baum(92, 772, .85)}<path d="M0 790q130-34 240-10t160-14v180H0z" fill="#132327"/></g>
  ${hell < 1 ? `<rect width="400" height="860" fill="#12102b" opacity="${1 - hell}"/>` : ''}</svg>`;
}
const kopf = (z, suche) => `<div class="top">${STERN}<span>${z.punkte}</span><span class="sp"></span>${suche ? `<button data-suche aria-label="Alle Buchstaben">${RASTER}</button>` : ''}<span class="d">${PUNKTE}</span></div>`;
const hausbild = (x, y, s) => `<g transform="translate(${x} ${y}) scale(${s})"><rect x="-17" y="-24" width="34" height="24" fill="#6b4c55"/><path d="M-23-22Q-8-32 0-46 8-32 23-22z" fill="#33243a"/><path d="M-5 0v-11a5 5 0 0 1 10 0V0z" fill="#ffd58a"/><rect x="-14" y="-17" width="6" height="7" fill="#ffd58a"/><rect x="8" y="-17" width="6" height="7" fill="#ffd58a"/></g>`;

const bau = {
  // A: heutiger Pfad, aber Bildtafeln statt Klötze, aktuelle Tafel groß, Himmel leer
  A(z) {
    let y = 300; const p = LEKTIONEN.map((l, i) => { const x = l[0] === z.jetzt ? 200 : 200 + 104 * Math.sin(i * 1.7 + .4); const vor = l[0] === z.jetzt ? 62 : 0; if (i) y += 168 + vor + (LEKTIONEN[i - 1][0] === z.jetzt ? 62 : 0); return [x, y]; });
    const d = p.map(([x, y], i) => i ? `C${p[i - 1][0]} ${(p[i - 1][1] + y) / 2} ${x} ${(p[i - 1][1] + y) / 2} ${x} ${y}` : `M${x} ${y}`);
    const h = y + 260, j = LEKTIONEN.findIndex(l => l[0] === z.jetzt);
    return landschaft({ laternen: 1 }) + kopf(z) + `<div class="pf" data-zu="${p[j][1] - 372}"><div class="in" style="height:${h}px"><svg width="400" height="${h}" style="position:absolute" fill="none" stroke-linecap="round" stroke-width="9" stroke-dasharray="0 22" aria-hidden="true"><path d="${d.join('')}" stroke="#f8f9f8" opacity=".25"/><path d="${d.slice(0, j + 1).join('')}" stroke="#f0a818" opacity=".7"/>${hausbild(200, h - 60, 2)}</svg>` +
      LEKTIONEN.map((l, i) => `<button data-l="${l[0]}" class="${l[0] === z.jetzt ? 'ak' : ''}" ${name(l, z)} style="left:${p[i][0]}px;top:${p[i][1]}px">${l[0] === z.jetzt ? '<span class="hof"></span><span class="atem" style="display:block">' : ''}${tafel(l)}${l[0] === z.jetzt ? '</span>' : ''}${zeichen(l, z)}</button>`).join('') + '</div></div>';
  },
  // B: Karussell in der Abendlandschaft
  B(z) {
    const k = LEKTIONEN.map((l, i) => { const x = 6 + i * 9.6 + (gruppe(l[0]) - 1) * 3.4, f = z.fertig.has(l[0]); return `<circle data-p="${l[0]}" cx="${x}" cy="22" r="${f ? 3.6 : 2.8}" fill="${f ? '#ffd27a' : '#f6ebcf'}" opacity="${f ? 1 : .4}"/>`; }).join('');
    return landschaft({ laternen: 2 }) + kopf(z, true) + `<div class="kar" tabindex="-1" data-karte="${z.jetzt}">` + LEKTIONEN.map(l => `<button data-l="${l[0]}" ${name(l, z)}>${l[0] === z.jetzt ? '<span class="hof"></span>' : ''}${tafel(l, l[0] === z.jetzt ? 'atem' : '')}${zeichen(l, z)}</button>`).join('') + `</div><svg class="kette" viewBox="0 0 352 40" aria-hidden="true">${k}<circle class="hier" cy="22" r="8" fill="none" stroke="#fff3c4" stroke-width="2.500"/>${hausbild(342, 30, .52)}</svg>`;
  },
  // C: Buchstabenhaus, alle 34 auf einen Blick
  C(z) {
    return landschaft({ laternen: 0, hell: .75, tief: 30 }) + kopf(z) + `<svg class="bg" viewBox="0 0 400 860" aria-hidden="true"><rect x="290" y="84" width="30" height="70" fill="#4a3444"/><path d="M0 178Q130 150 200 78 270 150 400 178z" fill="#33243a"/><circle cx="200" cy="138" r="15" fill="#ffd58a"/><path d="M200 123v30M185 138h30" stroke="#33243a" stroke-width="3"/></svg><div class="haus">` +
      LEKTIONEN.map(l => `<button data-l="${l[0]}" class="${l[0] === z.jetzt ? 'ak' : z.fertig.has(l[0]) ? 'fe' : ''} ${l[1].length > 2 ? 'v' : ''}" ${name(l, z)}>${l[1].map(laut).join('')}</button>`).join('') + '<span class="tuer"></span></div>';
  },
  // D: eine große Laterne, darunter die Kette mit allen anderen
  D(z) {
    const l = LEKTIONEN[(z.zeig || z.jetzt) - 1];
    return landschaft({ laternen: 0, hell: .85 }) + kopf(z) + `<button class="gr" data-l="${l[0]}" ${name(l, z)}><span class="hof" style="inset:-70px"></span><i></i>${tafel(l, 'atem')}${zeichen(l, z)}</button><svg class="bg" viewBox="0 0 400 860" aria-hidden="true"><path d="M0 588Q200 606 400 584" fill="none" stroke="#f6ebcf" stroke-opacity=".5" stroke-width="3"/></svg><div class="lk" data-kette="${l[0]}">` +
      LEKTIONEN.map((x, i) => `<button data-w="${x[0]}" class="${x[0] === l[0] ? 'an' : ''}" style="--h:${[0, 8, 3, 10, 5][i % 5]}" ${name(x, z)}>${tafel(x)}${zeichen(x, z)}</button>`).join('') + '</div>';
  }
};
const stand = n => ({ jetzt: n, fertig: new Set(Array.from({ length: n - 1 }, (_, i) => i + 1)), punkte: n === 1 ? 0 : 148 });

// Suche: Anlauttabelle in ABC-Folge, springt zur ersten Lektion, die den Laut einführt
const LAUTE = (() => { const m = new Map(); LEKTIONEN.forEach(l => l[1].forEach(x => m.has(x[0]) || m.set(x[0], [x, l[0]]))); return [...m.values()].sort((a, b) => a[0][0].localeCompare(b[0][0], 'de')); })();
const suche = () => `<div class="abc"><button class="x" data-zu-suche aria-label="Schließen"><svg viewBox="0 0 24 24" stroke="currentColor" stroke-width="3" stroke-linecap="round" aria-hidden="true"><path d="M5 5l14 14M19 5L5 19"/></svg></button>${LAUTE.map(([x, n]) => `<button class="pap lt k t${gruppe(n)}" data-sprung="${n}" aria-label="${x[2]}">${laut(x).replace('class="lt"', 'style="display:contents"')}</button>`).join('')}</div>`;

function sagen(t, ton) {
  if (!ton || !window.speechSynthesis) return;
  try { speechSynthesis.cancel(); const u = new SpeechSynthesisUtterance(t); u.lang = 'de-DE'; u.rate = .85; speechSynthesis.speak(u); } catch (e) { /* ohne Stimme bleibt der Untertitel */ }
}

// Setzt einen Entwurf in ein .ph-Element. opt: live (bedienbar), ton, hoert(text), offen (Suche von Anfang an)
function telefon(ph, art, n, opt = {}) {
  let z = stand(n);
  const st = document.createElement('div'); st.className = 'st' + (opt.live ? ' live' : ''); if (!opt.live) st.inert = true;
  ph.replaceChildren(st);
  const mass = () => ph.style.setProperty('--s', ph.clientWidth / 400);
  ph._ro?.disconnect(); ph._ro = new ResizeObserver(mass); ph._ro.observe(ph); mass();
  const hoert = t => { opt.hoert?.(t); sagen(t, opt.ton); };
  let mitte = 0, warte;
  const kar = () => st.querySelector('.kar');
  const zuKarte = (i, sanft) => kar().scrollTo({ left: (i - 1) * 292, behavior: sanft && !REDUZIERT.matches ? 'smooth' : 'instant' });
  function rollen() {
    const k = kar(), m = k.scrollLeft / 292 + 1;
    [...k.children].forEach((c, i) => { const a = Math.min(1, Math.abs(i + 1 - m)); c.style.setProperty('--k', 1 - a * .12); c.style.setProperty('--o', 1 - a * .28); });
    const i = Math.max(1, Math.min(34, Math.round(m))), p = st.querySelector(`[data-p="${i}"]`), h = st.querySelector('.hier');
    h.setAttribute('cx', p.getAttribute('cx'));
    clearTimeout(warte);
    if (i !== mitte) warte = setTimeout(() => { if (mitte && opt.live) hoert(ansage(LEKTIONEN[i - 1])); mitte = i; }, mitte ? 350 : 0);
  }
  function zeichne(neu) {
    st.innerHTML = bau[art](z); mitte = 0;
    if (neu) st.querySelector(`[data-l="${neu}"]`)?.classList.add('neu');
    if (art === 'A') { const p = st.querySelector('.pf'); p.scrollTop = +p.dataset.zu; }
    if (art === 'B') { const k = kar(); zuKarte(neu || z.jetzt); rollen(); k.addEventListener('scroll', rollen, { passive: true }); ziehen(k); if (neu && neu !== z.jetzt) setTimeout(() => kar() === k && zuKarte(z.jetzt, true), 1300); }
    if (art === 'B' && opt.live && !neu && z.jetzt === 1) { const k = kar(), io = new IntersectionObserver(e => { if (e[0].isIntersecting) { k.classList.add('z'); io.disconnect(); } }, { threshold: .7 }); io.observe(ph); }
    if (art === 'D') { const k = st.querySelector('.lk'); k.scrollLeft = (k.dataset.kette - 1) * 106 - 148; ziehen(k); }
  }
  // Mit der Maus ziehen wie mit dem Finger
  let gezogen = false;
  function ziehen(k) {
    k.addEventListener('pointerdown', e => {
      if (e.pointerType !== 'mouse') return; gezogen = false;
      const x = e.clientX, s = k.scrollLeft, f = ph.clientWidth / 400;
      const mv = q => { if (Math.abs(q.clientX - x) > 6) { gezogen = true; k.style.scrollSnapType = 'none'; k.scrollLeft = s - (q.clientX - x) / f; } };
      const up = q => { removeEventListener('pointermove', mv); removeEventListener('pointerup', up); if (gezogen && art === 'B') { const dx = q.clientX - x, ziel = Math.round(s / 292 + 1 + (Math.abs(dx) > 40 ? -Math.sign(dx) * Math.max(1, Math.round(Math.abs(dx) / f / 292)) : 0)); zuKarte(Math.max(1, Math.min(34, ziel)), true); setTimeout(() => k.style.scrollSnapType = '', 500); } setTimeout(() => gezogen = false, 50); };
      addEventListener('pointermove', mv); addEventListener('pointerup', up);
    });
  }
  function oeffne(i) {
    const l = LEKTIONEN[i - 1]; hoert(ansage(l));
    st.insertAdjacentHTML('beforeend', `<button class="off" data-ende="${i}" aria-label="Lektion beenden">${tafel(l)}<span>Hier beginnt die Lektion.<br>Tippen = geschafft, zurück zur Auswahl</span></button>`);
  }
  if (opt.live) st.addEventListener('click', e => {
    const b = e.target.closest('button'); if (!b || gezogen) return; const d = b.dataset;
    if (d.ende) { const i = +d.ende; z.fertig.add(i); z.punkte += 12; z.zeig = 0; if (i >= z.jetzt) { let w = i + 1; while (z.fertig.has(w)) w++; z.jetzt = Math.min(34, w); } zeichne(i); hoert(ansage(LEKTIONEN[z.jetzt - 1])); }
    else if (d.l) { if (art === 'B' && +d.l !== Math.round(kar().scrollLeft / 292 + 1)) zuKarte(+d.l, true); else oeffne(+d.l); }
    else if (d.w) { z.zeig = +d.w; zeichne(); hoert(ansage(LEKTIONEN[d.w - 1])); }
    else if ('suche' in d) st.insertAdjacentHTML('beforeend', suche());
    else if ('zuSuche' in d) st.querySelector('.abc').remove();
    else if (d.sprung) { st.querySelector('.abc').remove(); zuKarte(+d.sprung, false); }
  });
  zeichne();
  if (opt.offen) st.insertAdjacentHTML('beforeend', suche());
  if (opt.live) opt.hoert?.(ansage(LEKTIONEN[z.jetzt - 1]));
  return { start: () => hoert(ansage(LEKTIONEN[z.jetzt - 1])) };
}
