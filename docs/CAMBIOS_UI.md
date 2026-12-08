# CAMBIOS_UI — auditoría prototipo vs. aplicación real

Auditoría del 6-dic-2026. **No se editó nada** de la aplicación, de las plantillas ni de la base: solo se abrieron páginas y se tomaron capturas.

- **Prototipo:** `index.html` servido en `http://127.0.0.1:8090/` (cuentas de demostración del propio prototipo).
- **App real:** `http://localhost:8080/` con las 5 cuentas de demostración. Todo fue **de solo lectura**: no se envió ningún formulario POST (salvo el inicio de sesión, con credenciales correctas e incorrectas).
- **Capturas** (escritorio 1440×900, y 390×844 para celular):
  - `capturas_ui/auditoria/proto/` — prototipo (52 archivos, más `_dump.json` y `_dump2.json` con los textos).
  - `capturas_ui/auditoria/app/` — app real (47 archivos, más `_dump.json` y `_dump2.json`).
  - `capturas_ui/auditoria/lado/` — **51 comparaciones lado a lado** (`<pantalla prototipo>__<pantalla app>.png`; donde no hay equivalente, el recuadro dice «no existe»).

## 1. Conclusiones principales

1. **El CSS, las imágenes y el JS de mapa son idénticos** (comparados con `cmp`), y el login ya es prácticamente igual. La diferencia no está en los estilos sino en **qué pantallas existen y qué datos las alimentan**.
2. **Lo que la app no tiene en ningún rol:** pantalla **Inicio**, campana de **notificaciones**, franja de avisos, **toasts**, aviso de **sesión** (15 min), menú de usuario desplegable, **cajón lateral** de detalle, **modales** de acción, buscador y filtro por modalidad, indicador de **prioridad**, columna «hace X h», esqueletos de carga.
3. **El prototipo trabaja con datos que el servidor no produce hoy** (ver sección 7): variaciones «frente a ayer», prioridad Alta/Media/Baja, notificaciones, libro de ocurrencias, agenda de intervenciones, tendencias semanales, auditoría, estado activo/desactivado de catálogos, adjuntos, medio de la exigencia, punto en mapa. Mostrarlos exigiría Java/SQL, que la regla 1 prohíbe; inventarlos en el cliente lo prohíbe la regla 3.
4. **Lo que la app tiene y el prototipo no:** Geografía (comisarías y sectores, admin), páginas 403/404, y para el analista un mapa por **celdas** con base OpenStreetMap, resumen real y filtros por fecha, estado y sector. El prototipo no tiene pantallas de error 403/404 (`grep` sin coincidencias).
5. **Acciones del prototipo que la app no ofrece:** corregir una denuncia observada (mesa), programar intervención y registrar su resultado (detective), desactivar valores de catálogo, adjuntar evidencias, marcar el punto del hecho en un mapa. Dependen del servidor, no de plantillas.
6. **Error de maquetación en celular (app):** a 390 px el `rol-chip` («Mesa de denuncias») se superpone con los íconos de navegación y el botón «Cerrar sesión» ocupa media cabecera (`capturas_ui/auditoria/lado/mov_*`). El prototipo usa íconos, chip corto «Mesa», campana y solo el avatar, con «Cerrar sesión» dentro del menú.
7. **Datos de la app que se ven raros** (no son de interfaz): textos como «POLICE STATION 001», «Extortion demand reported…», un carácter dañado en la descripción de la 31804 («integraci�n») y 321 denuncias en la comisaría 001 frente a las 11 del prototipo.

Esfuerzo: **bajo** = solo plantilla/CSS con datos que ya llegan; **medio** = plantilla + JS de presentación nuevo con datos que ya llegan, o varias plantillas; **alto** = necesita datos o acciones que el servidor no entrega (hoy imposible sin tocar Java/SQL) o es un componente complejo.

## 2. Componentes compartidos (todos los roles)

| Pieza del prototipo | Equivalente en la app | Diferencias visibles | Datos y servidor | Esfuerzo |
|---|---|---|---|---|
| Cabecera: escudo, **nav con insignia numérica** (p. ej. «Denuncias ①»), rol-chip, avatar | `fragments/cabecera.html` | Mismo escudo, rol-chip y estilos. Falta la pestaña **Inicio**, las insignias, la campana y el avatar como botón. | Insignias (pendientes por rol): la app solo calcula conteos por estado; ver sección 7. | Medio |
| **Campana de notificaciones** (menú «Marcar todas como leídas») | no existe | Menú con lista, contador y estado leído/no leído. | **No** hay origen de notificaciones en el servidor. | Alto |
| **Menú de usuario** (nombre, rol · lugar, usuario, aviso de 15 min, «Cerrar sesión») | texto fijo + botón «Cerrar sesión» | La app muestra siempre el botón blanco; el prototipo lo mete en un menú. | `u.nombre()`, `u.rol()`, `u.lugar()` ya existen; el usuario Oracle/cuenta no se pasa a la vista (la sesión lo tiene). | Bajo |
| **Franja de avisos** (p. ej. «El comisario observó la denuncia 31703…», «Ver observadas», ✕) | no existe | Banda ámbar bajo la cabecera con acción. | Hay conteos por estado (observadas) en la bandeja de mesa; no hay «la comisaría observó la X». | Medio |
| **Toasts** («Denuncia reenviada…») | `aviso ok/mal` dentro de la página (ya existe en detalle y formularios) | Distinta presentación: bloque fijo en la página vs. tarjeta flotante con temporizador. | Los mensajes ya llegan (`exito`, `error`). | Bajo |
| **Aviso de sesión** (a los 13 min: «se cerrará en N min · Seguir conectado») y cierre por inactividad | no existe | Franja roja con cuenta atrás y botón. | Duración de sesión (15 min) es configuración del servidor; «Seguir conectado» necesitaría una llamada que renueve la sesión (hoy no hay endpoint). | Medio |
| **Cajón lateral** de detalle (mapa pequeño, datos, denunciante reservado, evidencias, línea de tiempo) | página completa `denuncia-detalle.html` | Otra estructura: la app es una página con cajas; el prototipo, un panel sobre la lista. | Detalle y cronología ya los entrega el servidor; **mapa pequeño y evidencias no**. | Alto |
| **Modales de acción** (revisar, asignar, resolver solicitud, avance, resultado, editar/eliminar/agregar catálogo, registrar/editar efectivo) | formularios dentro de `denuncia-detalle.html` y páginas de edición | Mismos campos en esencia, otro contenedor. | Los POST con CSRF ya existen para validar, observar, asignar, avance, archivo, derivación, aprobar y rechazar. | Medio |
| **Esqueletos de carga** y **estados vacíos** con ilustración | estado vacío con texto y «Ver todas» (sin ilustración) | Falta la ilustración (`estado_sin_resultados.svg`, `estado_todo_al_dia.svg`, `estado_mapa_vacio.svg`, ya en `static/`). | — | Bajo |
| **Buscador `/`** + filtro por modalidad | no existe (el parámetro `?q=` se ignora: 321 filas con `q=zzzzzzzz`) | Falta el cuadro de búsqueda y el desplegable. | **No** hay filtro de texto ni de modalidad en `list_inbox`. | Alto |
| **Insignia «Prioridad» (Alta/Media/Baja)** | no existe | Columna y chips de color. | **No existe en la base**; el prototipo la calcula en el cliente con datos de ejemplo. | Alto |
| Fechas relativas «hace 2 h» | fecha y hora absolutas | Cambia el texto de la columna. | `registrada` ya llega; se puede formatear en la plantilla. | Bajo |

## 3. Mesa de denuncias (`mesa01`)

| Pantalla del prototipo | Equivalente en la app | Diferencias visibles | Datos que necesita y si el servidor los entrega | Esfuerzo |
|---|---|---|---|---|
| **Inicio** (saludo «Buenos días, Sub. C. Mendoza», banner con escudo e ilustración del horizonte, KPIs «Registradas hoy / Observadas por corregir / Esperan validación / En trámite / Total» con «+1 frente a ayer», «Requieren su atención», «Libro de ocurrencias», mini-mapa) | **no existe** (tras el login se abre la bandeja) | Toda la pantalla. | Total, observadas y por etapa: **sí** (`conteos`). Registradas hoy, variaciones, libro de ocurrencias y mini-mapa: **no**. «Requieren su atención» (observadas primero): se puede armar con `pagina(estado=OBSERVED)`. | Alto (completa) / Medio (reducida a lo que ya llega) |
| **Denuncias** (bandeja: pestañas Todas/Observadas·corregir/Esperan validación/En trámite, buscador, filtro de modalidad, tabla con prioridad, reserva de identidad y «hace X h») | `/mesa` (`bandeja.html`) | La app tiene **9 pestañas por estado** (Todas, Registrada, Observada, Validada, En investigación, Intervención programada, Derivada a fiscalía, Resuelta, Archivada) frente a 4 agrupadas; columnas distintas (Denunciante, Monto, Dirección; sin Prioridad). Sin buscador ni filtro. Paginada (25 por página). | Estados y conteos: **sí**. Búsqueda, modalidad, prioridad: **no**. Agrupar pestañas es solo presentación. | Medio |
| **Corregir** una observada (modal con la observación, dirección y aclaración, «Reenviar a validación») | **no existe** (solo se ve el motivo en el detalle) | La mesa no puede corregir desde la app. | **No** hay acción en el servidor para corregir y reenviar. | Alto |
| **Registrar denuncia** (3 pasos: hecho, **lugar con mapa para marcar el punto**, denunciante y **evidencias**; panel «Resumen» con sector, coordenadas, reserva y archivos; botón fijo) | `/mesa/registrar` (`registro-mesa.html`) | La app es un formulario largo de una sola columna. Faltan: mapa de sectores con punto y dirección sugerida, «Medio por el que llegó la exigencia», panel Resumen, adjuntar archivos. Tiene opciones propias (Identificado/Anónimo, Frecuencia de pago, selección de sector). | Campos de la app: modalidad, ocurrió, sector, dirección, descripción, monto, moneda, frecuencia, denunciante. **No** se envían medio, coordenadas ni archivos. Sectores de la comisaría: **sí**. | Alto |
| **Detalle** (cajón) | `/mesa/denuncia/{id}` | Ver sección 2: es una página; el cajón incluye mapa, evidencias y línea de tiempo con íconos. La app muestra datos, observación y «Historial». | Cronología y observación: **sí**. Mapa y evidencias: **no**. | Alto |
| Estado vacío («sin resultados») | `?estado=VALIDATED_BY_STATION` (0 filas) | Texto + «Ver todas», sin ilustración. | Sí. | Bajo |

## 4. Comisario (`comisario01`)

| Pantalla del prototipo | Equivalente en la app | Diferencias visibles | Datos que necesita y si el servidor los entrega | Esfuerzo |
|---|---|---|---|---|
| **Inicio** (saludo, mapa de jurisdicción con casos activos, «Por validar» con tendencia, «Derivación a Fiscalía» con ilustración, «Sin detective / Solicitudes del detective / Activas», «Prioridad del día», «Cuadro de detectives» con medidor n/10) | **no existe** | Toda la pantalla. | Cuadro de detectives con carga n/10: **sí** (`detectives()`, `DetectiveCarga`). Solicitudes pendientes: **sí** (`pendientes()`). Por validar/sin detective/activas: **sí**, por conteos. Tendencias, mapa de jurisdicción, «más de 24 h»: **no**. | Alto |
| **Por atender** (5 pestañas: Todo lo pendiente, Por validar +24 h, Sin detective, Solicitudes del detective, En investigación; columnas Detective y Espera; botones por fila «Revisar y validar / Asignar detective / Resolver solicitud») | `/comisario` (misma `bandeja.html` que la mesa) | La app muestra la misma lista que la mesa (9 pestañas por estado) y un bloque «Revisar y decidir» solo cuando hay solicitudes pendientes (**no había ninguna en la base**, no pude verlo). Sin columnas Detective/Espera ni botones de acción por fila. | Pendientes por etapa: **sí**. «Espera» y «+24 h»: calculable con `registrada`; detective de cada fila: **no** llega en la bandeja. | Alto |
| **Detectives** (tabla con carga n/10, «Sin cupo», casos en esta comisaría) | **no existe** como pantalla | Toda la pantalla. | `detectives()` ya entrega nombre y carga; lista de casos por detective: **no**. | Medio |
| **Modal «Revisar denuncia»** (resumen + Cancelar / Observar / Validar) | bloque «Decisión del comisario» en el detalle de una REGISTRADA (formularios Validar y Observar con motivo) | Mismas acciones y reglas; distinto contenedor. | Sí (POST con CSRF existentes). | Medio |
| **Modal «Asignar detective principal»** (lista con cupos libres) | bloque «Asignar detective principal» en el detalle de una VALIDADA | Mismo contenido, otro contenedor. **No pude abrirlo en la app**: ninguna denuncia estaba en estado Validada. | Carga por detective: **sí**. | Medio |
| **Modal «Resolver solicitud»** (motivo del detective, comentario, «Devolver / Aprobar») | bloque «Decisión del comisario sobre la solicitud» | Igual que arriba. **No pude abrirlo en la app** (sin solicitudes pendientes). | Solicitudes: **sí**. | Medio |
| **Cajón de detalle** | `/comisario/denuncia/{id}` | Ver sección 2. | — | Alto |
| Campana (3 avisos) y franja («Requiere su atención…») | no existe | — | **No** hay origen. | Alto |

## 5. Detective (`detective01`)

| Pantalla del prototipo | Equivalente en la app | Diferencias visibles | Datos que necesita y si el servidor los entrega | Esfuerzo |
|---|---|---|---|---|
| **Inicio** («Lleva 7 de 10 casos activos…», **Próxima intervención**, KPIs, «Expedientes a su cargo») | **no existe** | Toda la pantalla. | Carga n/10: **sí** (`carga()`). Próxima intervención y días promedio en el estado: **no**. | Alto |
| **Mis casos** (casos activos 7 de 10, buscador, filtro por estado, columnas Prioridad, Días en el estado, Última anotación, botones por fila «Registrar avance / Registrar resultado / Ver detalle») | `/detective` (`casos-detective.html`) | La app muestra 8 pestañas por estado con conteos y columnas Denunciante, Sector, Asignado, Dirección; botón único «Abrir caso». Sin buscador, sin «última anotación», sin prioridad. | Casos y conteos: **sí**. Última anotación y días en el estado: **no** en la lista. | Medio |
| **Intervenciones** (agenda: «LUN 07 · Jr. Paruro 940 · 06:00 · 6 efectivos · jefe operativo») | **no existe** | Toda la pantalla. | La tabla `intervention` existe en la base, pero **ningún servicio de la app la lee**. | Alto |
| **Modal «Registrar avance»** (diligencia / programar intervención / solicitar derivación / solicitar archivo + detalle + evidencias) | bloque «Su trabajo en este caso» en el detalle (Registrar avance, Solicitar archivo, Solicitar derivación a Fiscalía) | Faltan **Programar intervención** y **evidencias**. | Avance, archivo y derivación: **sí**. Programar intervención y adjuntos: **no**. | Alto |
| **Modal «Resultado de la intervención»** (con/sin hallazgos, detenidos) | **no existe** | — | **No** hay acción en el servidor. | Alto |
| **Cajón de detalle** del caso | `/detective/denuncia/{id}` | Ver sección 2. Incluye en la app la cronología y el estado de solicitudes. | — | Alto |

## 6. Analista (`analista01`) y Administrador (`admin01`)

| Pantalla del prototipo | Equivalente en la app | Diferencias visibles | Datos que necesita y si el servidor los entrega | Esfuerzo |
|---|---|---|---|---|
| **Analista · Inicio** (resumen de 30 días «155 (+12 %)», mapa de intensidad por sector, sector con mayor alza, «Descargar CSV», sectores con mayor alza) | **no existe** | Toda la pantalla. | Totales del período: **sí** (`resumen`). Variaciones mensuales, alzas por sector y CSV: **no**. | Alto |
| **Analista · Mapa del delito** (filtros Período/Modalidad, 4 KPIs con variación, capas, **polígonos de sectores con grupos y calor**, ficha del sector, denuncias recientes) | `/analista` (`analista-mapa.html` + `analista-mapa.js`) | Misma idea, **otra solución**: la app muestra sectores y **celdas** sobre base OpenStreetMap con filtros Modalidad/Estado/Sector/Desde/Hasta, panel «Detalle» y «Resumen» (31 705 denuncias, por modalidad y por estado con barras). Sin KPIs con variación ni tabla de denuncias recientes. El mapa pinta los **sectores** como polígonos coloreados y desde el zoom 12 pide **celdas** del área visible (`analista-mapa.js`, `ZOOM_CELDAS = 12`); en la captura, a zoom de carga, se ven las celdas. Los 400 sectores de la base son cuadrículas sintéticas, no los distritos reales que dibuja el prototipo. | Conteos y polígonos: **sí**. Variación frente al período anterior: **no**. «Denuncias recientes» con distrito: **no** (el analista no ve direcciones). | Alto |
| **Analista · Reportes** (por modalidad, denuncias por semana, activas por etapa, sectores con mayor alza, CSV) | **no existe** (el «Resumen» del mapa cubre modalidad y estado) | Faltan semana, alzas y CSV. | Modalidad y estado: **sí**. Serie semanal y alzas: **no**. | Alto |
| **Admin · Inicio** (valores activos, catálogos, «Sectores con contorno», **Libro de auditoría**) | **no existe** | Toda la pantalla. | Catálogos con conteos de uso: **sí**. Valores activos/desactivados y libro de auditoría: **no** en la app. | Alto |
| **Admin · Catálogos** (4 pestañas: Modalidades, Monedas, Comisarías, Sectores; columna «Activo»; Agregar / Editar / Eliminar con aviso «se puede desactivar») | `/admin` (`admin-catalogos.html`) y `/admin/catalogos/{tipo}/{id}` | La app tiene catálogos de modalidades, monedas, fiscalías, especialidades, rangos y estados (solo lectura), con «Lo usan N denuncias». Comisarías y sectores van aparte, en Geografía. | Crear, editar y eliminar: **sí**. **Desactivar** y la columna «Activo» en catálogos: **no** (el servidor solo permite eliminar lo que nada usa). | Medio |
| **Admin · Personal** («Registrar efectivo», buscador, filtro por especialidad, 7 efectivos) | `/admin/personal`, `/nuevo`, `/{id}` | La app trae 13 000 oficiales con filtros Comisaría/Rango/Especialidad/Estado y paginación (520 páginas); columnas CIP, supervisor. Formularios como páginas propias. | Todo **sí**. | Bajo |
| **Admin · modales** Agregar, Editar, Eliminar (con razón), Registrar y Editar efectivo | páginas de formulario (`admin-catalogo-form`, `admin-oficial-form`) | Distinto contenedor. | Sí. | Medio |
| — (no existe en el prototipo) | **Geografía** (`/admin/geografia`, comisarías y sectores) | Pantalla propia de la app. | Sí. | — |

## 7. Datos que el prototipo muestra y el servidor no entrega hoy

Sin tocar Java/SQL no se pueden mostrar, y no deben inventarse en el cliente:

- Variaciones «+1 frente a ayer» / «frente al mes anterior» y tendencias (sparklines).
- Prioridad Alta/Media/Baja de la denuncia (no hay columna).
- Notificaciones y avisos con origen en eventos («El comisario observó la 31703»).
- «Libro de ocurrencias» / «Libro de auditoría» (la app no lee `status_history` ni auditoría para esos listados).
- Agenda de intervenciones, próxima intervención, resultado de la intervención (tabla `intervention` sin uso en la app).
- Búsqueda de texto y filtro por modalidad en las bandejas.
- Evidencias adjuntas (tabla `evidence` existente, sin uso), medio de la exigencia y punto en el mapa al registrar.
- Corregir observada, programar intervención, desactivar valor de catálogo, renovar sesión.
- Reportes semanales, CSV, alzas por sector.
- Nombre del detective y fecha de espera en la bandeja del comisario; última anotación en «Mis casos».

Sí existen y se pueden usar: conteos por estado (mesa, comisario, detective), listas paginadas, detalle y cronología, observación, solicitudes pendientes y su historial, carga de cada detective (n/10), polígonos y conteos por sector, resumen del mapa, catálogos con su uso, oficiales, comisarías y sectores.

## 8. Login, errores y responsive

| Pantalla del prototipo | Equivalente en la app | Diferencias visibles | Datos / servidor | Esfuerzo |
|---|---|---|---|---|
| Login (mapa, alertas en vivo «Lima centro · simulación», tarjeta, «Cuentas de demostración») | `/login` | **Igual** a simple vista (mismo mapa, tarjeta, feed y leyenda; cambian los números de la simulación porque son aleatorios). | Sí. | Ninguno |
| Validación de campos vacíos | `/login` | Igual (mensajes «Ingrese su usuario/contraseña»). | — | Ninguno |
| Credenciales incorrectas | `/login` | La app responde con el mensaje del servidor en español. **No comparé pixel a pixel**; ver `lado/login_credenciales_incorrectas__…`. | Sí. | Bajo |
| «¿Olvidó su contraseña?» | `/login` | Igual. | — | Ninguno |
| Sesión cerrada por inactividad (mensaje en el login) | **no existe** (la sesión del servidor expira, pero la vista no avisa) | — | Depende de la configuración del servidor. | Medio |
| — (sin equivalente en el prototipo) | **403** «Acceso no autorizado» y **404** «Página no encontrada» (`/error/403.html`, `404.html`) | Páginas propias de la app; **no hay referencia visual en el prototipo**. | Sí. | A definir |
| Responsive 390 px (cabecera con íconos, chip corto, campana, avatar; pestañas con scroll; botones táctiles) | mismas rutas | **Errores en la app:** cabecera superpuesta (chip sobre la navegación), «Cerrar sesión» ocupa media cabecera. Las pestañas de estado se cortan sin indicación de scroll. La página no desborda en horizontal (`scrollWidth` = ancho) en las 6 rutas probadas.  | — | Medio |

## 9. Pantallas del prototipo que no pude ver o que no abrí por completo

- **Descarga del CSV** («Descargar CSV» en Inicio y Reportes del analista): el botón existe, **no lo ejecuté**; no sé cómo se ve el archivo ni el aviso asociado.
- **Estado «Solicitud pendiente / Intervención programada»** en la bandeja de mesa: no abrí variantes de estado que el prototipo solo muestra con otros datos.
- **Modo de movimiento reducido** del login (el prototipo tiene captura propia en `capturas/`): no lo probé en esta auditoría.
- **Mapa en pantalla completa** (botón ⛶) y el comportamiento de zoom/«Volver a la vista inicial»: no los accioné; solo vi la vista cargada.
- **Selección de un sector del mapa del analista en el prototipo:** el clic automático no cambió la ficha (siguió «Sector 57»); no confirmé cómo se ve otro sector seleccionado.
- **Validación del formulario «Registrar denuncia» con errores:** capturé `proto/desk_registro_errores.png`, pero **no analicé** cada mensaje.
- **Pantallas de tableta (768–1024 px):** solo probé 1440 y 390 px.
- **Teclado y foco** (`/` para buscar, Esc, atrapar foco en modales): leí el código, no probé la interacción real.

En la **app** no pude ver, por falta de datos en ese momento:
- el bloque «Revisar y decidir» de la bandeja del comisario (no había solicitudes pendientes);
- la asignación de detective (no había denuncias en estado Validada) y la decisión sobre una solicitud;
- `/admin/geografia/sectores/{id}` (no se capturó, `adm_sector_editar` falta en `app/`);
- los formularios con errores de validación del servidor (no envié ningún POST).

## 10. Orden sugerido (para decidirlo juntos)

No hay fases definidas todavía. Con lo anterior, lo que **se puede hacer solo con plantillas, CSS y JS de presentación** y datos que ya llegan: cabecera (menú de usuario, avatar, campana solo con avisos del servidor), toasts, aviso de sesión de solo presentación, estados vacíos con ilustración, fechas relativas, agrupación de pestañas, arreglo del móvil, y un Inicio **reducido** por rol con conteos reales. Todo lo de la sección 7 queda fuera de alcance mientras la regla 1 siga vigente.

## 11. Regla 1 actualizada y avance por fases

**Regla vigente (desde la revisión):** se puede tocar Java (controladores, modelos de vista, servicios) solo para armar datos de **lectura** con consultas y paquetes que ya existen. Siguen prohibidos SQL o PL/SQL nuevos, cambios de esquema, permisos por rol, CSRF y cualquier lógica de escritura. Lo que el servidor no tiene se omite o se muestra como «sin datos»; nunca se copian datos de ejemplo del prototipo.

| Fase | Estado |
|---|---|
| 1. Cabecera y shell (menú de usuario, campana con avisos reales, toasts, aviso de sesión de 15 min, contador en «Denuncias», cabecera en celular) | **Hecha** (6-dic-2026). Capturas en `capturas_app/fase1/`. |
| 2. Inicio de los 5 roles (+ franja de avisos) | **Hecha** (6-dic-2026). Capturas en `capturas_app/fase2/`. |
| 3. Bandejas y KPIs, buscador y fechas relativas | Pendiente |
| 3b. Mapa para marcar el lugar del hecho en «Registrar denuncia» | **Detenida: el formulario no recibe coordenadas** (ver abajo); espera decisión |
| 4. Cajón de detalle y modales | Pendiente |
| 5. Estados vacíos con ilustración, esqueletos de carga y revisión responsive | Pendiente |

### Fase 1: qué se hizo y de dónde salen los datos

- **Campana:** `ShellAdvice` (nuevo, solo lectura, solo vistas HTML y solo en GET) reutiliza `BandejaRepository.conteos` y `SeguimientoRepository.pendientes`. Mesa: denuncias observadas. Comisario: por validar (REGISTERED menos las observadas), sin detective (VALIDATED_BY_STATION) y solicitudes pendientes. Detective, analista y administrador: «No tiene notificaciones» (el servidor no tiene origen de avisos para ellos). No hay estado «leída»: los avisos son el estado actual de las bandejas.
- **Contador de «Denuncias»:** la suma de esos avisos (mesa y comisario); en los demás roles no se muestra.
- **Menú de usuario:** nombre, rol · lugar, usuario, nota de 15 min y «Cerrar sesión» (el mismo POST con `_csrf`).
- **Toasts:** `SIGDAE.toast(titulo, detalle, esError)` y los mensajes de éxito que el servidor deja en la página (`aviso ok`) se muestran como toast. Los errores siguen dentro de la página, junto al formulario.
- **Aviso de sesión:** a los 13 min sin peticiones aparece la franja «Su sesión se cerrará… · Seguir conectado»; a los 15 min redirige a `/login?sesion=expirada` (mensaje nuevo en el login). «Seguir conectado» hace una lectura (GET) de la página actual, que renueva la sesión del servidor. El reloj cuenta peticiones, no clics: una pantalla sin peticiones no renueva la sesión del servidor.
- **Celular:** «Cerrar sesión» pasó al menú y el chip usa el nombre corto (`Rol.corto()`), con lo que la cabecera cabe en 390 px sin solapes (comprobado en los 5 roles; objetivos táctiles de 44 px).
- **No se hizo en esta fase** (queda en Fase 2 si se confirma): franja de avisos bajo la cabecera con «Ver observadas» y la pestaña «Inicio».

## 12. Funcionalidad pendiente (fuera de este trabajo, no implementada)

Acciones del prototipo que la app no ofrece y que exigen lógica de escritura, SQL o PL/SQL nuevos:

- **Corregir una denuncia observada** y reenviarla a validación (mesa).
- **Programar una intervención** y **registrar su resultado** (detective); y la **agenda de intervenciones**.
- **Desactivar** valores de catálogo (hoy solo se elimina lo que nada usa).
- Adjuntar **evidencias**, registrar el **medio de la exigencia** y marcar el **punto del hecho** en un mapa al registrar.
- **Prioridad** de la denuncia, **libro de ocurrencias / auditoría**, **tendencias y variaciones** («frente a ayer»), **reportes semanales** y **CSV**.
- **Notificaciones** con origen en eventos (hoy la campana solo refleja el estado de las bandejas).

### Fase 2: Inicio de los 5 roles y franja de avisos

Rutas nuevas `/<rol>/inicio` (es a donde llega el login) y pestaña «Inicio» en la cabecera. Solo lectura, con consultas ya existentes:

- **Mesa:** registradas hoy (de las últimas 25 denuncias; solo compara con ayer si esas 25 llegan a un día anterior), observadas, por validar, en trámite, total; «Requieren su atención» (observadas primero); mini-mapa con un marcador por sector de la comisaría y su total (`pkg_complaint_query.list_sectors` + `pkg_crime_map.count_by_sector`, ya concedidos a la mesa).
- **Comisario:** por validar y la más antigua que espera, sin detective, solicitudes pendientes, activas; «Requieren su atención» (solicitudes, sin detective, las que más esperan); derivadas a Fiscalía; cuadro de los 8 detectives más cargados; mismo mini-mapa.
- **Detective:** casos activos n/máx con medidor, en investigación, intervención programada, solicitudes pendientes; expedientes a su cargo (los asignados hace más tiempo primero).
- **Analista:** total de denuncias y rango de fechas, modalidad principal, sectores, distribución por modalidad y por estado.
- **Administrador:** valores por catálogo, oficiales, comisarías y sectores.
- **Franja de avisos** bajo la cabecera (mesa y comisario): el mismo dato de la campana; la «X» la oculta mientras dure la sesión del navegador.
- **Omitido por no tener datos:** variaciones «frente a ayer» (salvo «registradas hoy» cuando es exacta), prioridad, libro de ocurrencias, próxima intervención, tendencias, mapa de intensidad del analista.

### Fase 3b: mapa para marcar el lugar del hecho (revisión previa, 6-dic-2026)

**1. ¿Reciben coordenadas el formulario y el paquete?**
- **Paquete: sí.** `pkg_complaint_workflow.register_complaint` recibe `p_latitude` y `p_longitude` (columnas `NOT NULL` de `complaint`, con `CHECK` de rango ±90 / ±180).
- **Formulario y aplicación: no.** `registro-mesa.html` solo envía `sectorId` y `direccion` (campos: modalidadId, ocurrio, sectorId, direccion, descripcion, monto, monedaId, frecuencia, denunciante, nombres, apellidos, dni, telefono, protegida). `FormDenuncia`, `ValidadorDenuncia` y `NuevaDenuncia` no tienen latitud ni longitud. `RegistroRepository.registrarDenuncia` envía al paquete el **punto de referencia del sector elegido** (`SectorRef.latitud()` / `longitud()`, de `pkg_complaint_query.list_sectors`), de modo que hoy todas las denuncias de un sector quedan con las mismas coordenadas.

**2. Cómo se valida hoy el punto contra el sector**
- La aplicación solo ofrece los sectores de la comisaría del oficial (`list_sectors(oficial)`) y exige que `sectorId` sea uno de ellos.
- El paquete **no recibe el sector**: lo deduce del punto con `pkg_crime_map.get_sector_for_point` (`SDO_ANYINTERACT` contra `sector.boundary`, `ROWNUM = 1`) y obtiene de ese sector la comisaría. Si el punto no cae en ningún sector responde `-20022` («queda fuera de todos los sectores», RN06).
- **No comprueba que el sector deducido sea el elegido ni que pertenezca a la comisaría del oficial.** Hoy es seguro solo porque la aplicación envía el punto de referencia del propio sector. Con un punto libre, una denuncia podría quedar en un sector (y comisaría) distintos del elegido; un punto sobre el borde compartido de dos sectores es ambiguo.

**Por qué me detuve:** para colocar un punto libre hay que cambiar el camino de escritura en Java (campos nuevos en el formulario, `FormDenuncia`, `ValidadorDenuncia`, `NuevaDenuncia` y los dos `setBigDecimal` de `registrarDenuncia`), aunque no se toque PL/SQL ni SQL. Propuesta mínima, a decidir:
1. Campos ocultos opcionales `latitud` y `longitud`; si faltan, se mantiene el comportamiento actual (punto de referencia del sector).
2. Validación en el servidor (la del cliente se puede saltar): rango de Lima y llamada de **solo lectura** a `pkg_crime_map.get_sector_for_point` (ya concedida a la mesa) para exigir que el sector del punto sea el elegido; si no, «El punto marcado queda fuera del sector elegido.»
3. Mapa Leaflet local (`static/vendor`) con los polígonos del sector elegido, un clic coloca el marcador, rellena los campos, resumen con coordenadas y ajuste al cambiar de sector.
- Los polígonos de los sectores solo los entrega `pkg_crime_analytics` (rol analista); para la mesa habría que dibujar solo el punto de referencia y un radio, o decidir otra fuente. Los 400 sectores de la base son cuadrículas sintéticas, no distritos reales.

### Formularios del prototipo con interacciones propias (pendientes de decidir)

Revisé `VISTAS.registro` y los modales de `sigdae.js`. Estado en la app y qué exige:

| Interacción del prototipo | En la app | Qué exige |
|---|---|---|
| Registrar: **mapa** para marcar el punto, dirección sugerida según el punto, resumen en vivo (sector, comisaría, coordenadas) | no existe | Fase 3b (arriba). La dirección sugerida necesitaría geocodificación inversa, que no existe. |
| Registrar: **medio por el que llegó la exigencia** (en persona, llamada, mensajería, redes) | no existe | El paquete no recibe canal (existe la tabla `communication_channel`, sin uso en la app): SQL/PL/SQL nuevo. |
| Registrar: **adjuntar archivos** (arrastrar y soltar, lista, 20 MB) | no existe | Tabla `evidence` sin uso y sin almacenamiento de archivos: lógica de escritura nueva. Solo se podría maquetar la zona sin guardar nada (engañoso). |
| Registrar: **contador de caracteres** «N de 500» y mínimo 20 | la app tiene `maxlength` y validación en servidor; sin contador visible | Solo interfaz. |
| Registrar: **panel «Resumen»** (reserva, archivos) | no existe | Solo interfaz con los campos que ya envía el formulario. |
| Registrar: **banner «Reservar la identidad»** con casilla marcada por defecto | la app tiene casilla «Reservar la identidad» sin marcar | Decidir si el valor por defecto cambia (es una regla de negocio, no de interfaz). |
| Registrar: validación en línea por campo (`.er`), foco al primer error, botón «Registrando…» | validación en servidor + botón «Registrando…» | Solo interfaz (validación en el cliente, el servidor sigue mandando). |
| Registrar: **fecha y hora por defecto = ahora** y máximo = ahora | la app tiene `max`, sin valor por defecto | Solo interfaz. |
| Corregir observada: modal con la observación, dirección y aclaración, «Reenviar a validación» | no existe | Escritura nueva (acción de la mesa): funcionalidad pendiente. |
| Avance del detective: **opciones** (diligencia, programar intervención, derivación, archivo) que muestran campos distintos, y evidencias | la app tiene tres formularios separados (avance, archivo, derivación) | Programar intervención y evidencias: funcionalidad pendiente. Unificar en un solo modal con opciones es solo interfaz. |
| Resultado de la intervención: con/sin hallazgos y detenidos | no existe | Funcionalidad pendiente. |
| Catálogos: modal «No se puede eliminar… puede desactivarlo» | la app muestra el error del servidor | Desactivar: funcionalidad pendiente. |
| Personal: casilla «Activo» con aviso «deja de recibir casos nuevos» | la app tiene campo de estado en el formulario del oficial | Revisar en la Fase 4. |
| **Vista previa** de lo que se enviará | el prototipo no tiene una pantalla de vista previa; solo el panel «Resumen» | — |

---

# PLAN 1:1 — propuesta para aprobar (6-dic-2026, sin código escrito)

**Reglas vigentes (decisión del usuario):** se levanta la restricción de SQL/PL/SQL con estas condiciones: (1) solo scripts nuevos numerados desde `36_*.sql`, idempotentes y aditivos, que ejecuta el usuario como SIGDAE (yo nunca me conecto como SIGDAE); los roles no reciben acceso a tablas, solo `EXECUTE` sobre paquetes y `SELECT` sobre vistas; (2) datos reales: nada de textos ni cifras del prototipo, y cada modelo de datos espera el OK del usuario antes de escribir su script; (3) fidelidad 1:1 en los 5 roles partiendo del HTML y las clases del prototipo; (4) RN04, RN07, RN08, RN09, RN11, RN13 y RN18 no se debilitan y cada código de error nuevo se documenta; (5) este plan primero y luego un rol por vez, con capturas lado a lado y un commit local por rol; (6) congelamiento el **8-dic-2026**; (7) tras cada rol: Playwright, `mvn package`, y comprobar que los POST con CSRF y los 403 por rol siguen funcionando.

## A. Calendario y qué entra (congelamiento 8-dic)

Hoy es domingo 6-dic; quedan unos dos días de trabajo y cada propuesta de modelo exige un ciclo «propuesta → OK → script → ejecución por el usuario → dump». **No es realista cerrar todo lo de este plan antes del 8**; por eso cada ítem lleva una marca:

- **[I] Imprescindible:** lo central; sin esto el diseño no se parece al prototipo.
- **[M] Importante:** se hace si el tiempo alcanza tras lo imprescindible.
- **[O] Opcional:** se recorta primero.

Orden propuesto: **0. datos de demostración y textos (script 36) → 1. mesa → 2. comisario → 3. detective → 4. analista → 5. admin**. Lo imprescindible de cada rol es Inicio, bandeja con KPIs y búsqueda, cajón de detalle con línea de tiempo y los modales con las acciones que **ya existen** (validar, observar, asignar, avance, archivo, derivación, aprobar, rechazar). Lo que necesita modelo nuevo (corregir, programar y cerrar intervención, desactivar, evidencias, medio de la exigencia) entra solo con el OK a su propuesta y se marca [M] u [O] salvo que se indique.

**Recomendación de corte si falta tiempo:** conservar todo lo [I]; recortar en este orden: evidencias (D8), libro de auditoría de catálogos (D11), CSV, esqueletos de carga, mini-mapa con puntos individuales, atajo `/`, mapa del analista tipo prototipo (se mantiene el actual con la cabecera y KPIs del prototipo).

## B. Propuestas de modelo de datos (cada una espera tu OK)

Convención: los objetos nuevos viven en paquetes nuevos (`pkg_ui_query`, `pkg_ui_workflow`, `pkg_ui_catalog`); no se modifica ningún paquete existente. Los códigos de error nuevos empiezan en **-20080** (los existentes llegan a -20073).

| N.º | Necesidad | Cómo se obtiene | Objetos y script | Roles con acceso | Marca |
|---|---|---|---|---|---|
| **D0** | Nombres y textos de demostración | Script de datos `36_demo_names.sql`: `MERGE`/`UPDATE` por `cip` o `id` (ver sección D). Nada de esquema. | UPDATE de `officer`, `police_station`, `sector`, `zone`, `police_division`; INSERT idempotente de rangos y especialidades que falten | — (datos) | [I] |
| **D1** | **Prioridad** Alta/Media/Baja | **Derivada, sin columna.** Regla documentada: cerrada (RESOLVED, ARCHIVED) → «No aplica»; **Alta** si (REGISTERED o VALIDATED_BY_STATION y lleva más de 24 h) o el monto exigido es ≥ 5 000 en soles; si no, **Media**. Es la del prototipo, aplicada a datos reales. **Advertencia:** en la base actual casi todas las REGISTERED tienen meses de antigüedad, así que casi todas saldrán «Alta». Umbrales (24 h, S/ 5 000) a confirmar. | Función `pkg_ui_query.priority_of(...)` y columna `priority` en las listas nuevas (script 37) | Mesa, comisario, detective (`EXECUTE`) | [I] |
| **D2** | **Libro de ocurrencias** (mesa, comisario) y «Movimientos de hoy» | **Derivado de `status_history`** de la comisaría: «Registró / Observó / Corrigió / Validó / Asignó detective / Avance…» con hora y oficial. **Folio = `status_history.id`** relleno a 4 dígitos (dato real, no inventado). Acción deducida del estado y de la nota (`Progress:`, `Archive requested:`, `Corrected:` …). | `pkg_ui_query.list_station_log(officer, limit)` (script 37) | Mesa, comisario (`EXECUTE`) | [M] |
| **D3** | **Variaciones** «frente a ayer», «frente al mes anterior», series de 7 días | **Derivadas por conteo**: ventanas de día/período en hora de Lima sobre `complaint.registered_at` y `status_history.changed_at`. Sin columnas nuevas. | `pkg_ui_query.kpi_*` (script 37) | Mesa, comisario, detective, analista | [I] mesa/comisario; [M] resto |
| **D4** | **Búsqueda real por texto** y filtro por modalidad | Paquete nuevo con `search_inbox(officer, status, text, modality_id, offset, limit)`: busca por número, dirección, sector y modalidad (nombre visible) **sin** buscar nombres de denunciantes con identidad reservada (RN04). Devuelve también `observed` y `priority`. | `pkg_ui_query.search_inbox`, `count_by_status_v2` (script 37) | Mesa, comisario, detective (`EXECUTE`) | [I] |
| **D5** | **Catálogos**: nombre en español, descripción y **Activo/Desactivar** | Columnas **aditivas** `display_name`, `description`, `is_active CHAR(1) DEFAULT 'Y'` (con `CHECK`) en `extortion_modality`, `currency`, `prosecutor_office`, `specialty`, `police_rank`. El nombre técnico (código) no se toca (los disparadores protegen estados, `COMMANDER` e `INVESTIGATION`). Paquete `pkg_ui_catalog.set_active(...)`; las listas de formularios filtran `is_active = 'Y'` y los registros existentes no cambian. Nuevos errores: -20090 (valor protegido), -20091 (ya está en ese estado), -20092 (valor inactivo en una denuncia nueva). | `ALTER TABLE … ADD` idempotente + `pkg_ui_catalog` (script 44) | Administrador (`EXECUTE`); listas de solo lectura para mesa/comisario | [M] |
| **D6** | **Medio por el que llegó la exigencia** | Columna aditiva `complaint.demand_channel VARCHAR2(20)` (nula permitida, `CHECK` en `IN_PERSON, PHONE, MESSAGING, SOCIAL_MEDIA`). La tabla `communication_channel` existente es de juntas vecinales y **no sirve**. La escritura la hace el contenedor nuevo de D7. Error -20085 (medio inválido). | `ALTER TABLE complaint ADD` idempotente (script 38) | Mesa (vía D7) | [M] |
| **D7** | **Mapa en «Registrar denuncia»** | Funciones de lectura `list_station_sectors_geojson(officer)` (polígonos del sector de la comisaría, `SDO_UTIL.TO_GEOJSON`) y de escritura **`pkg_ui_workflow.register_complaint_at(...)`**, que **llama sin cambios** a `pkg_complaint_workflow.register_complaint` tras validar: el punto cae en el **sector elegido** y ese sector es de la **comisaría del oficial** (hoy el paquete lo deduce del punto y no lo comprueba). Errores: -20083 (punto fuera del sector elegido), -20084 (sector de otra comisaría). El cliente repite la validación solo para guiar al usuario. | `pkg_ui_query` + `pkg_ui_workflow` (scripts 37 y 38) | Mesa (`EXECUTE`); comisario y detective solo lectura de polígonos | [I] (mapa) / [M] (medio) |
| **D8** | **Evidencias** (adjuntar archivos al registrar y en avances) | La tabla `evidence` ya existe (`file_path`). Opciones: **(a)** tabla aditiva `evidence_file` con el contenido en `BLOB` (entra en el `.dmp`; límite de 20 MB por archivo); **(b)** archivos en una carpeta del servidor y solo la ruta en `evidence.file_path` (no entran en el `.dmp`). Recomendación: (a). Tipos permitidos PHOTO/VIDEO/AUDIO/DOCUMENT, nombre aleatorio, sin ejecución. Errores -20095 a -20097. **Decisión tuya.** | `evidence_file` + `pkg_ui_workflow.add_evidence` (script 40) | Mesa y detective (`EXECUTE`); lectura en detalle para comisario | [O] |
| **D9** | **Agenda de intervenciones**, **programar** y **cerrar** | Usa las tablas existentes (`intervention`, `participation`, `detainee`) y `pkg_intervention_proc`. Lectura nueva `list_agenda(officer)`: lugar = dirección de la denuncia; efectivos = `COUNT(participation)`; jefe = participante con `duty = 'CHIEF'`. Escritura nueva en `pkg_ui_workflow`: **`schedule_intervention_ui`** (solo el detective principal del caso, caso en UNDER_INVESTIGATION, fecha futura; llama a `schedule_intervention`) y **`close_intervention_ui`** (con/sin hallazgos y detenidos; el caso vuelve a UNDER_INVESTIGATION como en el prototipo; RN18 sigue exigiendo que la derivación parta de INTERVENTION_SCHEDULED con informe, es decir, se solicita **antes** de cerrar). Errores -20086 a -20089. El prototipo trae «jefe operativo» y «efectivos» como texto: aquí salen de `participation`. | `pkg_ui_query` + `pkg_ui_workflow` (scripts 37 y 38) | Detective (`EXECUTE`); comisario lectura | [I] agenda (lectura) / [M] programar y cerrar |
| **D10** | **Corregir una observada** y que deje de contar como observada | Hoy «observada» = estado REGISTERED con más de un registro en `status_history`. Regla nueva: **observada = REGISTERED cuyo último registro no es una corrección**. `pkg_ui_workflow.correct_complaint(officer, complaint, address, clarification)` inserta un registro REGISTERED con nota `Corrected: …` y actualiza la dirección; solo oficial de la **mesa de la misma comisaría** y solo si está observada (RN07 sigue: validar/observar solo el comisario). La app pasa a usar las listas y conteos nuevos (D4) para que lo corregido salga de «Observadas». Errores -20080 (no está observada), -20081 (oficial de otra comisaría o sin rol de mesa), -20082 (aclaración obligatoria, mínimo 5 caracteres). | `pkg_ui_workflow` (script 38) | Mesa (`EXECUTE`) | [M] |
| **D11** | **Libro de auditoría** del administrador | `audit_log` existente solo audita `complaint`. Disparadores **aditivos** sobre los catálogos y `officer` que escriben en `audit_log` («Desactivó «X» · Modalidades · oficial»); folio = `audit_log.id`. | Disparadores + `pkg_ui_query.list_audit(limit)` (script 39) | Administrador (`EXECUTE`) | [O] |
| **D12** | **Analista:** variaciones a 30/90 días, alzas por sector, serie semanal, etapas, tiempo medio de validación, CSV | **Derivado** de `complaint` y `status_history` (conteos por ventana; tiempo medio = promedio de `VALIDATED_BY_STATION.changed_at − registered_at`). El CSV lo arma Java con esos datos. | `pkg_ui_analytics` (nuevo, script 41) | Analista (`EXECUTE`) | [M] |
| **D13** | **Distrito** del sector | La base **no** tiene distrito por sector ni polígonos de distrito (los 400 sectores son cuadrículas sintéticas). Propuesta: **omitir** la columna «Distrito» («sin datos»), o columna aditiva `sector.district` rellenada con una regla documentada. | — | — | [O], decisión tuya |
| **D14** | **Notificaciones con hora** («hace 10 h · sin leer») | **Derivadas** de lo que ya calcula la campana, con la hora del evento (`status_history.changed_at` de la observación, `registered_at` de la espera). «Leída» se guarda **en el navegador** (por huella del aviso), no en la base. | `pkg_ui_query.list_notifications(officer)` (script 37) | Mesa, comisario, detective | [M] |

**Reglas de negocio:** ninguna función de escritura salta RN04, RN07, RN08, RN09, RN11, RN13 ni RN18. Cada `*_ui` valida actor y estado **antes** de llamar a los paquetes existentes (que mantienen sus propios controles y disparadores `trg_assignment_case_limit`, etc.) y no hace `COMMIT` (lo decide la aplicación, como hoy).

**Scripts propuestos y orden de ejecución (siempre como SIGDAE, salvo que se indique):** `36_demo_names.sql` → `37_ui_query.sql` (solo lectura) → `38_ui_workflow.sql` (escritura + columna D6) → `39_ui_trends.sql` (gráfica de 12 semanas) → `40_ui_evidence.sql` (D8, opcional) → `41_ui_analytics.sql` (D12) → `42_real_sectors.sql` y `43_relocate_complaints.sql` (geografía real, sección H) → `44_ui_catalog.sql` (D5, D11; antes era el 39). Cada uno traerá su verificación, un bloque de pruebas con `ROLLBACK` y la lista de `GRANT`, y se actualizará `CAMBIOS_PENDIENTES.md` y el `.dmp`.

## C. Componentes por rol y pantalla (dato, fuente, marca)

Fuentes: **E** = dato que el servidor ya entrega; **D#** = propuesta de la sección B; **J** = se calcula en Java/plantilla a partir de datos existentes; **—** = sin datos (se omite o «sin datos»).

### C.0 Compartido

| Componente | Dato / fuente | Marca |
|---|---|---|
| Cabecera, menú de usuario, toasts, aviso de sesión, franja de avisos | **Hechos (Fase 1 y 2)** | — |
| Campana: texto, hora «hace X», «Marcar todas como leídas» | D14 (+ navegador) | [M] |
| Cajón lateral de detalle y modales con **trampa de foco**, Esc, devolución de foco | J (JS de presentación) | [I] |
| Estados vacíos con ilustración | J (ilustraciones ya en `static/`) | [I] |
| Esqueletos de carga | J (solo al filtrar/buscar con `fetch`) | [O] |
| Fechas relativas «hace X» | J (`Relativo`, ya existe) | [I] |
| Atajo `/` para buscar | J | [O] |
| Chip de prioridad | D1 | [I] |

### C.1 Mesa de denuncias

| Pantalla | Componente del prototipo | Dato / fuente | Marca |
|---|---|---|---|
| Inicio | Portada (saludo, resumen, «Registrar denuncia», «Corregir observadas»), métrica «Registradas hoy» con serie de 7 días y variación | E + D3 | [I] |
| | Tira: observadas por corregir, esperan validación, en trámite, total, cada una con variación | E + D3 | [I] |
| | «Requieren su atención» con prioridad y botón Corregir/Ver detalle | D4 (lista con `observed`, `priority`) | [I] |
| | «Libro de ocurrencias» | D2 | [M] |
| | Mini-mapa con las denuncias de la comisaría (puntos y grupos) | `list_station_points` (lat/lon reales, sin datos personales; script 37) | [M] |
| Denuncias | Pestañas Todas / Observadas·corregir / Esperan validación / En trámite con conteo y chip «corregir» | D4 (`count_by_status_v2`) | [I] |
| | Buscador, atajo `/`, filtro de modalidad, contador «N denuncias», pie «Mostrando N de M» | D4 | [I] |
| | Tabla: N.°, modalidad, **reserva** (ícono), lugar + distrito, sector, **prioridad**, estado + motivo de la observación, registrada «hace X», acción | E + D1 (+ D13 distrito) | [I] |
| | Fila nueva resaltada y esqueleto | J | [O] |
| Corregir | Modal: observación, dirección, aclaración, «Reenviar a validación» | D10 | [M] |
| Registrar | Pasos 1–3 con panel «Resumen» (sector, comisaría, coordenadas, reserva, archivos) | E + J | [I] |
| | Mapa: clic, marcador, coordenadas, ajuste al sector elegido | D7 | [I] |
| | Medio de la exigencia | D6 | [M] |
| | Adjuntar archivos (arrastrar y soltar, lista, 20 MB) | D8 | [O] |
| | Contador «N de 500», mínimo 20, validación en línea, foco al primer error, fecha por defecto = ahora | J | [I] |
| | «Reservar la identidad»: valor por defecto marcado (el prototipo lo marca; **decisión tuya**, es regla de negocio) | — | decisión |
| Detalle (cajón) | Cabecera EXP + estado + prioridad, mapa pequeño, datos del hecho, denunciante (reservado), evidencias, **línea de tiempo con íconos**, descripción | E (+ D1, D8, punto en mapa de `complaint.latitude/longitude`) | [I] (sin evidencias) |

### C.2 Comisario

| Pantalla | Componente del prototipo | Dato / fuente | Marca |
|---|---|---|---|
| Inicio | Portada con mapa de jurisdicción (casos activos) | `list_station_points` | [M] |
| | Métrica «Por validar» con serie, variación y «una supera el plazo de 24 h» | E + D1 + D3 | [I] |
| | «Derivación a Fiscalía» con ilustración, derivadas y solicitudes de archivo con «Resolver» | E (bandeja REFERRED + `pendientes`) | [I] |
| | Tira: sin detective, solicitudes, activas, con variación | E + D3 | [I] |
| | «Prioridad del día» (ordenadas por espera) con botón por fila | E + D1 | [I] |
| | «Cuadro de detectives» con medidor n/10 y cupos | E (`detectives`) | [I] |
| Por atender | 5 pestañas (Todo lo pendiente, Por validar +24 h, Sin detective, Solicitudes del detective, En investigación), «Actualizar», buscador, modalidad | D4 + D1 | [I] |
| | Tabla con prioridad, detective, espera y botones «Revisar y validar / Asignar detective / Resolver solicitud» | E (detective de la fila: D4 lo devuelve) + D1 | [I] |
| | Cajas inferiores «Carga de detectives» y «Movimientos de hoy» | E + D2 | [I] / [M] |
| Detectives | Tabla: detective, unidad, casos activos n/10, cupo y **sus expedientes** en la comisaría | E + `list_cases_by_detective` (nuevo, script 37) | [M] |
| Modales | Revisar (Cancelar/Observar/Validar con motivo), Asignar (cupos libres), Resolver solicitud (aprobar o devolver, fiscalía, comentario) | POST existentes, mismos campos y CSRF | [I] |
| Detalle | Cajón con línea de tiempo | E | [I] |

### C.3 Detective

| Pantalla | Componente del prototipo | Dato / fuente | Marca |
|---|---|---|---|
| Inicio | Portada con **próxima intervención** (día, hora, lugar, efectivos, jefe operativo) | D9 | [M] |
| | Métrica «Casos activos n/10» con medidor grande y cupos libres | E | [I] |
| | Tira vertical: intervenciones programadas, días promedio en el estado, solicitudes pendientes | D9 (+ J: `changed_at` del último estado) | [I]/[M] |
| | «Expedientes a su cargo» en tarjetas (modalidad, lugar, sector, **última anotación**, prioridad, botón) | E + D1 + J (última nota `Progress:` de `status_history`) | [I] |
| | «Mis casos en el mapa» | `list_station_points` filtrado a sus casos | [O] |
| Mis casos | KPI de carga, buscador, filtro por estado, tabla con prioridad, días en el estado, última anotación, botón por fila | E + D4 + D1 | [I] |
| Intervenciones | Agenda (día, hora, lugar, expediente, efectivos, jefe) | D9 | [I] lectura |
| Modales | **Avance** con opciones (diligencia / programar intervención / derivación / archivo) + detalle + evidencias | Diligencia, archivo y derivación: POST existentes; programar: D9; evidencias: D8 | [I] / [M] / [O] |
| | **Resultado** de la intervención (con/sin hallazgos, detenidos, resumen) | D9 | [M] |
| Detalle | Cajón con línea de tiempo | E | [I] |

### C.4 Analista

| Pantalla | Componente del prototipo | Dato / fuente | Marca |
|---|---|---|---|
| Inicio | Resumen de 30 días con variación; mapa «Intensidad por sector»; «Sector con mayor alza», modalidad principal, tiempo medio de validación, sectores con alza; ranking de alzas; **línea semanal** 8 semanas; «Descargar CSV» | D12 + `pkg_crime_analytics` existente (polígonos y conteos) | [M] |
| Mapa del delito | Filtros Período (30/90/año) y Modalidad; 4 KPI con variación; chips de capas; mapa con polígonos coloreados, **grupos** de denuncias y calor; ficha del sector; denuncias recientes (sin datos personales) | E (polígonos, conteos) + D12 | [M] (se mantiene la vista por celdas actual; el estilo y los controles pasan a los del prototipo) |
| Reportes | Por modalidad, denuncias por semana, activas por etapa (donut), sectores con mayor alza, CSV | D12 + E (estado, modalidad) | [M] |

### C.5 Administrador de datos

| Pantalla | Componente del prototipo | Dato / fuente | Marca |
|---|---|---|---|
| Inicio | Portada, métrica «Valores activos» + «N desactivados», fichas de catálogos con activos/desactivados, **Sectores con contorno**, **Libro de auditoría** | E + D5 + D11 | [I] portada y fichas con lo que hay / [M] activos / [O] auditoría |
| Catálogos | 4 pestañas (Modalidades, Monedas, Comisarías, Sectores) con conteo, columna **Activo**, Agregar/Editar/Eliminar, modal «No se puede eliminar… puede desactivarlo». La app tiene además Fiscalías, Especialidades, Rangos y Estados (solo lectura): **se conservan** | E + D5 | [I] estructura / [M] Desactivar |
| Personal | Buscador por nombre o unidad, filtro por especialidad, tabla (nombre, grado, especialidad, unidad, estado), «Registrar efectivo» y «Editar» como modales | E (`list_officers`; la app tiene 13 000 oficiales y paginación: se conserva) + D0 | [I] |
| — (no existe en el prototipo) | Geografía (comisarías y sectores) | E | se conserva |

## D. Nombres y datos de demostración (lista de cambios, **antes** de escribir `36`)

Toma de `sigdae.js` (`ROL`, `DET`, `PER`, `CAT`): nombres simulados.

**Cuentas (aplicación y base):**

| Cuenta | Hoy | Prototipo | Dónde se aplica |
|---|---|---|---|
| `mesa01` | Sub. Carmen Garcia · Comisaría 001 (oficial 655) | **Sub. Carla Mendoza Ríos** · Comisaría Alfonso Ugarte (grado Suboficial, especialidad «Mesa de denuncias») | `application.yml` + `officer` 655 |
| `comisario01` | Cmdte. Carlos Vargas · Comisaría 001 (oficial 1) | **Cmdte. PNP Raúl Herrera Soto** · Comisaría Alfonso Ugarte (Comandante) | `application.yml` + `officer` 1 |
| `detective01` | Sub. Luis Quispe (oficial 1200) | **S1 PNP Luis Quispe Huamán** · Depincri Cercado (ver pregunta 3) | `application.yml` + `officer` 1200 |
| `analista01` | Analista de estadística · Oficina de Estadística | **Cap. Ana Torres Salas** · Oficina de Estadística | solo `application.yml` (sin fila en `officer`) |
| `admin01` | Administrador de datos · Unidad de TI | **Téc. Jorge Ramos Vidal** · Unidad de TI | solo `application.yml` |

**Otros personajes del prototipo:** detectives Sgto. **Marco Ríos Paz**, Sub. **Rosa Díaz León**, S2 **José Campos Vega**; efectivo de campo inactivo S2 PNP **Pedro Salas Ruiz**; comisaría **Alfonso Ugarte** y las del catálogo (**Monserrate**, **Breña**, **Condevilla**). Se aplican a oficiales y comisarías existentes (por `id`/`cip`), conservando su identificador y sus casos; los otros ~13 000 oficiales de relleno no se tocan.

**Grados y especialidades:** el prototipo usa S1 PNP, S2 PNP, Sargento, Suboficial, Comandante, Capitán; la base tiene `SUBOFFICER, LIEUTENANT, CAPTAIN, COMMANDER`. Se **insertan** de forma idempotente los grados que faltan (S1 PNP, S2 PNP, Sargento) y las especialidades «Mesa de denuncias» y «Comisario»; los nombres visibles en español van en `display_name` (D5). `COMMANDER` e `INVESTIGATION` **no se renombran** (disparadores).

**Textos en inglés visibles (propuesta de limpieza):**

| Dónde se ve | Hoy | Propuesta |
|---|---|---|
| Nombre de comisarías | `POLICE STATION 001 … 109` | `Comisaría 001 … 109`; las cuatro del prototipo con su nombre |
| Divisiones y zonas | `DIVPOL 01 · NORTH`, `CENTER`, `EAST`, … | `División Policial 01 · Norte`, `Centro`, `Este`, … |
| Sectores | `SECTOR 110` (y su descripción) | `Sector 110` y descripción en español |
| Estados, modalidades, rangos, especialidades, fiscalías | códigos en inglés (hoy traducidos en pantalla por `Etiquetas`) | `display_name` en español en base (D5), de modo que también se vean bien en listas y búsquedas |
| Descripción de denuncias (31 705 filas) | «Extortion demand reported by the victim, case N» | **No** actualizar en masa (31 705 filas y el disparador de auditoría); traducir al mostrar en la aplicación. **Decisión tuya.** |
| Direcciones («Av. Example 893, block 13») | en inglés | igual: traducir al mostrar o dejar; **decisión tuya** |
| Denuncia 31804 | «PRUEBA de integraci�n: reutiliza denunciante» (carácter dañado) | `UPDATE` puntual a «PRUEBA de integración: reutiliza denunciante» |
| Registros de las pruebas de esta sesión (31802–31805, 31902; denunciante DNI 99000002 «Prueba Uno Registro Demo»; direcciones «Av. Prueba …», «Av. Demo 100») | datos de prueba | **Decisión tuya:** conservarlos, renombrarlos a datos realistas en español o dejarlos para la demostración |

**Usuarios:** los usuarios Oracle (`u_desk01`, `u_commissioner01`, `u_detective01`, `u_analyst01`, `u_dataadmin01`) **no cambian** y coinciden con los del prototipo. **Diferencia a decidir:** en el prototipo el **nombre de usuario del login es el mismo usuario Oracle** (`u_desk01`…; se muestra en el menú «Usuario: u_desk01») y en la aplicación es `mesa01`, `comisario01`, … Cambiarlo afecta al README y a lo que ya conoce el profesor; propongo **conservar `mesa01`…** salvo que quieras lo contrario.

## E. Preguntas que bloquean el trabajo

1. **Alcance y corte:** ¿apruebas las marcas [I]/[M]/[O] y el orden de recorte de la sección A? Con el 8-dic como límite, propongo hacer solo lo [I] y entrar a lo [M] si sobra tiempo.
2. **Login:** ¿conservo `mesa01`… o paso a `u_desk01`…?
3. **Unidades de los detectives:** el prototipo los pone en «Depincri Cercado/Breña» (unidades distintas de la comisaría). Opción A (recomendada): todos en la Comisaría Alfonso Ugarte y la unidad se muestra como comisaría. Opción B: crear dos unidades como `police_station` (la asignación entre comisarías ya está permitida, pero el cuadro de detectives del comisario hoy lista los de su comisaría).
4. **D1 prioridad:** ¿umbrales 24 h y S/ 5 000?, ¿solo soles o también otras monedas?
5. **D8 evidencias:** (a) `BLOB` en la base, (b) carpeta en disco, o (c) fuera del alcance.
6. **D6, D5, D10, D9:** OK individual a cada propuesta para poder escribir su script (se pueden aprobar por bloques: lectura 37; escritura 38; catálogos 39).
7. **D13 distrito:** ¿omitir la columna o columna nueva con una regla?
8. **Traducción de descripciones y direcciones:** ¿al mostrar (propuesto) o `UPDATE` masivo?
9. **Registros de prueba** y **«Reservar la identidad» marcada por defecto.**

Mientras no respondas, **no escribo ningún script ni cambio de pantalla**. Con tus OK empiezo por el script 36 (te muestro el contenido antes de que lo ejecutes) y luego mesa.

---

## F. Decisiones del usuario (6-dic-2026) — sustituyen lo dicho en la sección E

- **Alcance:** se hace **todo** ([I], luego [M], luego [O]) y **no hay congelamiento del 8-dic**. D0 a D14 aprobadas en bloque. El `.dmp` se regenera **una sola vez, al final**, cuando el usuario lo pida.
- **Login:** se conservan `mesa01`, `comisario01`, `detective01`, `analista01`, `admin01`.
- **Detectives:** opción A, todos en la **Comisaría Alfonso Ugarte** (comisaría 1).
- **Evidencias (D8):** guardadas **en la base** (`BLOB`), con tope por archivo y tipos permitidos (imagen, PDF, audio). Se informará cuánto crece el `.dmp`.
- **Traducción de textos (E6):** **al mostrar en pantalla**, sin `UPDATE` masivo (direcciones, descripciones y valores de catálogos), con reglas de reemplazo en la aplicación. *(Un mensaje anterior pedía un `UPDATE` con reglas de reemplazo; el último mensaje, que acepta mi propuesta, pide traducir al mostrar. Si prefieres el `UPDATE`, se cambia sin tocar el resto.)*
- **Registros de prueba:** se conservan y se renombran a datos realistas (script 36). Solo auditan los cambios de estado y de oficial de `complaint`, así que cambiar dirección o descripción no escribe en `audit_log`.
- **«Reservar la identidad»:** marcada por defecto.
- **Distrito:** se omite.

### Regla de prioridad calibrada (D1)

Medida con la base real (31 705 denuncias; consulta de solo lectura como `u_analyst01` sobre `v_complaint_summary`). Hechos que condicionan la regla: los montos son uniformes entre 100 y 20 000 en soles y en dólares; el 40 % (12 682) no tiene monto; **no hay euros**; la antigüedad de las denuncias se reparte en tres años (casi todas las que esperan decisión tienen más de 6 meses), así que un umbral de 24 h dejaba todo en «Alta».

**Regla (todo en soles; los dólares se convierten a S/ 3.80 por dólar, constante documentada en el paquete):**

| Prioridad | Condición |
|---|---|
| **No aplica** | Estado RESOLVED o ARCHIVED |
| **Alta** | monto ≥ **S/ 18 000**, o está esperando decisión (REGISTERED o VALIDATED_BY_STATION) desde hace más de **900 días** |
| **Baja** | monto < **S/ 6 000** (o sin monto) y no lleva esperando decisión más de **540 días** |
| **Media** | todo lo demás |

Distribución resultante en las denuncias activas (19 024):

| Grupo | Alta | Media | Baja |
|---|---|---|---|
| Todas las activas | 3 512 (18 %) | 6 797 (36 %) | 8 715 (46 %) |
| Esperando decisión (REGISTERED / VALIDATED) — 6 337 | 1 830 (29 %) | 3 661 (58 %) | 846 (13 %) |
| En curso (UNDER_INVESTIGATION / INTERVENTION_SCHEDULED) — 9 515 | 299 (3 %) | 1 941 (20 %) | 7 275 (76 %) |

Efectos a tener en cuenta: (1) en las denuncias en dólares el 77 % sale «Alta» por la conversión (1 212 de 1 585 activas en USD); (2) en las que están en curso predomina «Baja» porque el 40 % no tiene monto y no tienen espera de decisión; (3) umbrales ajustables en una sola constante del paquete si quieres otra mezcla.

### Script 36 (listo para revisar; no ejecutado)

`Scripts_SIGDAE_GRUPO 11/36_demo_names.sql` — solo datos, idempotente, no crea ni borra objetos; lo ejecuta el usuario como SIGDAE. Contenido:
1. **Inserta** los rangos `SUBOFFICER_1` (S1 PNP), `SUBOFFICER_2` (S2 PNP), `SERGEANT` (Sargento) y las especialidades `STATION_DESK` (Mesa de denuncias) y `STATION_COMMAND` (Comisario), solo si faltan.
2. **Geografía en español:** zonas (Norte, Centro, Este, Sur); divisiones («División Policial 01», sede); comisarías («Comisaría 005» …; las 1 a 4 son **Alfonso Ugarte, Monserrate, Breña, Condevilla**); sectores («Sector 110», descripción «Cuadrícula x,y»); juntas vecinales («Junta vecinal 0001»).
3. **Siete oficiales** de la comisaría 1 (mismos ids y CIP; casos e historial intactos): 1 → Raúl Herrera Soto (Comandante, especialidad Comisario); 655 → Carla Mendoza Ríos (Suboficial, Mesa de denuncias); 1200 → Luis Quispe Huamán (S1 PNP); 110 → Marco Ríos Paz (Sargento); 219 → Rosa Díaz León (Suboficial); 328 → José Campos Vega (S2 PNP); 6105 → Pedro Salas Ruiz (S2 PNP, Patrullaje, inactivo). Elegí 1200, 110, 219 y 328 por su carga actual (7, 10, 4 y 5 casos activos) para que el cuadro de detectives tenga variedad real.
4. **Registros de prueba:** 31802 a 31805 y 31902 con dirección y descripción realistas en español (31804 pierde el carácter dañado) y renombra solo a los denunciantes de prueba (DNI que empieza por 99).
5. **Verificación** (solo lectura) al final.

**Nota sobre el oficial 655:** el sembrado de la base le asignó 5 casos como detective principal. Al ser ahora «Mesa de denuncias», esos casos siguen asignados a él (no se reasignan en este script, porque sería escritura de negocio). El cuadro de detectives que armaré filtrará por especialidad `INVESTIGATION`, así que no aparecerá allí.

**En la aplicación (ya cambiado):** `application.yml` usa los nombres y la unidad del prototipo para las cinco cuentas. Los textos traducidos al mostrar y el nombre corto del avatar («CM») se hacen en el paso de mesa.

### Nota: observación de la denuncia 31803 con caracteres rotos (6-dic-2026)

La observación de la **31803** («Falta precisar la direcci�n exacta y el n�mero de tel�fono…») está guardada en `status_history` con el carácter de reemplazo U+FFFD: el daño ocurrió **al insertar**, no al mostrar. Comprobado leyendo los tres casos por la aplicación: la observación de la **31804** (12:21) y la de la **32006** (18:24, escrita con «número»), ambas enviadas desde la aplicación Java, se guardan y se leen con los acentos correctos (U+00F3, U+00FA, U+00E9); y la descripción de la 32005, también enviada desde el formulario, conserva la «ó». La de la 31803 (12:20) entró por otro camino, un cliente SQL con una página de códigos que no era UTF-8. Conclusión: **la aplicación Java guarda bien los acentos**; el fallo viene del cliente SQL.

- La fila no se puede reparar: `status_history` es inmutable por disparador (RN14, -20014).
- No se usa la 31803 en pruebas ni en capturas (las capturas de la mesa y del comisario filtran por otras denuncias).
- Para comprobarlo en la base: `SELECT complaint_id, remarks, DUMP(remarks, 1016) FROM status_history WHERE complaint_id IN (31803, 32006);` — la 31803 mostrará los bytes `ef bf bd` (U+FFFD) y la 32006 `c3 ba` para la «ú».
- Para que no se repita con un cliente SQL: `NLS_LANG=.AL32UTF8` y `chcp 65001` (SQL*Plus), codificación UTF-8 en SQL Developer/SQLcl, o escribir los acentos con `UNISTR('\00F3')` como hacen los scripts 36 a 38.

---

## G. Rol mesa de denuncias — informe (6-dic-2026)

Capturas lado a lado contra el prototipo en `capturas_app/mesa/lado/` (inicio, bandeja, registrar, cajón, modal corregir, campana) y capturas sueltas en `capturas_app/mesa/` (también 390 px: `mov_*`). La denuncia 31803 no aparece en ninguna captura (se filtra la bandeja por modalidad y se quitan del DOM sus filas del inicio y de la campana antes de capturar).

**Hecho (todo con datos reales de `pkg_ui_query` y `pkg_ui_workflow`):**
- **Inicio:** portada con «Registradas hoy» (serie de 7 días y variación frente a ayer), franja de KPI con variación del día, «Requieren su atención» con prioridad (Corregir / Ver detalle abren el cajón o el modal), libro de ocurrencias (folio = `status_history.id`) y mini-mapa con las denuncias de la comisaría agrupadas por zoom. La variación de «observadas», «esperan validación» y «en trámite» es el **movimiento neto del día** (entradas menos salidas, según `status_history`), no una comparación con ayer.
- **Bandeja:** 4 pestañas agrupadas (Todas, Observadas·corregir, Esperan validación, En trámite), buscador real (sin acentos, por número, dirección, sector y modalidad; nunca por nombres reservados) con envío mientras se escribe y atajo `/`, filtro de modalidad, prioridad, motivo de la observación en la fila, «hace X», paginación, estado vacío con ilustración.
- **Cajón de detalle** (clic en el número o «Ver detalle», o `?ver=ID`): estado, prioridad, mapa Leaflet con el polígono del sector y el punto de la denuncia, datos del hecho, denunciante según RN04, descripción y línea de tiempo en 6 etapas con el historial real. Foco atrapado, Esc cierra.
- **Corregir** (modal, POST con CSRF a `/mesa/denuncia/{id}/corregir`): llama a `pkg_ui_workflow.correct_complaint`; la denuncia deja de contar como observada y vuelve a «Esperan validación». Códigos -20080/-20081/-20082 traducidos.
- **Registrar con mapa:** polígonos de los sectores, clic = marcador + latitud/longitud + sector + resumen en vivo; clic fuera de un sector avisa; medio de la exigencia; contador; «Reservar la identidad» marcada por defecto; llama a `pkg_ui_workflow.register_complaint_at` (códigos -20083/-20084/-20085 traducidos). Si falta el punto (sin JavaScript) se usa el punto de referencia del sector, como antes.
- **Campana y franja:** «El comisario observó la denuncia N · hace X h», con el conteo corregido; traducción al mostrar (`Textos`: «Av. Ejemplo», «Mz.», «Exigencia de extorsión…»); avatar «CM» y «Mesa de denuncias · Comisaría Alfonso Ugarte» en la cabecera.

**Pruebas (Playwright, `mvn package`):** 18/18 en el recorrido de mesa; las 17 páginas de los 5 roles responden 200 sin errores de JS; 403 por rol y POST sin CSRF rechazados (incluido el nuevo de corregir); el servidor rechaza un punto fuera del sector con ORA-20083; 390 px sin desborde.

**Pendiente de este rol / diferencias con el prototipo:**
- **Evidencias** (zona de arrastrar y soltar, lista de archivos y bloque «Evidencias» del cajón): necesitan el script 40 (`BLOB`), que está aprobado pero **no escrito**; te lo muestro antes de ejecutarlo.
- **Esqueletos de carga** del cajón sí; los de la tabla no (la bandeja se recarga completa): [O].
- **Mapa del registro:** el prototipo dibuja un croquis; aquí es un mapa real (OpenStreetMap, necesita Internet; sin él se ven los polígonos). Los 4 sectores de la comisaría están muy separados (cuadrículas sintéticas), por eso el mapa abre a nivel de ciudad: se elige el sector y el mapa acerca.
- **Datos sembrados:** *(corregido el 7-dic)* las coordenadas sí caen dentro de su sector (medido: 0 fuera); lo que falla es el territorio: los sectores son cuadrículas sintéticas y muchas caen en el mar (ver sección H). Mi nota anterior atribuía el desfase del mapa del cajón a los datos; era un error de CSS que ya se corrigió.
- **Observada en la página del comisario:** `/comisario/denuncia/{id}` todavía usa la definición antigua (una denuncia corregida sigue figurando observada allí); se corrige en la fase del comisario.


---

## H. Plan: geografía real (sectores que siguen el territorio) — propuesta, nada ejecutado (7-dic-2026)

### 1. Medición (solo lectura)
Herramientas en `herramientas/geografia/` (`Geo.java` lee, con el usuario del analista, los polígonos de `sector_polygons` y las denuncias de `area_complaints`; `an.py` las compara con una máscara de tierra de OpenStreetMap: provincias de Lima y Callao).

| Dato | Resultado |
|---|---|
| Sectores y comisarías | **400 sectores, 109 comisarías** (73 con 4 sectores y 36 con 3). Rejilla de 20 × 20 celdas de 0,015° × 0,0175° (≈ 1,6 × 1,9 km) entre lon −77,20 y −76,90 y lat −12,20 y −11,85. |
| Sectores frente a la tierra | **248 en tierra**, **55 parciales** (cruzan la costa) y **97 totalmente en el mar**. |
| Denuncias fuera de su sector | **0**: la carga (script 09) las generó dentro de la celda de su sector. |
| Denuncias fuera de tierra firme | **31,2 %** de la muestra (6 248 de 20 011) = **≈ 9 900 de las 31 705**; **92 de las 109 comisarías** tienen denuncias en el agua (solo 17 tienen todos sus sectores en tierra). Un sector medio tiene ≈ 79 denuncias, de ahí los grupos de 79–88 frente al Callao. |
| Comisarías del demo | Alfonso Ugarte (1): 2 de 4 sectores no totalmente en tierra, **29 %** de sus denuncias en el agua; Monserrate (2): 1 de 4, **25 %**; Breña (3): 2 de 4, **50 %**; Condevilla (4): 2 de 4, **50 %**. |

Límites de la medición: `area_complaints` devuelve como máximo 50 filas por llamada, así que la muestra es de unas 50 denuncias por sector (20 011 de 31 705, repartidas por igual); y la máscara de tierra son los polígonos de provincia de OSM, simplificados, con un margen de pocos puntos porcentuales en la costa. Para cifras exactas se puede correr, como SIGDAE, una consulta de solo lectura equivalente con `SDO_ANYINTERACT` (la incluiré con el script de verificación).

### 2. Cómo obtener y cargar polígonos reales
1. **Fuente (una sola vez, sin dependencia en producción):** límites administrativos de OpenStreetMap (Overpass, `admin_level=8`: los 43 distritos de Lima y 7 del Callao, más la provincia como máscara de tierra) con `polygon_geojson`; se guardan en `datos/osm/` con su aviso de licencia **ODbL** y la atribución «© OpenStreetMap contributors» (ya la muestran los mapas; se añade al README). Se respeta la política de uso (User-Agent propio, ≤ 1 petición por segundo). Alternativa sin red: `static/mapas/lima_callao_distritos.geojson` (IGN, licencia no declarada).
2. **Asignación comisaría → distrito:** las 4 del demo, con su distrito real (Alfonso Ugarte y Monserrate: Cercado de Lima; Breña: Breña; Condevilla: San Martín de Porres); las otras 105, repartidas entre los 50 distritos con una regla documentada (por superficie), y renombradas «Comisaría <Distrito> N».
3. **División en sectores orgánicos:** en un distrito con *k* comisarías, partición de Voronoi del polígono entre las *k* semillas; cada región se parte otra vez en 3 o 4 sectores (semillas relajadas con Lloyd y generador de números aleatorios con semilla fija, para repetir el resultado). Cada sector conserva su **id y su comisaría** actuales (solo cambia su geometría): ninguna clave ni relación se toca.
4. **Recorte a tierra:** intersección con la máscara de tierra (provincias de OSM); se revisa visualmente sobre las teselas de OSM y con la medición del punto 1 (objetivo: 0 sectores y 0 denuncias en el agua).
5. **Simplificación:** Douglas-Peucker con topología compartida (las fronteras comunes se simplifican una sola vez para que no queden huecos ni solapes), a **≤ 40 vértices por sector**.
6. **Carga en `SDO_GEOMETRY`:** tabla de trabajo `tmp_sector_geojson(id, geojson CLOB)` con 400 filas y un `UPDATE sector SET boundary = SDO_UTIL.FROM_GEOJSON(geojson, NULL, 4326)`; después `SDO_UTIL.RECTIFY_GEOMETRY` si hace falta (orientación) y `SDO_GEOM.VALIDATE_GEOMETRY_WITH_CONTEXT = 'TRUE'` para los 400. Todo en un script nuevo (`42_real_sectors.sql`, ≈ 350 KB), idempotente, con verificación y sin borrar nada.

### 3. Denuncias sembradas, disparadores, índices y restricciones
- **Coordenadas:** las 31 705 (más las de prueba) se reubican **dentro de su sector nuevo y sobre tierra**: puntos uniformes con semilla fija, a ≥ 5 m del borde (evita la ambigüedad de `get_sector_for_point` en fronteras). Se calculan fuera de la base y se cargan en `tmp_complaint_point(id, lat, lon)` (≈ 1 MB) con un `UPDATE complaint` por correlación (`43_relocate_complaints.sql`). Los conteos por sector, por estado y por comisaría **no cambian** (solo cambia dónde está cada punto).
- **Disparador `trg_complaint_location`** (antes de insertar o actualizar `latitude`/`longitude`): se dispara por fila y mantiene `location`; es el comportamiento correcto y cuesta unos minutos con 31 705 filas.
- **Índices espaciales:** el de `sector.boundary` y el de `complaint.location` se mantienen solos; se verifica `SDO_INDEX_STATUS = 'VALID'` al final (si no, `ALTER INDEX … REBUILD`). Los metadatos (`USER_SDO_GEOM_METADATA`, tolerancia) no cambian.
- **No se afectan:** `trg_complaint_audit` (solo registra cambios de estado u oficial), `trg_complaint_state_flow` (solo se dispara al cambiar de estado), las restricciones `ck_complaint_latitude/longitude` (rangos), las claves foráneas (no cambian ids), `v_crime_map_sector` (agrega por id de sector), `register_complaint_at` y `get_sector_for_point` (usan los polígonos nuevos).
- **Aplicación:** los mapas (registro, cajón, inicio, analista) leen los polígonos de la base, así que se ven bien sin cambios de código; el analista pasa de celdas cuadradas a una malla real porque `map_cells` agrupa por las nuevas coordenadas.
- **Verificación posterior (solo lectura):** cada denuncia dentro de su sector (`SDO_ANYINTERACT`), 400 geometrías válidas, ningún solape entre sectores de comisarías distintas, ninguna denuncia fuera de la máscara de tierra y los conteos iguales a los de antes.

### 4. Alcance recomendado
**Las 109 comisarías.** Razones: el analista ve los 400 sectores y 92 comisarías tienen denuncias en el agua, así que arreglar solo las 4 del demo dejaría el problema visible en el analista y el administrador; el administrador lista todas las comisarías y sectores; y el costo es casi el mismo (el generador trata todos los distritos con el mismo código). Para limitar el riesgo, la generación se **revisa primero sobre las comisarías 1 a 4** (capturas sobre OpenStreetMap) y solo entonces se emiten los scripts para el resto. Riesgos: (a) simplificar sin topología compartida deja huecos; (b) polígonos geodésicos con orientación o vértices repetidos (ORA-13367/13356) se resuelven con `RECTIFY_GEOMETRY`; (c) el borde costero de OSM no es exacto: se valida con las teselas; (d) licencia ODbL: la base derivada de los sectores debe atribuirse a OSM.

### 5. Hecho mientras tanto (no toca datos)
- **Versionado de CSS y JS** con el hash del contenido (`/css/sigdae.css?v=125fc7532b`): componente `Assets` y `${assets.url('/css/…')}` en las 32 referencias de las plantillas; el hash cambia solo cuando cambia el archivo.
- **`fitBounds` al área de la comisaría:** el mini-mapa del inicio dibuja los polígonos de los sectores y se ajusta a ellos; el mapa de registro y el del cajón ya se ajustaban a sus polígonos.
- **Gráfica de «Registradas hoy» a 12 semanas:** script **`39_ui_trends.sql`** (paquete `pkg_ui_trends.registered_by_week`, solo lectura, `EXECUTE` para mesa, comisario y detective; semanas ISO de Lima con ceros incluidos) y código de la aplicación listo. **Sin ejecutarlo**, la aplicación sigue mostrando los últimos 7 días (verificado: usa ese respaldo y registra un aviso de nivel info).


### 6. Aprobación del plan y condiciones (7-dic-2026)
El usuario aprobó el plan de la sección H con estas condiciones, que sustituyen lo anterior donde haya diferencias:
1. **Respaldo previo:** nada se ejecuta sin copiar aparte el `sigdae_export.dmp` actual (lo hace el usuario; ver `25_backup_datapump.txt`). El script 42 crea tablas temporales de respaldo (geometría y coordenadas viejas de `sector` y `complaint`) que se borran al final de la verificación; los `tmp_*` de carga también. Los conteos de objetos del informe no cambian.
2. **Formato de los scripts nuevos:** ASCII puro, `SET DEFINE OFF` y las tildes con `UNISTR`.
3. **Otras tablas con geometría o coordenadas:** medido en `03_tables.sql`: solo **`sector.boundary`** y **`complaint`** (`latitude`, `longitude`, `location`). **No existen** coordenadas ni geometría en `neighborhood_board` (juntas vecinales), `affected_establishment`, `intervention`, `police_station` ni `evidence`: solo tienen direcciones en texto (`address`, `incident_address`) o dependen de la denuncia (la agenda de intervenciones toma el lugar de `complaint`). Por tanto **no pueden tener puntos en el agua**. Las únicas coordenadas sueltas fuera de la carga masiva son las de pruebas: denuncia 31805 (script 33, −12,111611/−77,064064), las del script 16 y 18 (−12,0464/−77,0428) y las de pruebas del 15; el script 43 las reubica y la verificación las incluye.
4. **Primero solo las comisarías 1 a 4** (hecho, ver abajo); el resto solo con aprobación de las capturas.
5. **Numeración sin repetidos:** 39 = tendencias, 40 = evidencias, 41 = analítica, 42 y 43 = geografía, 44 = catálogos (antes 39). Corregido arriba en el orden de ejecución y en D5.
6. **Atribución:** «© OpenStreetMap contributors» (ODbL) y «límites ilustrativos, no oficiales» en `LEEME.md` y en la nota del informe de `CAMBIOS_PENDIENTES.md`.

**Dependencia nueva descubierta:** `38_ui_workflow.sql` (bloque de pruebas, líneas ≈ 263–271) calcula el «centro» de un sector con el punto medio de su rectángulo envolvente. Con polígonos irregulares ese punto puede caer **fuera del sector o en el agua**. El script 42 debe sustituirlo por `SDO_GEOM.SDO_POINTONSURFACE` (o equivalente) y el script 38 se actualiza antes de volver a correrlo. Falta confirmar si algún otro lugar usa el centro del rectángulo (la aplicación usa los polígonos para el mapa de registro).

### 7. Comisarías 1 a 4 generadas (sin tocar la base de datos)
`herramientas/geografia/generar_sectores.py` (primera version, solo 1 a 4; superada por la seccion 8 y su carpeta de salida `preview/` eliminada). Fuente: relaciones OSM de Lima (1944756), Breña (1944693) y San Martín de Porres (1944821) por Overpass.
- Regla provisional: cada distrito lo parten entre sí las comisarías del demo (Cercado de Lima: 1 y 2 por Voronoi entre sus ubicaciones aproximadas; Breña: la 3; San Martín de Porres: la 4); las otras 105 se reparten en los demás distritos, de modo que **los sectores 1 a 4 no cambian** al emitir el resto.
- Resultado: 16 sectores, todos válidos, **sin solapes**, de 6 a 39 vértices (máximo 40), 807 denuncias de prueba dibujadas, **0 fuera de su sector y 0 en el agua** (comprobado contra el polígono del distrito). Al simplificar, 0,18 km² de sector sobresalen del distrito.
- Límites: las ubicaciones de las comisarías son aproximadas; los sectores de San Martín de Porres son grandes (7 a 12 km²) porque una sola comisaría del demo cubre el distrito; hay una franja larga y angosta junto a la Av. Industrial. Los puntos de la vista previa usan la muestra de ≈ 50 por sector, no las ≈ 79 reales.

### 8. Geografia de las 109 comisarias generada en local (7-dic-2026, sin emitir 42 ni 43)
`herramientas/geografia/generar_geografia.py` (sustituye a `generar_sectores.py`, que solo hacia 1 a 4) -> `datos/osm/generado/` (`sectores_109.geojson`, `comisarias_109.json`, `informe_calidad.txt`, `vista_previa.html`). Capturas en `capturas_geografia/`. Fuentes en `datos/osm/` (Overpass: 50 distritos de Lima y Callao; Nominatim: provincias como mascara de tierra), con `LICENCIA.txt`.
- **Resultado:** 400 sectores en 109 comisarias y 50 distritos; 0 invalidos, **maximo 40 vertices**, solape entre sectores ~0, **0 sectores con relacion largo/ancho > 3,5** y la mediana es de 8,6 km2 (0,12 a 19,2 km2). Cada sector conserva su id y su comisaria.
- **Franjas largas y sectores muy pequenos (minimo documentado):** se prueban hasta 40 particiones por region y se elige la que cumple **largo/ancho <= 3,5** (rectangulo minimo orientado) y **area >= 0,25 km2**; en distritos muy chicos el minimo baja a la mitad del reparto igual. Como cada comisaria debe conservar sus 3 o 4 ids, no se fusionan sectores: se vuelve a partir. Quedan 7 sectores bajo 0,5 km2 por ser distritos diminutos: La Punta (4 sectores de 0,12 a 0,19 km2), Carmen de la Legua-Reynoso (2) y Lince (1). La franja junto a la Av. Industrial en San Martin de Porres desaparecio; queda una angosta en Independencia (el distrito mismo es angosto), dentro del limite.
- **Reparto de comisarias a distritos:** 1 y 2 en el Cercado de Lima, 3 en Brena, 4 en San Martin de Porres; las otras 105 en los 47 restantes con peso = raiz cuadrada de la superficie (minimo 1 por distrito, mayor resto; con la superficie directa los distritos desérticos recibían decenas de comisarías). Decision mia, anotada aqui.
- **Limite ilustrativo (aceptado):** la comisaria 4 cubre todo San Martin de Porres y por eso sus sectores son grandes (7 a 12 km2).
- **Costa:** los distritos de OSM siguen la linea de costa; al simplificar quedan 4,8 km2 de sector fuera de la mascara de tierra en total (la mayoria en Pachacamac, islas e islotes del propio distrito, 2,1 km2, y Ancon, 0,16 km2). Las denuncias se colocan solo dentro de sector y tierra, a >= 5,5 m del borde. Se revisa sobre teselas de OSM en las capturas.
- **Script 38 actualizado:** el centro de los sectores de prueba usa `SDO_GEOM.SDO_POINTONSURFACE(boundary, 0.001)` (tolerancia obligatoria). Debe volver a correrse **despues** de los sectores nuevos (42).
- **Falta para emitir 42 y 43 (espera tu OK a las capturas):** los ids de las 31 705 denuncias con su sector (`area_complaints` solo devuelve 50 por llamada; se leera con una consulta de solo lectura), los nombres de comisaria por distrito y la lista de tablas `tmp_*`.

### 9. Borradores de los scripts 42 y 43 (escritos, NO ejecutados ni entregados para correr hasta tu OK a las capturas)
Generados por `herramientas/geografia/emitir_42_43.py` desde `datos/osm/generado/sectores_109.geojson` y `datos/osm/denuncias_ids.tsv` (ids de las 31 714 denuncias con su sector, leidos como `u_analyst01` con `LeerDenuncias.java`; son 9 mas que las 31 705 que conte antes: incluyen las de prueba). ASCII puro, `SET DEFINE OFF`, sin tildes.
- **`42_real_sectors.sql`** (217 KB): crea `tmp_bk_sector` y `tmp_bk_complaint` (solo si no existen: nunca pisa el primer respaldo) y `tmp_sector_geojson` con los 400 polígonos; `UPDATE sector SET boundary = SDO_UTIL.FROM_GEOJSON(...)`; verifica (con ROLLBACK y error si algo falla): 400 sectores con los mismos ids y comisarias, 400 geometrias validas (`VALIDATE_GEOMETRY_WITH_CONTEXT`, tolerancia 0.005; un intento de `RECTIFY_GEOMETRY`), <= 40 vertices, un punto interior propio (`SDO_POINTONSURFACE`) dentro de cada sector, ningun solape > 100 m2 entre sectores distintos e indice `SIDX_SECTOR_BOUNDARY` VALID. Hace `COMMIT` al final.
- **`43_relocate_complaints.sql`** (1 MB): carga `tmp_complaint_point` (31 714 filas) y hace un `UPDATE complaint` de `latitude` y `longitude`; `trg_complaint_location` rehace `location` fila a fila. Verifica: mismas filas; cada denuncia dentro de su sector (`SDO_GEOM.RELATE ANYINTERACT`); conteos por sector, comisaria y estado iguales a `tmp_bk_complaint`; `audit_log` sin cambios (el disparador de auditoria solo registra estado u oficial); ambos indices espaciales VALID. Si todo pasa, `COMMIT` y **borra** `tmp_complaint_point`, `tmp_sector_geojson`, `tmp_bk_complaint` y `tmp_bk_sector`, de modo que los conteos de objetos no cambian; si algo falla no confirma nada y deja las `tmp_*`.
- Ambos incluyen en la cabecera cómo deshacer antes de la limpieza. Tras ellos hay que **volver a correr el 38**.
- Decisiones: no se renombran las comisarias ni los sectores (solo cambia la geometria); las coordenadas de las denuncias de prueba tambien se reubican, y la verificacion las incluye. **Sin probar contra Oracle** (no se ejecuta nada hasta tu OK): la sintaxis la revisaras tu al leerlos y la primera corrida real debe hacerse tras copiar el `.dmp`.

### 10. Login rediseñado y pantalla de carga (7-dic-2026)
Cambio pedido por el usuario; sustituye la fidelidad 1:1 con el prototipo solo en el login.
- **Tarjeta centrada** (escritorio y celular); retirados el panel «Alertas en vivo», la leyenda inferior, el patrullero, las ilustraciones de edificios, la foto de fondo y el texto «Uso exclusivo…/anexo 4120».
- **Fondo:** `static/img/mapa-lima.svg` (14 KB), generado por `herramientas/generar_mapa_login.py` con los 40 distritos de OSM que caen en el encuadre (simplificados a ~100 m, línea fina verde, 25 nombres de distritos principales a baja opacidad), sin consultas a Internet. «© OpenStreetMap contributors · límites ilustrativos, no oficiales» en HTML (siempre visible, también a 390 px).
- **Luces:** `login-luces.js` pone, de vez en cuando y en lugares distintos (70 puntos de `login-puntos.js`), un punto que pulsa con una onda y se desvanece (máx. 4 a la vez; sin pines; se pausa con la pestaña oculta; evita los puntos detrás de la tarjeta). Con `prefers-reduced-motion` quedan **9 luces fijas** sin animación.
- **Cuentas de demostración:** fila de 5 botones visibles bajo «Ingresar» (Mesa, Comisario, Detective, Analista, Administrador); un clic rellena usuario y clave sin enviar. Con `sigdae.demo.autocompletar=false` `AuthService.cuentasDemo()` devuelve lista vacía: **no se muestran ni se rellenan** (antes solo se omitía la clave).
- Retirados del código: `login-mapa.js`, `geo-lima.js`, `mapa.js` (solo los usaba el login).
- **Pantalla de carga** (`carga.js` + CSS al final de `sigdae.css`, incluida en el login y en todas las páginas internas por `fragments/cabecera.html`): barra fina dorada/verde arriba y una píldora con el escudo y «Cargando…». Aparece al seguir un enlace del mismo sitio o al enviar un formulario **solo si la respuesta tarda más de ~160 ms** y, una vez visible, no se oculta antes de ~300 ms; se oculta sola en el regreso con «atrás» (bfcache), a los 12 s y ante descargas (`.csv`, `.pdf`, `/export…`, `download`, `data-sin-carga`). Nunca cancela ni retrasa el evento y no toca los campos, así que CSRF, sesión y POST no cambian; si el JS falla no aparece nada. Con movimiento reducido: barra fija, sin animación. Como cada página es un documento nuevo, el «mínimo de 300 ms» se cumple mientras el documento antiguo sigue vivo; no puede persistir entre documentos (decisión mía, anotada).
- **Pruebas (Playwright, `herramientas/pruebas/login_test.mjs`):** sin panel/leyenda/horizonte; 5 botones; tarjeta centrada (x = 720 de 1440); a 390 px la tarjeta cabe y no hay desplazamiento horizontal; clic rellena sin enviar; movimiento reducido: luces fijas; credenciales malas: aviso; las 5 cuentas entran a su inicio y cada una recibe **403** en la ruta de otro rol; indicador visible durante un POST lento (a los ~500 ms, respuesta a los ~2400 ms) y el inicio de sesión sigue bien; sin indicador residual; sin errores de JS. Capturas: `capturas_login/antes_escritorio.jpg` y `despues_*.png`.

---

## I. Rol comisario — primera entrega (7-dic-2026)

**Hecho (sin SQL nuevo: usa `pkg_ui_query` del script 37):**
- **Por atender** (`/comisario`): pestañas Todo lo pendiente, Por validar, Sin detective, Solicitudes del detective, En investigación y Todas; buscador, modalidad, prioridad, detective, espera; botón de decisión por fila; cajón de detalle; cajas «Carga de detectives» y «Últimos movimientos».
- **Modales** Revisar (validar u observar), Asignar y Resolver solicitud: mismos POST con CSRF que la página de detalle (`volver=bandeja` regresa a la bandeja).
- **Inicio:** «Por validar» con variación del día y registradas por semana (script 39; sin él, 7 días), prioridad en la lista, polígonos de los sectores en el mapa.
- **Observada:** inicio y detalle usan la definición del script 37 (una corregida deja de contar).

**Probado sin base de datos:** renderizado con repositorios simulados (páginas, modales, redirecciones, 403 por rol y sin CSRF) y capturas. **Falta probar contra Oracle.**

**Pendiente:** página «Detectives» con sus expedientes (necesita una función nueva) y «Actualizar» sin recargar.

## J. Registrar denuncia en una sola pantalla progresiva

Solo plantilla, CSS y JS (`registro-mesa.html`, `registro.js`, `registro-mapa.js`, `sigdae.css`). Sin cambios en la base, en el POST ni en la validación del servidor.

- Tres secciones (Hecho denunciado, Lugar del hecho, Denunciante): solo una abierta; las demás quedan en una fila con resumen y botón «Editar»/«Abrir».
- Cada sección completa se confirma con «Siguiente» (apagado y con «Falta: …» hasta completar lo obligatorio); la siguiente no aparece antes. Sin avance automático.
- Si ya había datos en una sección posterior y se rompe una anterior, queda visible pero bloqueada.
- Resumen fijo y en vivo, lista «Falta: …» y botón desactivado (`aria-disabled`, enfocable) con la misma explicación.
- Mapa encuadrado en los sectores de la comisaría (`zoomSnap` 0.25), aviso inmediato de punto fuera del sector, marcado con teclado (Enter marca el centro).
- Cambiar de sector descarta el punto que queda fuera y la sección vuelve a «Pendiente» con el motivo.
- El teléfono sigue siendo obligatorio para el denunciante identificado (`ValidadorDenuncia` y `complainant.phone NOT NULL`).

## K. Cabecera, notificaciones, contador de sesión y retrato del saludo

Solo interfaz (todos los roles). Sin cambios en la base ni scripts.

- Saludo: el panel izquierdo muestra `img/retratos/poli_mujer.png` o `poli_hombre.png` (versionados con `?v=hash`). **Respaldo provisional:** la base no guarda el sexo del oficial, así que `web/Retratos.java` lo asigna por cuenta demo (mesa01 y analista01 mujer; comisario01, detective01 y admin01 hombre). Una cuenta sin asignación muestra el emblema.
- Cabecera: rol y comisaría en dorado junto a la marca; junto al círculo de iniciales solo el nombre; sin la píldora de rol.
- Notificaciones: panel de 360 px anclado a la campana, con flecha; foco al abrir y de vuelta al cerrar (Esc o clic fuera).
- Sesión: contador con el plazo que informa el servidor (`getMaxInactiveInterval`). La actividad envía `POST /sesion/latido` (CSRF, sin consultas a la base, máximo uno cada 20 s); aviso en el último minuto; a 0:00 `POST /sesion/cerrar` y redirección a `/login?sesion=expirada`.

## L. Segunda tanda de diseño: indicadores, iconos de modalidad, tarjeta «Registradas hoy» y pie

Solo interfaz (plantillas, CSS, JS y presentación en Java). Sin cambios en la base ni scripts.

- Inicio: sobre el saludo queda solo la fecha.
- «Registradas hoy» (y «Por validar» del comisario): cifra grande, comparación como etiqueta con flecha y color (ámbar sube, verde baja, gris igual) y gráfica desde cero con escala, valor actual y tres fechas (`grafica.js` recibe las cantidades reales en `data-valores`).
- Indicadores y filtros: un solo componente (`fragments/indicador.html`, `Etiquetas.indicador`), usado en los Inicio y en las bandejas de mesa, comisario y detective. Delta 0 se muestra como «sin cambios hoy». Las pestañas conservan `role=tab`/`aria-selected` y admiten flechas, Enter y Espacio.
- Iconos de modalidad: un solo mapa (`Etiquetas.MODALIDADES`) y un fragmento (`fragments/modalidad.html`).

| Modalidad | Icono | Color |
|---|---|---|
| Cobro de cupos a negocios | tienda con moneda | #8A5300 |
| Extorsión telefónica | auricular con ondas | #1D4E89 |
| Cobro a transportistas | bus | #5B3A9B |
| Préstamo «gota a gota» | gota con signo de dinero | #0B6E6E |
| Atentado contra la propiedad | llama | #B4232A |
| (preparada) Amenaza | globo de mensaje con ! | #B04A0E |
| (preparada) Secuestro o retención | esposas | #8B1E5B |
| (preparada) Ciberextorsión | portátil con candado | #4D6B12 |
| Cualquier otra | documento con ? | #4B5563 |

Las «preparadas» no existen en el catálogo; se reconocen por código o por nombre si el administrador las crea.

- Pie: `fragments/pie.html` (horizonte de Lima, `aria-hidden`, no flotante) en las 14 pantallas con cabecera y en las de error. El login no lo lleva: su fondo oscuro ya es un mapa.

## M. Tercera tanda: saludo, botones, encabezado único y pie animado

Solo interfaz. Sin cambios en la base ni scripts.

- Saludo (mesa y comisario): solo lo pendiente, sin cifras en cero; si no hay nada, «No tiene pendientes por ahora.».
- Botones: la bandeja de la mesa ya no repite «Registrar denuncia»; sin observadas, el segundo botón del Inicio es «Ver denuncias»; el comisario sin pendientes ve solo «Ver denuncias»; se quitó «Ver bandeja» sobre su mapa.
- Encabezado: `fragments/encabezado.html` en las 13 pantallas con título (icono, título serif, subtítulo, línea dorada, acciones). Se quitaron las etiquetas de rol sobre el título.
- Pie animado: `ilustraciones/horizonte_pie.svg` (sin auto) se desplaza una repetición (432 px) cada 60 s con `transform`; el patrullero es una capa de `fragments/pie.html` (rebote, ruedas, baliza). Estático con `prefers-reduced-motion`; en pausa con la pestaña oculta.

### Diagnóstico de la 31803 (7-dic-2026, solo lectura como `u_desk01`)

Dato dañado, no la aplicación: `status_history` id 190400 guarda `ef bf bd` (U+FFFD) 3 veces; la base es AL32UTF8 y la 32006 guarda `c3 ba`/`c3 b3`. 1 fila dañada de 126 846 en `remarks`; 0 de 31 714 en `incident_address`; 0 de 330 en `description` (solo la comisaría 1: ninguna vista expone esa columna). Pendiente de decisión del usuario.

## N. Cuarta tanda: mapas a pantalla completa, pie variado, valores en la gráfica, indicadores y franja

Solo interfaz. Sin cambios en la base ni scripts.

- Mapas: botón ampliar/cerrar (`js/mapa-completo.js`) en el Inicio de mesa y comisario, el registro y el mapa del analista; Esc cierra y el foco vuelve al botón; se conservan centro y zoom. Es una capa propia y no la Fullscreen API, para que el cajón de una denuncia se vea encima. El detective no tiene mapas Leaflet.
- Pie: dos capas sin tramos repetidos (`ilustraciones/pie_frente.svg` 2400 px cada 28 s; `pie_fondo.svg` 2200 px cada 62 s) y patrullero redibujado. Reemplaza a `horizonte_pie.svg`.
- Gráfica: valor al pasar el cursor, tocar o con teclado (Tab y flechas). El enlace de la tarjeta ya no envuelve la gráfica.
- Indicadores y filtros: más margen, cifra de 40 px, etiqueta alineada por la base y alturas iguales.
- Comisario: la franja amarilla solo aparece si hay solicitudes del detective por resolver (la campana no cambia).

## O. Paneles de la cabecera (notificaciones y usuario)

Solo interfaz. Una sola base (`.pop`, posición en `shell.js`): borde derecho alineado con su botón, 8 px bajo la cabecera, flecha al centro del botón y ajuste dentro de la ventana. Anchos 360 y 280 px. El menú de usuario ya no repite el aviso de los 15 minutos; rol y comisaría solo salen cuando la cabecera los oculta (hasta 900 px). Notificaciones: dos líneas como máximo, punto y fondo de «sin atender», estado vacío y desplazamiento interno.

## P. La observación de la 31803 se repara solo al mostrar

Decisión del usuario: la base no se toca (RN14). `inbox/TextoReparador` actúa solo si el texto trae U+FFFD y solo corrige una palabra con una única coincidencia en un diccionario cerrado. Los repositorios de `inbox` lo aplican al leer observaciones, motivos y notas de solicitudes, detalle de avisos, descripción y dirección. Prueba: `TextoReparadorTest`. Con esto la 31803 puede salir en capturas.

## Q. Rediseño del comisario (Inicio, Por atender, Detectives)

Solo interfaz: sin scripts, sin consultas nuevas.

- Sin franja amarilla para el comisario. La campana avisa por denuncia (sin detective; más de 24 h sin validar), resume el resto y cuenta las solicitudes pendientes. `web/ColaComisario` lee `search_inbox` (máximo 100 filas por llamada) y es la fuente común de la campana, el Inicio y «Por atender».
- Navegación: Inicio, Por atender y Detectives (`/comisario/detectives`).
- Detectives usa `list_detectives` (entrega los 27): búsqueda, orden y páginas en la aplicación. No existe el dato «unidad» (`officer` no lo tiene): se distinguen por CIP. Los chips confirman el id con `get_detail`, porque la bandeja solo trae el nombre.
- Hallazgo en los datos demo: la mayoría de casos en investigación de la comisaría 1 los tienen oficiales que no figuran en su lista de detectives, con nombres iguales a otros que sí figuran.
- Inicio: «Prioridad del día», «Derivación a Fiscalía» compacta y cuadro de detectives. Por atender: columnas de la mesa, espera en rojo desde 24 h y línea de tiempo «Movimientos» (hasta 15).

## R. El cajón del expediente se abría con cualquier botón

**Causa:** `capas.js` buscaba `closest('[data-ver]')` y el `<body>` de `mesa-bandeja.html` y `bandeja.html` llevaba `data-ver` cuando la URL traía `?ver=`; cada clic reabría el cajón y anulaba la acción (enlaces, búsqueda, cerrar sesión, formularios).

**Arreglo:** solo `button[data-ver]` y `a[data-ver]` lo abren; desaparece `?ver=` (ya no se abre al cargar). Los enlaces del comisario van a `/comisario/denuncia/{id}` y los de la mesa a su bandeja filtrada por el número. Regresión: `herramientas/regresion_cajon.mjs` (en el repositorio, `tools/`).

## S. «Movimientos» y «Libro de ocurrencias»

Un solo componente (`fragments/movimientos.html`) para el comisario y la mesa: hora exacta y relativa, icono por tipo, oficial junto al texto y folio con la nota del oficial. Dos columnas desde 1100 px de contenedor (se lee hacia abajo y luego a la derecha) y una debajo. La consulta del libro no trae modalidad ni lugar: no se muestran. El detective no tiene una lista de movimientos.

## T. Rediseño del rol detective (Inicio, Mis casos y cajón)

Solo interfaz: sin scripts, sin consultas nuevas y sin cambios en la base.

**Referencia usada:** `prototipo/index.html` (idéntico a `SIGDAE-repo/prototipo-ui/index.html`) y su `js/sigdae.js`. Se tomaron ideas de disposición; ningún dato de ejemplo ni «OFICIO N.°».

**Datos reales y de dónde salen**
- Casos: `pkg_case_followup.list_my_cases` (se piden todos y se filtran en Java).
- Última anotación y días en el estado: `get_case_timeline` de cada caso mostrado.
- Solicitudes: `list_case_requests` de cada caso (como máximo 60).
- Mapa y sectores: `pkg_ui_query.list_station_points` y `list_station_sectors_geojson`, que el rol ya podía ejecutar.
- Prioridad: `list_my_cases` no la trae; `inbox/Prioridad.java` repite la regla de `priority_of` (script 37). Si la regla cambia en la base, hay que cambiarla ahí.

**Intervenciones:** existe la tabla `intervention` y `pkg_intervention_proc` programa, pero no hay función de lectura para el detective. No se muestra fecha, aviso, tarjeta ni página; solo el estado «Intervención programada».

**Cambios**
- Cabecera: «Mis casos». Sin franja ni avisos nuevos.
- Inicio: KPIs (el de intervención solo si es mayor que 0), expedientes en tarjetas (hasta 6, más tiempo sin cambios primero), mapa con pantalla completa y solicitudes enviadas.
- Mis casos: 5 filtros (Activos, En investigación, Derivadas a fiscalía, Intervención programada, Cerrados), búsqueda con «/», modalidad y paginación.
- Cajón y ventanas nuevas para el detective: `/detective/denuncia/{id}/cajon` y `/accion/{avance|archivo|derivacion}`; envían a los POST que ya existían, que ahora aceptan `volver=inicio|casos`.
- Ámbar a partir de 15 días en el estado; barra de casos activos ámbar a 9/10 y roja a 10/10.

**Límite conocido:** los casos que no son de la comisaría del detective (datos semilla) no tienen punto en el mapa ni mapa en el cajón; la leyenda dice cuántos son.

## U. Intervenciones del detective (script 45, solo lectura)

**Script:** `database/45_ui_intervention.sql` (40, 41 y 44 siguen reservados). **Ejecutado por el usuario el 07/12/2026** (14 de 14 pruebas). Lo corrió el usuario en SQL Developer como SIGDAE, por partes: diagnóstico (solo SELECT), paquete y GRANT, pruebas con ROLLBACK. La prueba 7 (rol sin permiso) se corre a mano con `u_desk01`.

**Objetos nuevos:** 1 paquete, `pkg_ui_intervention` (especificación y cuerpo), con `list_my_interventions` y `list_case_interventions`; 2 GRANT EXECUTE (`role_investigator`, `role_commissioner`). Ninguna tabla, vista, índice, disparador ni secuencia.

- La base no distingue entre detectives (comparten `u_detective01`): la aplicación pasa el `officer_id` de la sesión web, como en `pkg_case_followup`.
- La fecha sale de la base ya en hora de Lima; la aplicación no la vuelve a convertir.
- El comisario ve las intervenciones en el cajón de una denuncia de su comisaría; la de otra comisaría no se abre.

**Interfaz (aparece sola al instalar el paquete):** enlace «Intervenciones» y página con Próximas, Pendientes de resultado y Realizadas (sin próximas, las pendientes van primero); en el hero, todas las del día futuro más cercano (solo si hay); fecha en la tarjeta y en el cajón; aviso en la campana si hay una mañana. Mientras no exista, no se muestra nada. No se puede programar ni registrar resultados.

Verificado con datos reales el 07/12/2026: detective (Próximas 2, Pendientes 2, Realizadas 4, dos avisos para el 08/12) y comisario, sin errores de consola ni respuestas 4xx/5xx en el recorrido. La página de Intervenciones muestra además el estado del caso.

**Pulidos (07/12/2026):** referencia relativa junto a la fecha («mañana», «en N días»; «hace N días» en ámbar en las pendientes); tarjetas de expedientes con la misma estructura (intervención y anotación, o su ausencia) para que no queden huecos; nota del mapa «Mostrando N de M casos; los otros K pertenecen a otras jurisdicciones».

**Rediseño visual (07/12/2026):** tarjeta verde oscura «Próxima intervención» en el hero (la más cercana en grande, hasta dos más en filas y enlace al resto); filas con insignia de calendario y patrullero (`ilustraciones/patrullero_linea.svg`, el del pie) o icono de recorrido en los patrullajes; ámbar en las pendientes y tono sobrio en las realizadas. La función no devuelve distrito ni jefe operativo: se muestra la dirección del caso.

**Sin anotación (07/12/2026):** en lugar del recuadro «Sin anotaciones todavía», la tarjeta muestra el último cambio de estado («Pasó a En investigación · hace N días»), tomado del historial que ya se consultaba.

## Analista: Inicio, Mapa del delito y Reportes (07/12/2026, solo interfaz)

- Fuente de todo: `pkg_crime_analytics` (las mismas consultas con distintos rangos de fechas). Sin scripts ni consultas nuevas en la base.
- Inicio: mini mapa de intensidad (90 días) con «Explorar»; KPIs (total, modalidad principal, sector con más denuncias, 90 días frente a los 90 anteriores); ranking de 5 sectores; 12 semanas completas; modalidad y estado.
- Mapa: grupos sobre una cuadrícula fija (no cambian al desplazarse), animados al cambiar de zoom, en todos los niveles; chips, capas, ficha de sector, denuncias recientes (las 50 más recientes), pantalla completa. La respuesta del detalle ya no incluye las coordenadas de cada denuncia.
- Reportes (`/analista/reportes`): modalidad, estado (dona), semanas y ranking. Sin CSV.
- No disponible con las consultas del rol: nombre de comisaría, distrito, tiempos de validación.
- Los recuadros que se ven en el mar son del mapa base de OpenStreetMap (áreas protegidas de islas), no sectores.
- **Pendiente de base (no corregido):** `23_security_grants.sql` da a `role_analyst` SELECT sobre `v_complaint_summary`, que tiene nombre del denunciante y dirección. La aplicación no la usa, pero el usuario Oracle del analista podría leerla.

## Analista: rediseño analítico y privacidad (07/12/2026)

- **`database/46_analyst_privacy.sql` (NO ejecutado; lo corre el usuario como SIGDAE).** Revoca a `role_analyst`: SELECT `v_complaint_summary` (denunciante y dirección), EXECUTE `pkg_crime_map` (`complaints_near` devuelve la dirección) y SELECT `v_detective_workload` (datos del personal). Comprueba contra el diccionario y trae la prueba manual para `u_analyst01`. Ninguna pantalla depende de esos permisos. Si se vuelve a correr el script 23, hay que correr el 46 de nuevo.
- Periodos «Último año» (defecto), «Últimos 90 días» y «Todo el periodo» en Inicio, Mapa y Reportes; la variación es contra el periodo anterior de igual largo («Todo» no tiene). 
- Cálculos en la aplicación (`web/Estadistica.java`, `web/Analisis.java`), probados en `EstadisticaTest` contra valores hechos a mano. Respuestas guardadas 5 minutos.
- Tendencia: la regresión usa solo tramos completos y con carga de datos; el fin de la carga se detecta (3 semanas seguidas sin denuncias en las últimas 26). «Todo el periodo» se agrupa solo por mes.
- Gráficas en SVG propio (`js/analista-graficas.js`), sin biblioteca ni CDN. Mapa de calor YlOrRd por cuantiles (`js/analista-calor.js`).
- Mapa: capas «Calor por sector / Grupos / Puntos» y serie mensual del sector (`/analista/api/serie`). Sin capa de densidad.
- Omitido por falta de consultas: nombre de comisaría y distrito, tiempo medio de validación o resolución, paso real entre estados (embudo), monto exigido, denuncias por hora del día.

### Ajustes de legibilidad (07/12/2026)

- Fuera de pantalla: aviso amarillo, «Ver los datos en tabla» y párrafos «Método» (los métodos van al informe; ver abajo). Quedan chips: «Datos hasta 30/10/2026», promedio y tendencia.
- Tendencia: solo semanas o meses completos con carga de datos; eje ajustado al rango (margen 8 %) y que abarca como mínimo el ±10 % del promedio; «Al alza / A la baja» solo si la pendiente es significativa al 95 % y el cambio acumulado llega al 2 % del promedio; proyección solo en ese caso.
- Top 15 sectores en lugar del Pareto; un mini gráfico por modalidad con cursor enlazado (cada eje abarca como mínimo el ±10 % de su promedio).
- **Métodos para el informe:** recta de mínimos cuadrados y R²; media móvil de 4 semanas o 3 meses; proyección con intervalo de predicción al 95 %; promedio y desviación estándar poblacional por sector, atípico a más de 2σ; clases del mapa por cuantiles; variación contra el periodo anterior de igual largo.

## Administrador de datos: rediseño (07/12/2026, solo interfaz)

- **Inicio:** saludo con retrato, KPIs (oficiales activos, comisarías, sectores, valores en catálogos), «Datos por revisar», fichas de catálogos, comisarías por división y personal por rango y especialidad. Todo sale de `pkg_admin_query` (`PanelAdmin`, en caché 5 min; se descarta al escribir).
- **Campana:** comisarías sin sectores, sin oficiales o sin comandante activo, y oficiales inactivos con casos. Hoy los cuatro están en cero. Sin franja.
- **Listas:** búsqueda con «/», filtros al vuelo, paginación (en catálogos, en la página), estados vacíos, iconos de color.
- **Escrituras:** confirmación en modal (alta, cambio con antes → después, baja en rojo). Si una edición no cambia nada, no se envía.
- **Corregido:** «Nueva rango», «1 oficiales», separador de miles distinto entre el inicio y las listas.
- **Funciones del paquete sin pantalla** (no hay lectura para listarlas o no se expusieron): zonas, divisiones, juntas vecinales, canales, establecimientos, extorsionadores, baja de oficial, de comisaría y alta o baja de sector. Del prototipo antiguo no van el libro de auditoría ni el mapa de contornos: el rol no tiene función de lectura para eso.
- **Sin probar contra la base:** no se confirmó ninguna escritura; se verificó que el modal envía el formulario correcto con el envío sustituido en el navegador.

## Administrador: diagnóstico de datos y pulido (07/12/2026)

**Diagnóstico (leído por la aplicación, solo GET).** El script 08 arma los nombres con `MOD(id, 20)`: solo hay 20 combinaciones (más los 7 de la presentación, 27 nombres en 13.000 oficiales). Nombre y comisaría coinciden cada 2.180 ids (20 × 109). 12.993 oficiales comparten nombre con otro de su comisaría (2.180 grupos de 5 o 6, las 109 comisarías); 2.994 de ellos tienen casos activos (12.661 casos). Ningún oficial de la presentación está en un grupo repetido; analista01 y admin01 no tienen fila en `officer`.
**Sectores.** `sector` solo guarda nombre, descripción y contorno; el script 42 cambió el contorno y no cargó distrito. Se ocultó la columna Descripción (sigue editable en el formulario).
**Script `47_unique_officer_names.sql` (sin ejecutar).** Por defecto hace la prueba y termina en `ROLLBACK`; para aplicar, `c_apply := TRUE`. Simulado en memoria: 10.813 renombrados, 0 repetidos por comisaría, 1.627 nombres distintos (cada nombre original queda una vez por comisaría, hasta 109 homónimos en todo el sistema).

**Interfaz.** Tablas sin scroll interno y con encabezado fijo; nómina en memoria (`Nomina`, unos 2 s la primera vez) para ordenar columnas, buscar CIP exacto y contar homónimos; alta de catálogos en modal; candado con motivo; «Fiscalía NN» en pantalla; cuatro KPIs en Geografía; formularios por secciones con validación en línea; rangos por jerarquía (orden fijado en la aplicación: la base no lo guarda); divisiones en tabla resumen.

## Administrador: rediseño visual (07/12/2026)

**Script `48_ui_geography.sql` (sin ejecutar).** Paquete `pkg_ui_geography` (`list_station_points`, `list_station_sectors`) y `GRANT EXECUTE` a `role_data_admin`. Añade 1 paquete (2 objetos en `USER_OBJECTS`); ninguna tabla, vista, índice ni tipo. Hasta ejecutarlo, Geografía muestra «El mapa se activará al ejecutar el script» y el inicio una tarjeta en lugar del mini mapa. Las pruebas de la parte 2 no se han corrido.
**Capturas `-SIMULADO`.** Se tomaron con una instancia de prueba fuera del proyecto que sustituye solo `GeografiaRepository`: contornos del archivo con que se generó el script 42; nombres, oficiales y denuncias, de la base. Falta comprobar el mapa contra el paquete real.
**Pantallas.** Geografía con pestañas Mapa y Lista (ordenable); Personal por comisaría (alertas, organigrama, gráficos, listado por especialidad) y «Todo el personal» ordenado por jerarquía; Inicio con pirámide de rangos, anillo de actividad, división × especialidad, casos por detective y salud de datos; Catálogos con gráfico de uso. Todo se calcula en la aplicación con lo que ya leía.
**Observación del dato.** Las comisarías están repartidas en las divisiones de forma rotativa (la división 01 tiene la 1, la 12, la 23…), así que los colores del mapa no forman zonas.

## Administrador: nombres, formularios y enlaces repetidos (07/12/2026)

**Script `49_unique_names_all_staff.sql` (sin ejecutar).** Datos, 0 objetos. Añade un segundo apellido (140 posibles, no 40: 20 combinaciones se repiten 109 veces) a quienes tienen el nombre que les dio el 08 o el 47. `c_apply` FALSE por defecto; `c_undo` lo revierte. Comprobado reproduciendo su algoritmo con los 13.000 nombres leídos por la app: 12.993 cambian, 0 repetidos; no se compiló contra Oracle.
**Capturas.** `comandantes-SIMULADO` muestra esos apellidos desde una instancia de prueba fuera del proyecto; `comandantes-antes-del-49` es la base actual. Con los scripts 47 y 48 ya ejecutados, el mapa se comprobó con el paquete real.
**Formularios** de oficial, comisaría, sector y catálogo: dos columnas, con resumen, reglas aplicables y «Al guardar».
**Personal:** 25/50/100 por página. **Inicios:** sin botones que repiten la barra (todos los roles); quedan las fichas con cifras.

## Administrador: Personal en una sola pantalla, selector y subtítulos (07/12/2026)

**Personal.** Se retiran la tabla «Todo el personal» y el tamaño de página 25/50/100. Queda la vista por comisaría con un buscador global (CIP exacto o palabras del nombre, hasta 20 resultados, `/admin/personal/buscar`); los filtros actúan sobre la búsqueda o, si está vacía, sobre el listado de la comisaría abierta. Los enlaces que iban a la tabla apuntan a la búsqueda (`?ver=repetidos`, `?ver=inactivos-con-casos`) o dejan de ser enlaces (pirámide y anillo del inicio).
**Selector.** `fragments/selector.html`: dos mitades, rol de pestañas, flechas. Usado en Geografía (Mapa | Lista).
**Subtítulos.** Solo quedan los que informan un conteo, período, advertencia o regla. Las bandejas de mesa y comisario ya no tienen scroll interno.
**Script 49 (reescrito, sin ejecutar).** Cambia nombre de pila y los dos apellidos (80 / 120 / 140), conserva el sexo del nombre, `c_apply` FALSE, `c_undo`. Simulado en Python con los 13.000 nombres reales: 12.993 cambian, 0 nombres completos repetidos, máximo 2 con el mismo nombre y primer apellido y 2 con el mismo par de apellidos. No se compiló contra Oracle. El 47 del repositorio es la versión liviana ejecutada, con `c_apply` FALSE.

**Tarjetas de la comisaría (08/12/2026).** Oficiales, Activos e Inactivos son botones (`aria-pressed`) que cambian el filtro de estado; el selector es el único estado. Los filtros se aplican sin recargar, a la búsqueda y al listado a la vez, y los contadores por especialidad son los del listado filtrado.

**Organigrama como filtro (08/12/2026).** Las tarjetas filtran por rango (la de «Personal», suboficiales y demás rangos, opción nueva del selector «Rango»); pulsar la elegida la suelta. Cada clic de filtro lleva al listado si no se ve (sin animación con `prefers-reduced-motion`), que muestra el filtro activo, su conteo y «Quitar filtros». Se retira «Sin personal a cargo».

## Portadas de Inicio: mesa, comisario, detective y analista (08/12/2026, solo interfaz)

Saludo, línea de estado y bloque de datos, con altura según contenido y sin botones. Sin consultas nuevas. Los indicadores que pasan a la portada salen de la franja inferior (analista: los cuatro; comisario: los tres; mesa: «Esperan validación»). Comisario no tiene «intervenciones de hoy» ni mesa un gráfico por hora porque esas pantallas no cargan esos datos. «Última registrada» muestra la hora solo si ya estaba leída.

## Inicio de sesión: rediseño (08/12/2026, solo interfaz)

Mapa tenue a la izquierda y foto a la derecha sobre un mismo verde; tarjeta de 440 px con escudo, formulario, cuentas de demostración y pie. La foto (`static/img/fondo.jpg`, 1200 px, 104 KB) es un fondo CSS que no se descarga por debajo de 900 px. La fila de tres rasgos solo sale con 880 px de alto o más. Pendiente: fuente y autor de la foto (TODO en `login.html`). Sin cambios en autenticación, campos ni mensajes.

## Inicio de sesión: ajustes (08/12/2026, solo interfaz)

- Mapa regenerado (`herramientas/generar_mapa_login.py`) con Lima Metropolitana y el Callao completos, a la izquierda de la tarjeta.
- Se retiran las luces animadas (`login-luces.js`, `login-puntos.js`) y la franja "Acceso restringido y auditado". Cabecera más grande.
- **El login no muestra la atribución de OpenStreetMap por decisión de diseño.** El crédito "© OpenStreetMap contributors" vive en el pie de las pantallas de la aplicación (`fragments/pie.html`) y en el informe (ODbL).

## Inicio de sesión: espera, alertas y mapa mayor (08/12/2026, solo interfaz)

- Pantalla de espera con el escudo al enviar (sustituye a "Verificando…" en el botón). El envío sale tras 600 ms; el POST y sus campos no cambian.
- Alertas animadas del mapa (`login-alertas.js` + `login-puntos.js`): puntos en tierra, fuera de la tarjeta y del título, máximo dos, sin movimiento con prefers-reduced-motion ni con la pestaña oculta.
- Mapa a casi toda la altura, con relleno suave y contornos más claros. Escudo de la tarjeta a 94 px.
- Foco inicial en Usuario, aviso de Bloq Mayús, sacudida al rechazar y píldora marcada.

## Inicio de sesión: cara "Equipo" y logo de uRi Labs (08/12/2026, solo interfaz)

- Botón "Equipo" que voltea la tarjeta (fundido con prefers-reduced-motion) y línea de pie del proyecto académico (`equipo.js`).
- La cara posterior incluye el crédito "© OpenStreetMap contributors (ODbL)"; la foto de fondo va sin línea de crédito por decisión del equipo.
- Logo vectorizado desde `img/urilabs_logo.png` con `herramientas/generar_logo_urilabs.py` (salidas en `img/urilabs/`).
- Pendiente: foto del desarrollador (`img/piero.jpg`); hoy se muestran las iniciales.

## Inicio de sesión: ajustes de la cara "Equipo" (08/12/2026, solo interfaz)

- "Volver" en la misma esquina que "Equipo"; se quita la línea de pie bajo la tarjeta y el acordeón.
- Logo completo en variante clara (PNG generado desde `img/urilabs_logo.png`) y foto del desarrollador recortada al rostro.
- Chips de tecnología según lo que consta en el proyecto (LaTeX no figura en SIGDAE). Logos locales de Simple Icons (CC0) en `static/img/tec/`; sin logo disponible, ícono genérico.
- La tarjeta toma la altura de la cara visible; en pantallas bajas se desplaza la página.

## Prueba de escritura de punta a punta (08/12/2026)

- Resultados, ids de prueba y filas nuevas: `docs/PRUEBAS_E2E.md`.
- Textos demasiado largos (ORA-12899) en las acciones: ahora se explica que las tildes y la «ñ» ocupan el doble (`AccionesRepository`, `RegistroRepository`, `AdminRepository`).
- `sigdae.db.pool-max` baja de 4 a 3, igual que `SESSIONS_PER_USER` del perfil.

## Auditoria final (scripts 50 y 51, 08/12/2026)

- `50_auditoria_final.sql`: solo lectura; lo ejecuta el usuario como SIGDAE y su salida va al informe.
- `51_pruebas_reglas.sql`: pruebas de -20081, -20082, -20084, -20085 y -20014; cada bloque termina con ROLLBACK.
- Ninguno se ha ejecutado; solo se compilo cada bloque sin ejecutarlo (DBMS_SQL.PARSE).

## Registrar denuncia: error del monto exigido (08/12/2026)

- El campo «Monto exigido» mostraba solo el icono de error; ahora explica si hay letras, si el monto no es valido o si falta la moneda (`registro-mesa.html` y `registro.js`).

## Preparacion para publicar (08/12/2026)

- «Derivacion a Fiscalia» usa una ilustracion propia (`img/derivacion-fiscalia.svg`); se retiro la imagen de terceros.
- El repositorio ya no incluye el volcado `.dmp`; `.gitignore` excluye volcados, archivos de entorno, wallets y credenciales.
- README con aviso de proyecto academico, scripts hasta el 51 y creditos; credito ODbL dentro de `mapa-lima.svg`.
- Retratos del saludo propios en SVG (`img/retratos/oficial_hombre.svg` y `oficial_mujer.svg`); sustituyen a los PNG anteriores, que venian de una grafica de terceros.
