/* SIGDAE · componente de mapa vectorial (SVG, sin teselas externas).
   Usa window.GEO (js/geo-lima.js). Script clásico: expone window.MAPA. */
(function(){
'use strict';
const G=window.GEO,P=G.proy;
const xy=(lat,lon)=>[(lon-P.lon0)*P.cos*P.k,(P.lat0-lat)*P.k];
const VISTAS={
  centro:{x:120,y:250,w:640,h:720},      /* los 10 distritos de Lima centro */
  nucleo:{x:330,y:500,w:330,h:300},      /* Cercado, Breña, Rímac */
  todo:{x:-260,y:-60,w:1500,h:1500}
};
const MOD={ /* orden fijo, validado (DISENO.md §2) */
  'Cobro de cupos':{c:'#13805F',i:'store',v:'--m-cupos'},
  'Extorsión a transportistas':{c:'#3A6FC4',i:'bus',v:'--m-transp'},
  'Amenaza telefónica':{c:'#B58A1E',i:'phone-incoming',v:'--m-tel'},
  'Amenaza por redes':{c:'#C2410C',i:'message-square-warning',v:'--m-redes'},
  'Préstamo gota a gota':{c:'#4B5563',i:'hand-coins',v:'--tx2'}};
const modDe=m=>MOD[m]||MOD['Cobro de cupos'];
const NS='http://www.w3.org/2000/svg';

/* capa base: distritos vecinos tenues + 10 distritos de Lima centro */
function base(opc={}){
  const sel=opc.sel||'';
  let s=opc.ctx===false?'':G.contexto.map(d=>`<path class="ctx" d="${d.d}"/>`).join('');
  s+=G.centro.map(d=>`<path class="dis${d.n===sel?' sel':''}" d="${d.d}"><title>${d.n}</title></path>`).join('');
  return s}
function nombres(u,cls='nom'){
  return G.centro.map(d=>`<text class="${cls}" x="${d.c[0]}" y="${d.c[1]}" text-anchor="middle" font-size="${10*u}" letter-spacing="${1.2*u}">${d.n}</text>`).join('')}
/* forma de pin en píxeles de pantalla; se escala con u (unidades SVG por píxel) */
const PIN='M0 0C-4 -6 -11 -11.5 -11 -19.5a11 11 0 0 1 22 0C11 -11.5 4 -6 0 0z';
function pinSVG(x,y,u,m,extra=''){const d=modDe(m);
  return `<g transform="translate(${x} ${y}) scale(${u})"${extra}><path class="gota" d="${PIN}" fill="${d.c}" stroke="#fff" stroke-width="1.6"/><use href="#i-${d.i}" x="-6.5" y="-26" width="13" height="13" fill="none" stroke="#fff" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></g>`}

/* mini-mapa estático (portadas, drawer, catálogos) */
function mini(opc){
  const v=opc.vista||VISTAS.centro,w=opc.ancho||400,u=v.w/w;
  let s=`<svg viewBox="${v.x} ${v.y} ${v.w} ${v.h}" preserveAspectRatio="${opc.par||'xMidYMid slice'}" aria-hidden="true" focusable="false" class="${opc.cls||''}">`;
  s+=`<rect class="mar" x="${v.x-2000}" y="${v.y-2000}" width="${v.w+4000}" height="${v.h+4000}"/>`+base(opc);
  if(opc.nombres)s+=nombres(u*(opc.fNom||1));
  (opc.calor||[]).forEach((c,i)=>{s+=`<circle cx="${c.x}" cy="${c.y}" r="${c.r}" fill="url(#cm-${opc.id}-${i})"/><defs><radialGradient id="cm-${opc.id}-${i}"><stop offset="0" stop-color="${c.c}" stop-opacity=".6"/><stop offset="1" stop-color="${c.c}" stop-opacity="0"/></radialGradient></defs>`});
  (opc.puntos||[]).forEach(p=>{s+=pinSVG(p.x,p.y,u*(opc.escPin||1),p.mod)});
  (opc.marcas||[]).forEach(p=>{s+=`<circle cx="${p.x}" cy="${p.y}" r="${5*u}" fill="${p.c||'#005643'}" stroke="#fff" stroke-width="${2*u}"/>`});
  return s+'</svg>'}

/* mapa interactivo: zoom, arrastre, agrupación de puntos, capa de calor */
function crear(el,opc){
  const st={v:{...(opc.vista||VISTAS.centro)},ini:{...(opc.vista||VISTAS.centro)},sel:null,selSec:opc.selSec??null};
  el.classList.add('mapa-w');
  el.innerHTML=`<svg role="group" aria-label="${opc.etiqueta||'Mapa'}"><rect class="mar" x="-3000" y="-3000" width="8000" height="8000"/><g class="capa-base">${base(opc)}</g><g class="capa-nom"></g><g class="capa-calor"></g><g class="capa-pts"></g><g class="capa-et"></g></svg>
   ${opc.zoom===false?'':`<div class="zoom"><button type="button" data-z="1" aria-label="Acercar"><svg class="i" aria-hidden="true"><use href="#i-plus"/></svg></button><button type="button" data-z="-1" aria-label="Alejar"><svg class="i" aria-hidden="true"><use href="#i-minus"/></svg></button><button type="button" data-z="0" aria-label="Volver a la vista inicial"><svg class="i s16" aria-hidden="true"><use href="#i-maximize"/></svg></button></div>`}
   <div class="mapa-tip" role="status" aria-live="polite"></div>${opc.extra||''}`;
  const svg=el.querySelector('svg'),tip=el.querySelector('.mapa-tip');
  const gN=svg.querySelector('.capa-nom'),gC=svg.querySelector('.capa-calor'),gP=svg.querySelector('.capa-pts'),gE=svg.querySelector('.capa-et');
  const u=()=>st.v.w/Math.max(el.clientWidth,1);
  function ajustar(){ /* conserva la proporción del contenedor */
    const r=el.clientHeight/Math.max(el.clientWidth,1),cx=st.v.x+st.v.w/2,cy=st.v.y+st.v.h/2;
    if(st.v.h/st.v.w<r){st.v.h=st.v.w*r}else{st.v.w=st.v.h/r}st.v.x=cx-st.v.w/2;st.v.y=cy-st.v.h/2;
    svg.setAttribute('viewBox',`${st.v.x} ${st.v.y} ${st.v.w} ${st.v.h}`)}
  function mostrarTip(x,y,html){const r=svg.getBoundingClientRect();tip.innerHTML=html;tip.style.left=((x-st.v.x)/st.v.w*r.width)+'px';tip.style.top=((y-st.v.y)/st.v.h*r.height)+'px';tip.classList.add('ver')}
  const ocultarTip=()=>tip.classList.remove('ver');
  function pintar(){
    if(!el.clientWidth||!el.clientHeight)return; /* oculto o sin tamaño: se pinta al aparecer (ResizeObserver) */
    ajustar();const k=u();
    gN.innerHTML=nombres(k);
    /* calor por sector */
    gC.innerHTML=opc.calor!==false&&st.calor!==false?(opc.sectores||[]).map(s=>{const r=s.n?22+Math.sqrt(s.n)*8:14;
      return `<g class="calor-s${st.selSec===s.s?' sel':''}" data-s="${s.s}" tabindex="0" role="button" aria-label="Sector ${s.s}, ${s.n} denuncias">
       <defs><radialGradient id="cg${s.s}"><stop offset="0" stop-color="${s.c}" stop-opacity=".55"/><stop offset=".7" stop-color="${s.c}" stop-opacity=".18"/><stop offset="1" stop-color="${s.c}" stop-opacity="0"/></radialGradient></defs>
       <circle cx="${s.x}" cy="${s.y}" r="${r}" fill="url(#cg${s.s})"/><circle class="anillo-s" cx="${s.x}" cy="${s.y}" r="${r*.62}"/>
       </g>`}).join(''):'';
    /* rótulos de sector encima de todo, desplazados hacia arriba-derecha */
    gE.innerHTML=opc.calor!==false&&st.calor!==false?(opc.sectores||[]).map(s=>{const r=s.n?22+Math.sqrt(s.n)*8:14;return `<text class="et-s" x="${s.x+r*.5}" y="${s.y-r*.75}" font-size="${11*k}" stroke-width="${3.5*k}">S${s.s}${s.n!==''?' · '+s.n:''}</text>`}).join(''):'';
    /* puntos agrupados en una cuadrícula de 52 px de pantalla */
    let pts=st.pines===false?[]:(opc.puntos||[]);
    const celda=74*k,grupos=new Map();
    if(opc.agrupar!==false)pts.forEach(p=>{const key=Math.floor(p.x/celda)+':'+Math.floor(p.y/celda);(grupos.get(key)||grupos.set(key,[]).get(key)).push(p)});
    else pts.forEach((p,i)=>grupos.set(i,[p]));
    let h='';
    grupos.forEach(g=>{
      if(g.length===1){const p=g[0];h+=pinSVG(p.x,p.y,k,p.mod,` class="pt${st.sel===p?' sel':''}" tabindex="0" role="button" data-i="${pts.indexOf(p)}" aria-label="${p.etq||p.mod}"`);return}
      const x=g.reduce((a,p)=>a+p.x,0)/g.length,y=g.reduce((a,p)=>a+p.y,0)/g.length,r=(11+Math.min(Math.log2(g.length)*2.4,10))*k;
      const cuenta={};g.forEach(p=>cuenta[p.mod]=(cuenta[p.mod]||0)+1);const top=Object.entries(cuenta).sort((a,b)=>b[1]-a[1])[0][0];
      h+=`<g class="grupo" tabindex="0" role="button" data-x="${x}" data-y="${y}" data-n="${g.length}" data-top="${top}" aria-label="${g.length} denuncias agrupadas, mayoría ${top}. Acercar"><circle class="h" cx="${x}" cy="${y}" r="${r*1.32}"/><circle class="g" cx="${x}" cy="${y}" r="${r}" stroke-width="${2*k}"/><text x="${x}" y="${y+4.2*k}" text-anchor="middle" font-size="${12*k}">${g.length}</text></g>`});
    gP.innerHTML=h;
    opc.alPintar&&opc.alPintar(pts.length,grupos.size)}
  function zoom(f,cx,cy){const w=st.v.w/f,min=st.ini.w/10,max=st.ini.w*1.6;if(w<min||w>max)return;
    cx??=st.v.x+st.v.w/2;cy??=st.v.y+st.v.h/2;st.v={x:cx-(cx-st.v.x)/f,y:cy-(cy-st.v.y)/f,w,h:st.v.h/f};ocultarTip();pintar()}
  el.querySelectorAll('[data-z]').forEach(b=>b.onclick=()=>{const z=+b.dataset.z;if(!z){st.v={...st.ini};pintar()}else zoom(z>0?1.6:1/1.6)});
  /* arrastre */
  let arr=null;
  svg.addEventListener('pointerdown',e=>{if(e.button)return;arr={x:e.clientX,y:e.clientY,v:{...st.v},mov:false}});
  svg.addEventListener('pointermove',e=>{if(!arr)return;const dx=e.clientX-arr.x,dy=e.clientY-arr.y;if(!arr.mov&&Math.hypot(dx,dy)<5)return;
    if(!arr.mov){arr.mov=true;svg.setPointerCapture(e.pointerId);el.classList.add('arrastra');ocultarTip()}const k=u();st.v.x=arr.v.x-dx*k;st.v.y=arr.v.y-dy*k;svg.setAttribute('viewBox',`${st.v.x} ${st.v.y} ${st.v.w} ${st.v.h}`)});
  const soltar=e=>{if(arr&&arr.mov){el.classList.remove('arrastra');pintar();e.stopPropagation()}setTimeout(()=>arr=null)};
  svg.addEventListener('pointerup',soltar);svg.addEventListener('pointercancel',soltar);
  svg.addEventListener('dblclick',e=>{const r=svg.getBoundingClientRect();zoom(2,st.v.x+(e.clientX-r.left)/r.width*st.v.w,st.v.y+(e.clientY-r.top)/r.height*st.v.h)});
  /* selección y tooltips */
  function activar(t){
    const g=t.closest('.grupo'),p=t.closest('.pt'),c=t.closest('.calor-s');
    if(g){zoom(2.2,+g.dataset.x,+g.dataset.y);return true}
    if(p){const pt=(opc.puntos||[])[+p.dataset.i];st.sel=pt;if(opc.selSecDePunto!==false&&pt.sec!=null)st.selSec=pt.sec;pintar();opc.onPunto&&opc.onPunto(pt);return true}
    if(c){st.selSec=+c.dataset.s;pintar();opc.onSector&&opc.onSector(st.selSec);return true}}
  svg.addEventListener('click',e=>{if(arr&&arr.mov)return;activar(e.target)});
  svg.addEventListener('keydown',e=>{if((e.key==='Enter'||e.key===' ')&&activar(e.target)){e.preventDefault();
    const q=st.selSec!=null?svg.querySelector(`.calor-s[data-s="${st.selSec}"]`):null;(e.target.closest('.calor-s')&&q)&&q.focus()}});
  const tipDe=t=>{const g=t.closest('.grupo'),p=t.closest('.pt'),c=t.closest('.calor-s');
    if(g)return[+g.dataset.x,+g.dataset.y-16*u(),`<b>${g.dataset.n} denuncias</b><small>Mayoría: ${g.dataset.top} · clic para acercar</small>`];
    if(p){const pt=(opc.puntos||[])[+p.dataset.i];return[pt.x,pt.y-26*u(),opc.tip?opc.tip(pt):`<b>${pt.mod}</b>`]}
    if(c){const s=(opc.sectores||[]).find(x=>x.s===+c.dataset.s);return[s.x,s.y-10*u(),`<b>Sector ${s.s}</b><small>${s.n} denuncias${s.com?' · '+s.com:''}</small>`]}};
  ['pointerover','focusin'].forEach(ev=>svg.addEventListener(ev,e=>{if(arr&&arr.mov)return;const t=tipDe(e.target);t?mostrarTip(...t):ocultarTip()}));
  svg.addEventListener('pointerleave',ocultarTip);svg.addEventListener('focusout',ocultarTip);
  new ResizeObserver(()=>pintar()).observe(el);
  pintar();
  return{pintar,
    set(o){Object.assign(opc,o);if(o.selSec!==undefined)st.selSec=o.selSec;pintar()},
    capas(c){st.calor=c.calor;st.pines=c.pines;pintar()},
    estado:st}}

window.MAPA={xy,VISTAS,MOD,modDe,base,mini,crear,pinSVG,PIN};
})();
