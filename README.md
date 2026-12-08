<div align="center">

<img src="docs/img/unmsm.png" alt="UNMSM" height="90">&nbsp;&nbsp;&nbsp;&nbsp;<img src="docs/img/pnp.png" alt="PNP" height="90">&nbsp;&nbsp;&nbsp;&nbsp;<img src="docs/img/urilabs.png" alt="uRi Labs" height="90">

# SIGDAE

### Sistema Geoespacial de Denuncias y Alertas de Extorsión

Registro, seguimiento y análisis territorial de denuncias de extorsión de una división policial.

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Thymeleaf](https://img.shields.io/badge/Thymeleaf-005F0F?style=for-the-badge&logo=thymeleaf&logoColor=white)
![Oracle](https://img.shields.io/badge/Oracle-26ai-F80000?style=for-the-badge&logo=oracle&logoColor=white)
![PL/SQL](https://img.shields.io/badge/PL%2FSQL-Paquetes-F80000?style=for-the-badge&logo=oracle&logoColor=white)
![Maven](https://img.shields.io/badge/Maven-3.9+-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)
![Leaflet](https://img.shields.io/badge/Leaflet-1.9-199900?style=for-the-badge&logo=leaflet&logoColor=white)
![OpenStreetMap](https://img.shields.io/badge/OpenStreetMap-7EBC6F?style=for-the-badge&logo=openstreetmap&logoColor=white)

![Curso](https://img.shields.io/badge/Curso-Administraci%C3%B3n_de_Base_de_Datos_2026--II-005643?style=flat-square)
![Grupo](https://img.shields.io/badge/Grupo-11_·_uRi_Labs-B08A3E?style=flat-square)
![Estado](https://img.shields.io/badge/Estado-Proyecto_acad%C3%A9mico-4b5563?style=flat-square)

</div>

> **Proyecto académico sin vínculo oficial con la Policía Nacional del Perú** ni con ninguna otra institución. El nombre, el escudo y la imagen institucional aparecen solo como contexto del caso de estudio. No es un sistema oficial ni está en uso.
>
> **Todos los datos son ficticios.** Nombres, DNI, direcciones, teléfonos, denuncias, oficiales y comisarías fueron generados para fines académicos y no corresponden a personas, casos ni dependencias reales.

---

## Tabla de contenido

- [Descripción](#descripción)
- [Capturas](#capturas)
- [Arquitectura](#arquitectura)
- [Tecnologías](#tecnologías)
- [Los 5 roles](#los-5-roles)
- [Estructura del repositorio](#estructura-del-repositorio)
- [Instalación](#instalación)
- [Ejecución](#ejecución)
- [Cuentas de demostración](#cuentas-de-demostración)
- [Créditos y licencias](#créditos-y-licencias)
- [Equipo](#equipo)

## Descripción

SIGDAE cubre el recorrido completo de una denuncia: la mesa de denuncias la registra, el comisario la valida u observa, se asigna un detective principal y, si corresponde, se deriva a la fiscalía. El analista consulta el mapa del delito por sectores.

**La lógica de negocio vive en la base de datos** (paquetes PL/SQL, triggers, roles y auditoría). La aplicación web solo invoca esos paquetes.

| | |
|---|---|
| 28 tablas | 17 paquetes PL/SQL |
| 10 triggers | 81 índices |
| 5 roles con usuario Oracle propio | Auditoría y reglas de negocio en la base |

## Capturas

<table>
  <tr>
    <td align="center"><img src="docs/img/login.png" width="420"><br><sub>Ingreso</sub></td>
    <td align="center"><img src="docs/img/mesa_inicio.png" width="420"><br><sub>Mesa de denuncias</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/img/comisario_inicio.png" width="420"><br><sub>Comisario</sub></td>
    <td align="center"><img src="docs/img/detective_inicio.png" width="420"><br><sub>Detective</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/img/analista_mapa.png" width="420"><br><sub>Analista: mapa del delito</sub></td>
    <td align="center"><img src="docs/img/admin_inicio.png" width="420"><br><sub>Administrador de datos</sub></td>
  </tr>
</table>

## Arquitectura

```
Navegador ──► Spring Boot + Thymeleaf ──► JDBC (pool HikariCP por rol) ──► Paquetes PL/SQL ──► Oracle 26ai
                  │                                                              │
                  └─ rutas por rol, CSRF, sesión                                 └─ reglas, triggers, auditoría, Spatial
```

Cada rol se conecta con su propio usuario Oracle y solo tiene los permisos de su función.

<details>
<summary>Modelo físico de datos (28 tablas)</summary>

<img src="docs/img/pdm_final.png" alt="Modelo físico de SIGDAE">

</details>

## Tecnologías

| Capa | Tecnología |
|---|---|
| Lenguaje y build | Java 21, Maven |
| Servidor web | Spring Boot 3 (Spring MVC), Thymeleaf |
| Acceso a datos | JDBC puro (sin ORM) con ojdbc11 y HikariCP |
| Base de datos | Oracle Database 26ai, PL/SQL, Oracle Spatial |
| Mapas | Leaflet 1.9 y OpenStreetMap |

## Los 5 roles

| Rol | Qué hace |
|---|---|
| **Mesa de denuncias** | Registra denuncias, consulta la bandeja de su comisaría y corrige las observadas. |
| **Comisario** | Valida u observa denuncias, asigna al detective principal y decide las derivaciones a la fiscalía. |
| **Detective** | Ve sus casos, registra avances, programa intervenciones y solicita la derivación. |
| **Analista** | Consulta el mapa de sectores y celdas de calor con filtros (solo lectura, sin datos personales). |
| **Administrador de datos** | Mantiene catálogos, personal, comisarías y sectores. |

## Estructura del repositorio

| Carpeta | Contenido |
|---|---|
| `app/` | Aplicación web (Maven): `pom.xml` y `src/`. |
| `database/` | Scripts numerados del 01 al 51: SQL y PL/SQL, además de MongoDB, Data Pump y RMAN. |
| `prototipo-ui/` | Prototipo HTML estático del diseño. |
| `datos/osm/` | Datos de OpenStreetMap y sectores derivados. |
| `tools/` | Generadores de la geografía y del mapa del login. |
| `docs/` | Registro de cambios, pruebas de punta a punta y capturas. |

## Instalación

**Requisitos:** Oracle Database 26ai (servicio `FREEPDB1`, puerto 1521), JDK 21 y Maven 3.9 o superior.

Los scripts de `database/` se ejecutan en este orden, siempre sobre `FREEPDB1`:

| Scripts | Usuario | Qué hacen |
|---|---|---|
| `01` | `SYSTEM` | Tablespaces y usuario `sigdae`. |
| `02` a `11` | `SIGDAE` | Secuencias, tablas, claves foráneas, índices y datos de prueba. |
| `12_packages_fix.sql` | `SIGDAE` | Los paquetes. En instalación limpia use este y no el `12_packages.sql`. |
| `13` a `21` | `SIGDAE` | Triggers, vistas, pruebas, auditoría, transacciones, concurrencia e inyección SQL (`21` es MongoDB). |
| `22`, `24` | `SYSTEM` | Roles, perfil y usuarios Oracle. El `23` (permisos) va como `SIGDAE`. |
| `25`, `26`, `27` | — | Respaldo Data Pump, respaldo RMAN y auditoría de la base. |
| `28` | `SYSTEM` | Rol y usuario del comisario. |
| `29`, `30` | `SIGDAE` | Bandeja de denuncias e índice. |
| `31_hardening.sql` | `SIGDAE` | Endurece reglas. Si repite el 12, repita el 31. |
| `32`, `33` | `SIGDAE` | Seguimiento del caso y datos de demostración. |
| `34` a `39` | `SIGDAE` | Analítica, administración, nombres de demostración y paquetes de la interfaz. |
| `42`, `43` | `SIGDAE` | Sectores derivados de OpenStreetMap y reubicación de denuncias. Haga un respaldo antes. |
| `45` a `49` | `SIGDAE` | Intervenciones, privacidad del analista, nombres únicos y consultas del mapa. |
| `50`, `51` | `SIGDAE` | Auditoría final y pruebas de reglas (cada bloque termina en `ROLLBACK`). |

<details>
<summary>Notas importantes</summary>

- No existen scripts con los números 40, 41 ni 44.
- El script `24` deja un marcador de clave y crea los usuarios con `PASSWORD EXPIRE`. Antes de ejecutarlo, defina la clave de desarrollo de su entorno y quite el vencimiento.
- Si repite el `23`, repita el `46`.
- Los scripts `47` y `49` solo prueban y deshacen por defecto; para guardar use `c_apply := TRUE`.
- Respaldo Data Pump (opcional): `database/25_backup_datapump.txt`. Se importa con el esquema original `sigdae`, sin `remap_schema`.

</details>

## Ejecución

```bash
cd app
mvn package
java -jar target/sigdae-app-0.1.0.jar
```

Abra <http://localhost:8080>. La configuración está en `app/src/main/resources/application.yml`:

| Variable | Descripción |
|---|---|
| `sigdae.db.url` | `jdbc:oracle:thin:@//localhost:1521/FREEPDB1` |
| `SIGDAE_DB_PASSWORD` | Clave de los usuarios Oracle de la aplicación. |
| `SIGDAE_DEMO_AUTOCOMPLETAR` | Con `true` los botones de demostración rellenan el login; en producción debe ser `false`. |

## Cuentas de demostración

En el login, el desplegable **Cuentas de demostración** rellena usuario y clave. La clave de desarrollo figura en `application.yml` y no es una clave de producción.

| Cuenta | Rol | Usuario Oracle |
|---|---|---|
| `mesa01` | Mesa de denuncias | `u_desk01` |
| `comisario01` | Comisario | `u_commissioner01` |
| `detective01` | Detective | `u_detective01` |
| `analista01` | Analista | `u_analyst01` |
| `admin01` | Administrador de datos | `u_dataadmin01` |

## Créditos y licencias

**Mapas y datos geográficos**

- Mapas base y límites de sectores: © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright), licencia ODbL 1.0. Los sectores de SIGDAE derivan de esos datos, se ofrecen también bajo ODbL 1.0 y son ilustrativos y no oficiales (`datos/osm/LICENCIA.txt`).
- `lima_callao_distritos.geojson` y `lima_centro_simplificado.geojson`: IGN, vía `joseluisq/peru-geojson-datasets`, que no indica licencia. Uso académico.

**Bibliotecas, fuentes e íconos**

- [Leaflet](https://leafletjs.com): BSD 2-Clause.
- [Lucide](https://lucide.dev): ISC.
- Logos de tecnologías: [Simple Icons](https://simpleicons.org), CC0 1.0. Las marcas pertenecen a sus titulares.
- Fuentes: ver `app/src/main/resources/static/fonts/LICENCIAS.txt`.

**Imágenes**

Las fotografías, escudos y portadas se usan solo con fines académicos; los derechos pertenecen a sus titulares. Las ilustraciones, los retratos del saludo y `derivacion-fiscalia.svg` se hicieron para SIGDAE.

## Equipo

<div align="center">

**uRi Labs · Grupo 11**

Paredes Galvez, Piero Alfonso · 24200026

Universidad Nacional Mayor de San Marcos · Facultad de Ingeniería de Sistemas e Informática
Curso: Administración de Base de Datos 2026-II · Docente: Mg. Jorge Luis Chavez Soto

</div>
