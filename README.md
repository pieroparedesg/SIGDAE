# SIGDAE — Sistema Geoespacial de Denuncias y Alertas de Extorsión

Proyecto del curso **Administración de Base de Datos 2026-II**, UNMSM – FISI, **Grupo 11**, **uRi Labs**.

SIGDAE registra, da seguimiento y analiza territorialmente las denuncias de extorsión de una división policial: desde que la mesa de denuncias registra el caso hasta que el comisario lo valida, se asigna un detective y, si corresponde, se deriva a la fiscalía. La lógica de negocio vive en la base de datos (paquetes PL/SQL, triggers, roles y auditoría); la aplicación web solo la invoca.

> **Proyecto académico sin vínculo oficial con la Policía Nacional del Perú** ni con ninguna otra institución. El nombre, el escudo y la imagen institucional aparecen solo como contexto del caso de estudio. No es un sistema oficial ni está en uso.

> **⚠️ Todos los datos del caso son ficticios.** Los nombres, DNI, direcciones, teléfonos, denuncias, oficiales y comisarías de este repositorio (scripts, datos, capturas y prototipo) fueron generados para fines académicos. No corresponden a personas, casos ni dependencias reales.

## Tecnologías

Java 21 · Spring Boot 3 · Thymeleaf · JDBC puro (sin ORM) con un pool HikariCP por rol · Oracle 26ai (Spatial para sectores y mapa) · Leaflet.

## Estructura

| Carpeta | Contenido |
|---|---|
| `app/` | Aplicación web (Maven): `pom.xml` y `src/`. |
| `database/` | Scripts numerados del `01` al `51`: SQL y PL/SQL, además de los de MongoDB, Data Pump y RMAN. |
| `prototipo-ui/` | Prototipo HTML estático del diseño (`index.html`, `css`, `js`, `img`, `fonts`, `iconos`, `ilustraciones`, `mapas`). |
| `datos/osm/` | Datos de OpenStreetMap descargados y los sectores derivados de ellos. |
| `tools/` | Generadores de la geografía y del mapa del login, y pruebas auxiliares. |
| `docs/` | Registro de cambios, pruebas de punta a punta y capturas. |

## Requisitos

- Oracle Database 26ai (probado en el contenedor `oracle26ai`, servicio `FREEPDB1`, puerto 1521).
- JDK 21 y Maven 3.9 o superior.

## Preparar la base de datos

Los scripts están en `database/`. Se ejecutan en este orden; el usuario indicado es con el que debe conectarse (siempre a `FREEPDB1`):

| Scripts | Como | Qué hacen |
|---|---|---|
| `01` | `SYSTEM` | Tablespaces y usuario `sigdae`. |
| `02` a `11` | `SIGDAE` | Secuencias, tablas, claves foráneas, índices y carga de datos de prueba, con verificaciones. |
| `12_packages.sql` **o** `12_packages_fix.sql` | `SIGDAE` | Los 8 paquetes. **En una instalación limpia use `12_packages_fix.sql` en lugar del 12** (corrige el error PLS-00231 en `register_complaint` y `observe_complaint`). |
| `13` a `21` | `SIGDAE` | Triggers, vistas, pruebas de paquetes y reglas, auditoría, demostraciones de transacciones, concurrencia e inyección SQL (`21` es un script de MongoDB). |
| `22`, `24` | `SYSTEM` | Roles, perfil y usuarios Oracle. El `23` (permisos) va como `SIGDAE`. Ejecútelos en el orden 22, 23, 24. |
| `25`, `26`, `27` | — | Respaldo Data Pump, respaldo RMAN y auditoría de la base. |
| `28_commissioner.sql` | `SYSTEM` | Rol y usuario del comisario. |
| `29`, `30` | `SIGDAE` | Bandeja de denuncias (`pkg_complaint_query`) e índice. |
| `31_hardening.sql` | `SIGDAE` | Endurece reglas en la base de datos. **Si vuelve a ejecutar el 12 (o el `12_packages_fix.sql`), repita el 31 después**, porque contiene el cuerpo completo de `pkg_complaint_workflow` con las correcciones. |
| `32`, `33` | `SIGDAE` | Seguimiento del caso (`case_request`; ejecutar una sola vez) y datos de demostración (opcional). |
| `34`, `35` | `SIGDAE` | Analítica del delito y consultas de administración. |
| `36_demo_names.sql` | `SIGDAE` | Datos: nombres y textos de las cuentas de demostración. |
| `37`, `38`, `39` | `SIGDAE` | Paquetes de la interfaz: consultas, acciones de escritura y series semanales. |
| `42`, `43` | `SIGDAE` | Datos: sectores con contornos derivados de OpenStreetMap y reubicación de las denuncias dentro de ellos. Haga un respaldo antes. |
| `45_ui_intervention.sql` | `SIGDAE` | Consultas de intervenciones (solo lectura). |
| `46_analyst_privacy.sql` | `SIGDAE` | Retira al analista todo acceso a datos personales. Si repite el `23`, repita el `46`. |
| `47_unique_officer_names.sql` | `SIGDAE` | Datos: sin nombres repetidos dentro de una comisaría. Por defecto solo prueba y deshace; para guardar, `c_apply := TRUE`. |
| `48_ui_geography.sql` | `SIGDAE` | Consultas del mapa de comisarías (solo lectura). |
| `49_unique_names_all_staff.sql` | `SIGDAE` | Datos: nombres variados para todo el personal. Mismo modo de prueba que el `47`. |
| `50_auditoria_final.sql` | `SIGDAE` | Auditoría final de solo lectura. |
| `51_pruebas_reglas.sql` | `SIGDAE` | Pruebas de reglas de negocio; cada bloque termina con `ROLLBACK`. |

No existen scripts con los números `40`, `41` ni `44`.

**Usuarios Oracle de la aplicación.** El script `24` deja `<password>` como marcador y crea los usuarios con `PASSWORD EXPIRE`. Para que la aplicación pueda conectarse, use la clave de desarrollo `ClaveDev2026` (como ya hace el `28`) y quite `PASSWORD EXPIRE`, o ejecute después `ALTER USER <usuario> IDENTIFIED BY "ClaveDev2026" PROFILE profile_sigdae_staff;`.

### Respaldo con Data Pump (opcional)

El repositorio no incluye ningún volcado. `database/25_backup_datapump.txt` explica cómo generar e importar un export `expdp schemas=sigdae`. **Se importa con el esquema original `sigdae`**, sin `remap_schema`: con otro nombre, los `DEFAULT seq_xxx.NEXTVAL` seguirían apuntando al esquema `SIGDAE`. Antes hay que tener creados los tablespaces `ts_sigdae_*` y los roles (scripts `01` y `22`).

## Ejecutar la aplicación

Con la base lista:

```bash
cd app
mvn package
java -jar target/sigdae-app-0.1.0.jar
```

Abra <http://localhost:8080>. La configuración está en `app/src/main/resources/application.yml`:

- `sigdae.db.url`: `jdbc:oracle:thin:@//localhost:1521/FREEPDB1`.
- `SIGDAE_DB_PASSWORD`: clave de los usuarios Oracle (por defecto `ClaveDev2026`).
- `SIGDAE_DEMO_AUTOCOMPLETAR`: con `true` (por defecto) los botones de cuentas de demostración del login rellenan usuario y clave; en producción debe ser `false`.

## Cuentas de demostración

Clave de desarrollo de todas: `ClaveDev2026` (no es una clave de producción). En el login, el desplegable «Cuentas de demostración» rellena usuario y clave.

| Cuenta de la aplicación | Rol | Usuario Oracle | Clave |
|---|---|---|---|
| `mesa01` | Mesa de denuncias | `u_desk01` | `ClaveDev2026` |
| `comisario01` | Comisario | `u_commissioner01` | `ClaveDev2026` |
| `detective01` | Detective | `u_detective01` | `ClaveDev2026` |
| `analista01` | Analista | `u_analyst01` | `ClaveDev2026` |
| `admin01` | Administrador de datos | `u_dataadmin01` | `ClaveDev2026` |

## Los 5 roles

Cada rol se conecta con su propio usuario Oracle y solo tiene los permisos de su función.

- **Mesa de denuncias:** registra denuncias, consulta la bandeja de su comisaría y ve las observadas con el motivo para corregirlas.
- **Comisario:** revisa las denuncias de su comisaría, las observa o valida, asigna al detective principal y decide las solicitudes de derivación a la fiscalía.
- **Detective:** ve sus casos asignados, registra avances, programa intervenciones y solicita la derivación del caso.
- **Analista:** consulta el mapa de sectores y celdas de calor, con filtros y detalle por celda (solo lectura).
- **Administrador de datos:** mantiene catálogos, personal, comisarías y sectores; los estados de la denuncia son de solo lectura.

## Prototipo de interfaz

`prototipo-ui/index.html` es el prototipo estático del diseño; ábralo con un servidor local (por ejemplo `npx serve prototipo-ui`) para que cargue los GeoJSON de `mapas/`.

## Créditos y licencias

**Mapas y datos geográficos**

- Mapas base y límites usados para los sectores y el mapa del login: © OpenStreetMap contributors, [Open Database License (ODbL) 1.0](https://www.openstreetmap.org/copyright).
- Los sectores de SIGDAE derivan de esos datos, se ofrecen **también bajo ODbL 1.0** y son **ilustrativos y no oficiales**. Detalle en `datos/osm/LICENCIA.txt`.
- `lima_callao_distritos.geojson` y `lima_centro_simplificado.geojson` (carpetas `mapas/`): IGN, vía el repositorio `joseluisq/peru-geojson-datasets`, que no indica licencia. Se usan con fines académicos.

**Bibliotecas, fuentes e íconos**

- [Leaflet](https://leafletjs.com): BSD 2-Clause (`app/src/main/resources/static/vendor/leaflet/LICENSE`).
- Íconos de [Lucide](https://lucide.dev): ISC (`app/src/main/resources/static/iconos/LICENSE_lucide.txt`).
- Fuentes: ver `app/src/main/resources/static/fonts/LICENCIAS.txt`.
- Logos de tecnologías: [Simple Icons](https://simpleicons.org), CC0 1.0 (`app/src/main/resources/static/img/tec/LICENCIA.txt`). Las marcas pertenecen a sus titulares.

**Fotografías e ilustraciones**

Las fotografías, ilustraciones, escudos y portadas incluidos en este repositorio se usan únicamente con fines académicos. Los derechos pertenecen a sus respectivos titulares. Las ilustraciones de las carpetas `ilustraciones/`, los retratos del saludo (`img/retratos/`) y `derivacion-fiscalia.svg` se hicieron para SIGDAE.
