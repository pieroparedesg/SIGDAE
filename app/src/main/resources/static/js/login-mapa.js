/* SIGDAE · mapa vivo de la pantalla de inicio de sesión.
   Es ambiente: decorativo (aria-hidden), barato en CPU, se pausa con la pestaña oculta
   y respeta prefers-reduced-motion (alertas ya colocadas, nada se mueve). */
(function(){
'use strict';
const G=window.GEO;
const $=s=>document.querySelector(s);
const reducido=matchMedia('(prefers-reduced-motion: reduce)');
const movil=matchMedia('(max-width: 600px)');
const R={x:150,y:300,w:600,h:640}; /* región que debe quedar a la vista */
const dist=n=>G.centro.find(d=>d.n===n);

const TIPOS=[
 ['Cobro de cupos','Bodega','store'],['Extorsión a transportistas','Paradero de mototaxis','bus'],
 ['Amenaza telefónica','Clínica dental','phone-incoming'],['Amenaza por redes','Pollería','message-square-warning'],
 ['Cobro de cupos','Puesto de mercado','store'],['Extorsión a transportistas','Empresa de combis','bus'],
 ['Cobro de cupos','Ferretería','store'],['Amenaza telefónica','Colegio particular','phone-incoming'],
 ['Cobro de cupos','Obra en construcción','hand-coins'],['Amenaza por redes','Gimnasio','message-square-warning'],
 ['Cobro de cupos','Taller mecánico','store'],['Amenaza telefónica','Botica','phone-incoming']];
const LUGARES=['Cercado de Lima','Breña','Rímac','San Martín de Porres','La Victoria','Cercado de Lima','Independencia','Jesús María','Lince','Pueblo Libre','San Miguel','Cercado de Lima','Breña','La Victoria','Rímac'];
const CALOR=[['Cercado de Lima',30,-40,11,0],['La Victoria',-20,-30,13,2.5],['San Martín de Porres',30,40,12,5],['Breña',0,-10,10,7.5],['Rímac',-10,10,14,4]];

let svg,gAl,gPat,ruta,largo=0,pos=0,raf=0,tUlt=0,timer=0,activo=false,n=0,minuto=0;
let cont={al:38,zo:5,pa:12};
const feed=[];
let semilla=7;const azar=()=>(semilla=(semilla*16807)%2147483647)/2147483647;

function punto(nombre){const d=dist(nombre),p=document.querySelector(`.lm [data-d="${nombre}"]`);
  for(let i=0;i<12;i++){const x=d.c[0]+(azar()-.5)*70,y=d.c[1]+(azar()-.5)*70;if(!p||!p.isPointInFill||p.isPointInFill(new DOMPoint(x,y)))return[x,y]}
  return d.c}

function construir(){
  const cont=$('#lm');
  let s=`<svg id="lm-svg" preserveAspectRatio="none" focusable="false"><defs>
   <radialGradient id="lm-calor"><stop offset="0" stop-color="#F05252" stop-opacity=".75"/><stop offset=".45" stop-color="#C5A059" stop-opacity=".35"/><stop offset="1" stop-color="#C5A059" stop-opacity="0"/></radialGradient>
   <radialGradient id="lm-luz"><stop offset="0" stop-color="#fff" stop-opacity=".5"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient></defs>
   <rect class="mar" x="-4000" y="-4000" width="9000" height="9000"/><g>`;
  for(let x=-1000;x<=2000;x+=60)s+=`<line class="rejilla" x1="${x}" y1="-1000" x2="${x}" y2="2200"/>`;
  for(let y=-1000;y<=2200;y+=60)s+=`<line class="rejilla" x1="-1000" y1="${y}" x2="2000" y2="${y}"/>`;
  s+='</g>'+G.contexto.map(d=>`<path class="ctx" d="${d.d}"/>`).join('');
  s+=G.centro.map((d,i)=>`<path class="dis${i%2?' d2':''}" data-d="${d.n}" d="${d.d}"/>`).join('');
  s+=G.contexto.filter(d=>['San Juan De Lurigancho','Callao','San Isidro','Los Olivos','Comas','El Agustino','Miraflores','Santa Anita','Bellavista','Surquillo'].includes(d.n))
     .map(d=>`<text class="nom c" x="${d.c[0]}" y="${d.c[1]}" text-anchor="middle">${d.n.replace(' De ',' de ')}</text>`).join('');
  s+=G.centro.map(d=>`<text class="nom" x="${d.c[0]}" y="${d.c[1]+4}" text-anchor="middle">${d.n}</text>`).join('');
  /* ruta del patrullero: Av. Alfonso Ugarte → Plaza Dos de Mayo → Av. Grau → Av. Abancay → Rímac (aprox.) */
  s+=`<path class="ruta" id="lm-ruta" d="M300 520 C360 560 400 600 430 650 S470 720 520 730 S600 700 640 660 S620 600 590 580 S520 560 480 600 S420 690 400 760 S430 840 520 850 S600 800 610 760"/>`;
  s+=`<g id="lm-calor">${CALOR.map(([n,dx,dy,dur,d])=>{const c=dist(n).c;return `<circle class="calor" cx="${c[0]+dx}" cy="${c[1]+dy}" r="${60+azar()*30}" fill="url(#lm-calor)" style="--dur:${dur}s;--d:-${d}s"/>`}).join('')}</g>`;
  s+=`<g id="lm-al"></g><g id="lm-pat" class="patrulla"><circle r="26" fill="url(#lm-luz)"/><g id="lm-auto"><image href="ilustraciones/patrullero.svg" x="-30" y="-26" width="60" height="33"/><circle class="patrulla-luz" cx="-7.9" cy="-17.9" r="2.3" fill="#F05252"/><circle class="patrulla-luz b" cx="-3.4" cy="-17.9" r="2.3" fill="#3B82F6"/></g></g></svg>`;
  cont.innerHTML=s;
  svg=$('#lm-svg');gAl=$('#lm-al');gPat=$('#lm-pat');ruta=$('#lm-ruta');largo=ruta.getTotalLength();
  ajustar();addEventListener('resize',ajustar,{passive:true})}

function ajustar(){if(!svg)return;const W=innerWidth,H=innerHeight;let s,lx,ty;
  if(W<=820){s=Math.max(W/R.w,H/R.h)*.8;lx=(W-R.w*s)/2;ty=(H-R.h*s)/2}
  else{const Lp=W>1100?Math.min(560,W*.42):Math.min(520,W*.5),Aw=W-Lp-40;s=Math.min(Aw/R.w,(H-40)/R.h)*.86;lx=Lp+(Aw-R.w*s)/2;ty=(H-R.h*s)/2}
  svg.setAttribute('viewBox',`${R.x-lx/s} ${R.y-ty/s} ${W/s} ${H/s}`)}

function nuevaAlerta(inmediata){
  const t=TIPOS[n%TIPOS.length],lugar=LUGARES[n%LUGARES.length],alta=n%3===1;n++;minuto++;
  const [x,y]=punto(lugar),col=alta?'#E5484D':'#C5A059';
  const g=document.createElementNS('http://www.w3.org/2000/svg','g');
  g.setAttribute('transform',`translate(${x.toFixed(1)} ${y.toFixed(1)})`); /* el translate va fuera: la animación usa transform */
  g.innerHTML=`<g class="alerta"><ellipse class="onda" cx="0" cy="0" rx="12" ry="5" stroke="${col}"/><ellipse class="onda" cx="0" cy="0" rx="12" ry="5" stroke="${col}" style="animation-delay:1.2s"/><path d="M0 0C-4 -6 -10 -11 -10 -18a10 10 0 0 1 20 0C10 -11 4 -6 0 0z" fill="${col}" stroke="#00241C" stroke-width="1.5"/><circle cy="-18" r="3.6" fill="#00241C"/></g>`;
  gAl.appendChild(g);
  const max=movil.matches?4:7,todas=gAl.children;
  [...todas].forEach((a,i)=>{if(i<todas.length-2)a.firstChild.classList.add('vieja');a.querySelectorAll('.onda').forEach(o=>{if(i<todas.length-1)o.remove()})});
  while(gAl.children.length>max)gAl.firstChild.remove();
  feed.unshift({t,lugar,alta,min:minuto});feed.length=Math.min(feed.length,5);
  if(!inmediata){cont.al++;if(n%4===0)cont.zo=4+(n%3);if(n%5===0)cont.pa=11+(n%4)}
  pintarFeed()}

function pintarFeed(){
  const L=$('#lm-lista');if(!L)return;
  L.innerHTML=feed.map((f,i)=>{const h=minuto-f.min;return `<li class="${f.alta?'alta':''}" style="${i?'animation:none':''}"><span class="ico"><svg class="i s16" aria-hidden="true"><use href="#i-${f.alta?'siren':f.t[2]}"/></svg></span><span><b>${f.t[0]}</b> · ${f.t[1]}<small>${f.lugar} · ${h<1?'ahora':h===1?'hace 1 min':'hace '+h+' min'}${f.alta?' · prioridad alta':''}</small></span></li>`}).join('');
  $('#lm-c-al').textContent=cont.al;$('#lm-c-zo').textContent=cont.zo;$('#lm-c-pa').textContent=cont.pa}

/* patrullero: ~30 cuadros por segundo, solo transform */
function mover(ts){raf=requestAnimationFrame(mover);if(ts-tUlt<33)return;const dt=Math.min(ts-tUlt,100);tUlt=ts;
  const ant=ruta.getPointAtLength(pos);pos=(pos+dt*.028)%largo;const p=ruta.getPointAtLength(pos);gPat.setAttribute('transform',`translate(${p.x.toFixed(1)} ${p.y.toFixed(1)})`);
  const izq=p.x<ant.x-.01;if(izq!==mover.izq){mover.izq=izq;$('#lm-auto').setAttribute('transform',izq?'scale(-1 1)':'')}}

function programar(){clearTimeout(timer);timer=setTimeout(()=>{if(activo&&!document.hidden){nuevaAlerta()}programar()},2900)}

function iniciar(){
  if(!svg)construir();
  activo=true;$('#login').classList.remove('pausado');
  if(!gAl.children.length){for(let i=0;i<(reducido.matches?7:3);i++)nuevaAlerta(true)}
  if(reducido.matches){const p=ruta.getPointAtLength(largo*.42);gPat.setAttribute('transform',`translate(${p.x} ${p.y})`);return}
  programar();cancelAnimationFrame(raf);if(!movil.matches)raf=requestAnimationFrame(mover);else gPat.setAttribute('transform','translate(-999 -999)')}
function pausar(){activo=false;clearTimeout(timer);cancelAnimationFrame(raf);$('#login')&&$('#login').classList.add('pausado')}

document.addEventListener('visibilitychange',()=>{if($('#login').classList.contains('oculto'))return;document.hidden?pausar():iniciar()});
reducido.addEventListener?.('change',()=>{pausar();iniciar()});

/* pantalla de carga con el mismo lenguaje del mapa */
function veloHTML(){
  const v={x:300,y:470,w:400,h:400},nuc=['Cercado de Lima','Breña','Rímac','La Victoria','Jesús María','Lince','Pueblo Libre','San Martín de Porres','Independencia','San Miguel'];
  const pins=[['Cercado de Lima',.15],['Breña',.45],['Rímac',.75],['La Victoria',1.05]].map(([n,d])=>{const c=dist(n).c;return `<path class="pv" style="animation-delay:${d}s" transform="translate(${c[0]} ${c[1]})" d="M0 0C-4 -6 -10 -11 -10 -18a10 10 0 0 1 20 0C10 -11 4 -6 0 0z" fill="#C5A059" stroke="#00241C" stroke-width="1.5"/>`}).join('');
  return `<div class="velo-mapa" aria-hidden="true"><svg viewBox="${v.x} ${v.y} ${v.w} ${v.h}">
   <defs><clipPath id="vc"><circle cx="500" cy="670" r="196"/></clipPath><linearGradient id="vb" x1="0" x2="1"><stop offset="0" stop-color="#C5A059" stop-opacity="0"/><stop offset="1" stop-color="#C5A059" stop-opacity=".35"/></linearGradient></defs>
   <g clip-path="url(#vc)">${G.centro.filter(d=>nuc.includes(d.n)).map((d,i)=>`<path class="dis" pathLength="1" style="animation-delay:${i*.06}s" d="${d.d}"/>`).join('')}
   <circle class="anillo" cx="500" cy="670" r="60"/><circle class="anillo" cx="500" cy="670" r="120"/><circle class="anillo" cx="500" cy="670" r="180"/>
   <path class="barrido" d="M500 670 L500 474 A196 196 0 0 1 696 670 Z" fill="url(#vb)"/>${pins}</g>
   <circle cx="500" cy="670" r="196" fill="none" stroke="#C5A059" stroke-opacity=".6" stroke-width="1.5"/></svg>
   <img class="escudo" src="img/emblema.png" alt="" width="58" height="71"></div>`}

window.LoginMapa={iniciar,pausar,veloHTML};
})();
