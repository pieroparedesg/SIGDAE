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
