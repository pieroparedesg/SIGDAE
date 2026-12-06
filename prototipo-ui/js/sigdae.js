/* SIGDAE v5 · lógica del prototipo (datos simulados, roles, flujos, vistas).
   Script clásico: se abre con doble clic, sin servidor. Depende de geo-lima.js, mapa.js y login-mapa.js. */
'use strict';
const $=s=>document.querySelector(s),$$=s=>[...document.querySelectorAll(s)];

/* ---------- íconos: sprite inline (#i-…) ---------- */
const ALIAS={panel:'layout-dashboard',plus:'plus',mapa:'map',carp:'folder-open',cal:'calendar-days',db:'database',gente:'users',chart:'chart-column',busc:'search',bandeja:'inbox',
 ok:'circle-check',alerta:'triangle-alert',info:'info',cerrar:'x',salir:'log-out',cand:'lock-keyhole',reloj:'clock-alert',sub:'upload',refr:'refresh-cw',desc:'download'};
const ic=(n,st='',cls='')=>`<svg class="i ${cls}" aria-hidden="true" focusable="false"${st?` style="${st}"`:''}><use href="#i-${ALIAS[n]||n}"/></svg>`;
const esc=s=>String(s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));

/* ---------- datos ---------- */
const EST={REGISTRADO:['Registrado','#4B5563','file-text'],OBSERVADO:['Observado','#B91C1C','circle-alert'],VALIDADO:['Validado','#0E7490','badge-check'],'EN INVESTIGACIÓN':['En investigación','#005643','user-round-search'],'INTERVENCIÓN PROGRAMADA':['Intervención programada','#1D4E89','calendar-clock'],'DERIVADO A FISCALÍA':['Derivado a fiscalía','#4338CA','gavel'],RESUELTO:['Resuelto','#15803D','circle-check'],ARCHIVADO:['Archivado','#4B5563','archive']};
const est=s=>`<span class="est" style="--c:${EST[s][1]}">${ic(EST[s][2])}${EST[s][0]}</span>`;
const ACTIVOS=['REGISTRADO','OBSERVADO','VALIDADO','EN INVESTIGACIÓN','INTERVENCIÓN PROGRAMADA'];
let DEN=[
 {id:31708,mod:'Cobro de cupos',lugar:'Bodega, Jr. Huallaga 412',dist:'Cercado de Lima',sec:57,est:'REGISTRADO',det:null,h:2,res:true,monto:'S/ 300 semanales'},
 {id:31707,mod:'Amenaza telefónica',lugar:'Clínica dental, Av. Brasil 1840',dist:'Breña',sec:12,est:'REGISTRADO',det:null,h:5,res:false,monto:'S/ 5 000'},
 {id:31705,mod:'Extorsión a transportistas',lugar:'Paradero de la ruta 45, Av. Perú',dist:'San Martín de Porres',sec:88,est:'REGISTRADO',det:null,h:27,res:true,monto:'S/ 10 diarios por unidad'},
 {id:31703,mod:'Cobro de cupos',lugar:'Puesto de mercado, Jr. Ayacucho',dist:'Cercado de Lima',sec:33,est:'OBSERVADO',det:null,h:30,res:false,monto:'—',obs:'Falta la dirección exacta del puesto y la fecha del primer cobro.'},
 {id:31702,mod:'Cobro de cupos',lugar:'Taller mecánico, Av. Argentina 655',dist:'Cercado de Lima',sec:57,est:'VALIDADO',det:null,h:49,res:true,monto:'S/ 800 mensuales'},
 {id:31699,mod:'Amenaza por redes',lugar:'Pollería, Av. Tacna 520',dist:'Cercado de Lima',sec:33,est:'EN INVESTIGACIÓN',det:0,h:72,res:true,monto:'S/ 2 000'},
 {id:31696,mod:'Cobro de cupos',lugar:'Obra en construcción, Jr. Ica 301',dist:'Cercado de Lima',sec:57,est:'EN INVESTIGACIÓN',det:0,h:96,res:false,monto:'S/ 15 000',sol:{t:'archivo',m:'El denunciante desistió y no aporta más pruebas.'}},
 {id:31694,mod:'Extorsión a transportistas',lugar:'Empresa de mototaxis, Jr. Trujillo',dist:'Rímac',sec:5,est:'INTERVENCIÓN PROGRAMADA',det:1,h:130,res:true,monto:'S/ 5 diarios por unidad'},
 {id:31690,mod:'Amenaza telefónica',lugar:'Colegio particular, Jr. Huaraz',dist:'Breña',sec:12,est:'DERIVADO A FISCALÍA',det:2,h:210,res:true,monto:'S/ 20 000'},
 {id:31688,mod:'Cobro de cupos',lugar:'Ferretería, Jr. Paruro 940',dist:'Cercado de Lima',sec:33,est:'INTERVENCIÓN PROGRAMADA',det:0,h:240,res:true,monto:'S/ 500 semanales'},
 {id:31681,mod:'Amenaza por redes',lugar:'Gimnasio, Av. Alfonso Ugarte 1210',dist:'Cercado de Lima',sec:57,est:'RESUELTO',det:1,h:400,res:false,monto:'S/ 3 000'}];
/* casos fuera de esta página para que la carga sea coherente */
const DET=[{n:'S1 PNP Luis Quispe Huamán',c:'S1 L. Quispe',otros:4},{n:'Sgto. Marco Ríos Paz',c:'Sgto. M. Ríos',otros:9},{n:'Sub. Rosa Díaz León',c:'Sub. R. Díaz',otros:4},{n:'S2 José Campos Vega',c:'S2 J. Campos',otros:9}];
const carga=i=>DET[i].otros+DEN.filter(d=>d.det===i&&['EN INVESTIGACIÓN','INTERVENCIÓN PROGRAMADA'].includes(d.est)).length;
const OTRAS_ACTIVAS=137; /* denuncias activas de la división fuera de esta muestra */
const hace=h=>h<1?'hace un momento':h<24?`hace ${h} h`:`hace ${Math.round(h/24)} d`;
let EVENTOS=[['08:31','Observó la denuncia 31703','Cmdte. Herrera'],['11:20','Validó la denuncia 31702','Cmdte. Herrera'],['18:05','Registró la denuncia 31707','Sub. C. Mendoza'],['21:40','Registró la denuncia 31708','Sub. C. Mendoza']];
const ahora=()=>new Date().toTimeString().slice(0,5);
function evento(t){EVENTOS.push([ahora(),t,R.cor])}

/* ubicación de cada sector (centro aproximado) para los mapas */
const SECT={5:{lat:-12.0305,lon:-77.0320,dist:'Rímac',com:'Rímac'},12:{lat:-12.0590,lon:-77.0520,dist:'Breña',com:'Breña'},33:{lat:-12.0465,lon:-77.0345,dist:'Cercado de Lima',com:'Monserrate'},
 57:{lat:-12.0525,lon:-77.0418,dist:'Cercado de Lima',com:'Alfonso Ugarte'},88:{lat:-12.0215,lon:-77.0745,dist:'San Martín de Porres',com:'Condevilla'},21:{lat:-12.0520,lon:-77.0225,dist:'Cercado de Lima',com:'Cotabambas'},
 44:{lat:-12.0790,lon:-77.0335,dist:'Lince',com:'Petit Thouars'},172:{lat:-12.0260,lon:-76.9960,dist:'San Juan de Lurigancho',com:'Zárate'}};
function rnd(s){return()=>{s=(s*16807)%2147483647;return s/2147483647}}
const gauss=r=>{let u=0,v=0;while(!u)u=r();while(!v)v=r();return Math.sqrt(-2*Math.log(u))*Math.cos(2*Math.PI*v)};
function xyDen(d){if(d._xy&&d._xy.s===d.sec)return d._xy;const s=SECT[d.sec]||SECT[57],[x,y]=MAPA.xy(s.lat,s.lon),r=rnd(d.id);d._xy={x:x+gauss(r)*9,y:y+gauss(r)*9,s:d.sec};return d._xy}
const ptDen=d=>({...xyDen(d),mod:d.mod,id:d.id,sec:d.sec,etq:`Denuncia ${d.id}, ${d.mod}, ${d.dist}`,den:d});

/* ---------- roles ---------- */
const ROL={
 desk:{u:'u_desk01',nom:'Sub. Carla Mendoza Ríos',cor:'Sub. C. Mendoza',ini:'CM',rol:'Mesa de denuncias',corto:'Mesa',ico:'clipboard-pen',lugar:'Comisaría Alfonso Ugarte',nav:[['inicio','Inicio','house'],['registros','Denuncias','inbox'],['registro','Registrar denuncia','file-plus']]},
 com:{u:'u_commissioner01',nom:'Cmdte. PNP Raúl Herrera Soto',cor:'Cmdte. Herrera',ini:'RH',rol:'Comisario',corto:'Comisario',ico:'shield-user',lugar:'Comisaría Alfonso Ugarte',nav:[['inicio','Inicio','house'],['atender','Por atender','inbox'],['detectives','Detectives','users']]},
 det:{u:'u_detective01',nom:'S1 PNP Luis Quispe Huamán',cor:'S1 L. Quispe',ini:'LQ',rol:'Detective',corto:'Detective',ico:'user-round-search',lugar:'Depincri Cercado',idx:0,nav:[['inicio','Inicio','house'],['casos','Mis casos','folder-open'],['agenda','Intervenciones','calendar-days']]},
 ana:{u:'u_analyst01',nom:'Cap. Ana Torres Salas',cor:'Cap. Torres',ini:'AT',rol:'Analista',corto:'Analista',ico:'chart-no-axes-combined',lugar:'Oficina de Estadística',nav:[['inicio','Inicio','house'],['mapa','Mapa del delito','map'],['reportes','Reportes','chart-column']]},
 adm:{u:'u_dataadmin01',nom:'Téc. Jorge Ramos Vidal',cor:'Téc. Ramos',ini:'JR',rol:'Administrador de datos',corto:'Adm. datos',ico:'database',lugar:'Unidad de TI',nav:[['inicio','Inicio','house'],['catalogos','Catálogos','database'],['personal','Personal','users']]}};
let R=null,vistaAct=null,yaCargo={},leidas=new Set();

/* contadores derivados de los datos */
const porValidar=()=>DEN.filter(d=>d.est==='REGISTRADO'),sinDet=()=>DEN.filter(d=>d.est==='VALIDADO'),solic=()=>DEN.filter(d=>d.sol),observadas=()=>DEN.filter(d=>d.est==='OBSERVADO');
const mios=()=>DEN.filter(d=>d.det===0&&d.est!=='RESUELTO'&&d.est!=='ARCHIVADO');
function badgeNav(v){if(v==='atender'){const n=porValidar().length+sinDet().length+solic().length;return n}if(v==='registros')return observadas().length;return 0}
function notifs(){const k=R.k,L=[];
 if(k==='com'){porValidar().filter(d=>d.h>24).forEach(d=>L.push(['n'+d.id+'v',`La denuncia ${d.id} lleva ${d.h} h sin validar`,hace(d.h-24),d.id,'clock-alert']));sinDet().forEach(d=>L.push(['n'+d.id+'a',`La denuncia ${d.id} está validada y sin detective`,hace(d.h),d.id,'user-plus']));solic().forEach(d=>L.push(['n'+d.id+'s',`${DET[d.det].c} solicita ${d.sol.t==='archivo'?'archivar':'derivar a fiscalía'} la ${d.id}`,'hace 6 h',d.id,'send']))}
 if(k==='desk'){observadas().forEach(d=>L.push(['n'+d.id+'o',`El comisario observó la denuncia ${d.id}`,hace(d.h-20),d.id,'circle-alert']))}
 if(k==='det'){L.push(['n31699',`Se le asignó la denuncia 31699 como detective principal`,'hace 3 d',31699,'user-check']);L.push(['n31688i','Intervención de la 31688 confirmada para el lunes 7 a las 06:00','hace 1 d',31688,'calendar-clock'])}
 if(k==='ana'){L.push(['nana','El Sector 57 subió 31 % frente a noviembre','hoy',null,'trending-up'])}
 if(k==='adm'){L.push(['nadm','La modalidad «Préstamo gota a gota» está desactivada desde el 28/11','hace 8 d',null,'database'])}
 return L}
function franjaRol(){const k=R.k;
 if(k==='com'){const t=porValidar().filter(d=>d.h>24),a=sinDet();const p=[];if(t.length)p.push(`${t.length===1?'la denuncia '+t[0].id+' lleva':t.length+' denuncias llevan'} más de 24 h sin validar`);if(a.length)p.push(`${a.length===1?'la '+a[0].id+' sigue':a.length+' siguen'} sin detective`);if(solic().length)p.push(`${solic().length} solicitud${solic().length>1?'es':''} del detective por resolver`);
  return p.length?['adv','Requiere su atención: '+p.join(', ')+'.','Ver pendientes',()=>{filtro.atender='pend';ir('atender')}]:null}
 if(k==='desk'){const o=observadas();return o.length?['adv',`El comisario observó ${o.length===1?'la denuncia '+o[0].id:o.length+' denuncias'}. Corríja${o.length===1?'la':'las'} para que continúe${o.length===1?'':'n'} su trámite.`,'Ver observadas',()=>{filtro.registros='obs';ir('registros')}]:null}
 if(k==='det'){const c=DEN.find(d=>d.id===31688);return c&&c.est==='INTERVENCIÓN PROGRAMADA'?['info','Mañana, lunes 7, a las 06:00 tiene la intervención de la denuncia 31688 en Jr. Paruro 940.','Ver intervención',()=>ir('agenda')]:null}
 return null}

/* ---------- login ---------- */
$('#cuentas').innerHTML=Object.entries(ROL).map(([k,r])=>`<button type="button" class="cuenta" data-k="${k}">${ic(r.ico)}<span><b>${r.rol}</b><code>${r.u}</code></span></button>`).join('');
$$('.cuenta').forEach(b=>b.onclick=()=>{$$('.cuenta').forEach(x=>x.classList.remove('on'));b.classList.add('on');$('#usr').value=ROL[b.dataset.k].u;$('#pwd').value='Demo2026';$$('#f-login .campo').forEach(c=>c.classList.remove('mal'));$('#b-in').focus()});
$('#ver').onclick=e=>{const p=$('#pwd'),v=p.type==='password',b=e.currentTarget;p.type=v?'text':'password';b.innerHTML=ic(v?'eye-off':'eye','','s16')+(v?'Ocultar':'Mostrar');b.setAttribute('aria-pressed',v)};
try{const u=localStorage.getItem('sigdae_usr');if(u){$('#usr').value=u;$('#recordar').checked=true}}catch(e){}
function marcar(c,ok){const el=$(c);el.classList.remove('mal');void el.offsetWidth;if(!ok)el.classList.add('mal');return ok}
function msgLogin(t,m){const e=$('#msg-login');e.className='aviso '+t;e.innerHTML=ic(t==='ok'?'ok':t==='mal'?'alerta':'info','','s16')+`<span>${m}</span>`}
$('#olvido').onclick=()=>msgLogin('info','Las contraseñas las restablece la Mesa de ayuda de TI (anexo 4120). Tenga a mano su CIP.');
let intentos=3;
$('#f-login').onsubmit=e=>{e.preventDefault();
 const a=marcar('#c-usr',$('#usr').value.trim()),b=marcar('#c-pwd',$('#pwd').value.trim());if(!a||!b){$('.campo.mal .ctrl').focus();return}
 const usr=$('#usr').value.trim(),k=Object.keys(ROL).find(k=>ROL[k].u===usr);
 const btn=$('#b-in');btn.disabled=true;btn.innerHTML='<span class="giro"></span>Verificando…';
 setTimeout(()=>{if(!k){btn.disabled=false;btn.innerHTML='Ingresar'+ic('arrow-right','','flecha');intentos--;msgLogin('mal',intentos>0?`Usuario o contraseña incorrectos. Le quedan ${intentos} intento${intentos>1?'s':''} antes de que la cuenta se bloquee.`:'La cuenta se bloqueó por seguridad. Comuníquese con la Mesa de ayuda (anexo 4120).');marcar('#c-pwd',false);$('#pwd').select();return}
  try{$('#recordar').checked?localStorage.setItem('sigdae_usr',usr):localStorage.removeItem('sigdae_usr')}catch(e){}
  const v=document.createElement('div');v.id='velo';v.setAttribute('role','status');
  v.innerHTML=`${LoginMapa.veloHTML()}<b>Cargando su bandeja…</b><ul class="velo-pasos"><li>Verificando credenciales</li><li>Cargando la jurisdicción · ${ROL[k].lugar}</li><li>Preparando la bandeja de ${ROL[k].rol.toLowerCase()}</li></ul>`;
  document.body.appendChild(v);const pasos=v.querySelectorAll('li');[150,550,950].forEach((t,i)=>setTimeout(()=>pasos[i].classList.add('ok'),t));
  setTimeout(()=>{entrar(k);v.style.transition='opacity .25s';v.style.opacity=0;setTimeout(()=>v.remove(),250)},1300)},400)};

function entrar(k){R=ROL[k];R.k=k;yaCargo={};leidas=new Set();LoginMapa.pausar();$('#login').classList.add('oculto');$('#app').classList.remove('oculto');
 $('#av').textContent=R.ini;$('#u-nom').textContent=R.nom;$('#u-rol').textContent=R.rol+' · '+R.lugar;
 $('#rol-chip').innerHTML=`${ic(R.ico,'','s16')}<span class="sr">Rol activo: </span><span class="largo">${R.rol}</span><span class="corto" aria-hidden="true">${R.corto}</span>`;
 $('#rol-chip').title=`Rol activo: ${R.rol}`;
 const b=$('#b-in');b.disabled=false;b.innerHTML='Ingresar'+ic('arrow-right','','flecha');$('#msg-login').className='oculto';
 ir(R.nav[0][0]);reloj()}
function salir(motivo){cerrarMenus();cerrarCapas();clearInterval(iv);$('#app').classList.add('oculto');$('#login').classList.remove('oculto');$('#pwd').value='';$$('.cuenta').forEach(x=>x.classList.remove('on'));$('#toasts').innerHTML='';
 msgLogin(motivo?'info':'ok',motivo||'Sesión cerrada correctamente.');document.title='SIGDAE · Iniciar sesión';LoginMapa.iniciar();$('#pwd').focus()}

/* ---------- avisos fijos ---------- */
let franjaOculta=false,sesAviso=false;
function pintarAvisos(){const el=$('#avisos');let h='';const f=franjaOculta?null:franjaRol();
 if(sesAviso)h+=`<div class="franja mal" role="alert"><div class="franja-in">${ic('reloj')}<span>Su sesión se cerrará por inactividad en <b id="ses-min">${Math.ceil(ts/60)} min</b>. Guarde los cambios pendientes.</span><span class="acc"><button id="seguir">Seguir conectado</button></span></div></div>`;
 if(f)h+=`<div class="franja ${f[0]}" role="status"><div class="franja-in">${ic(f[0]==='info'?'calendar-clock':'alerta')}<span>${f[1]}</span><span class="acc"><button id="f-acc">${f[2]}</button><button aria-label="Ocultar aviso" id="f-x">${ic('cerrar','','s16')}</button></span></div></div>`;
 el.innerHTML=h;
 if(f){$('#f-acc').onclick=f[3];$('#f-x').onclick=()=>{franjaOculta=true;pintarAvisos()}}
 if(sesAviso)$('#seguir').onclick=()=>{ts=SES;sesAviso=false;pintarAvisos();toast('Sesión extendida','Tiene 15 minutos más.')};
 posToasts()}
function posToasts(){const cab=$('.cab')?.offsetHeight||64,r=$('#app').classList.contains('oculto')?0:($('#avisos').getBoundingClientRect().bottom||cab);$('#toasts').style.top=Math.max(r,cab)+12+'px'}
addEventListener('scroll',posToasts,{passive:true});addEventListener('resize',posToasts);

/* ---------- sesión: 15 min sin actividad, aviso a los 2 min finales ---------- */
const SES=900;let iv,ts;
function reloj(){clearInterval(iv);ts=SES;sesAviso=false;iv=setInterval(()=>{ts--;if(ts===120){sesAviso=true;pintarAvisos()}if(sesAviso&&$('#ses-min'))$('#ses-min').textContent=ts>59?Math.ceil(ts/60)+' min':ts+' s';if(ts<=0)salir('Su sesión se cerró por inactividad. Vuelva a ingresar.')},1000)}
['click','keydown'].forEach(ev=>addEventListener(ev,()=>{if(R&&!sesAviso)ts=SES},true));

/* ---------- menús ---------- */
function cerrarMenus(){$$('.menu').forEach(m=>m.remove());$$('.der [aria-expanded=true]').forEach(b=>b.setAttribute('aria-expanded','false'))}
function contarNotif(){const n=notifs().filter(x=>!leidas.has(x[0])).length;const p=$('#n-notif');p.textContent=n;p.classList.toggle('oculto',!n);$('#b-notif').setAttribute('aria-label',n?`Notificaciones, ${n} sin leer`:'Notificaciones')}
$('#b-notif').onclick=e=>{e.stopPropagation();const ab=$('#b-notif').getAttribute('aria-expanded')==='true';cerrarMenus();if(ab)return;$('#b-notif').setAttribute('aria-expanded','true');
 const L=notifs();$('.der').insertAdjacentHTML('beforeend',`<div class="menu" role="dialog" aria-label="Notificaciones"><div class="menu-h">Notificaciones ${L.length?'<button class="btn btn-t btn-ch" id="leer">Marcar todas como leídas</button>':''}</div>${L.length?L.map(n=>`<button class="notif ${leidas.has(n[0])?'':'nueva'}" data-n="${n[0]}" data-id="${n[3]||''}"><span class="ico">${ic(n[4]||'bell','','s16')}</span><span>${n[1]}<small>${n[2]}${leidas.has(n[0])?'':' · sin leer'}</small></span></button>`).join(''):'<div class="vacio-m">No tiene notificaciones.</div>'}</div>`);
 $('#leer')&&($('#leer').onclick=ev=>{ev.stopPropagation();L.forEach(n=>leidas.add(n[0]));$$('.notif').forEach(n=>n.classList.remove('nueva'));contarNotif()});
 $$('.notif').forEach(b=>b.onclick=()=>{leidas.add(b.dataset.n);contarNotif();cerrarMenus();if(b.dataset.id)detalle(+b.dataset.id);else if(R.k==='ana')ir('mapa')});
 $('.notif')?.focus()};
$('#b-yo').onclick=e=>{e.stopPropagation();const ab=$('#b-yo').getAttribute('aria-expanded')==='true';cerrarMenus();if(ab)return;$('#b-yo').setAttribute('aria-expanded','true');
 $('.der').insertAdjacentHTML('beforeend',`<div class="menu" style="width:290px"><div class="dato"><b>${R.nom}</b>${R.rol} · ${R.lugar}<br>Usuario: ${R.u}</div><div class="dato">La sesión se cierra tras 15 minutos sin actividad.</div><button class="it" id="b-salir">${ic('salir')}Cerrar sesión</button></div>`);$('#b-salir').onclick=()=>salir();$('#b-salir').focus()};
document.addEventListener('click',e=>{if(!e.target.closest('.menu'))cerrarMenus();const a=e.target.closest('a[data-v]');if(a){e.preventDefault();if(a.dataset.f)filtro[a.dataset.v]=a.dataset.f;ir(a.dataset.v)}});
$('#ir-inicio').onclick=e=>{e.preventDefault();ir(R.nav[0][0])};
document.addEventListener('keydown',e=>{if(e.key==='Escape'){if($('.menu')){cerrarMenus();return}cerrarCapa()}
 if(e.key==='/'&&$('#q')&&!/INPUT|TEXTAREA|SELECT/.test(document.activeElement.tagName)&&!$('.modal-f,.cajon')){e.preventDefault();$('#q').focus()}
 if(e.key==='Tab'){const capa=$('.modal-f .modal')||$('.cajon');if(!capa)return;const f=[...capa.querySelectorAll('button,input,select,textarea,[tabindex]:not([tabindex="-1"])')].filter(x=>!x.disabled&&x.offsetParent);if(!f.length)return;
  if(e.shiftKey&&document.activeElement===f[0]){e.preventDefault();f.at(-1).focus()}else if(!e.shiftKey&&document.activeElement===f.at(-1)){e.preventDefault();f[0].focus()}}});

/* ---------- toasts ---------- */
function toast(t,s,mal){const el=document.createElement('div');el.className='toast'+(mal?' mal':'');el.setAttribute('role',mal?'alert':'status');
 el.innerHTML=`${ic(mal?'alerta':'ok',`color:${mal?'var(--rojo)':'var(--v)'}`)}<div><b>${t}</b><small>${s}</small></div><button class="x" aria-label="Cerrar">${ic('cerrar','','s16')}</button>${mal?'':'<span class="tm"></span>'}`;
 $('#toasts').prepend(el);posToasts();const fuera=()=>{el.classList.add('sale');setTimeout(()=>el.remove(),200)};el.querySelector('.x').onclick=fuera;if(!mal)setTimeout(fuera,5000)}

/* ---------- navegación ---------- */
const VISTAS={};const post={};
function ir(v){vistaAct=v;cerrarCapas();cerrarMenus();
 $('#nav').innerHTML=R.nav.map(([x,t,i])=>{const n=badgeNav(x);return `<a href="#" data-v="${x}" class="${x===v?'on':''}" ${x===v?'aria-current="page"':''} title="${t}">${ic(i)}<span class="t">${t}</span>${n?`<span class="n" aria-label="${n} pendientes">${n}</span>`:''}</a>`}).join('');
 document.title=`${R.nav.find(n=>n[0]===v)?.[1]||'SIGDAE'} · SIGDAE`;
 $('#main').innerHTML=`<div class="pag">${VISTAS[v]()}</div>`;window.scrollTo(0,0);(post[v]||(()=>{}))();pintarAvisos();contarNotif();yaCargo[v]=1}
function refrescar(){const y=scrollY;ir(vistaAct);scrollTo(0,y)}

/* ---------- utilidades de interfaz ---------- */
function skel(n,c){return Array.from({length:n},()=>`<tr>${Array.from({length:c},(_,i)=>`<td><div class="sk" style="width:${[50,140,40,150,40,60,100,80,70][i%9]}px"></div></td>`).join('')}</tr>`).join('')}
const ILU={lista:'ilustraciones/estado_sin_resultados.svg',ok:'ilustraciones/estado_todo_al_dia.svg',mapa:'ilustraciones/estado_mapa_vacio.svg'};
function vacio(t,d,btn,tipo){return `<div class="vacio"><img src="${ILU[tipo||'lista']}" alt="" width="120" height="100"><b>${t}</b><p>${d}</p>${btn||''}<div><span class="sello"><img src="img/emblema.png" alt="" width="16" height="20">SIGDAE · Policía Nacional del Perú</span></div></div>`}
const resCol=d=>d.res?`<span class="candado" title="Identidad reservada">${ic('shield-check','','s16')}<span class="sr">Identidad reservada</span></span>`:'';
function cargar(v,tbody,cols,fn){if(yaCargo[v]){fn();return}$(tbody).innerHTML=skel(5,cols);setTimeout(fn,450)}
const filtro={registros:'todas',atender:'pend'};
function etapas(v,arr){return `<div class="flujo" role="tablist" aria-label="Filtrar por etapa">${arr.map(([k,t,n,tag])=>`<button class="etapa" role="tab" aria-selected="${filtro[v]===k}" data-et="${k}"><b>${n}</b><span>${t}</span>${tag?`<span class="tag">${ic('clock-alert','width:12px;height:12px')}${tag}</span>`:''}</button>`).join('')}</div>`}
function enlazarEtapas(v,fn){$$('.etapa').forEach(b=>b.onclick=()=>{filtro[v]=b.dataset.et;$$('.etapa').forEach(x=>x.setAttribute('aria-selected',x===b));fn()})}
function filtrosTxt(ph){return `<div class="buscar">${ic('busc','','s16')}<label class="sr" for="q">Buscar</label><input class="ctrl" id="q" placeholder="${ph}" aria-keyshortcuts="/"><kbd aria-hidden="true">/</kbd></div>`}
const MODS_L=['Cobro de cupos','Amenaza telefónica','Extorsión a transportistas','Amenaza por redes'];
const selMod=`<label class="sr" for="f-mod">Modalidad</label><select class="ctrl" id="f-mod"><option value="">Todas las modalidades</option>${MODS_L.map(m=>`<option>${m}</option>`).join('')}</select>`;
const coincide=(d,q,m)=>(!m||d.mod===m)&&(!q||`${d.id} ${d.lugar} ${d.dist} ${d.mod}`.toLowerCase().includes(q));
const modIco=(m,chico=true)=>{const d=MAPA.modDe(m);return `<span class="mod-ico${chico?' chico':''}" style="--mc:${d.c}">${ic(d.i)}</span>`};
const modTD=d=>`<span class="td-mod">${modIco(d.mod)}<span>${d.mod}</span></span>`;
const montoN=d=>{const m=String(d.monto).replace(/[^\d]/g,'');return m?+m:0};
function prioDe(d){if(!ACTIVOS.includes(d.est))return['baja','No aplica','minus'];
 if((['REGISTRADO','VALIDADO','OBSERVADO'].includes(d.est)&&d.h>24)||montoN(d)>=5000)return['alta','Alta','octagon-alert'];return['media','Media','triangle-alert']}
const prio=d=>{const p=prioDe(d);return `<span class="prio ${p[0]}">${ic(p[2])}${p[1]}</span>`};
const pie=(n,t)=>`<div class="pie-t"><span id="pie">${n}</span><span>${t||'Pulse <b>/</b> para buscar · clic en el número para ver el detalle'}</span></div>`;
const medidor=(k,w)=>`<div class="medidor ${k>=10?'lleno':k>=8?'casi':''}" ${w?`style="width:${w}px"`:''} aria-hidden="true">${Array.from({length:10},(_,j)=>`<i class="${j<k?'on':''}"></i>`).join('')}</div>`;

/* ---------- portada: saludo, KPI con sparkline ---------- */
function saludo(){const h=new Date().getHours();return h<12?'Buenos días':h<19?'Buenas tardes':'Buenas noches'}
function fechaLarga(){const s=new Date().toLocaleDateString('es-PE',{weekday:'long',day:'numeric',month:'long'});return s.charAt(0).toUpperCase()+s.slice(1)}
function spark(vals,color){const w=96,h=34,mx=Math.max(...vals),mn=Math.min(...vals),r=mx-mn||1;
 const p=vals.map((v,i)=>[+(i*w/(vals.length-1)).toFixed(1),+(h-4-(v-mn)/r*(h-10)).toFixed(1)]),l=p.map(q=>q.join(',')).join(' ');
 return `<svg class="spark" viewBox="0 0 ${w} ${h}" aria-hidden="true" focusable="false"><polygon points="0,${h} ${l} ${w},${h}" fill="${color}" opacity=".14"/><polyline points="${l}" fill="none" stroke="${color}" stroke-width="2" stroke-linejoin="round" stroke-linecap="round"/><circle cx="${p.at(-1)[0]}" cy="${p.at(-1)[1]}" r="3.5" fill="${color}" stroke="#fff" stroke-width="1.5"/></svg>`}
function kpi(o){const d=o.delta,dir=d>0?'arrow-up-right':d<0?'arrow-down-right':'minus',cls=o.neutro||d===0?'neutro':((d>0)===!!o.subeMalo?'malo':'bueno');
 const col=o.dest?'#C5A059':{rojo:'#C20B19',oro:'#A9843C',azul:'#1D4E89'}[o.tono]||'#005643',tag=o.v?'a':'div';
 return `<${tag} ${o.v?`href="#" data-v="${o.v}"${o.f?` data-f="${o.f}"`:''}`:''} class="kpi ${o.tono||''} ${o.dest?'dest':''}">
  <div class="kpi-h"><span class="kpi-ico">${ic(o.ic)}</span>${o.t}</div>
  <div class="kpi-v"><b>${o.val}${o.suf?`<small>${o.suf}</small>`:''}</b>${spark(o.serie,col)}</div>
  <div class="kpi-d"><span class="delta ${cls}">${ic(dir,'width:13px;height:13px')}${d>0?'+':d<0?'−':''}${Math.abs(d)}${o.pct?' %':''}</span>${o.txt||'frente a ayer'}</div></${tag}>`}
const ladoMapa=(et,ir_,txt)=>`<span class="mini-et">${ic('map-pinned','width:14px;height:14px')}${et}</span><div class="mini" id="mini-p"></div>${ir_?`<a href="#" class="btn btn-s btn-ch mini-ir" data-v="${ir_}">${txt}${ic('arrow-right','','s16 flecha')}</a>`:''}`;
/* encuadre: caja de los puntos con margen, nunca menor que ~2 km */
function encuadre(pts,minW=190,minH=150){if(!pts.length)return MAPA.VISTAS.nucleo;const xs=pts.map(p=>p.x),ys=pts.map(p=>p.y);
 const x0=Math.min(...xs),x1=Math.max(...xs),y0=Math.min(...ys),y1=Math.max(...ys),w=Math.max((x1-x0)*1.7,minW),h=Math.max((y1-y0)*1.7,minH);
 return{x:(x0+x1)/2-w/2,y:(y0+y1)/2-h/2+8,w,h}}
function miniMapa(sel,den,vista){const el=$(sel);if(!el)return;const pts=den.map(ptDen);
 return MAPA.crear(el,{vista:vista||encuadre(pts),zoom:false,calor:false,agrupar:true,etiqueta:'Mapa de la jurisdicción con las denuncias',puntos:pts,
  tip:p=>`<b>${p.den.id} · ${p.mod}</b><small>${p.den.dist} · ${EST[p.den.est][0]}</small>`,onPunto:p=>detalle(p.id)})}

VISTAS.inicio=()=>INICIO[R.k]();
/* ---------- piezas institucionales ---------- */
const ANIO=2026;
const exp=id=>`<span class="exp"><small>Exp.</small>${id}-${ANIO}</span>`;
const nro=id=>`<button class="nro" data-ver="${id}" aria-label="Ver expediente ${id}-${ANIO}">${exp(id)}</button>`;
const oficio=n=>`<span class="oficio"><img src="img/emblema.png" alt="" width="13" height="16">Oficio N.° ${ANIO}-${String(n).padStart(4,'0')}</span>`;
const cabSec=(of,ico,t,extra='')=>`<div class="caja-h"><div class="caja-t">${oficio(of)}<h2>${ic(ico)}${t}</h2></div>${extra}</div>`;
function deltaHTML(o){const d=o.delta,dir=d>0?'arrow-up-right':d<0?'arrow-down-right':'minus',cls=o.neutro||d===0?'neutro':((d>0)===!!o.subeMalo?'malo':'bueno');
 return `<span class="kpi-d"><span class="delta ${cls}">${ic(dir,'width:13px;height:13px')}${d>0?'+':d<0?'−':''}${Math.abs(d)}${o.pct?' %':''}</span>${o.txt||'frente a ayer'}</span>`}
const enlace=(o,cls,inner)=>o.v?`<a href="#" data-v="${o.v}"${o.f?` data-f="${o.f}"`:''} class="${cls}">${inner}</a>`:`<div class="${cls}">${inner}</div>`;
/* una métrica principal por rol: grande, con su tendencia */
function metrica(o,extra=''){const col=o.rojo?'#C20B19':'#005643';
 return enlace(o,`metrica${o.rojo?' rojo':''}${o.cls?' '+o.cls:''}`,`<span class="m-t">${ic(o.ic,'','s16')}${o.t}</span><b class="m-v">${o.val}${o.suf?`<small>${o.suf}</small>`:''}</b>${deltaHTML(o)}${o.serie?spark(o.serie,col).replace('class="spark"','class="spark" preserveAspectRatio="none"'):''}${o.nota?`<p class="m-nota">${o.nota}</p>`:''}${extra}`)}
/* el resto, en una franja compacta */
const tira=(items,cls='')=>`<div class="tira ${cls}">${items.map(o=>enlace(o,'tira-i',`<span class="t">${o.t}</span><b>${o.val}${o.suf?`<small>${o.suf}</small>`:''}</b>${deltaHTML(o)}`)).join('')}</div>`;
function portada(resumen,accesos,lado,cls=''){return `<section class="portada ${cls}" aria-labelledby="sal"><div class="caratula"><img src="img/emblema.png" alt="Emblema de la Policía Nacional del Perú" width="70" height="86"></div><div class="portada-t"><p class="fecha">${ic('calendar-days','','s16')}${fechaLarga()} · ${R.lugar}</p><h1 id="sal">${saludo()}, ${R.cor}</h1><p class="resumen-dia">${resumen}</p><div class="accesos">${accesos}</div></div><div class="portada-x">${lado}</div></section>`}
function filaAccion(d,btn){return `<li>${modIco(d.mod,false)}<div class="t"><b>${nro(d.id)} · ${d.mod}</b><small>${esc(d.lugar)} · ${hace(d.h)}</small><div style="margin-top:4px;display:flex;gap:14px;flex-wrap:wrap">${est(d.est)}${prio(d)}</div></div>${btn}</li>`}
const ILU_DER=`<figure class="ilu-der"><img src="img/ilustracion-derecho.png" alt="Ilustración de efectivos de la Policía Nacional del Perú"></figure>`;

const INICIO={
 /* Mesa de denuncias: libro de registro. Métrica principal en la portada; atención + libro de ocurrencias */
 desk(){const reg=DEN.filter(d=>d.h<24&&d.est==='REGISTRADO').length,o=observadas().length,pv=porValidar().length,tr=DEN.filter(d=>['VALIDADO','EN INVESTIGACIÓN','INTERVENCIÓN PROGRAMADA','DERIVADO A FISCALÍA'].includes(d.est)).length;
  const L=[...observadas(),...porValidar()].slice(0,5);
  return portada(`Hoy registró <b>${reg} denuncia${reg===1?'':'s'}</b>. ${o?`<b>${o} observada${o>1?'s':''}</b> espera${o>1?'n':''} su corrección`:'No tiene observaciones pendientes'} y <b>${pv}</b> esperan la validación del comisario.`,
   `<a href="#" class="btn btn-p" data-v="registro">${ic('file-plus')}Registrar denuncia</a>${o?`<a href="#" class="btn btn-s" data-v="registros" data-f="obs">${ic('circle-alert')}Corregir observadas</a>`:''}`,
   metrica({v:'registros',f:'todas',ic:'file-plus',t:'Registradas hoy',val:reg,serie:[3,1,4,2,3,1,reg],delta:reg-1,neutro:true,cls:'con-hz'},`<img class="lado-hz" src="ilustraciones/horizonte_lima_claro.svg" alt="" aria-hidden="true">`)) +
  tira([{v:'registros',f:'obs',t:'Observadas por corregir',val:o,delta:o,subeMalo:true},{v:'registros',f:'val',t:'Esperan validación',val:pv,delta:pv-2,subeMalo:true},{v:'registros',f:'curso',t:'En trámite',val:tr,delta:1,neutro:true},{v:'registros',f:'todas',t:'Total en la comisaría',val:DEN.length,delta:reg,neutro:true,txt:'nuevas hoy'}]) +
  `<div class="comp comp-desk"><section class="caja">${cabSec(142,'clipboard-list','Requieren su atención','<small>Observadas primero</small>')}${L.length?`<ul class="lista-p">${L.map(d=>filaAccion(d,d.est==='OBSERVADO'?`<button class="btn btn-p btn-ch" data-corr="${d.id}">Corregir</button>`:`<button class="btn btn-s btn-ch" data-ver="${d.id}">Ver detalle</button>`)).join('')}</ul>`:vacio('Todo al día','No hay denuncias observadas ni pendientes.','','ok')}</section>
  <div class="pila"><section class="caja">${cabSec(143,'notebook-pen','Libro de ocurrencias')}<ul class="libro">${[...EVENTOS].reverse().slice(0,5).map((e,i)=>`<li><span class="folio">Folio ${String(188-i).padStart(4,'0')}</span><div>${e[1]}<small>${e[2]}</small></div><time>${e[0]}</time></li>`).join('')}</ul></section>
  <section class="caja">${cabSec(144,'map-pinned','Denuncias de la comisaría')}<div id="mini-p" style="height:230px;border-radius:0 0 var(--r) var(--r)"></div></section></div></div>`},

 /* Comisario: mando. Mapa en la portada; columna izquierda con la métrica crítica y Fiscalía; derecha la prioridad; abajo el cuadro de detectives */
 com(){const pv=porValidar(),sd=sinDet().length,so=solic().length,act=DEN.filter(d=>ACTIVOS.includes(d.est)).length+OTRAS_ACTIVAS,viejo=Math.max(0,...pv.map(d=>d.h));
  const L=DEN.filter(d=>d.est==='REGISTRADO'||d.est==='VALIDADO'||d.sol).sort((a,b)=>b.h-a.h);
  const F=DEN.filter(d=>d.est==='DERIVADO A FISCALÍA'||(d.sol&&d.sol.t==='derivacion')),S=DEN.filter(d=>d.sol&&d.sol.t==='archivo');
  return portada(`Tiene <b>${pv.length} denuncia${pv.length===1?'':'s'} por validar</b>${viejo>24?` (la más antigua espera ${viejo} h)`:''}, <b>${sd} sin detective</b> y <b>${so} solicitud${so===1?'':'es'}</b> del detective.`,
   `<a href="#" class="btn btn-p" data-v="atender" data-f="pend">${ic('inbox')}Atender pendientes</a><a href="#" class="btn btn-s" data-v="detectives">${ic('users')}Carga de detectives</a>`,
   ladoMapa('Jurisdicción · casos activos','atender','Ver bandeja')) +
  `<div class="comp comp-com"><div class="pila">${metrica({v:'atender',f:'val',ic:'badge-check',t:'Por validar',val:pv.length,rojo:viejo>24,serie:[1,2,2,3,2,2,pv.length],delta:1,subeMalo:true,nota:viejo>24?`${ic('clock-alert','width:14px;height:14px;vertical-align:-2px;color:var(--rojo)')} Una supera el plazo de 24 h.`:''})}
   <section class="caja">${cabSec(147,'gavel','Derivación a Fiscalía')}${ILU_DER}
    <ul class="lista-p">${F.map(d=>`<li>${modIco(d.mod,false)}<div class="t"><b>${nro(d.id)}</b><small>${d.est==='DERIVADO A FISCALÍA'?'Derivada · '+hace(d.h):'Solicitud de derivación pendiente'} · ${DET[d.det]?.c||''}</small></div><span></span></li>`).join('')}
    ${S.map(d=>`<li>${modIco(d.mod,false)}<div class="t"><b>${nro(d.id)}</b><small>Solicitud de archivo · ${DET[d.det].c}</small></div><button class="btn btn-s btn-ch" data-sol="${d.id}">Resolver</button></li>`).join('')}</ul></section></div>
   <div class="pila">${tira([{v:'atender',f:'asig',t:'Sin detective',val:sd,delta:0,subeMalo:true},{v:'atender',f:'sol',t:'Solicitudes del detective',val:so,delta:so-1,subeMalo:true},{v:'atender',f:'curso',t:'Activas en la jurisdicción',val:act,delta:2,subeMalo:true}])}
   <section class="caja">${cabSec(145,'octagon-alert','Prioridad del día','<small>Ordenadas por tiempo de espera</small>')}${L.length?`<ul class="lista-p">${L.map(d=>filaAccion(d,accionCom(d))).join('')}</ul>`:vacio('Todo al día','No hay denuncias por validar, asignar ni solicitudes pendientes.','','ok')}</section></div></div>
  <section class="caja">${cabSec(146,'users','Cuadro de detectives','<small>Máximo 10 casos activos</small>')}<div class="cuadro-det">${DET.map((d,i)=>{const k=carga(i);return `<div><span style="font-weight:600">${d.n}</span><span class="k">${k}<small>/10</small></span>${medidor(k)}<small style="color:${k>=10?'var(--rojo)':'var(--tx3)'};font-weight:${k>=10?600:400}">${k>=10?'Sin cupo':`${10-k} cupo${10-k===1?'':'s'} libre${10-k===1?'':'s'}`}</small></div>`}).join('')}</div></section>`},

 /* Detective: carpeta de investigación. Operativo en la portada; carga como medidor grande; expedientes en tarjetas */
 det(){const k=carga(0),M=mios(),it=M.filter(d=>d.est==='INTERVENCIÓN PROGRAMADA'),so=M.filter(d=>d.sol).length,prom=M.length?Math.round(M.reduce((a,d)=>a+diasEstado(d),0)/M.length):0;
  const L=[...M].sort((a,b)=>b.h-a.h),c=it[0];
  return portada(`Lleva <b>${k} de 10 casos activos</b>${it.length?` y tiene <b>${it.length} intervención${it.length>1?'es':''} programada${it.length>1?'s':''}</b>`:''}. ${so?`Espera la respuesta del comisario a ${so} solicitud${so>1?'es':''}.`:''}`,
   `${L[0]&&!L[0].sol?`<button class="btn btn-p" data-av="${L[0].id}">${ic('notebook-pen')}Registrar avance</button>`:''}<a href="#" class="btn btn-s" data-v="agenda">${ic('calendar-days')}Intervenciones</a>`,
   c?`<div class="prox"><span class="et">Próxima intervención · ${exp(c.id).replace('class="exp"','class="exp" style="background:transparent;color:#fff;border-color:rgba(255,255,255,.4)"')}</span><div class="fila"><div class="dia"><small>LUN</small><b>07</b></div><div><h3>${esc(c.lugar.split(',').pop().trim())}</h3><p>06:00 · 6 efectivos</p><p>Jefe operativo: Cap. Vargas</p></div></div><div><button class="btn btn-oro btn-ch" data-ver="${c.id}">Ver expediente${ic('arrow-right','','s16 flecha')}</button></div><img class="patrullero" src="ilustraciones/patrullero.svg" alt="" aria-hidden="true"></div>`:ladoMapa('Mis casos','casos','Ver casos')) +
  `<div class="comp comp-det"><div class="pila">${metrica({v:'casos',ic:'folder-open',t:'Casos activos',val:k,suf:'/10',delta:0,neutro:true,txt:k>=8?'cerca del máximo':`${10-k} cupos libres`},`<div class="medidor grande ${k>=10?'lleno':k>=8?'casi':''}" aria-hidden="true">${Array.from({length:10},(_,j)=>`<i class="${j<k?'on':''}"></i>`).join('')}</div>`)}
   ${tira([{v:'agenda',t:'Intervenciones programadas',val:it.length,delta:0,neutro:true},{v:'casos',t:'Días promedio en el estado',val:prom,suf:' d',delta:1,subeMalo:true},{v:'casos',t:'Solicitudes pendientes',val:so,delta:0,neutro:true}],'vertical')}</div>
   <section class="caja">${cabSec(151,'folder-open','Expedientes a su cargo','<small>Más tiempo sin cambios primero</small>')}${L.length?`<div class="exp-grid">${L.map(d=>`<article class="exp-card" style="--mc:${MAPA.modDe(d.mod).c}"><header>${nro(d.id)}${est(d.est)}</header><b>${d.mod}</b><p>${esc(d.lugar)} · Sector ${d.sec}</p><p>${ULT[d.id]||'Registró un avance hoy'}</p><footer>${prio(d)}${d.est==='INTERVENCIÓN PROGRAMADA'?`<button class="btn btn-p btn-ch" data-res="${d.id}">Registrar resultado</button>`:d.sol?`<button class="btn btn-s btn-ch" data-ver="${d.id}">Ver detalle</button>`:`<button class="btn btn-p btn-ch" data-av="${d.id}">Registrar avance</button>`}</footer></article>`).join('')}</div>`:vacio('Sin casos activos','Cuando el comisario le asigne una denuncia aparecerá aquí.','','ok')}</section></div>
  <section class="caja">${cabSec(152,'map-pinned','Mis casos en el mapa')}<div id="mini-c" style="height:260px;border-radius:0 0 var(--r) var(--r)"></div></section>`},

 /* Analista: el mapa manda. Portada con mapa ancho; cifra principal junto al ranking; tendencia grande */
 ana(){const top=[...SEC].sort((a,b)=>b.v-a.v)[0];
  return portada(`En los últimos 30 días se registraron <b>155 denuncias</b> (<span class="sube">+12 %</span>). El <b>Sector ${top.s}</b> tiene la mayor alza: <span class="sube">+${top.v} %</span> frente a noviembre.`,
   `<a href="#" class="btn btn-p" data-v="mapa">${ic('map')}Abrir mapa del delito</a><a href="#" class="btn btn-s" data-v="reportes">${ic('chart-column')}Reportes</a><button class="btn btn-t" id="csv">${ic('desc')}Descargar CSV</button>`,
   ladoMapa('Intensidad por sector · 30 días','mapa','Explorar'),'ana') +
  tira([{v:'mapa',t:'Sector con mayor alza',val:'S'+top.s,delta:top.v,pct:true,subeMalo:true,txt:'frente a noviembre'},{v:'reportes',t:'Cobro de cupos',val:46,suf:' %',delta:1,pct:true,subeMalo:true,txt:'del total'},{v:'reportes',t:'Tiempo medio de validación',val:19,suf:' h',delta:-3,subeMalo:true,txt:'frente a la semana anterior'},{v:'mapa',t:'Sectores con alza',val:SEC.filter(s=>s.v>0).length,suf:` de ${SEC.length}`,delta:1,subeMalo:true,txt:'frente al mes anterior'}]) +
  `<div class="comp comp-ana"><div class="pila">${metrica({v:'reportes',ic:'file-text',t:'Denuncias en 30 días',val:155,serie:[33,35,36,38,36,38,40,41],delta:12,pct:true,subeMalo:true,txt:'frente al mes anterior'})}
   <section class="caja">${cabSec(161,'trending-up','Sectores con mayor alza')}<div class="caja-b">${rankingSec()}</div></section></div>
   <section class="caja">${cabSec(162,'chart-line','Denuncias por semana','<small>Últimas 8 semanas</small>')}<div class="caja-b">${lineaSemanal('ls-i')}</div></section></div>`},

 /* Administrador de datos: registro y auditoría. Catálogos como fichas; libro de auditoría foliado */
 adm(){const vals=Object.values(CAT).flatMap(c=>c.f),act=vals.filter(r=>r[2]).length,ina=vals.length-act,per=PER.filter(p=>p[4]).length;
  return portada(`Los catálogos tienen <b>${act} valores activos</b> y ${ina} desactivado${ina===1?'':'s'}. Hay <b>${per} efectivos</b> habilitados para registrar denuncias o recibir casos.`,
   `<a href="#" class="btn btn-p" data-v="catalogos">${ic('database')}Gestionar catálogos</a><a href="#" class="btn btn-s" data-v="personal">${ic('user-plus')}Personal</a>`,
   metrica({v:'catalogos',ic:'circle-check',t:'Valores activos',val:act,delta:0,neutro:true,txt:'sin cambios desde ayer',nota:`${ina} valor${ina===1?'':'es'} desactivado${ina===1?'':'s'} · ${per} efectivos activos`})) +
  `<div class="comp comp-adm"><section class="caja">${cabSec(171,'database','Catálogos del sistema','<small>Valores que usan los formularios</small>')}<div class="tiles">${Object.entries(CAT).map(([k,c])=>`<a href="#" class="tile" data-v="catalogos" data-cat="${k}"><span class="mod-ico" style="--mc:var(--v)">${ic({Modalidades:'list-filter',Monedas:'banknote',Comisarías:'building-2',Sectores:'map'}[k])}</span><b>${k}</b><span class="n">${c.f.filter(r=>r[2]).length}<small style="font-size:13px;color:var(--tx3);font-weight:500"> activos</small></span><small style="grid-column:2">${c.f.filter(r=>!r[2]).length} desactivados</small></a>`).join('')}</div></section>
   <section class="caja">${cabSec(172,'map','Sectores con contorno')}<div id="mini-p" style="height:300px;border-radius:0 0 var(--r) var(--r)"></div></section></div>
  <section class="caja">${cabSec(173,'history','Libro de auditoría')}<ul class="libro">${AUD.map((a,i)=>`<li><span class="folio">Folio ${String(412-i).padStart(4,'0')}</span><div>${a[1]}<small>${a[2]}</small></div><time>${a[3]}</time></li>`).join('')}</ul></section>`}};
const AUD=[['circle-x','Desactivó «Préstamo gota a gota»','Modalidades · Téc. Ramos','28/11'],['map','Reemplazó el contorno del Sector 33','Sectores · Téc. Ramos','25/11'],['user-plus','Registró a S2 PNP Pedro Salas Ruiz','Personal · Téc. Ramos','21/11'],['file-pen','Editó la descripción de «Amenaza por redes»','Modalidades · Téc. Ramos','18/11']];
post.inicio=()=>{
 const k=R.k,m=$$('.metrica,.tira');
 if(!yaCargo.inicio)m.forEach(el=>{const h=el.innerHTML,alto=el.offsetHeight;el.style.minHeight=alto+'px';el.innerHTML=`<div style="padding:16px;display:flex;flex-direction:column;gap:10px;width:100%" aria-hidden="true"><div class="sk" style="width:40%"></div><div class="sk" style="height:34px;width:55%"></div><div class="sk" style="width:70%"></div></div>`;setTimeout(()=>{el.innerHTML=h;el.style.minHeight=''},420)});
 if(k==='desk')miniMapa('#mini-p',DEN.filter(d=>d.est!=='RESUELTO'));
 if(k==='com')miniMapa('#mini-p',DEN.filter(d=>ACTIVOS.includes(d.est)));
 if(k==='det'){miniMapa('#mini-p',mios());miniMapa('#mini-c',mios())}
 if(k==='ana'){const el=$('#mini-p');MAPA.crear(el,{vista:encuadre(SEC.filter(s=>s.n).map(sectorXY),260,220),zoom:false,etiqueta:'Intensidad de denuncias por sector',sectores:sectoresMapa(),puntos:[],onSector:s=>{secSel=s;ir('mapa')}});setTimeout(()=>enlazarLinea('ls-i'),440);$('#csv').onclick=descargarCSV}
 if(k==='adm'){const el=$('#mini-p');MAPA.crear(el,{vista:encuadre([5,12,33,57,88].map(s=>sectorXY({s})),240,200),zoom:false,etiqueta:'Sectores con contorno',sectores:SEC.filter(s=>CAT.Sectores.f.some(r=>r[0]==='Sector '+s.s)).map(s=>({...sectorXY(s),n:'',c:'#005643'})),puntos:[],onSector:()=>{pestAct='Sectores';ir('catalogos')}});
  $$('[data-cat]').forEach(a=>a.addEventListener('click',()=>{pestAct=a.dataset.cat},true))}
 setTimeout(()=>enlazarAcciones($('#main')),yaCargo.inicio?0:440);enlazarAcciones($('#main'))};
function enlazarAcciones(raiz){
 raiz.querySelectorAll('[data-ver]').forEach(b=>b.onclick=()=>detalle(+b.dataset.ver,b));raiz.querySelectorAll('[data-corr]').forEach(b=>b.onclick=()=>corregir(+b.dataset.corr,b));
 raiz.querySelectorAll('[data-asig]').forEach(b=>b.onclick=()=>asignar(+b.dataset.asig,b));raiz.querySelectorAll('[data-rev]').forEach(b=>b.onclick=()=>revisar(+b.dataset.rev,b));
 raiz.querySelectorAll('[data-sol]').forEach(b=>b.onclick=()=>resolverSol(+b.dataset.sol,b));raiz.querySelectorAll('[data-av]').forEach(b=>b.onclick=()=>avance(+b.dataset.av,b));
 raiz.querySelectorAll('[data-res]').forEach(b=>b.onclick=()=>resultado(+b.dataset.res,b))}

/* ======== MESA DE DENUNCIAS ======== */
VISTAS.registros=()=>{const reg=DEN;
 return `<div class="pag-h"><div><p class="miga">${ic('inbox','','s16')}Mesa de denuncias</p><h1>Denuncias de la comisaría</h1><p>Denuncias registradas en la Comisaría Alfonso Ugarte y su estado actual.</p></div><div class="acc"><a href="#" class="btn btn-p" data-v="registro">${ic('file-plus')}Registrar denuncia</a></div></div>
 ${etapas('registros',[['todas','Todas',reg.length],['obs','Observadas',observadas().length,observadas().length?'corregir':''],['val','Esperan validación',porValidar().length],['curso','En trámite',reg.filter(d=>['VALIDADO','EN INVESTIGACIÓN','INTERVENCIÓN PROGRAMADA','DERIVADO A FISCALÍA'].includes(d.est)).length]])}
 <section class="caja"><div class="filtros">${filtrosTxt('Buscar por número, lugar o distrito')}${selMod}<span class="cnt" id="cnt"></span></div>
 <div class="tw"><table><thead><tr><th>N.°</th><th>Modalidad</th><th class="c-res"><span title="Reserva de identidad">${ic('shield-check','','s16')}</span><span class="sr">Reserva de identidad</span></th><th>Lugar</th><th>Sector</th><th>Prioridad</th><th>Estado</th><th>Registrada</th><th class="c-acc"><span class="sr">Acción</span></th></tr></thead><tbody id="tb"></tbody></table></div>${pie('')}</section>`};
function filasReg(){const q=($('#q').value||'').toLowerCase(),m=$('#f-mod').value,f=filtro.registros;
 const r=DEN.filter(d=>f==='todas'||(f==='obs'&&d.est==='OBSERVADO')||(f==='val'&&d.est==='REGISTRADO')||(f==='curso'&&['VALIDADO','EN INVESTIGACIÓN','INTERVENCIÓN PROGRAMADA','DERIVADO A FISCALÍA'].includes(d.est))).filter(d=>coincide(d,q,m));
 $('#cnt').textContent=`${r.length} denuncia${r.length===1?'':'s'}`;$('#pie').textContent=`Mostrando ${r.length} de ${DEN.length} denuncias`;
 $('#tb').innerHTML=r.length?r.map(d=>`<tr class="${d.nueva?'nueva':''}"><td>${nro(d.id)}</td><td>${modTD(d)}</td><td class="c-res">${resCol(d)}</td><td>${d.lugar}<span class="s">${d.dist}</span></td><td class="num">${d.sec}</td><td>${prio(d)}</td><td>${est(d.est)}${d.est==='OBSERVADO'?`<span class="s" style="max-width:260px;white-space:normal;margin-top:4px">${d.obs}</span>`:''}</td><td class="num">${hace(d.h)}</td><td class="c-acc">${d.est==='OBSERVADO'?`<button class="btn btn-p btn-ch" data-corr="${d.id}">Corregir</button>`:`<button class="btn btn-s btn-ch" data-ver="${d.id}">Ver detalle</button>`}</td></tr>`).join(''):`<tr><td colspan="9">${vacio('No hay denuncias con estos filtros','Cambie la etapa o busque por el número completo de la denuncia.','<button class="btn btn-s" id="limpiar">Ver todas</button>')}</td></tr>`;
 DEN.forEach(d=>d.nueva=0);
 $('#limpiar')&&($('#limpiar').onclick=()=>{filtro.registros='todas';ir('registros')});
 enlazarAcciones($('#tb'))}
post.registros=()=>{cargar('registros','#tb',9,filasReg);enlazarEtapas('registros',filasReg);$('#q').oninput=filasReg;$('#f-mod').onchange=filasReg};
function corregir(id,origen){const d=DEN.find(x=>x.id===id);
 modal(`<div class="modal-h"><h2>Corregir denuncia ${id}</h2><p>Complete lo que pidió el comisario. La denuncia volverá a quedar pendiente de validación.</p></div><div class="modal-b"><div class="aviso adv">${ic('alerta','','s16')}<span><b>Observación:</b> ${d.obs}</span></div><div class="campo"><label for="cd">Dirección</label><input class="ctrl" id="cd" value="${esc(d.lugar)}"></div><div class="campo" id="c-ca"><label for="ca">Aclaración para el comisario</label><textarea class="ctrl" id="ca" placeholder="Qué datos completó o corrigió."></textarea><span class="er">${ic('circle-alert','','s16')}Escriba qué corrigió.</span></div></div><div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-p" id="ok">Reenviar a validación</button></div>`,origen);
 $('#ok').onclick=()=>{if(!marcar('#c-ca',$('#ca').value.trim()))return;d.lugar=$('#cd').value.trim()||d.lugar;d.est='REGISTRADO';d.h=0;delete d.obs;d.nueva=1;evento(`Corrigió la denuncia ${id}`);cerrarCapas();ir(vistaAct==='inicio'?'inicio':'registros');toast('Denuncia reenviada',`La ${id} volvió a la bandeja del comisario.`)}}

/* ======== REGISTRO ======== */
const ZONAS=[{s:12,c:'Breña',p:'20,20 220,10 230,140 30,150',calle:'Av. Brasil'},{s:57,c:'Alfonso Ugarte',p:'220,10 420,20 410,150 230,140',calle:'Jr. Huallaga'},{s:33,c:'Monserrate',p:'420,20 590,30 580,160 410,150',calle:'Av. Tacna'},{s:88,c:'Condevilla',p:'30,150 230,140 240,270 40,270',calle:'Av. Perú'},{s:5,c:'Rímac',p:'230,140 410,150 420,270 240,270',calle:'Jr. Trujillo'},{s:21,c:'Cotabambas',p:'410,150 580,160 590,270 420,270',calle:'Av. Grau'}];
function dentro(x,y,pts){const p=pts.split(' ').map(s=>s.split(',').map(Number));let c=false;for(let i=0,j=p.length-1;i<p.length;j=i++){const[xi,yi]=p[i],[xj,yj]=p[j];if((yi>y)!==(yj>y)&&x<(xj-xi)*(y-yi)/(yj-yi)+xi)c=!c}return c}
VISTAS.registro=()=>`<div class="pag-h"><div><p class="miga">${ic('file-plus','','s16')}Mesa de denuncias</p><h1>Registrar denuncia</h1><p>La denuncia queda en estado <b>registrado</b> hasta que el comisario la valide.</p></div></div>
 <form id="f-reg" class="reg" novalidate><div style="display:flex;flex-direction:column;gap:20px;min-width:0">
 <section class="caja"><div class="caja-h"><h2>${ic('file-text')}Hecho denunciado</h2><small>Paso 1 de 3</small></div><div class="caja-b form-g">
  <div class="campo" id="c-mod"><label for="r-mod">Modalidad</label><select class="ctrl" id="r-mod"><option value="">Seleccione</option>${MODS_L.map(m=>`<option>${m}</option>`).join('')}</select><span class="er">${ic('circle-alert','','s16')}Seleccione la modalidad.</span></div>
  <div class="campo"><label for="r-can">Medio por el que llegó la exigencia</label><select class="ctrl" id="r-can"><option>En persona</option><option>Llamada telefónica</option><option>Mensajería (WhatsApp, Telegram)</option><option>Redes sociales</option></select></div>
  <div class="campo" id="c-fec"><label for="r-fec">Fecha y hora del hecho</label><input class="ctrl" id="r-fec" type="datetime-local"><span class="er">${ic('circle-alert','','s16')}La fecha no puede ser posterior a hoy.</span></div>
  <div class="campo" id="c-mon"><label for="r-mon">Monto exigido</label><div style="display:flex;gap:8px"><label class="sr" for="r-mon-m">Moneda</label><select class="ctrl" id="r-mon-m" style="width:96px;flex:0 0 96px"><option>S/</option><option>US$</option></select><input class="ctrl" id="r-mon" inputmode="decimal" placeholder="Por ejemplo, 1500"></div><span class="ay">Déjelo vacío si no se exigió un monto.</span><span class="er">${ic('circle-alert','','s16')}Use solo números, por ejemplo 1500.</span></div>
  <div class="campo ancho" id="c-des"><label for="r-des">¿Qué ocurrió?</label><textarea class="ctrl" id="r-des" maxlength="500" placeholder="Quién hizo la exigencia, cómo se comunicó y qué pidió."></textarea><span class="ay" id="cc">Mínimo 20 caracteres · 0 de 500</span><span class="er">${ic('circle-alert','','s16')}Describa el hecho con al menos 20 caracteres.</span></div>
 </div></section>
 <section class="caja"><div class="caja-h"><h2>${ic('map-pin')}Lugar del hecho</h2><small>Paso 2 de 3 · toque el mapa para marcar el punto</small></div><div class="caja-b" style="display:flex;flex-direction:column;gap:14px">
  <div class="mapa-r" id="mapa-r" role="application" aria-label="Mapa para marcar el lugar del hecho">${mapaReg()}<div class="pin" id="pin" style="left:52%;top:42%"><svg viewBox="0 0 28 36"><path d="M14 35S2 23 2 13a12 12 0 0 1 24 0c0 10-12 22-12 22z" fill="#005643" stroke="#fff" stroke-width="2"/><circle cx="14" cy="13" r="4.5" fill="#C5A059"/></svg></div></div>
  <div class="campo"><label for="r-dir">Dirección del hecho</label><input class="ctrl" id="r-dir" value="Jr. Huallaga 412, Cercado de Lima"><span class="ay">Se propone según el punto marcado. Puede corregirla.</span></div>
 </div></section>
 <section class="caja"><div class="caja-h"><h2>${ic('id-card')}Denunciante y evidencias</h2><small>Paso 3 de 3</small></div><div class="caja-b" style="display:flex;flex-direction:column;gap:16px">
  <label class="check reserva-op"><input type="checkbox" id="r-res" checked><span><b>${ic('shield-check','color:var(--oro700)','s16')} Reservar la identidad del denunciante.</b><br><span style="color:var(--tx2)">Solo el comisario y el detective principal podrán ver sus datos.</span></span></label>
  <div class="form-g"><div class="campo"><label for="r-nom">Nombres y apellidos</label><input class="ctrl" id="r-nom" autocomplete="off"></div><div class="campo" id="c-dni"><label for="r-dni">DNI</label><input class="ctrl" id="r-dni" inputmode="numeric" maxlength="8"><span class="er">${ic('circle-alert','','s16')}El DNI tiene 8 dígitos.</span></div><div class="campo" id="c-tel"><label for="r-tel">Teléfono de contacto</label><input class="ctrl" id="r-tel" inputmode="tel" maxlength="9"><span class="er">${ic('circle-alert','','s16')}Ingrese un celular de 9 dígitos.</span></div></div>
  <div><label class="soltar" id="soltar">${ic('sub','width:24px;height:24px;color:var(--v)')}<div style="margin-top:6px"><b style="color:var(--v)">Adjuntar archivos</b> o arrástrelos aquí</div><small>Capturas, audios, fotos o documentos · hasta 20 MB cada uno</small><input type="file" id="r-arch" multiple class="sr"></label><ul class="archivos" id="lista-arch"></ul></div>
 </div></section></div>
 <aside class="caja resumen" aria-label="Resumen"><div class="caja-h"><h2>${ic('clipboard-check')}Resumen</h2></div><div class="caja-b" style="display:flex;flex-direction:column;gap:16px">
  <dl><dt>Sector</dt><dd id="s-sec">57</dd><dt>Comisaría</dt><dd id="s-com">Alfonso Ugarte</dd><dt>Coordenadas</dt><dd id="s-xy" class="num">-12.0503, -77.0390</dd><dt>Reserva</dt><dd id="s-res">Sí</dd><dt>Archivos</dt><dd id="s-arch">Ninguno</dd></dl>
  <button type="submit" class="btn btn-p" id="b-g">Registrar denuncia</button><a href="#" class="btn btn-s" data-v="registros">Cancelar</a>
 </div></aside></form>`;
function mapaReg(){let s='<svg viewBox="0 0 610 280" preserveAspectRatio="none" aria-hidden="true"><rect width="610" height="280" fill="#EEF2EF"/><path d="M0 262 C150 236 330 284 610 246" stroke="#C7DDEA" stroke-width="14" fill="none"/>';
 [[60,5],[170,8],[300,5],[430,7],[540,5]].forEach(([x,w])=>s+=`<path d="M${x} 0 L${x+40} 280" stroke="#fff" stroke-width="${w}"/>`);[[70,5],[150,9],[215,5]].forEach(([y,w])=>s+=`<path d="M0 ${y} L610 ${y-20}" stroke="#fff" stroke-width="${w}"/>`);
 ZONAS.forEach((z,i)=>{const p=z.p.split(' ').map(q=>q.split(',').map(Number));const cx=p.reduce((a,b)=>a+b[0],0)/4,cy=p.reduce((a,b)=>a+b[1],0)/4;s+=`<polygon class="zona ${z.s===57?'act':''}" data-i="${i}" points="${z.p}"/><text x="${cx}" y="${cy-34}" text-anchor="middle">Sector ${z.s}</text>`});return s+'</svg>'}
post.registro=()=>{const now=new Date(Date.now()-new Date().getTimezoneOffset()*6e4);$('#r-fec').value=now.toISOString().slice(0,16);$('#r-fec').max=now.toISOString().slice(0,16);
 $('#r-des').oninput=e=>{const n=e.target.value.length;$('#cc').textContent=n<20?`Mínimo 20 caracteres · ${n} de 500`:`${n} de 500`};
 $('#r-res').onchange=e=>$('#s-res').textContent=e.target.checked?'Sí':'No';
 $('#mapa-r').onclick=e=>{const r=e.currentTarget.getBoundingClientRect(),x=(e.clientX-r.left)/r.width,y=(e.clientY-r.top)/r.height;
  const i=ZONAS.findIndex(z=>dentro(x*610,y*280,z.p));if(i<0){toast('Fuera de la jurisdicción','El punto no cae en ningún sector registrado. Márquelo dentro de un sector.',true);return}
  const z=ZONAS[i];$('#pin').style.left=x*100+'%';$('#pin').style.top=y*100+'%';$$('.zona').forEach(p=>p.classList.toggle('act',+p.dataset.i===i));
  $('#s-sec').textContent=z.s;$('#s-com').textContent=z.c;$('#s-xy').textContent=`${(-12.035-y*.03).toFixed(4)}, ${(-77.06+x*.04).toFixed(4)}`;$('#r-dir').value=`${z.calle} ${100+Math.round(x*900)}, ${z.s===12?'Breña':z.s===88?'San Martín de Porres':z.s===5?'Rímac':'Cercado de Lima'}`};
 const inp=$('#r-arch'),sol=$('#soltar');const lista=fs=>{const a=[...fs];$('#lista-arch').innerHTML=a.map(f=>`<li><span>${esc(f.name)}</span><span style="color:var(--tx3)">${(f.size/1048576).toFixed(1)} MB</span></li>`).join('');$('#s-arch').textContent=a.length?`${a.length} archivo${a.length>1?'s':''}`:'Ninguno'};
 inp.onchange=()=>lista(inp.files);['dragenter','dragover'].forEach(t=>sol.addEventListener(t,e=>{e.preventDefault();sol.classList.add('sobre')}));['dragleave','drop'].forEach(t=>sol.addEventListener(t,e=>{e.preventDefault();sol.classList.remove('sobre')}));sol.addEventListener('drop',e=>lista(e.dataTransfer.files));
 $('#f-reg').onsubmit=e=>{e.preventDefault();
  const ok=[marcar('#c-mod',$('#r-mod').value),marcar('#c-fec',$('#r-fec').value&&$('#r-fec').value<=$('#r-fec').max),marcar('#c-mon',!$('#r-mon').value||/^\d+(\.\d{1,2})?$/.test($('#r-mon').value.trim())),marcar('#c-des',$('#r-des').value.trim().length>=20),marcar('#c-dni',!$('#r-dni').value||/^\d{8}$/.test($('#r-dni').value)),marcar('#c-tel',!$('#r-tel').value||/^9\d{8}$/.test($('#r-tel').value))].every(Boolean);
  if(!ok){$('.campo.mal .ctrl').focus();return}
  const b=$('#b-g');b.disabled=true;b.innerHTML='<span class="giro"></span>Registrando…';
  setTimeout(()=>{const id=Math.max(...DEN.map(d=>d.id))+1;const dir=$('#r-dir').value.split(',');DEN.unshift({id,mod:$('#r-mod').value,lugar:dir[0],dist:(dir[1]||'Cercado de Lima').trim(),sec:+$('#s-sec').textContent,est:'REGISTRADO',det:null,h:0,res:$('#r-res').checked,monto:$('#r-mon').value?$('#r-mon-m').value+' '+$('#r-mon').value:'—',nueva:1});
   evento(`Registró la denuncia ${id}`);filtro.registros='todas';ir('registros');toast(`Denuncia ${id} registrada`,'Quedó pendiente de validación del comisario.')},700)}};

/* ======== COMISARIO ======== */
VISTAS.atender=()=>{const enCurso=DEN.filter(d=>ACTIVOS.includes(d.est)).length+OTRAS_ACTIVAS;
 return `<div class="pag-h"><div><p class="miga">${ic('shield-user','','s16')}Comisaría Alfonso Ugarte</p><h1>Por atender</h1><p>${enCurso} denuncias activas en la jurisdicción.</p></div><div class="acc"><button class="btn btn-s" id="b-act">${ic('refr')}Actualizar</button></div></div>
 ${etapas('atender',[['pend','Todo lo pendiente',porValidar().length+sinDet().length+solic().length],['val','Por validar',porValidar().length,porValidar().some(d=>d.h>24)?'+24 h':''],['asig','Sin detective',sinDet().length],['sol','Solicitudes del detective',solic().length],['curso','En investigación',DEN.filter(d=>['EN INVESTIGACIÓN','INTERVENCIÓN PROGRAMADA'].includes(d.est)).length]])}
 <section class="caja"><div class="filtros">${filtrosTxt('Buscar por número, lugar o distrito')}${selMod}<span class="cnt" id="cnt"></span></div>
 <div class="tw"><table><thead><tr><th>N.°</th><th>Modalidad</th><th class="c-res"><span title="Reserva de identidad">${ic('shield-check','','s16')}</span><span class="sr">Reserva</span></th><th>Lugar</th><th>Sector</th><th>Prioridad</th><th>Estado</th><th>Detective</th><th>Espera</th><th class="c-acc"><span class="sr">Acción</span></th></tr></thead><tbody id="tb"></tbody></table></div>${pie('')}</section>
 <div class="fila2b"><section class="caja"><div class="caja-h"><h2>${ic('users')}Carga de detectives</h2><small>Máximo 10 casos activos</small></div><div class="caja-b carga" id="carga"></div></section>
 <section class="caja"><div class="caja-h"><h2>${ic('history')}Movimientos de hoy</h2></div><div class="caja-b"><ul class="hist-l" id="movs"></ul></div></section></div>`};
function accionCom(d){if(d.est==='REGISTRADO')return `<button class="btn btn-p btn-ch" data-rev="${d.id}">Revisar y validar</button>`;if(d.est==='VALIDADO')return `<button class="btn btn-p btn-ch" data-asig="${d.id}">Asignar detective</button>`;if(d.sol)return `<button class="btn btn-p btn-ch" data-sol="${d.id}">Resolver solicitud</button>`;return `<button class="btn btn-s btn-ch" data-ver="${d.id}">Ver detalle</button>`}
function filasCom(){const q=($('#q').value||'').toLowerCase(),m=$('#f-mod').value,f=filtro.atender;
 const r=DEN.filter(d=>(f==='pend'&&(d.est==='REGISTRADO'||d.est==='VALIDADO'||d.sol))||(f==='val'&&d.est==='REGISTRADO')||(f==='asig'&&d.est==='VALIDADO')||(f==='sol'&&d.sol)||(f==='curso'&&['EN INVESTIGACIÓN','INTERVENCIÓN PROGRAMADA'].includes(d.est))).filter(d=>coincide(d,q,m)).sort((a,b)=>b.h-a.h);
 $('#cnt').textContent=`${r.length} denuncia${r.length===1?'':'s'}`;$('#pie').textContent=`Mostrando ${r.length} · ordenadas por tiempo de espera`;
 $('#tb').innerHTML=r.length?r.map(d=>`<tr class="${d.nueva?'nueva':''}"><td>${nro(d.id)}</td><td>${modTD(d)}${d.sol?`<span class="s" style="margin-left:36px">Solicitud: ${d.sol.t==='archivo'?'archivar':'derivar a fiscalía'}</span>`:''}</td><td class="c-res">${resCol(d)}</td><td>${d.lugar}<span class="s">${d.dist}</span></td><td class="num">${d.sec}</td><td>${prio(d)}</td><td>${est(d.est)}</td><td>${d.det!=null?DET[d.det].c:'<span style="color:var(--tx3)">—</span>'}</td><td class="num ${(d.est==='REGISTRADO'||d.est==='VALIDADO')&&d.h>24?'tarde':''}">${(d.est==='REGISTRADO'||d.est==='VALIDADO')&&d.h>24?ic('clock-alert','width:14px;height:14px;margin-right:4px;vertical-align:-2px'):''}${hace(d.h)}</td><td class="c-acc">${accionCom(d)}</td></tr>`).join(''):`<tr><td colspan="10">${f==='pend'?vacio('Todo al día','No hay denuncias por validar, asignar ni solicitudes pendientes.','','ok'):vacio('No hay denuncias en esta etapa','Elija otra etapa o quite el filtro de modalidad.')}</td></tr>`;
 DEN.forEach(d=>d.nueva=0);
 enlazarAcciones($('#tb'))}
function cargaHTML(){return DET.map((d,i)=>{const k=carga(i);return `<div class="f"><div>${d.n}<small>${k>=10?`<span style="color:var(--rojo);font-weight:600">${ic('octagon-alert','width:13px;height:13px;vertical-align:-2px')} Sin cupo</span>`:`${10-k} cupo${10-k===1?'':'s'} libre${10-k===1?'':'s'}`}</small></div>${medidor(k)}<b>${k}/10</b></div>`}).join('')}
post.atender=()=>{$('#carga').innerHTML=cargaHTML();$('#movs').innerHTML=[...EVENTOS].reverse().slice(0,5).map(e=>`<li><span class="h">${e[0]}</span><div>${e[1]}<small>${e[2]}</small></div></li>`).join('');
 cargar('atender','#tb',10,filasCom);enlazarEtapas('atender',filasCom);$('#q').oninput=filasCom;$('#f-mod').onchange=filasCom;
 $('#b-act').onclick=()=>{const b=$('#b-act');b.disabled=true;b.innerHTML='<span class="giro"></span>Actualizando';$('#tb').innerHTML=skel(4,10);setTimeout(()=>{b.disabled=false;b.innerHTML=ic('refr')+'Actualizar';filasCom();toast('Bandeja actualizada','No hay denuncias nuevas desde la última consulta.')},600)}};
const tras=()=>vistaAct==='inicio'?'inicio':'atender';
function revisar(id,origen){const d=DEN.find(x=>x.id===id);
 modal(`<div class="modal-h"><h2>Revisar denuncia ${id}</h2><p>Valide si los datos permiten iniciar la investigación. Si falta algo, obsérvela.</p></div><div class="modal-b"><div class="resumen-m"><b>${d.mod} · ${d.monto}</b>${d.lugar}, ${d.dist} · Sector ${d.sec}<br><span style="color:var(--tx3)">Registrada ${hace(d.h)} por Sub. C. Mendoza</span></div>
  <div class="campo oculto" id="c-mo"><label for="mo">Motivo de la observación</label><textarea class="ctrl" id="mo" placeholder="Por ejemplo: falta la dirección exacta del hecho."></textarea><span class="er">${ic('circle-alert','','s16')}Indique qué debe corregir la mesa de denuncias.</span></div></div>
  <div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-s" id="obs">Observar</button><button class="btn btn-p" id="ok">Validar</button></div>`,origen);
 $('#obs').onclick=()=>{const c=$('#c-mo');if(c.classList.contains('oculto')){c.classList.remove('oculto');$('#mo').focus();$('#obs').textContent='Enviar observación';$('#obs').className='btn btn-p';$('#ok').className='btn btn-s';return}
  if(!marcar('#c-mo',$('#mo').value.trim()))return;d.est='OBSERVADO';d.obs=$('#mo').value.trim();evento(`Observó la denuncia ${id}`);cerrarCapas();ir(tras());toast('Denuncia observada',`La mesa de denuncias verá el motivo y la corregirá.`)};
 $('#ok').onclick=()=>{d.est='VALIDADO';d.h=0;d.nueva=1;evento(`Validó la denuncia ${id}`);cerrarCapas();ir(tras());toast('Denuncia validada',`Ahora asigne un detective a la ${id}.`)}}
function asignar(id,origen){
 modal(`<div class="modal-h"><h2>Asignar detective principal</h2><p>Denuncia ${id}. Cada detective puede llevar hasta 10 casos activos.</p></div><div class="modal-b" role="radiogroup" aria-label="Detective"><div id="m-err"></div>${DET.map((d,i)=>{const k=carga(i);return `<label class="opc"><input type="radio" name="d" value="${i}"><span class="x2"><b>${d.n}</b><small>${k>=10?'Sin cupo':`${10-k} cupo${10-k===1?'':'s'} libre${10-k===1?'':'s'}`}</small></span>${medidor(k)}</label>`}).join('')}</div><div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-p" id="ok">Asignar</button></div>`,origen);
 $('#ok').onclick=()=>{const sel=$('input[name=d]:checked');if(!sel){$('#m-err').innerHTML=`<div class="aviso adv">${ic('info','','s16')}<span>Elija a un detective.</span></div>`;return}
  const i=+sel.value,b=$('#ok');b.disabled=true;b.innerHTML='<span class="giro"></span>Asignando';
  setTimeout(()=>{b.disabled=false;b.textContent='Asignar';if(carga(i)>=10){const m=$('.modal');m.classList.remove('sac');void m.offsetWidth;m.classList.add('sac');$('#m-err').innerHTML=`<div class="aviso mal" role="alert">${ic('alerta','','s16')}<span><b>No se pudo asignar.</b> ${DET[i].n} ya tiene 10 casos activos, que es el máximo. Elija a otro detective.</span></div>`;return}
   const d=DEN.find(x=>x.id===id);d.det=i;d.est='EN INVESTIGACIÓN';d.h=0;evento(`Asignó la ${id} a ${DET[i].c}`);cerrarCapas();ir(tras());toast('Detective asignado',`${DET[i].n} lleva ahora la denuncia ${id}.`)},500)}}
function resolverSol(id,origen){const d=DEN.find(x=>x.id===id),t=d.sol.t;
 modal(`<div class="modal-h"><h2>Solicitud de ${t==='archivo'?'archivo':'derivación a fiscalía'}</h2><p>Denuncia ${id} · enviada por ${DET[d.det].n}</p></div><div class="modal-b"><div class="resumen-m"><b>Motivo del detective</b>${esc(d.sol.m)}</div><div class="campo"><label for="rc">Comentario (opcional)</label><textarea class="ctrl" id="rc"></textarea></div></div>
 <div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-s" id="no">Devolver al detective</button><button class="btn btn-p" id="si">${t==='archivo'?'Aprobar archivo':'Autorizar derivación'}</button></div>`,origen);
 $('#no').onclick=()=>{delete d.sol;evento(`Devolvió la solicitud de la ${id}`);cerrarCapas();ir(tras());toast('Solicitud devuelta','El caso sigue en investigación.')};
 $('#si').onclick=()=>{d.est=t==='archivo'?'ARCHIVADO':'DERIVADO A FISCALÍA';delete d.sol;evento(t==='archivo'?`Archivó la denuncia ${id}`:`Derivó la ${id} a fiscalía`);cerrarCapas();ir(tras());toast(t==='archivo'?'Denuncia archivada':'Derivación autorizada',`La denuncia ${id} quedó ${t==='archivo'?'archivada':'derivada a fiscalía'}.`)}}
VISTAS.detectives=()=>`<div class="pag-h"><div><p class="miga">${ic('users','','s16')}Comisaría Alfonso Ugarte</p><h1>Detectives</h1><p>Casos activos de cada detective. El sistema impide pasar de 10.</p></div></div>
 <section class="caja"><div class="tw"><table><thead><tr><th>Detective</th><th>Unidad</th><th>Casos activos</th><th>Cupo</th><th>Casos en esta comisaría</th></tr></thead><tbody>${DET.map((d,i)=>{const k=carga(i),m=DEN.filter(x=>x.det===i&&ACTIVOS.includes(x.est));return `<tr><td><span style="display:flex;gap:10px;align-items:center;font-weight:600"><span class="av" style="width:30px;height:30px;flex-basis:30px;box-shadow:none">${d.c.split(' ').slice(-2).map(x=>x[0]).join('')}</span>${d.n}</span></td><td>${i<2?'Depincri Cercado':'Depincri Breña'}</td><td><div style="display:flex;gap:10px;align-items:center">${medidor(k,120)}<span class="num">${k}/10</span></div></td><td class="${k>=10?'tarde':''}">${k>=10?ic('octagon-alert','width:14px;height:14px;vertical-align:-2px')+' Sin cupo':10-k}</td><td>${m.length?m.map(x=>`${nro(x.id)}`).join(', '):'—'}</td></tr>`}).join('')}</tbody></table></div>${pie(`${DET.length} detectives`,'Cupo máximo: 10 casos activos')}</section>`;
post.detectives=()=>enlazarAcciones($('#main'));

/* ======== DETECTIVE ======== */
const diasEstado=d=>Math.round(d.h/24);
VISTAS.casos=()=>{const k=carga(0);
 return `<div class="pag-h"><div><p class="miga">${ic('user-round-search','','s16')}Depincri Cercado</p><h1>Mis casos</h1><p>Denuncias en las que usted es detective principal.</p></div><div class="mi-carga" role="img" aria-label="Casos activos: ${k} de 10"><div><small style="color:var(--tx3);display:block;font-size:12px">Casos activos</small><b>${k} de 10</b></div>${medidor(k)}</div></div>
 <section class="caja"><div class="filtros">${filtrosTxt('Buscar en mis casos')}<label class="sr" for="f-e">Estado</label><select class="ctrl" id="f-e"><option value="">Todos los estados</option><option value="EN INVESTIGACIÓN">En investigación</option><option value="INTERVENCIÓN PROGRAMADA">Intervención programada</option></select><span class="cnt" id="cnt"></span></div>
 <div class="tw"><table><thead><tr><th>N.°</th><th>Modalidad</th><th>Lugar</th><th>Prioridad</th><th>Estado</th><th>Días en el estado</th><th>Última anotación</th><th class="c-acc"><span class="sr">Acción</span></th></tr></thead><tbody id="tb"></tbody></table></div>${pie('','Los casos con más de 15 días en el mismo estado se marcan en ámbar.')}</section>
 <div class="fila2"><section class="caja"><div class="caja-h"><h2>${ic('calendar-clock')}Próximas intervenciones</h2><a href="#" class="btn btn-t btn-ch" data-v="agenda">Ver todas</a></div><div class="caja-b agenda" id="ag"></div></section>
 <section class="caja"><div class="caja-h"><h2>${ic('send')}Solicitudes enviadas al comisario</h2></div><div class="caja-b" id="sols"></div></section></div>`};
const ULT={31699:'Diligencia en Av. Tacna, 04/12',31696:'Se recibió el desistimiento, 03/12',31688:'Intervención programada, 05/12'};
function filasDet(){const q=($('#q').value||'').toLowerCase(),e=$('#f-e').value;const r=mios().filter(d=>(!e||d.est===e)&&coincide(d,q,''));
 $('#cnt').textContent=`${r.length} de ${mios().length}`;$('#pie').textContent=`Mostrando ${r.length} de ${mios().length} casos`;
 $('#tb').innerHTML=r.length?r.map(d=>{const dd=diasEstado(d);return `<tr class="${d.nueva?'nueva':''}"><td>${nro(d.id)}</td><td>${modTD(d)}<span class="s" style="margin-left:36px">${d.monto}</span></td><td>${d.lugar}<span class="s">Sector ${d.sec}</span></td><td>${prio(d)}</td><td>${est(d.est)}</td><td class="num ${dd>15?'ojo':''}">${dd>15?ic('clock-alert','width:14px;height:14px;margin-right:4px;vertical-align:-2px'):''}${dd} d</td><td>${ULT[d.id]||'Registró un avance hoy'}${d.sol?'<span class="s">Solicitud de archivo pendiente</span>':''}</td><td class="c-acc">${d.est==='INTERVENCIÓN PROGRAMADA'?`<button class="btn btn-p btn-ch" data-res="${d.id}">Registrar resultado</button>`:d.sol?`<button class="btn btn-s btn-ch" data-ver="${d.id}">Ver detalle</button>`:`<button class="btn btn-p btn-ch" data-av="${d.id}">Registrar avance</button>`}</td></tr>`}).join(''):`<tr><td colspan="8">${vacio('Sin casos con ese criterio','Pruebe con otro estado o borre la búsqueda.')}</td></tr>`;
 DEN.forEach(d=>d.nueva=0);
 enlazarAcciones($('#tb'))}
function citasHTML(){const c=mios().filter(d=>d.est==='INTERVENCIÓN PROGRAMADA');if(!c.length)return vacio('Sin intervenciones programadas','Cuando programe una intervención desde «Registrar avance» aparecerá aquí.','','ok');
 return c.map((d,i)=>`<div class="cita"><div class="dia"><small>${i?'JUE':'LUN'}</small><b>${i?'10':'07'}</b></div><img class="patrullero" src="ilustraciones/patrullero.svg" alt="" aria-hidden="true"><div><b>Intervención en ${d.lugar.split(',').pop().trim()}</b><div class="paso">${ic('clock-alert','width:13px;height:13px;vertical-align:-2px')} ${i?'09:30':'06:00'} · ${exp(d.id)} · 6 efectivos · jefe operativo: Cap. Vargas</div></div><button class="btn btn-s btn-ch" data-ver="${d.id}">Ver caso</button></div>`).join('')}
function solsHTML(){const s=mios().filter(d=>d.sol);return s.length?`<ul class="hist-l">${s.map(d=>`<li><span class="h">${d.id}</span><div>${d.sol.t==='archivo'?'Archivo':'Derivación a fiscalía'} · esperando al comisario<small>${esc(d.sol.m)}</small></div></li>`).join('')}</ul>`:`<p style="margin:0;color:var(--tx2)">No tiene solicitudes pendientes.</p>`}
post.casos=()=>{cargar('casos','#tb',8,filasDet);$('#q').oninput=filasDet;$('#f-e').onchange=filasDet;$('#ag').innerHTML=citasHTML();$('#sols').innerHTML=solsHTML();enlazarAcciones($('#ag'))};
VISTAS.agenda=()=>`<div class="pag-h"><div><p class="miga">${ic('calendar-days','','s16')}Depincri Cercado</p><h1>Intervenciones</h1><p>Operativos programados en sus casos.</p></div></div><section class="caja"><div class="caja-b agenda" id="ag"></div></section>`;
post.agenda=()=>{$('#ag').innerHTML=citasHTML();enlazarAcciones($('#ag'))};
function avance(id,origen){
 modal(`<div class="modal-h"><h2>Registrar avance</h2><p>Denuncia ${id}</p></div><div class="modal-b" role="radiogroup" aria-label="Tipo de avance">
  ${[['dil','Diligencia realizada','Queda en el historial; el caso sigue en investigación.'],['int','Programar intervención','El caso pasa a intervención programada.'],['fis','Solicitar derivación a fiscalía','La decide el comisario.'],['arc','Solicitar archivo','Lo aprueba el comisario.']].map((o,i)=>`<label class="opc"><input type="radio" name="o" value="${o[0]}" ${i?'':'checked'}><span class="x2"><b>${o[1]}</b><small>${o[2]}</small></span></label>`).join('')}
  <div class="campo" id="c-nt"><label for="nt">Detalle</label><textarea class="ctrl" id="nt" placeholder="Qué se hizo, con quién y qué se obtuvo."></textarea><span class="er">${ic('circle-alert','','s16')}Describa el avance.</span></div>
  <div class="campo"><span class="lb">Evidencias (opcional)</span><label class="soltar" style="padding:12px">${ic('paperclip','width:18px;height:18px;color:var(--v);vertical-align:-4px')} Adjuntar archivos<input type="file" multiple class="sr" id="ev"></label><ul class="archivos" id="evl"></ul></div></div>
  <div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-p" id="ok">Guardar</button></div>`,origen);
 $('#ev').onchange=e=>$('#evl').innerHTML=[...e.target.files].map(f=>`<li><span>${esc(f.name)}</span></li>`).join('');
 $('#ok').onclick=()=>{if(!marcar('#c-nt',$('#nt').value.trim()))return;const d=DEN.find(x=>x.id===id),o=$('input[name=o]:checked').value,t=$('#nt').value.trim();ULT[id]=t.slice(0,48)+(t.length>48?'…':'');d.nueva=1;
  if(o==='int'){d.est='INTERVENCIÓN PROGRAMADA';d.h=0;toast('Intervención programada','Aparece en su agenda. El jefe operativo asignará a los efectivos.')}
  else if(o==='fis'||o==='arc'){d.sol={t:o==='arc'?'archivo':'derivacion',m:t};toast('Solicitud enviada','El comisario la verá en su bandeja.')}
  else{d.h=0;toast('Diligencia registrada',`Se añadió al historial de la ${id}.`)}
  evento(`Registró un avance en la ${id}`);cerrarCapas();ir(vistaAct)}}
function resultado(id,origen){
 modal(`<div class="modal-h"><h2>Resultado de la intervención</h2><p>Denuncia ${id}</p></div><div class="modal-b" role="radiogroup" aria-label="Resultado"><label class="opc"><input type="radio" name="r" value="con" checked><span class="x2"><b>Con hallazgos</b><small>Hubo detenidos o se incautaron evidencias.</small></span></label><label class="opc"><input type="radio" name="r" value="sin"><span class="x2"><b>Sin hallazgos</b><small>El caso vuelve a investigación.</small></span></label>
 <div class="campo"><label for="nd">Detenidos</label><input class="ctrl" id="nd" type="number" min="0" value="0" inputmode="numeric"></div><div class="campo" id="c-rs"><label for="rs">Resumen</label><textarea class="ctrl" id="rs"></textarea><span class="er">${ic('circle-alert','','s16')}Escriba un resumen de la intervención.</span></div></div>
 <div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-p" id="ok">Guardar resultado</button></div>`,origen);
 $('#ok').onclick=()=>{if(!marcar('#c-rs',$('#rs').value.trim()))return;const d=DEN.find(x=>x.id===id);d.est='EN INVESTIGACIÓN';d.h=0;d.nueva=1;ULT[id]='Resultado de la intervención registrado';evento(`Registró el resultado de la intervención ${id}`);cerrarCapas();ir(vistaAct);toast('Resultado registrado','Si corresponde, solicite la derivación a fiscalía desde «Registrar avance».')}}

/* ======== ANALISTA ======== */
const SEC=[{s:5,n:11,v:-18},{s:12,n:28,v:-5},{s:33,n:19,v:12},{s:57,n:42,v:31},{s:88,n:35,v:8},{s:21,n:6,v:0},{s:44,n:14,v:4},{s:172,n:0,v:0}];
const MODS=[['Cobro de cupos',.46],['Extorsión a transportistas',.25],['Amenaza telefónica',.18],['Amenaza por redes',.11]];
let periodo=1,modSel='',secSel=57,capas={calor:true,pines:true};
const factor=()=>periodo*(modSel?MODS.find(m=>m[0]===modSel)[1]:1);
const nSec=s=>Math.round(s.n*factor());
const ESCALA=['#D5E3DD','#7FB3A2','#2E7D66','#00402F','#C20B19'];
const col=n=>{const f=factor();return n>=40*f?ESCALA[4]:n>=30*f?ESCALA[3]:n>=18*f?ESCALA[2]:n>=8*f?ESCALA[1]:ESCALA[0]};
const sectorXY=s=>{const p=SECT[s.s],[x,y]=MAPA.xy(p.lat,p.lon);return{s:s.s,x,y,com:p.com}};
const sectoresMapa=()=>SEC.map(s=>{const n=nSec(s);return{...sectorXY(s),n,c:col(n)==='#D5E3DD'?'#7FB3A2':col(n)}});
const TIPOS_L={'Cobro de cupos':['Bodega','Puesto de mercado','Ferretería','Taller mecánico','Obra en construcción'],'Extorsión a transportistas':['Paradero','Empresa de mototaxis','Empresa de combis'],'Amenaza telefónica':['Clínica dental','Colegio particular','Botica'],'Amenaza por redes':['Pollería','Gimnasio','Restaurante']};
function puntosAna(){const out=[];SEC.forEach(s=>{const n=nSec(s),c=sectorXY(s),r=rnd(s.s*7919+Math.round(periodo*10));
  for(let i=0;i<n;i++){let mod=modSel;if(!mod){const t=(i+.5)/n;let a=0;mod=MODS.find(m=>(a+=m[1])>=t)?.[0]||MODS[0][0]}const sd=12+Math.sqrt(s.n)*1.6;
   const L=TIPOS_L[mod];out.push({x:c.x+gauss(r)*sd,y:c.y+gauss(r)*sd,mod,sec:s.s,lug:L[i%L.length],d:1+Math.floor(r()*30*periodo)})}});return out}
VISTAS.mapa=()=>{const tot=SEC.reduce((a,s)=>a+nSec(s),0),top=[...SEC].sort((a,b)=>nSec(b)-nSec(a))[0];
 return `<div class="pag-h"><div><p class="miga">${ic('radar','','s16')}Análisis territorial</p><h1>Mapa del delito</h1><p>Denuncias por sector según el lugar del hecho. No incluye datos del denunciante.</p></div><div class="acc"><label class="sr" for="m-per">Período</label><select class="ctrl" id="m-per" style="width:auto"><option value="1">Últimos 30 días</option><option value="2.8">Últimos 90 días</option><option value="10.6">Año 2026</option></select><label class="sr" for="m-mod">Modalidad</label><select class="ctrl" id="m-mod" style="width:auto"><option value="">Todas las modalidades</option>${MODS.map(m=>`<option>${m[0]}</option>`).join('')}</select></div></div>
 ${tira([{t:'Denuncias en el período',val:tot.toLocaleString('es-PE'),delta:periodo===1?12:0,pct:true,subeMalo:true,neutro:periodo!==1,txt:periodo===1?'frente a los 30 días anteriores':'comparación solo para 30 días'},{t:'Sector con más denuncias',val:'S'+top.s,delta:top.v,pct:true,subeMalo:true,txt:SECT[top.s].com},{t:modSel?'Modalidad filtrada':'Modalidad principal',val:modSel?Math.round(MODS.find(m=>m[0]===modSel)[1]*100):46,suf:' %',delta:0,neutro:true,txt:modSel||'Cobro de cupos'},{t:'Sectores con alza',val:SEC.filter(s=>s.v>0).length,suf:` de ${SEC.length}`,delta:1,subeMalo:true,txt:'frente al mes anterior'}])}
 <div class="mapa-lay"><section class="caja"><div class="mapa-barra" role="group" aria-label="Filtrar por modalidad">${MODS.map(m=>`<button type="button" class="mchip ${modSel?'hay-sel':''}" aria-pressed="${modSel===m[0]}" data-mod="${m[0]}">${modIco(m[0],false)}${m[0]}</button>`).join('')}
   <div class="capas" role="group" aria-label="Capas del mapa"><label><input type="checkbox" id="cp-calor" ${capas.calor?'checked':''}>Calor por sector</label><label><input type="checkbox" id="cp-pines" ${capas.pines?'checked':''}>Denuncias</label></div></div>
  <div class="grande" id="mp"></div></section>
 <aside class="caja ficha" aria-live="polite"><div class="caja-h"><h2 id="fs-t"></h2><small>Seleccione un sector o un punto</small></div><div class="caja-b" id="fs"></div></aside></div>
 <section class="caja"><div class="caja-h"><h2>${ic('list-filter')}Denuncias recientes</h2><small>Sin datos personales</small></div><div class="tw"><table><thead><tr><th>N.°</th><th>Modalidad</th><th>Distrito</th><th>Sector</th><th>Estado</th><th>Registrada</th></tr></thead><tbody>${DEN.filter(d=>!modSel||d.mod===modSel).map(d=>`<tr><td>${exp(d.id)}</td><td>${modTD(d)}</td><td>${d.dist}</td><td class="num">${d.sec}</td><td>${est(d.est)}</td><td class="num">${hace(d.h)}</td></tr>`).join('')||`<tr><td colspan="6">${vacio('Sin denuncias recientes','No hay denuncias de esta modalidad en la muestra.','','mapa')}</td></tr>`}</tbody></table></div></section>`};
function fichaSec(){const s=SEC.find(x=>x.s===secSel),n=nSec(s),rank=[...SEC].sort((a,b)=>b.n-a.n).findIndex(x=>x.s===secSel)+1,info=SECT[s.s];
 $('#fs-t').innerHTML=`${ic('map-pinned')}Sector ${s.s}`;
 const den=DEN.filter(d=>d.sec===s.s&&(!modSel||d.mod===modSel));
 $('#fs').innerHTML=`<div class="ficha-cab"><span class="n">${n}</span><span><b>denuncias</b><br><span class="${s.v>0?'sube':s.v<0?'baja':''}">${s.v>0?ic('arrow-up-right','width:14px;height:14px')+'+':s.v<0?ic('arrow-down-right','width:14px;height:14px')+'−':''}${Math.abs(s.v)} %</span> <small style="color:var(--tx3)">variación mensual</small></span></div>
 <div class="ficha-sep"></div><dl><dt>Comisaría</dt><dd>${info.com}</dd><dt>Distrito</dt><dd>${info.dist}</dd><dt>Puesto en la división</dt><dd>${rank} de ${SEC.length}</dd><dt>Modalidad principal</dt><dd>${n?(modSel||'Cobro de cupos'):'—'}</dd></dl>
 <div class="ficha-sep"></div><p class="st">Por modalidad</p><div class="barras">${MODS.map(m=>{const v=modSel?(m[0]===modSel?n:0):Math.round(n*m[1]),mx=modSel?n:n*.46;return `<div class="f"><div><span>${modIco(m[0])}${m[0]}</span><b class="num">${v}</b></div><div class="p"><i style="width:${mx?v/mx*100:0}%;--bc:${MAPA.modDe(m[0]).c}"></i></div></div>`}).join('')}</div>
 <div class="ficha-sep"></div><p class="st">Denuncias de la muestra</p>${den.length?`<ul class="ficha-lista">${den.map(d=>`<li><button data-ver="${d.id}">${modIco(d.mod)}<span>${exp(d.id)} · ${d.mod}<small>${EST[d.est][0]} · ${hace(d.h)}</small></span></button></li>`).join('')}</ul>`:`<p style="margin:0;color:var(--tx2);font-size:13.5px">Sin denuncias de la muestra en este sector.</p>`}`;
 enlazarAcciones($('#fs'))}
let mapaAna=null;
post.mapa=()=>{$('#m-per').value=String(periodo);$('#m-mod').value=modSel;
 $('#m-per').onchange=e=>{periodo=+e.target.value;ir('mapa')};$('#m-mod').onchange=e=>{modSel=e.target.value;ir('mapa')};
 $$('.mchip').forEach(b=>b.onclick=()=>{modSel=modSel===b.dataset.mod?'':b.dataset.mod;ir('mapa');$(`.mchip[data-mod="${b.dataset.mod}"]`)?.focus()});
 const el=$('#mp');
 mapaAna=MAPA.crear(el,{vista:{x:230,y:400,w:520,h:500},etiqueta:'Mapa del delito: sectores y denuncias',sectores:sectoresMapa(),puntos:puntosAna(),selSec:secSel,
  tip:p=>`<b>${p.mod}</b><small>${p.lug} · Sector ${p.sec} · hace ${p.d} d</small>`,
  onPunto:p=>{secSel=p.sec;fichaSec()},onSector:s=>{secSel=s;fichaSec()},
  alPintar:(n,g)=>{const c=el.querySelector('.mapa-cont');if(c)c.textContent=`${n.toLocaleString('es-PE')} denuncias · ${g} ${g===1?'marca':'marcas'}`},
  extra:`<span class="mapa-cont" aria-live="polite"></span><div class="mapa-ley" aria-hidden="true"><span>Intensidad por sector</span><span class="esc">Menos ${ESCALA.map(c=>`<i style="background:${c}"></i>`).join('')} Más</span><span class="g"><i></i>Grupo de denuncias (clic para acercar)</span></div>`});
 mapaAna.capas(capas);
 ['calor','pines'].forEach(k=>$('#cp-'+k).onchange=e=>{capas[k]=e.target.checked;mapaAna.capas(capas)});
 fichaSec()};

/* gráficos */
const SEMANAS=[33,35,36,38,36,38,40,41];
function lineaSemanal(id,W=440){const H=210,x0=36,x1=W-12,y0=16,y1=H-28,mn=30,mx=45,X=i=>x0+i*(x1-x0)/(SEMANAS.length-1),Y=v=>y1-(v-mn)/(mx-mn)*(y1-y0);
 const pts=SEMANAS.map((v,i)=>[X(i),Y(v)]),l=pts.map(p=>p.map(n=>n.toFixed(1)).join(',')).join(' ');
 return `<div class="graf" id="${id}"><svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Denuncias por semana, semanas 42 a 49: ${SEMANAS.join(', ')}. Sube de 33 a 41.">
  <defs><linearGradient id="${id}-a" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#005643" stop-opacity=".18"/><stop offset="1" stop-color="#005643" stop-opacity="0"/></linearGradient></defs>
  ${[30,35,40,45].map(v=>`<line class="rej" x1="${x0}" x2="${x1}" y1="${Y(v)}" y2="${Y(v)}"/><text class="eje" x="${x0-8}" y="${Y(v)+4}" text-anchor="end">${v}</text>`).join('')}
  <polygon points="${x0},${y1} ${l} ${x1},${y1}" fill="url(#${id}-a)"/><polyline points="${l}" fill="none" stroke="#005643" stroke-width="2" stroke-linejoin="round" stroke-linecap="round"/>
  <line class="guia" x1="0" x2="0" y1="${y0}" y2="${y1}"/>
  ${pts.map((p,i)=>`<circle cx="${p[0]}" cy="${p[1]}" r="${i===7?5:4}" fill="${i===7?'#005643':'#fff'}" stroke="#005643" stroke-width="2"/>`).join('')}
  <text x="${pts[7][0]}" y="${pts[7][1]-12}" text-anchor="end" font-size="13" font-weight="600" fill="#111827" font-family="IBM Plex Sans,sans-serif">41</text>
  ${SEMANAS.map((v,i)=>`<text class="eje" x="${X(i)}" y="${H-8}" text-anchor="middle">S${i+42}</text><rect class="hit" data-i="${i}" x="${X(i)-(x1-x0)/14}" y="${y0}" width="${(x1-x0)/7}" height="${y1-y0}"/>`).join('')}
 </svg><div class="mapa-tip"></div></div>`}
function enlazarLinea(id){let g=$('#'+id);if(!g)return;const w=Math.round(g.clientWidth);if(w>0){g.outerHTML=lineaSemanal(id,w);g=$('#'+id)}const svg=g.querySelector('svg'),tip=g.querySelector('.mapa-tip'),gu=g.querySelector('.guia');
 g.querySelectorAll('.hit').forEach(h=>{h.addEventListener('pointerenter',()=>{const i=+h.dataset.i,c=svg.querySelectorAll('circle')[i],vb=svg.viewBox.baseVal,r=svg.getBoundingClientRect(),cx=+c.getAttribute('cx'),cy=+c.getAttribute('cy');
  gu.setAttribute('x1',cx);gu.setAttribute('x2',cx);gu.classList.add('ver');tip.innerHTML=`<b>Semana ${i+42}</b><small>${SEMANAS[i]} denuncias${i?` · ${SEMANAS[i]-SEMANAS[i-1]>=0?'+':''}${SEMANAS[i]-SEMANAS[i-1]} vs. anterior`:''}</small>`;
  tip.style.left=cx/vb.width*r.width+'px';tip.style.top=cy/vb.height*r.height+'px';tip.classList.add('ver')})});
 svg.addEventListener('pointerleave',()=>{tip.classList.remove('ver');gu.classList.remove('ver')})}
function rankingSec(){return `<ol class="ranking">${[...SEC].filter(s=>s.n).sort((a,b)=>b.v-a.v).slice(0,5).map((s,i)=>`<li><span class="pos">${i+1}</span><span><b>Sector ${s.s}</b> · ${SECT[s.s].com}<br><small style="color:var(--tx3)">${s.n} denuncias en 30 días</small></span><span class="${s.v>0?'sube':s.v<0?'baja':''}" style="display:flex;align-items:center;gap:3px">${ic(s.v>0?'arrow-up-right':s.v<0?'arrow-down-right':'minus','width:14px;height:14px')}${s.v>0?'+':s.v<0?'−':''}${Math.abs(s.v)} %</span></li>`).join('')}</ol>`}
/* dona: etapas ordenadas → una sola gama de verde (secuencial) */
const ETAPAS=[['Registradas u observadas',24,'#B5D3C8'],['Validadas sin detective',9,'#7FB3A2'],['En investigación',64,'#2E7D66'],['Intervención programada',21,'#005643'],['Derivadas a fiscalía',17,'#00241C']];
function dona(){const T=ETAPAS.reduce((a,e)=>a+e[1],0),R1=80,R0=52,c=90;let a0=-Math.PI/2;
 const arcos=ETAPAS.map(e=>{const a1=a0+e[1]/T*Math.PI*2,g=.012,s=a0+g,f=a1-g,lg=f-s>Math.PI?1:0,P=(r,a)=>`${(c+r*Math.cos(a)).toFixed(2)} ${(c+r*Math.sin(a)).toFixed(2)}`;
  const d=`M${P(R1,s)}A${R1} ${R1} 0 ${lg} 1 ${P(R1,f)}L${P(R0,f)}A${R0} ${R0} 0 ${lg} 0 ${P(R0,s)}Z`;a0=a1;return `<path d="${d}" fill="${e[2]}"><title>${e[0]}: ${e[1]} (${Math.round(e[1]/T*100)} %)</title></path>`}).join('');
 return `<div class="dona"><svg viewBox="0 0 180 180" role="img" aria-label="Denuncias activas por etapa: ${ETAPAS.map(e=>e[0]+' '+e[1]).join(', ')}.">${arcos}<text x="90" y="88" text-anchor="middle" font-size="26" font-weight="600" fill="#111827" font-family="IBM Plex Sans,sans-serif">${T}</text><text x="90" y="106" text-anchor="middle" font-size="11" fill="#5F6B66" font-family="IBM Plex Sans,sans-serif">activas</text></svg>
 <ul class="ley-l">${ETAPAS.map(e=>`<li><i style="background:${e[2]}"></i><span>${e[0]}</span><b>${e[1]}</b><small>${Math.round(e[1]/T*100)} %</small></li>`).join('')}</ul></div>`}
VISTAS.reportes=()=>{const tot=MODS.map(m=>[m[0],Math.round(155*m[1])]);
 return `<div class="pag-h"><div><p class="miga">${ic('chart-column','','s16')}Oficina de Estadística</p><h1>Reportes</h1><p>Indicadores de los últimos 30 días para planificar patrullajes e intervenciones.</p></div><div class="acc"><button class="btn btn-s" id="csv">${ic('desc')}Descargar CSV</button></div></div>
 <div class="fila2"><section class="caja"><div class="caja-h"><h2>${ic('chart-column')}Por modalidad</h2><small>155 denuncias</small></div><div class="caja-b barras">${tot.map((m,i)=>`<div class="f"><div><span>${modIco(m[0])}${m[0]}</span><b class="num">${m[1]} <small style="color:var(--tx3);font-weight:500">${Math.round(m[1]/155*100)} %</small></b></div><div class="p"><i style="width:${m[1]/tot[0][1]*100}%;animation-delay:${i*60}ms;--bc:${MAPA.modDe(m[0]).c}"></i></div></div>`).join('')}</div></section>
 <section class="caja"><div class="caja-h"><h2>${ic('chart-line')}Denuncias por semana</h2><small>Últimas 8 semanas · las 4 últimas suman 155</small></div><div class="caja-b">${lineaSemanal('ls-r')}</div></section></div>
 <div class="fila2"><section class="caja"><div class="caja-h"><h2>${ic('chart-pie')}Denuncias activas por etapa</h2><small>Además, 20 cerradas (resueltas o archivadas)</small></div><div class="caja-b">${dona()}</div></section>
 <section class="caja"><div class="caja-h"><h2>${ic('trending-up')}Sectores con mayor alza</h2><small>Frente a noviembre</small></div><div class="caja-b">${rankingSec()}</div></section></div>`};
function descargarCSV(){const filas=[['numero','modalidad','distrito','sector','estado'],...DEN.map(d=>[d.id,d.mod,d.dist,d.sec,EST[d.est][0]])];const csv='﻿'+filas.map(f=>f.map(x=>`"${String(x).replace(/"/g,'""')}"`).join(';')).join('\n');
 const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([csv],{type:'text/csv'}));a.download='sigdae_denuncias_30_dias.csv';document.body.appendChild(a);a.click();a.remove();toast('Descarga iniciada','sigdae_denuncias_30_dias.csv, sin datos personales.')}
post.reportes=()=>{$('#csv').onclick=descargarCSV;enlazarLinea('ls-r')};

/* ======== ADMIN DE DATOS ======== */
let pestAct='Modalidades';
const CAT={Modalidades:{cols:['Nombre','Descripción'],uso:[1,1,1,1,0],f:[['Cobro de cupos','Pago periódico exigido a un negocio',1],['Amenaza telefónica','Exigencia por llamada o mensaje de voz',1],['Extorsión a transportistas','Cobro a empresas o unidades de transporte',1],['Amenaza por redes','Exigencia por redes sociales o mensajería',1],['Préstamo gota a gota','Cobro con amenaza por deuda informal',0]]},
 Monedas:{cols:['Código','Nombre'],uso:[1,1],f:[['PEN','Sol',1],['USD','Dólar estadounidense',1]]},
 Comisarías:{cols:['Nombre','Sector y distrito'],uso:[1,1,1,1],f:[['Alfonso Ugarte','Sector 57 · Cercado de Lima',1],['Monserrate','Sector 33 · Cercado de Lima',1],['Breña','Sector 12 · Breña',1],['Condevilla','Sector 88 · San Martín de Porres',1]]},
 Sectores:{cols:['Sector','Distrito'],geo:1,uso:[1,1,1,1,1],f:[['Sector 5','Rímac',1],['Sector 12','Breña',1],['Sector 33','Cercado de Lima',1],['Sector 57','Cercado de Lima',1],['Sector 88','San Martín de Porres',1]]}};
VISTAS.catalogos=()=>`<div class="pag-h"><div><p class="miga">${ic('database','','s16')}Unidad de TI</p><h1>Catálogos</h1><p>Valores que usan los formularios del sistema. Cada cambio queda en la auditoría.</p></div><div class="acc"><button class="btn btn-p" id="b-add">${ic('plus')}Agregar</button></div></div>
 <section class="caja"><div class="pest" role="tablist" aria-label="Catálogo">${Object.keys(CAT).map(k=>`<button role="tab" aria-selected="${k===pestAct}" data-p="${k}">${k}<span class="c">${CAT[k].f.length}</span></button>`).join('')}</div>
 <div class="tw" id="tcat"></div></section>
 <p style="margin:0;font-size:13px;color:var(--tx2);display:flex;gap:6px;align-items:center">${ic('lock-keyhole','','s16')} Este perfil no tiene acceso al contenido de las denuncias.</p>`;
function miniPoly(i,grande){const r=CAT.Sectores.f[i],num=r?+String(r[0]).replace(/\D/g,''):0,info=SECT[num];
 if(!info)return `<svg class="mini-mapa" viewBox="0 0 64 56" aria-hidden="true"><polygon points="10,10 50,6 54,40 14,46" fill="rgba(0,86,67,.18)" stroke="#005643" stroke-width="1.5"/></svg>`;
 const [x,y]=MAPA.xy(info.lat,info.lon),w=grande?260:170,h=grande?110:105;
 return MAPA.mini({id:'cat'+i+(grande?'g':''),vista:{x:x-w/2,y:y-h/2,w,h},ancho:grande?480:104,sel:info.dist,marcas:[{x,y}],cls:'mini-mapa',nombres:!!grande})}
function filasCat(){const c=CAT[pestAct];
 $('#tcat').innerHTML=`<table><thead><tr>${c.geo?'<th>Contorno</th>':''}<th>${c.cols[0]}</th><th>${c.cols[1]}</th><th>Activo</th><th class="c-acc"><span class="sr">Acciones</span></th></tr></thead><tbody>${c.f.map((r,i)=>`<tr class="${r.nueva?'nueva':''}">${c.geo?`<td>${miniPoly(i)}</td>`:''}<td style="font-weight:600">${pestAct==='Modalidades'&&MAPA.MOD[r[0]]?`<span class="td-mod">${modIco(r[0])}${esc(r[0])}</span>`:esc(r[0])}</td><td style="color:var(--tx2)">${esc(r[1])}</td><td><button class="sw" role="switch" aria-checked="${!!r[2]}" aria-label="${esc(r[0])} activo" data-sw="${i}"></button></td><td class="c-acc"><div style="display:flex;gap:6px;justify-content:flex-end"><button class="btn btn-s btn-ch" data-ed="${i}">${ic(c.geo?'map-pin-plus':'file-pen','','s16')}${c.geo?'Reemplazar contorno':'Editar'}</button><button class="btn btn-s btn-ch" style="color:var(--rojo)" data-del="${i}">Eliminar</button></div></td></tr>`).join('')}</tbody></table>`;
 c.f.forEach(r=>r.nueva=0);
 $$('[data-sw]').forEach(b=>b.onclick=()=>{const r=c.f[b.dataset.sw];r[2]=r[2]?0:1;b.setAttribute('aria-checked',!!r[2]);toast(r[2]?'Valor activado':'Valor desactivado',`«${r[0]}» ${r[2]?'vuelve a aparecer':'ya no aparecerá'} en los formularios.`)});
 $$('[data-ed]').forEach(b=>b.onclick=()=>editarCat(+b.dataset.ed,b));$$('[data-del]').forEach(b=>b.onclick=()=>eliminarCat(+b.dataset.del,b))}
function editarCat(i,origen){const c=CAT[pestAct],nuevo=i<0,r=nuevo?['','',1]:c.f[i];
 if(c.geo&&!nuevo){modal(`<div class="modal-h"><h2>Reemplazar contorno · ${esc(r[0])}</h2><p>Los sectores se guardan como geometría (SDO_GEOMETRY). Suba un GeoJSON con un solo polígono en EPSG:4326.</p></div><div class="modal-b">${miniPoly(i,true).replace('class="mini-mapa"','class="mini-mapa" style="width:100%;height:170px"')}<label class="soltar">${ic('sub','width:18px;height:18px;color:var(--v);vertical-align:-4px')} Seleccionar archivo .geojson<input type="file" accept=".geojson,.json" class="sr" id="gj"></label><ul class="archivos" id="gjl"></ul><div class="aviso adv">${ic('alerta','','s16')}<span>Las denuncias ya registradas conservan su sector. El nuevo contorno solo aplica a las siguientes.</span></div></div><div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-p" id="ok">Reemplazar</button></div>`,origen);
  $('#gj').onchange=e=>$('#gjl').innerHTML=[...e.target.files].map(f=>`<li>${esc(f.name)}</li>`).join('');$('#ok').onclick=()=>{if(!$('#gj').files.length){$('#gjl').innerHTML='<li style="color:var(--rojo);background:var(--rojo50)">Seleccione un archivo GeoJSON.</li>';return}cerrarCapas();toast('Contorno actualizado',`${r[0]} usa la nueva geometría.`)};return}
 modal(`<div class="modal-h"><h2>${nuevo?'Agregar a '+pestAct.toLowerCase():'Editar · '+esc(r[0])}</h2></div><div class="modal-b"><div class="campo" id="c-nn"><label for="nn">${c.cols[0]}</label><input class="ctrl" id="nn" value="${esc(r[0])}"><span class="er">${ic('circle-alert','','s16')}Este dato es obligatorio y no puede repetirse.</span></div><div class="campo"><label for="nd">${c.cols[1]}</label><input class="ctrl" id="nd" value="${esc(r[1])}"></div></div><div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-p" id="ok">Guardar</button></div>`,origen);
 $('#nn').focus();$('#ok').onclick=()=>{const n=$('#nn').value.trim();if(!marcar('#c-nn',n&&!c.f.some((x,j)=>j!==i&&x[0].toLowerCase()===n.toLowerCase())))return;
  if(nuevo){const f=[n,$('#nd').value.trim()||'—',1];f.nueva=1;c.f.unshift(f);c.uso.unshift(0)}else{r[0]=n;r[1]=$('#nd').value.trim()||'—';r.nueva=1}cerrarCapas();ir('catalogos');toast(nuevo?'Valor agregado':'Cambios guardados',`«${n}» en ${pestAct.toLowerCase()}.`)}}
function eliminarCat(i,origen){const c=CAT[pestAct],r=c.f[i];
 if(c.uso[i]){modal(`<div class="modal-h"><h2>No se puede eliminar «${esc(r[0])}»</h2><p>Hay registros que lo usan. Eliminarlo rompería su historial.</p></div><div class="modal-b"><div class="aviso info">${ic('info','','s16')}<span>Puede <b>desactivarlo</b>: dejará de aparecer en los formularios y los registros existentes no cambian.</span></div></div><div class="modal-p"><button class="btn btn-s" data-cerrar>Cerrar</button>${r[2]?'<button class="btn btn-p" id="des">Desactivar</button>':''}</div>`,origen);
  $('#des')&&($('#des').onclick=()=>{r[2]=0;cerrarCapas();filasCat();toast('Valor desactivado',`«${r[0]}» ya no aparecerá en los formularios.`)});return}
 modal(`<div class="modal-h"><h2>¿Eliminar «${esc(r[0])}»?</h2><p>Se quitará de ${pestAct.toLowerCase()}. Esta acción no se puede deshacer.</p></div><div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-r" id="ok">Eliminar</button></div>`,origen);
 $('#ok').onclick=()=>{c.f.splice(i,1);c.uso.splice(i,1);cerrarCapas();ir('catalogos');toast('Valor eliminado',`«${r[0]}» se quitó del catálogo.`)}}
post.catalogos=()=>{filasCat();$$('[data-p]').forEach(b=>b.onclick=()=>{pestAct=b.dataset.p;$$('[data-p]').forEach(x=>x.setAttribute('aria-selected',x===b));filasCat()});$('#b-add').onclick=e=>editarCat(-1,e.currentTarget)};
const PER=[['Luis Quispe Huamán','S1 PNP','Detective','Depincri Cercado',1],['Marco Ríos Paz','Sargento','Detective','Depincri Cercado',1],['Rosa Díaz León','Suboficial','Detective','Depincri Breña',1],['José Campos Vega','S2 PNP','Detective','Depincri Breña',1],['Carla Mendoza Ríos','Suboficial','Mesa de denuncias','Alfonso Ugarte',1],['Raúl Herrera Soto','Comandante','Comisario','Alfonso Ugarte',1],['Pedro Salas Ruiz','S2 PNP','Efectivo de campo','Alfonso Ugarte',0]];
VISTAS.personal=()=>`<div class="pag-h"><div><p class="miga">${ic('users','','s16')}Unidad de TI</p><h1>Personal</h1><p>Efectivos que pueden registrar denuncias o recibir casos.</p></div><div class="acc"><button class="btn btn-p" id="b-np">${ic('user-plus')}Registrar efectivo</button></div></div>
 <section class="caja"><div class="filtros">${filtrosTxt('Buscar por nombre o unidad')}<label class="sr" for="f-esp">Especialidad</label><select class="ctrl" id="f-esp"><option value="">Todas las especialidades</option><option>Detective</option><option>Mesa de denuncias</option><option>Comisario</option><option>Efectivo de campo</option></select><span class="cnt" id="cnt"></span></div><div class="tw"><table><thead><tr><th>Nombre</th><th>Grado</th><th>Especialidad</th><th>Unidad</th><th>Estado</th><th class="c-acc"><span class="sr">Acción</span></th></tr></thead><tbody id="tb"></tbody></table></div>${pie('')}</section>`;
function filasPer(){const q=$('#q').value.toLowerCase(),e=$('#f-esp').value;const r=PER.map((p,i)=>[p,i]).filter(([p])=>(!e||p[2]===e)&&(!q||`${p[0]} ${p[3]}`.toLowerCase().includes(q)));$('#cnt').textContent=`${r.length} efectivo${r.length===1?'':'s'}`;$('#pie').textContent=`Mostrando ${r.length} de ${PER.length} efectivos`;
 $('#tb').innerHTML=r.length?r.map(([p,i])=>`<tr class="${p.nueva?'nueva':''}"><td style="font-weight:600">${esc(p[0])}</td><td>${esc(p[1])}</td><td>${esc(p[2])}</td><td>${esc(p[3])}</td><td>${p[4]?`<span class="est" style="--c:#15803D">${ic('circle-check')}Activo</span>`:`<span class="est" style="--c:#4B5563">${ic('circle-x')}Inactivo</span>`}</td><td class="c-acc"><button class="btn btn-s btn-ch" data-ep="${i}">${ic('user-cog','','s16')}Editar</button></td></tr>`).join(''):`<tr><td colspan="6">${vacio('Sin resultados','Revise el nombre o cambie la especialidad.')}</td></tr>`;
 PER.forEach(p=>p.nueva=0);$$('[data-ep]').forEach(b=>b.onclick=()=>editarPer(+b.dataset.ep,b))}
function editarPer(i,origen){const nuevo=i<0,p=nuevo?['','S2 PNP','Detective','Alfonso Ugarte',1]:PER[i];const op=(arr,v)=>arr.map(x=>`<option ${x===v?'selected':''}>${x}</option>`).join('');
 modal(`<div class="modal-h"><h2>${nuevo?'Registrar efectivo':'Editar · '+esc(p[0])}</h2></div><div class="modal-b"><div class="campo" id="c-pn"><label for="pn">Apellidos y nombres</label><input class="ctrl" id="pn" value="${esc(p[0])}"><span class="er">${ic('circle-alert','','s16')}Ingrese el nombre completo.</span></div><div class="form-g"><div class="campo"><label for="pg">Grado</label><select class="ctrl" id="pg">${op(['S2 PNP','S1 PNP','Suboficial','Sargento','Teniente','Capitán','Comandante'],p[1])}</select></div><div class="campo"><label for="pe">Especialidad</label><select class="ctrl" id="pe">${op(['Detective','Mesa de denuncias','Comisario','Efectivo de campo'],p[2])}</select></div></div><div class="campo"><label for="pu">Unidad</label><select class="ctrl" id="pu">${op(['Alfonso Ugarte','Depincri Cercado','Depincri Breña'],p[3])}</select></div>${nuevo?'':`<label class="check"><input type="checkbox" id="pa" ${p[4]?'checked':''}><span>Activo. Si lo desactiva, deja de recibir casos nuevos.</span></label>`}</div><div class="modal-p"><button class="btn btn-s" data-cerrar>Cancelar</button><button class="btn btn-p" id="ok">Guardar</button></div>`,origen);
 $('#ok').onclick=()=>{if(!marcar('#c-pn',$('#pn').value.trim().split(' ').length>=2))return;const f=[$('#pn').value.trim(),$('#pg').value,$('#pe').value,$('#pu').value,nuevo?1:($('#pa').checked?1:0)];f.nueva=1;if(nuevo)PER.unshift(f);else PER[i]=f;cerrarCapas();ir('personal');toast(nuevo?'Efectivo registrado':'Cambios guardados',f[0])}}
post.personal=()=>{filasPer();$('#q').oninput=filasPer;$('#f-esp').onchange=filasPer;$('#b-np').onclick=e=>editarPer(-1,e.currentTarget)};

/* ---------- capas con foco retenido ---------- */
let origenFoco=null;
function cerrarCapas(){$$('.fondo,.cajon,.modal-f').forEach(e=>e.remove())}
function cerrarCapa(){if($('.modal-f')){$('.modal-f').remove();if($('.cajon'))$('.cajon').focus();else origenFoco?.focus?.();return}if($('.cajon')){cerrarCapas();origenFoco?.focus?.()}}
function modal(html,origen){if(!$('.cajon'))origenFoco=origen||document.activeElement;$('.modal-f')?.remove();document.body.insertAdjacentHTML('beforeend',`<div class="modal-f"><div class="modal" role="dialog" aria-modal="true" aria-labelledby="mt">${html.replace('<h2>','<h2 id="mt">')}</div></div>`);
 $('.modal-f').onclick=e=>{if(e.target.classList.contains('modal-f')||e.target.closest('[data-cerrar]'))cerrarCapa()};
 setTimeout(()=>{const f=$('.modal').querySelector('input:not([type=radio]):not(.sr),textarea,select,input[type=radio]')||$('.modal [data-cerrar]');f?.focus()},30)}

/* línea de tiempo del caso */
const ORDEN={REGISTRADO:1,OBSERVADO:1,VALIDADO:2,'EN INVESTIGACIÓN':3,'INTERVENCIÓN PROGRAMADA':4,'DERIVADO A FISCALÍA':5,RESUELTO:5,ARCHIVADO:5};
function lineaCaso(d){const idx=ORDEN[d.est],det=d.det!=null?DET[d.det].n:null;
 const cierre={'DERIVADO A FISCALÍA':['Derivada a fiscalía','gavel'],RESUELTO:['Caso resuelto','circle-check'],ARCHIVADO:['Denuncia archivada','archive']}[d.est]||['Cierre: fiscalía, resolución o archivo','flag'];
 const P=[
  ['Denuncia registrada','file-plus','Sub. C. Mendoza · Comisaría Alfonso Ugarte'],
  d.est==='OBSERVADO'?['Observada por el comisario','circle-alert',esc(d.obs||'')]:idx===1?['Validación del comisario','badge-check',`En espera ${hace(d.h)}`]:['Validada por el comisario','badge-check','Cmdte. Herrera'],
  idx===2?['Asignación de detective','user-plus',`Validada ${hace(d.h)} · sin detective`]:['Detective principal asignado','user-check',det||'Pendiente'],
  ['En investigación','user-round-search',idx===3?`${ULT[d.id]||'Diligencias en curso'} · ${hace(d.h)}`:idx>3?(ULT[d.id]||'Diligencias realizadas'):'Pendiente'],
  ['Intervención','calendar-clock',idx===4?(d.id===31688?'Lunes 7, 06:00 · Jr. Paruro 940':'Programada'):idx>4?'Realizada':'Si corresponde'],
  [cierre[0],cierre[1],idx===5?hace(d.h):'Pendiente']];
 return `<ol class="linea">${P.map((p,i)=>{const cl=i<idx?'hecho':i===idx?(idx===5?'hecho':'actual'):'pend';return `<li class="${cl}"><span class="nodo">${ic(cl==='hecho'&&i!==idx?'check':p[1])}</span><b>${p[0]}${cl==='actual'?' <span class="sr">(etapa actual)</span>':''}</b><small>${p[2]}</small></li>`}).join('')}</ol>`}
function detalle(id,origen){const d=DEN.find(x=>x.id===id);if(!d)return;cerrarCapas();origenFoco=origen||document.activeElement;
 const verDatos=R.k==='com'||(R.k==='det'&&d.det===0)||(R.k==='desk'&&!d.res);
 let acc='';if(R.k==='com')acc=d.est==='REGISTRADO'?`<button class="btn btn-p" id="cj-a">Revisar y validar</button>`:d.est==='VALIDADO'?`<button class="btn btn-p" id="cj-a">Asignar detective</button>`:d.sol?`<button class="btn btn-p" id="cj-a">Resolver solicitud</button>`:'';
 if(R.k==='det'&&d.det===0)acc=d.est==='INTERVENCIÓN PROGRAMADA'?`<button class="btn btn-p" id="cj-a">Registrar resultado</button>`:d.sol?'':`<button class="btn btn-p" id="cj-a">Registrar avance</button>`;
 if(R.k==='desk'&&d.est==='OBSERVADO')acc=`<button class="btn btn-p" id="cj-a">Corregir</button>`;
 document.body.insertAdjacentHTML('beforeend',`<div class="fondo"></div><aside class="cajon" role="dialog" aria-modal="true" aria-labelledby="cjt" tabindex="-1"><div class="cj-h"><div style="display:flex;gap:12px;align-items:center"><img src="img/emblema.png" alt="" width="34" height="42"><div><small>Expediente</small><h2 id="cjt">N.° ${id}-${ANIO}</h2></div></div><button class="x" aria-label="Cerrar">${ic('cerrar')}</button></div>
 <div class="cj-b" id="cjb"><div style="display:flex;flex-direction:column;gap:12px" aria-label="Cargando" role="status"><div class="sk" style="width:40%"></div><div class="sk" style="width:80%;height:20px"></div><div class="sk" style="width:100%;height:140px"></div><div class="sk" style="width:65%"></div><div class="sk" style="width:75%"></div></div></div>${acc?`<div class="cj-f">${acc}</div>`:''}</aside>`);
 $('.fondo').onclick=cerrarCapa;$('.cajon .x').onclick=cerrarCapa;$('.cajon .x').focus();
 const a=$('#cj-a');if(a)a.onclick=()=>{const f={com:d.est==='REGISTRADO'?revisar:d.est==='VALIDADO'?asignar:resolverSol,det:d.est==='INTERVENCIÓN PROGRAMADA'?resultado:avance,desk:corregir}[R.k];f(id,a)};
 const p=xyDen(d);
 setTimeout(()=>{if(!$('#cjb'))return;$('#cjb').innerHTML=`<div class="cj-res">${modIco(d.mod,false)}<div><div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center">${est(d.est)}${prio(d)}</div><h3>${d.mod}</h3><div style="color:var(--tx2)">${esc(d.lugar)}, ${d.dist}</div></div></div>
 ${d.est==='OBSERVADO'?`<div class="aviso adv">${ic('alerta','','s16')}<span><b>Observación del comisario:</b> ${esc(d.obs)}</span></div>`:''}
 ${d.sol?`<div class="aviso info">${ic('info','','s16')}<span><b>Solicitud de ${d.sol.t==='archivo'?'archivo':'derivación'} pendiente:</b> ${esc(d.sol.m)}</span></div>`:''}
 ${d.est==='DERIVADO A FISCALÍA'||(d.sol&&d.sol.t==='derivacion')?`<div><p class="st">Derivación a Fiscalía</p><figure class="ilu-der chica"><img src="img/ilustracion-derecho.png" alt="Ilustración de efectivos de la Policía Nacional del Perú"></figure><dl class="dl" style="margin-top:10px"><dt>Estado</dt><dd>${d.est==='DERIVADO A FISCALÍA'?'Derivada · '+hace(d.h):'Pendiente de autorización del comisario'}</dd><dt>Fiscalía</dt><dd>Fiscalía Provincial Penal de Lima</dd><dt>Oficio</dt><dd>${oficio(140+d.id%37)}</dd></dl></div>`:''}
 <div class="cj-mapa">${MAPA.mini({id:'cj',vista:{x:p.x-110,y:p.y-60,w:220,h:120},ancho:470,sel:d.dist,puntos:[{x:p.x,y:p.y,mod:d.mod}],escPin:1.2,nombres:true,fNom:1})}</div>
 <div><p class="st">Datos del hecho</p><dl class="dl"><dt>Sector</dt><dd>${d.sec} · ${SECT[d.sec]?.com||''}</dd><dt>Monto exigido</dt><dd>${d.monto}</dd><dt>Detective</dt><dd>${d.det!=null?DET[d.det].n:'Sin asignar'}</dd><dt>En este estado</dt><dd>${hace(d.h).replace('hace ','')}</dd></dl></div>
 <div><p class="st">Denunciante</p>${d.res?`<div class="reserva"><span class="ico">${ic('shield-check')}</span><span><b>Identidad reservada</b>${verDatos?'Usted puede verla por su rol. No la comparta fuera del expediente.':'Solo la ven el comisario y el detective principal.'}</span></div>`:`<div class="reserva abierta"><span class="ico">${ic(verDatos?'eye':'eye-off')}</span><span><b>Sin reserva de identidad</b>${verDatos?'El denunciante no pidió reserva.':'Su perfil no tiene acceso a los datos del denunciante.'}</span></div>`}
  ${verDatos?`<dl class="dl" style="margin-top:12px"><dt>Nombre</dt><dd>Juana Pérez Ccori</dd><dt>Teléfono</dt><dd class="num">987 654 321</dd></dl>`:''}</div>
 <div><p class="st">Evidencias · 3</p><div class="evid"><div><span class="ico">${ic('image','','s16')}</span><b>captura_01.jpg</b><small>Imagen · 1,2 MB</small></div><div><span class="ico">${ic('image','','s16')}</span><b>captura_02.jpg</b><small>Imagen · 0,9 MB</small></div><div><span class="ico">${ic('audio-lines','','s16')}</span><b>audio_llamada.m4a</b><small>Audio · 3,4 MB</small></div></div></div>
 <div><p class="st">Línea de tiempo del caso</p>${lineaCaso(d)}</div>`},300)}
