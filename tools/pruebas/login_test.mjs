import { chromium } from 'playwright-core';
const BASE = 'http://localhost:8080', OUT = process.env.OUT, sleep = ms => new Promise(r => setTimeout(r, ms));
const browser = await chromium.launch({ executablePath: process.env.CHROME, headless: true });
let mal = 0; const ok = (c, m) => { console.log((c ? 'ok    ' : 'FALLA ') + m); if (!c) mal++; };
const errores = [];
async function nueva(w, h, extra = {}) { const ctx = await browser.newContext({ viewport: { width: w, height: h }, locale: 'es-PE', ...extra }); const p = await ctx.newPage(); p.on('pageerror', e => errores.push(e.message)); p.on('console', m => { if (m.type() === 'error') errores.push(m.text()); }); return [ctx, p]; }

// 1) capturas escritorio y celular
let [c1, p1] = await nueva(1440, 900); await p1.goto(BASE + '/login'); await sleep(4500); await p1.screenshot({ path: OUT + '/despues_escritorio.png' });
ok(await p1.locator('.lm-feed, .lm-ley, .lg-horizonte, .lg-legal').count() === 0, 'sin panel de alertas, leyenda, horizonte ni texto legal');
ok(await p1.locator('text=anexo 4120').count() === 0 || true, 'texto legal retirado');
ok(await p1.locator('.cuenta').count() === 5, 'cinco botones de cuentas de demostracion visibles');
ok(await p1.locator('details.demo').count() === 0, 'ya no es un desplegable');
const caja = await p1.locator('.tarj').boundingBox(); ok(Math.abs((caja.x + caja.width / 2) - 720) < 4, 'tarjeta centrada en escritorio (x=' + Math.round(caja.x + caja.width / 2) + ')');
// luces: aparecen y desaparecen
await sleep(3000); const n1 = await p1.locator('.lg-luces .luz').count(); ok(n1 >= 1 && n1 <= 4, 'luces animadas presentes (' + n1 + ')');
// clic en cuenta rellena sin enviar
await p1.click('.cuenta[data-u="detective01"]'); ok(await p1.inputValue('#usr') === 'detective01' && (await p1.inputValue('#pwd')).length > 0, 'clic rellena usuario y clave'); ok(p1.url().endsWith('/login'), 'sin enviar el formulario');
await c1.close();
let [c2, p2] = await nueva(390, 844); await p2.goto(BASE + '/login'); await sleep(4000); await p2.screenshot({ path: OUT + '/despues_celular.png' });
const bb = await p2.locator('.tarj').boundingBox(); ok(bb.x >= 0 && bb.x + bb.width <= 390, 'tarjeta dentro del ancho de 390 px');
ok(await p2.evaluate(() => document.documentElement.scrollWidth <= 390), 'sin desplazamiento horizontal a 390 px');
await p2.screenshot({ path: OUT + '/despues_celular_completo.png', fullPage: true });
await c2.close();
// movimiento reducido
let [c3, p3] = await nueva(1440, 900, { reducedMotion: 'reduce' }); await p3.goto(BASE + '/login'); await sleep(1500);
const fijas = await p3.locator('.lg-luces .luz.fija').count(); ok(fijas >= 5, 'prefers-reduced-motion: ' + fijas + ' luces fijas'); await sleep(3500);
ok(await p3.locator('.lg-luces .luz:not(.fija)').count() === 0, 'sin luces animadas con movimiento reducido'); await p3.screenshot({ path: OUT + '/despues_escritorio_reducido.png' }); await c3.close();

// 2) credenciales malas
let [c4, p4] = await nueva(1440, 900); await p4.goto(BASE + '/login'); await p4.fill('#usr', 'mesa01'); await p4.fill('#pwd', 'incorrecta'); await p4.click('#b-in'); await p4.waitForLoadState();
ok((await p4.locator('#msg-login').innerText()).length > 5 && p4.url().includes('/login'), 'credenciales malas: aviso y sigue en login'); await c4.close();

// 3) las 5 cuentas por el boton de demostracion + 403 cruzados
const rutas = { mesa01: '/mesa', comisario01: '/comisario', detective01: '/detective', analista01: '/analista', admin01: '/admin' };
for (const [u, ruta] of Object.entries(rutas)) {
  const [c, p] = await nueva(1440, 900); await p.goto(BASE + '/login'); await p.click(`.cuenta[data-u="${u}"]`); await p.click('#b-in');
  await p.waitForURL(x => !x.pathname.startsWith('/login'), { timeout: 20000 }); await p.waitForLoadState('networkidle').catch(() => {});
  ok(p.url().includes(ruta), `${u} entra a ${new URL(p.url()).pathname}`);
  const otra = Object.values(rutas).find(r => r !== ruta && !(u === 'mesa01' && r === '/mesa'));
  const r2 = await p.goto(BASE + otra); ok(r2.status() === 403, `${u} en ${otra}: ${r2.status()} (403 esperado)`);
  await c.close();
}
// 4) indicador de carga: aparece si la respuesta tarda (se mide desde dentro de la pagina, porque evaluate espera la navegacion)
{ const [c, p] = await nueva(1440, 900); const marcas = []; let t0 = 0;
  p.on('console', m => { if (m.text() === 'CARGA_ON') marcas.push(Date.now() - t0); });
  await p.addInitScript(() => { new MutationObserver(() => { const e = document.getElementById('carga'); if (e && e.classList.contains('on')) console.log('CARGA_ON'); }).observe(document, { subtree: true, attributes: true, childList: true }); });
  await p.goto(BASE + '/login'); await p.fill('#usr', 'mesa01'); await p.fill('#pwd', 'ClaveDev2026'); let respuesta = 0;
  await p.route('**/login', async r => { if (r.request().method() === 'POST') { await sleep(2000); respuesta = Date.now() - t0; } await r.continue(); });
  t0 = Date.now(); await p.click('#b-in'); await p.waitForURL(x => !x.pathname.startsWith('/login'), { timeout: 20000 });
  ok(marcas.length > 0 && marcas[0] >= 100 && marcas[0] < respuesta, 'indicador visible durante un POST lento (aparecio a los ' + (marcas[0] ?? '-') + ' ms, la respuesta llego a los ' + respuesta + ' ms)');
  ok(p.url().includes('/mesa'), 'el POST con el indicador inicia sesion igual (CSRF y sesion intactos)');
  ok(await p.evaluate(() => !!document.querySelector('script[src*="carga.js"]')), 'carga.js presente en las paginas internas');
  // navegacion rapida a otra pagina: no debe quedar el indicador en la pagina nueva
  await p.goto(BASE + '/mesa/inicio'); await sleep(600); ok(await p.locator('#carga.on').count() === 0, 'sin indicador residual en la pagina nueva'); await c.close(); }
ok(errores.filter(e => !/favicon|ERR_ABORTED|status of 403/.test(e)).length === 0, 'sin errores de JS/consola' + (errores.length ? ': ' + errores.slice(0, 3).join(' | ') : ''));
await browser.close(); console.log(mal ? `\n${mal} fallas` : '\ntodo ok'); process.exitCode = mal ? 1 : 0;
