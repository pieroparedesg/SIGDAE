// Regresion del cajon de expediente, en los cinco roles. Requiere la app en :8080 y playwright-core.
//   node regresion_cajon.mjs
// Solo lectura: se corta todo POST que no sea entrar o salir.
import { chromium } from 'playwright-core';

const B = process.env.SIGDAE_URL || 'http://localhost:8080';
const br = await chromium.launch({ executablePath: process.env.NAVEGADOR || 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe' });
let fallos = 0;
const ok = (c, q) => { if (!c) fallos++; console.log(c ? 'ok   ' : 'FALLO', q); };

async function entrar(rol) {
  const ctx = await br.newContext({ viewport: { width: 1366, height: 768 }, reducedMotion: 'reduce' });
  await ctx.route('**/*', r => r.request().method() === 'GET' || /\/(login|logout)$/.test(r.request().url()) ? r.continue() : r.abort());
  const p = await ctx.newPage();
  await p.goto(B + '/login');
  await p.locator('.cuenta', { hasText: rol }).click();
  await p.getByRole('button', { name: 'Ingresar' }).click();
  await p.waitForURL('**/inicio');
  return p;
}
const abierto = p => p.locator('.cajon').count();
// Un clic anterior puede dejar una navegacion en curso que interrumpa la siguiente: se espera y se reintenta.
async function ir(p, url) {
  for (let i = 0; ; i++) {
    try { await p.waitForLoadState('load'); return await p.goto(url); } catch (e) { if (i === 2) throw e; await p.waitForTimeout(500); }
  }
}

// Pulsa cada control (que no sea de expediente) recargando la pagina antes: ninguno puede abrir el cajon.
async function ajenos(p, rol, ruta) {
  const controles = 'button:visible:not([data-ver]), a[href]:visible:not([data-ver]), input:visible, select:visible, h1:visible';
  await ir(p, B + ruta);
  await p.waitForTimeout(250);
  ok(!await abierto(p), `${rol} ${ruta}: no se abre al cargar`);
  const n = await p.locator(controles).count();
  const malos = [];
  let pulsados = 0;
  for (let i = 0; i < n; i++) {
    await ir(p, B + ruta);
    const el = p.locator(controles).nth(i);
    if (!await el.count()) continue;
    const info = await el.evaluate(e => ({ nombre: (e.getAttribute('aria-label') || e.textContent || e.name || e.tagName).trim().slice(0, 40), fuera: e.matches('a[href^="http"], .saltar, .yo-salir') }));
    if (info.fuera) continue;
    if (!await el.click({ timeout: 1500 }).then(() => true).catch(() => false)) continue;
    pulsados++;
    await p.waitForTimeout(120);
    if (await abierto(p)) malos.push(info.nombre);
  }
  ok(!malos.length, `${rol} ${ruta}: ${pulsados} controles ajenos sin abrir el cajón${malos.length ? ' · lo abren: ' + malos.join(', ') : ''}`);
}

const PANTALLAS = {
  Mesa: ['/mesa/inicio', '/mesa', '/mesa?estado=OBSERVED', '/mesa?ver=31803', '/mesa/registrar'],
  Comisario: ['/comisario/inicio', '/comisario', '/comisario?ver=31902', '/comisario/detectives', '/comisario/denuncia/31902'],
  Detective: ['/detective/inicio', '/detective'],
  Analista: ['/analista/inicio', '/analista'],
  Admin: ['/admin/inicio', '/admin', '/admin/personal', '/admin/geografia'],
};

for (const [rol, rutas] of Object.entries(PANTALLAS)) {
  const p = await entrar(rol);
  for (const ruta of rutas) await ajenos(p, rol, ruta);

  // En las bandejas: el numero y «Ver detalle» si abren; X, Esc y clic fuera cierran y devuelven el foco.
  if (rol === 'Mesa' || rol === 'Comisario' || rol === 'Detective') {
    const lista = rol === 'Mesa' ? '/mesa' : rol === 'Detective' ? '/detective' : '/comisario?estado=ALL';
    for (const [nombre, sel] of [['número de expediente', 'tbody button.nro[data-ver]'], [rol === 'Detective' ? 'Abrir caso' : 'Ver detalle', 'tbody button.btn[data-ver]']]) {
      await ir(p, B + lista);
      const el = p.locator(sel).first();
      if (!await el.count()) { ok(false, `${rol}: no hay «${nombre}» en ${lista}`); continue; }
      for (const [como, cerrar] of [
        ['la X', () => p.locator('.cajon .x').click()],
        ['Esc', () => p.keyboard.press('Escape')],
        ['clic fuera', () => p.mouse.click(60, 400)],
      ]) {
        await el.click();
        await p.waitForSelector('.cajon [data-cajon]', { timeout: 5000 }).catch(() => {});
        const abre = await abierto(p) === 1;
        // un clic dentro del cajon no lo vuelve a abrir ni lo cierra
        await p.locator('.cajon .cj-h h2').click().catch(() => {});
        const sigue = await abierto(p) === 1;
        await cerrar();
        await p.waitForTimeout(150);
        const cerrado = !await abierto(p) && !await p.locator('.fondo').count();
        const foco = await el.evaluate(e => document.activeElement === e);
        const scroll = await p.evaluate(() => !document.body.classList.contains('capa-abierta'));
        ok(abre && sigue && cerrado && foco && scroll && !p.url().includes('ver='),
          `${rol}: ${nombre} abre; ${como} cierra, devuelve el foco y libera el scroll${abre ? '' : ' (no abrió)'}${foco ? '' : ' (foco perdido)'}`);
        // despues de cerrar, un boton ajeno hace lo suyo y no reabre
        await p.locator('#b-notif').click();
        ok(!await abierto(p) && await p.locator('#m-notif').isVisible(), `${rol}: tras cerrar, la campana abre sus avisos y no el cajón`);
        await p.keyboard.press('Escape');
      }
    }
    await ir(p, B + lista);
    await p.reload();
    ok(!await abierto(p), `${rol}: recargar no abre el cajón`);
  }
  await p.context().close();
}
await br.close();
console.log(fallos ? `${fallos} fallo(s)` : 'sin fallos');
process.exit(fallos ? 1 : 0);
