# Pruebas de escritura de punta a punta (08/12/2026)

Contra la aplicación en marcha y la base real, con las cinco cuentas de demostración. Solo se escribió sobre denuncias nuevas con el texto «PRUEBA AUTOMATICA».

## Datos que quedaron

Denuncias de prueba (todas terminaron **archivadas**; el detective01 volvió a 7 casos activos): **32302, 32304, 32305, 32306**.

| Tabla | Antes | Después | Filas nuevas |
|---|---:|---:|---:|
| COMPLAINT | 31714 | 31718 | 4 |
| COMPLAINANT («PRUEBA AUTOMATICA», DNI 00000001) | 25002 | 25003 | 1 |
| STATUS_HISTORY | 126846 | 126873 | 27 |
| ASSIGNMENT | 50734 | 50738 | 4 |
| CASE_REQUEST (201 a 205) | 4 | 9 | 5 |
| AUDIT_LOG | 34 | 50 | 16 |

Las otras 22 tablas quedaron igual. La modalidad de prueba se creó y se eliminó; el oficial 5886 y la comisaría 109 se editaron y se restauraron. 0 objetos inválidos y 0 transacciones abiertas.

## Fallos encontrados

1. **Textos con tildes o «ñ» cerca del límite** (observar, corregir, avance, rechazar solicitud): respondían «No se pudo completar la operación». Causa: las columnas miden en bytes (`NLS_LENGTH_SEMANTICS=BYTE`, base AL32UTF8) y la aplicación cuenta caracteres; `AccionesRepository` no traducía ORA-12899. Arreglado con un mensaje que lo explica; las cuatro pruebas se repitieron y pasaron. El límite de la columna sigue siendo en bytes.
2. **Pool de 4 conexiones con un perfil que permite 3** (`SESSIONS_PER_USER`). No se llegó a ver un error en pantalla ni ORA-02391 en el log; se bajó el pool a 3 por coherencia.

## No probado

- **Resolver un caso** y **programar una intervención**: la aplicación no tiene esas acciones.
- **Derivar a Fiscalía hasta el final**: exige una intervención programada, que una denuncia nueva no puede tener desde la aplicación. Solo se probó el rechazo.
- **-20081, -20082, -20084 y -20085 en la base**: la aplicación los frena antes de llamar al paquete; se probó ese freno. La llamada directa al paquete no se ejecutó (permiso denegado).

## Observación

El tope RN11 cuenta como activo todo caso que no esté resuelto ni archivado, incluidos los ya derivados a Fiscalía (3 de los 7 de detective01).

## Resultados

Los cuatro FALLO son el estado anterior al arreglo; cada uno tiene su fila «REPETIDA» en OK.

| # | Prueba | Rol | Esperado | Obtenido | Verificación en la base | Resultado |
|---:|---|---|---|---|---|---|
| 1 | Registrar denuncia identificada por el formulario (C1) | mesa | Aviso de registro; estado REGISTERED, campos tal como se escribieron, 1 fila de historial, denunciante nuevo | La denuncia N.° 32302-2026 quedó registrada en estado «Registrada». | REGISTERED \| 655 \| com 1 sec 1 \| mod 1 \| denunciante 25201 \| reserva Y \| 1500.5 1 WEEKLY PHONE \| PRUEBA AUTOMATICA Av. de prueba 100 \| PRUEBA AUTOMATICA e2e C1: flujo completo (tildes: extorsión, señal) \| ocurrio<=registro si \|\| historial: REGISTERE | OK |
| 2 | Formulario vacío | mesa | Mensaje claro y nada guardado | 200 Revise los campos marcados. [Elija la modalidad.; Indique cuándo ocurrió el hecho.; Describa el hecho (mínimo 10 caracteres).] | conteos 31715/25003/126847/50734/4 | OK |
| 3 | -20083: punto dentro de Lima pero fuera del sector elegido | mesa | Mensaje claro y nada guardado | 200 El punto marcado queda fuera del sector elegido. Márquelo dentro del sector o cambie el sector. [Seleccione la modalidad.; La fecha no puede ser posterior a hoy.; Describa el hecho con al menos 10 caracteres.] | conteos 31715/25003/126847/50734/4 | OK |
| 4 | -20084: sector de otra comisaría (2) | mesa | Mensaje claro y nada guardado | 200 Revise los campos marcados. [Seleccione la modalidad.; La fecha no puede ser posterior a hoy.; Describa el hecho con al menos 10 caracteres.] | conteos 31715/25003/126847/50734/4 | OK |
| 5 | -20085: medio de exigencia inventado (FAX) | mesa | Mensaje claro y nada guardado | 200 Revise los campos marcados. [Seleccione la modalidad.; Elija un medio válido.; La fecha no puede ser posterior a hoy.] | conteos 31715/25003/126847/50734/4 | OK |
| 6 | Fecha futura | mesa | Mensaje claro y nada guardado | 200 Revise los campos marcados. [Seleccione la modalidad.; La fecha del hecho no puede ser posterior a hoy.; Describa el hecho con al menos 10 caracteres.] | conteos 31715/25003/126847/50734/4 | OK |
| 7 | Monto negativo | mesa | Mensaje claro y nada guardado | 200 Revise los campos marcados. [Seleccione la modalidad.; La fecha no puede ser posterior a hoy.; Ingrese un monto mayor que cero, con hasta 2 decimales.] | conteos 31715/25003/126847/50734/4 | OK |
| 8 | DNI de 5 dígitos | mesa | Mensaje claro y nada guardado | 200 Revise los campos marcados. [Seleccione la modalidad.; La fecha no puede ser posterior a hoy.; Describa el hecho con al menos 10 caracteres.] | conteos 31715/25003/126847/50734/4 | OK |
| 9 | Descripción de 500 caracteres con tildes (más de 500 bytes) | mesa | Mensaje claro y nada guardado | 200 Algún texto es más largo de lo permitido. Revise el formulario. [Seleccione la modalidad.; La fecha no puede ser posterior a hoy.; Describa el hecho con al menos 10 caracteres.] | conteos 31715/25003/126847/50734/4 | OK |
| 10 | CSRF ausente al registrar | mesa | 403 y nada guardado | 403 | — | OK |
| 11 | CSRF equivocado al registrar | mesa | 403 y nada guardado | 403 | — | OK |
| 12 | Entrar a las pantallas de otros roles | mesa | 403 en las cuatro | /comisario 403, /detective 403, /analista 403, /admin 403 | — | OK |
| 13 | Validar (acción del comisario) con sesión de mesa | mesa | 403 y C1 sigue REGISTERED | 403 | — | OK |
| 14 | Registrar C2 con el DNI ya registrado | mesa | Reutiliza el denunciante (sin fila nueva) | La denuncia N.° 32304-2026 quedó registrada en estado «Registrada». Se usó el denunciante ya registrado con ese DNI. | REGISTERED \| 655 \| com 1 sec 1 \| mod 1 \| denunciante 25201 \| reserva Y \| - - - - \| PRUEBA | OK |
| 15 | Registrar C3 anónima | mesa | REGISTERED sin denunciante | La denuncia N.° 32305-2026 quedó registrada en estado «Registrada». | REGISTERED \| 655 \| com 1 sec 1 \| mod 1 \| denunciante - \| reserva N \| - - - - \| PRUEBA AUTO | OK |
| 16 | Registrar C4 anónima | mesa | REGISTERED sin denunciante | La denuncia N.° 32306-2026 quedó registrada en estado «Registrada». | REGISTERED \| 655 \| com 1 sec 1 \| mod 1 \| denunciante - \| reserva N \| - - - - \| PRUEBA AUTO | OK |
| 17 | -20080: corregir una denuncia que no está observada | mesa | «no está observada» y sin historial nuevo | La denuncia no está observada: no hay nada que corregir (puede que ya la haya corregido). | — | OK |
| 18 | Observar sin motivo (4 caracteres) | comisario | Mensaje que explica el límite; nada guardado | 302 Escriba el motivo de la observación (mínimo 5 caracteres). | — | OK |
| 19 | Observar con 301 caracteres | comisario | Mensaje que explica el límite; nada guardado | 302 El motivo admite como máximo 300 caracteres. | — | OK |
| 20 | Observar con 300 caracteres con tildes (más de 300 bytes) | comisario | Mensaje que explica el límite; nada guardado | 302 No se pudo completar la operación en este momento. No se modificó nada: intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120). | — | **FALLO** |
| 21 | Observar C1 desde la bandeja | comisario | Aviso; sigue REGISTERED (RN08) y el motivo queda en el historial | La denuncia N.° 32302-2026 quedó observada. La mesa de denuncias verá el motivo. | REGISTERED (of 1) PRUEBA AUTOMATICA: falta precisar la dirección | OK |
| 22 | -20082 (app): aclaración de 4 caracteres | mesa | Mensaje que explica el límite; nada guardado | 302 Escriba la aclaración para el comisario (mínimo 5 caracteres). | — | OK |
| 23 | -20082 (app): aclaración de 281 caracteres | mesa | Mensaje que explica el límite; nada guardado | 302 La aclaración admite hasta 280 caracteres y la dirección hasta 150. | — | OK |
| 24 | -20082 (app): dirección de 151 caracteres | mesa | Mensaje que explica el límite; nada guardado | 302 La aclaración admite hasta 280 caracteres y la dirección hasta 150. | — | OK |
| 25 | Corregir con 280 caracteres con tildes (más de 300 bytes en el historial) | mesa | Mensaje que explica el límite; nada guardado | 302 No se pudo corregir la denuncia en este momento. No se modificó nada: intente nuevamente. | — | **FALLO** |
| 26 | Corregir C1 observada | mesa | Vuelve a la bandeja del comisario: historial «Corrected», dirección nueva, ya sin botón Corregir | La denuncia N.° 32302 volvió a la bandeja del comisario para su validación. | REGISTERED (of 655) Corrected: PRUEBA AUTOMATICA: dirección precisada \|\| PRUEBA AUTOMATICA Av. corregida 200 | OK |
| 27 | -20080: corregir de nuevo la ya corregida | mesa | «no está observada» | La denuncia no está observada: no hay nada que corregir (puede que ya la haya corregido). | — | OK |
| 28 | Alta de una modalidad | admin | Aviso y fila nueva | Se creó la modalidad «PRUEBA AUTOMATICA MODALIDAD». | 1 BUSINESS_PROTECTION_FEE, 2 PHONE_EXTORTION, 3 BUS_STOP_COLLECTION, 4 LOAN_SHARK_COLLECTION, 5 PROPERTY_DAMAGE_ATTACK, 106 PRUEBA AUTOMATICA MODALIDAD | OK |
| 29 | Alta duplicada | admin | Rechazo claro, sin fila | Ya existe la modalidad «PRUEBA AUTOMATICA MODALIDAD». Elija otro nombre para que no se confundan. / Ya existe la modalidad «PRUEBA AUTOMATICA MODALIDAD». Elija otro nombre para que no se confundan. | — | OK |
| 30 | Alta con nombre vacío | admin | Rechazo claro, sin fila | Escriba el nombre (de 1 a 100 caracteres). / Escriba el nombre (de 1 a 100 caracteres). | — | OK |
| 31 | Editar la modalidad de prueba | admin | Aviso y nombre cambiado | Se guardaron los cambios de «PRUEBA AUTOMATICA EDITADA». | 1 BUSINESS_PROTECTION_FEE, 2 PHONE_EXTORTION, 3 BUS_STOP_COLLECTION, 4 LOAN_SHARK_COLLECTION, 5 PROPERTY_DAMAGE_ATTACK, 106 PRUEBA AUTOMATICA EDITADA | OK |
| 32 | Candado: eliminar una modalidad en uso (id 1) | admin | Sin botón Eliminar y POST rechazado; la fila sigue | botones eliminar solo en ids [106] · No se puede eliminar «Cobro de cupos a negocios»: lo usan 12696 denuncias. Solo se pueden eliminar los registros que nada usa. | — | OK |
| 33 | Candado: renombrar el rango COMMANDER | admin | Rechazado; nada cambia | 302 «Comandante» lo usan las reglas del sistema: no se puede renombrar. | COMMANDER/INVESTIGATION/estados 11-7 | OK |
| 34 | Candado: eliminar la especialidad INVESTIGATION | admin | Rechazado; nada cambia | 302 «Investigación» lo usan las reglas del sistema: no se puede eliminar. | COMMANDER/INVESTIGATION/estados 11-7 | OK |
| 35 | Candado: crear un estado de denuncia | admin | Rechazado; nada cambia | 302 Los estados de denuncia no se pueden crear: los usan las reglas del sistema. / Los estados de denuncia son de solo lectura: los usan las reglas del sistema. | COMMANDER/INVESTIGATION/estados 11-7 | OK |
| 36 | Eliminar la modalidad de prueba (sin uso) | admin | Aviso y catálogo igual que al empezar | Se eliminó «PRUEBA AUTOMATICA EDITADA». | 1 BUSINESS_PROTECTION_FEE, 2 PHONE_EXTORTION, 3 BUS_STOP_COLLECTION, 4 LOAN_SHARK_COLLECTION, 5 PROPERTY_DAMAGE_ATTACK | OK |
| 37 | Editar un oficial (5886) | admin | Aviso; solo cambia el apellido | Se guardaron los cambios del oficial CIP 00005886. | 109\|1\|8\|109\|00005886\|Lizbeth\|Acevedo Vilca PRUEBA AUTOMATICA\|ACTIVE | OK |
| 38 | Oficial con CIP de otro (duplicado) | admin | Rechazo claro; el oficial no cambia | 200 Ya existe un registro con ese valor (00000109). Los nombres y códigos no se pueden repetir. | — | OK |
| 39 | Oficial sin nombres | admin | Rechazo claro; el oficial no cambia | 200 Revise los campos marcados. | — | OK |
| 40 | Oficial con CIP con símbolos | admin | Rechazo claro; el oficial no cambia | 200 Revise los campos marcados. | — | OK |
| 41 | Oficial supervisor de sí mismo | admin | Rechazo claro; el oficial no cambia | 200 Revise los campos marcados. | — | OK |
| 42 | Oficial de apellido de 60 caracteres con tildes (más de 60 bytes) | admin | Rechazo claro; el oficial no cambia | 200 Algún texto es más largo de lo permitido. Revise el formulario. | — | OK |
| 43 | Restaurar el oficial 5886 | admin | Vuelve a quedar como estaba | Se guardaron los cambios del oficial CIP 00005886. | 109\|1\|8\|109\|00005886\|Lizbeth\|Acevedo Vilca\|ACTIVE | OK |
| 44 | Inactivar al único comisario de una comisaría | admin | Rechazado | Carlos Cruz Coronado es el único comisario activo de Comisaría 109. Designe primero a otro comisario antes de cambiar su rango, su estado o su comisaría. | — | OK |
| 45 | Editar una comisaría (109) | admin | Aviso; cambian teléfono y dirección | Se guardaron los cambios de la comisaría «Comisaría 109». | 10\|Comisaría 109\|PRUEBA AUTOMATICA 1\|01-0000000 | OK |
| 46 | Comisaría con teléfono con letras | admin | Rechazo claro; no cambia | 200 Revise los campos marcados. | — | OK |
| 47 | Comisaría sin nombre | admin | Rechazo claro; no cambia | 200 Revise los campos marcados. | — | OK |
| 48 | Comisaría con división inexistente | admin | Rechazo claro; no cambia | 200 Revise los campos marcados. | — | OK |
| 49 | Restaurar la comisaría 109 | admin | Vuelve a quedar como estaba | Se guardaron los cambios de la comisaría «Comisaría 109». | 10\|Comisaría 109\|Av. Principal 863\|01-4493828 | OK |
| 50 | CSRF ausente en una acción del administrador | admin | 403, sin fila | 403 | — | OK |
| 51 | Entrar a las pantallas de otros roles | admin | 403 en las cuatro | /mesa 403, /comisario 403, /detective 403, /analista 403 | — | OK |
| 52 | Pantallas y escrituras de otros roles | analista | 403 y sin fila | /mesa 403, /comisario 403, /detective 403, /admin 403; POST catálogo 403 | — | OK |
| 53 | Logout y latido sin CSRF | analista | 403 y la sesión sigue | logout 403, latido 403, después GET 200 | — | OK |
| 54 | Sesión cerrada y reutilizada | analista | GET y POST van al login; latido 401 | cerrar 204; GET 302 /login; POST 302 /login; latido 401 | — | OK |
| 55 | Sin sesión: escribir; y credenciales inválidas | — | Al login; mensaje genérico | POST 302 /login; login Usuario o contraseña incorrectos | — | OK |
| 56 | Asignar sin haber validado | comisario | Rechazado | Solo se puede asignar detective a una denuncia validada. | — | OK |
| 57 | Validar C1 | comisario | VALIDATED_BY_STATION | La denuncia N.° 32302-2026 fue validada. Ya puede asignarle un detective. | VALIDATED_BY_STATION (of 1) Validated by the station commander | OK |
| 58 | Validar dos veces | comisario | Rechazado, sin historial nuevo | Solo se puede validar una denuncia en estado «Registrada». | — | OK |
| 59 | Asignar a un oficial que no es detective de la comisaría | comisario | Rechazado | Elija un detective de la lista de su comisaría. | — | OK |
| 60 | Validar una denuncia que no existe | comisario | 404 con mensaje | 404 | — | OK |
| 61 | Asignar C1 a detective01 (carga 7) | comisario | UNDER_INVESTIGATION y carga 8 | Luis Quispe Huamán quedó como detective principal de la denuncia N.° 32302-2026. La denuncia pasó a «En investigación». | 1200 PRIMARY · carga 8 | OK |
| 62 | Avance de 2 caracteres | detective | Mensaje claro; nada guardado | 302 Escriba el avance (mínimo 5 caracteres). | — | OK |
| 63 | Avance de 280 caracteres con tildes (más de 300 bytes) | detective | Mensaje claro; nada guardado | 302 No se pudo completar la operación en este momento. No se modificó nada: intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120). | — | **FALLO** |
| 64 | Pedir derivación sin intervención programada | detective | Mensaje claro; nada guardado | 302 Solo se puede pedir la derivación a Fiscalía cuando el caso tiene una intervención programada. | — | OK |
| 65 | Pedir archivo sin motivo | detective | Mensaje claro; nada guardado | 302 Escriba el motivo del archivo (mínimo 5 caracteres). | — | OK |
| 66 | Registrar avance en C1 | detective | Historial «Progress», mismo estado | El avance quedó registrado en el historial del caso 32302-2026. | UNDER_INVESTIGATION (of 1200) Progress: PRUEBA AUTOMATICA: primera diligencia | OK |
| 67 | Pedir el archivo de C1 | detective | Solicitud ARCHIVE PENDING; sigue en investigación | La solicitud de archivo quedó registrada. El comisario debe autorizarla: el caso sigue en investigación. | 201 ARCHIVE PENDING | OK |
| 68 | Segunda solicitud con una pendiente | detective | Rechazada (-20036) | El caso ya tiene una solicitud pendiente de decisión del comisario. | 201 ARCHIVE PENDING | OK |
| 69 | Avance en un caso no asignado a él (C4) | detective | 403/404 y nada guardado | 403 | — | OK |
| 70 | Acciones de otros roles | detective | 403 en las tres | 403, 403, 403 | — | OK |
| 71 | CSRF ausente en una acción del detective | detective | 403 | 403 | — | OK |
| 72 | Rechazar sin motivo | comisario | Mensaje que explica el límite; sigue PENDING | 302 Escriba el motivo del rechazo (mínimo 5 caracteres). | 201 ARCHIVE PENDING | OK |
| 73 | Rechazar con 300 caracteres (el campo admite 250 en pantalla y la base 250) | comisario | Mensaje que explica el límite; sigue PENDING | 302 El motivo del rechazo admite como máximo 250 caracteres. | 201 ARCHIVE PENDING | OK |
| 74 | Rechazar con 250 caracteres con tildes (más de 300 bytes en el historial) | comisario | Mensaje que explica el límite; sigue PENDING | 302 No se pudo completar la operación en este momento. No se modificó nada: intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120). | 201 ARCHIVE PENDING | **FALLO** |
| 75 | Rechazar la solicitud de C1 | comisario | REJECTED con nota; el caso sigue en investigación | La solicitud N.° 201 fue rechazada. El detective verá el motivo en el historial del caso. | 201 ARCHIVE REJECTED · UNDER_INVESTIGATION (of 1) Request rejected: PRUEBA AUTOMATICA: falta una diligencia | OK |
| 76 | Aprobar una solicitud ya decidida | comisario | «ya fue decidida» (-20038) | 302 Esa solicitud ya fue decidida. | — | OK |
| 77 | Sesión caducada de verdad (16 min sin actividad) y reutilizada | admin | GET y POST van al login; latido 401; sin fila | GET 302 /login; POST 302 /login; latido 401; modalidades 5 → 5 | — | OK |
| 78 | REPETIDA: observar con 300 caracteres con tildes | comisario | Mensaje que explica el límite; nada guardado | El texto es demasiado largo: las tildes y la «ñ» ocupan el doble. Acórtelo un poco e intente nuevamente. | — | OK |
| 79 | Observar C2 (para repetir la corrección) | comisario | Observada | La denuncia N.° 32304-2026 quedó observada. La mesa de denuncias verá el motivo. | — | OK |
| 80 | REPETIDA: corregir con 280 caracteres con tildes | mesa | Mensaje que explica el límite; nada guardado | El texto es demasiado largo: las tildes y la «ñ» ocupan el doble. Acórtelo un poco e intente nuevamente. | — | OK |
| 81 | Corregir C2 | mesa | Corregida | La denuncia N.° 32304 volvió a la bandeja del comisario para su validación. | REGISTERED (of 655) Corrected: PRUEBA AUTOMATICA: corregida C2 | OK |
| 82 | Validar 32304 | comisario | VALIDATED_BY_STATION | La denuncia N.° 32304-2026 fue validada. Ya puede asignarle un detective. | — | OK |
| 83 | Validar 32305 | comisario | VALIDATED_BY_STATION | La denuncia N.° 32305-2026 fue validada. Ya puede asignarle un detective. | — | OK |
| 84 | Validar 32306 | comisario | VALIDATED_BY_STATION | La denuncia N.° 32306-2026 fue validada. Ya puede asignarle un detective. | — | OK |
| 85 | RN11: asignar 32304 (carga 8) | comisario | Asignada; carga 9 | Luis Quispe Huamán quedó como detective principal de la denuncia N.° 32304-2026. La denuncia pasó a «En invest | carga 9 | OK |
| 86 | RN11: asignar 32305 (carga 9) | comisario | Asignada; carga 10 | Luis Quispe Huamán quedó como detective principal de la denuncia N.° 32305-2026. La denuncia pasó a «En invest | carga 10 | OK |
| 87 | RN11 en la ventana de asignación | comisario | Detective01 deshabilitado y con 10 casos | deshabilitado=true · Luis Quispe Huamán S1 PNP · Sin cupo 10/10 | — | OK |
| 88 | RN11: asignar la 11.ª (C4) forzando el envío | comisario | ORA-20011 explicado; C4 sigue validada sin asignación | Luis Quispe Huamán ya tiene 10 casos activos, que es el máximo permitido. Elija otro detective o espere a que cierre alguno de sus casos. | carga 10, asignaciones de C4 0 | OK |
| 89 | REPETIDA: avance de 280 caracteres con tildes | detective | Mensaje que explica el límite; nada guardado | El texto es demasiado largo: las tildes y la «ñ» ocupan el doble. Acórtelo un poco e intente nuevamente. | — | OK |
| 90 | Pedir archivo de 32302 | detective | Solicitud PENDING | La solicitud de archivo quedó registrada. El comisario debe autorizarla: el caso sigue en | — | OK |
| 91 | Pedir archivo de 32304 | detective | Solicitud PENDING | La solicitud de archivo quedó registrada. El comisario debe autorizarla: el caso sigue en | — | OK |
| 92 | Pedir archivo de 32305 | detective | Solicitud PENDING | La solicitud de archivo quedó registrada. El comisario debe autorizarla: el caso sigue en | — | OK |
| 93 | REPETIDA: rechazar con 250 caracteres con tildes | comisario | Mensaje que explica el límite; sigue PENDING | El texto es demasiado largo: las tildes y la «ñ» ocupan el doble. Acórtelo un poco e intente nuevamente. | — | OK |
| 94 | Aprobar el archivo de C1 desde la bandeja | comisario | ARCHIVED | La solicitud N.° 202 fue aprobada: la denuncia quedó archivada. | ARCHIVED (of 1) PRUEBA AUTOMATICA: cierre de la prueba | OK |
| 95 | Aprobar el archivo de 32304 | comisario | ARCHIVED | La solicitud N.° 203 fue aprobada: la denuncia quedó archivada. | — | OK |
| 96 | Aprobar el archivo de 32305 | comisario | ARCHIVED | La solicitud N.° 204 fue aprobada: la denuncia quedó archivada. | — | OK |
| 97 | RN11: con cupo liberado (carga 7) se asigna C4 | comisario | Asignada | Luis Quispe Huamán quedó como detective principal de la denuncia N.° 32306-2026. La denuncia pasó a «En invest | — | OK |
| 98 | Pedir archivo de C4 | detective | Solicitud PENDING | La solicitud de archivo quedó registrada. El comisario debe autorizarla: el caso sigue en | — | OK |
| 99 | Avance en un caso archivado (C1) | detective | Rechazado; nada guardado | 302 Solo se puede registrar avance en un caso abierto (en investigación o con intervención programada). | — | OK |
| 100 | Aprobar el archivo de C4 | comisario | ARCHIVED; carga de detective01 como al empezar (7) | La solicitud N.° 205 fue aprobada: la denuncia quedó archivada. | carga 7 | OK |
