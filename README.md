# SIGDAE — Sistema Geoespacial de Denuncias y Alertas de Extorsión

Proyecto del curso **Administración de Base de Datos 2026-II**, UNMSM – FISI, **Grupo 11**, **uRi Labs**.

SIGDAE registra, da seguimiento y analiza territorialmente las denuncias de extorsión de una división policial: desde que la mesa de denuncias registra el caso hasta que el comisario lo valida, se asigna un detective y, si corresponde, se deriva a la fiscalía. La lógica de negocio vive en la base de datos (paquetes PL/SQL, triggers, roles y auditoría); la aplicación web solo la invoca.

> **⚠️ Todos los datos son ficticios.** Los nombres, DNI, direcciones, teléfonos, denuncias, oficiales y comisarías de este repositorio (scripts, `.dmp`, capturas y prototipo) fueron generados para fines académicos. No corresponden a personas, casos ni dependencias reales.

## Tecnologías

Java 21 · Spring Boot 3 · Thymeleaf · JDBC puro (sin ORM) con un pool HikariCP por rol · Oracle 26ai (Spatial para sectores y mapa) · Leaflet.

## Estructura

| Carpeta | Contenido |
|---|---|
| `app/` | Aplicación web (Maven): `pom.xml` y `src/`. |
| `database/` | Scripts SQL 01 a 35 y el export Data Pump `sigdae_export.dmp`. |
| `prototipo-ui/` | Prototipo HTML estático del diseño (`index.html`, `css`, `js`, `img`, `fonts`, `iconos`, `ilustraciones`, `mapas`). |
| `docs/capturas/` | Capturas del recorrido de la aplicación por los 5 roles. |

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

**Usuarios Oracle de la aplicación.** El script `24` deja `<password>` como marcador y crea los usuarios con `PASSWORD EXPIRE`. Para que la aplicación pueda conectarse, use la clave de desarrollo `ClaveDev2026` (como ya hace el `28`) y quite `PASSWORD EXPIRE`, o ejecute después `ALTER USER <usuario> IDENTIFIED BY "ClaveDev2026" PROFILE profile_sigdae_staff;`.

### Restaurar desde el `.dmp` (alternativa)

`database/sigdae_export.dmp` es un export `expdp schemas=sigdae` (28 tablas, 31 705 denuncias, con los paquetes y triggers). **Se importa con el esquema original `sigdae`**, sin `remap_schema`: con otro nombre, los `DEFAULT seq_xxx.NEXTVAL` de 24 columnas seguirían apuntando al esquema `SIGDAE`. Antes hay que tener creados los tablespaces `ts_sigdae_*` y los roles (scripts `01` y `22`), que el export no incluye. Los usuarios `u_*` se crean con los scripts `22` a `24` y `28`. Procedimiento en `database/25_backup_datapump.txt`.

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

Íconos de [Lucide](https://lucide.dev) (ISC, ver `prototipo-ui/iconos/LICENSE_lucide.txt`). Fuentes en `prototipo-ui/fonts/LICENCIAS.txt`. Mapa base de OpenStreetMap. Límites distritales: IGN, vía `joseluisq/peru-geojson-datasets`.

## Atribucion y limites de los mapas
Mapas base y limites de distritos: © OpenStreetMap contributors, licencia ODbL 1.0 (https://www.openstreetmap.org/copyright).
Los limites de los sectores de SIGDAE se derivan de esos datos y son **ilustrativos y no oficiales**. Ver `datos/osm/LICENCIA.txt`.
