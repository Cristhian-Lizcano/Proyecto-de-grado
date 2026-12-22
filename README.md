# Prototipo web de seguimiento de videojuegos serios

Prototipo web orientado a servicios para la integración de videojuegos serios y la generación de informes
configurables de seguimiento. Trabajo de grado, Escuela de Ingeniería de Sistemas e Informática, UIS
(Grupo de Investigación SIMON).

| Componente | Tecnología |
|---|---|
| Backend | Java 21, Spring Boot 4.2 (Web MVC, Security, Data JPA), Flyway, springdoc-openapi |
| Base de datos | PostgreSQL 17: modelo relacional y columnas JSONB para la telemetría |
| Frontend | React 19, Vite, Material UI, Recharts |
| Despliegue | Docker y Docker Compose (nginx sirve el frontend y redirige `/api` al backend) |

## Inicio rápido

Requisitos: Docker con Docker Compose y Node.js 18 o superior (para generar la configuración y correr las pruebas).

```bash
node preparar-entorno.mjs --demo   # crea .env con secretos aleatorios y muestra las contraseñas iniciales
docker compose up -d --build
```

`preparar-entorno.mjs` genera el archivo `.env` (contraseña de la base de datos, clave de los tokens, clave de
cifrado y contraseña del administrador). **No hay contraseñas ni claves por defecto**: sin `.env`, o con los
valores de ejemplo, el prototipo no arranca y dice qué falta. Sin `--demo` no se crean datos de demostración.

| Servicio | URL |
|---|---|
| Aplicación web | http://localhost:8081 |
| API (para videojuegos) | http://localhost:8081/api/v1/telemetria |
| Documentación OpenAPI (Swagger) | http://localhost:8081/swagger-ui.html |
| Backend directo (solo desde este equipo) | http://localhost:8080 |
| PostgreSQL (solo desde este equipo) | `localhost:5442`, usuario y BD `repositorio`, contraseña `DB_PASSWORD` del `.env` |
| API de ejemplo de un videojuego (solo con `--demo`, desde este equipo) | http://localhost:4000/api/v2/sessions |

Usuarios iniciales, creados la primera vez que arranca con la base de datos vacía. Las contraseñas están en el
`.env` y el generador las muestra al terminar:

| Rol | Correo | Contraseña |
|---|---|---|
| Administrador | `admin@uis.edu.co` (`ADMIN_CORREO`) | `ADMIN_CONTRASENA` |
| Tutor (solo con `--demo`) | `tutor@uis.edu.co` | `DEMO_TUTOR_CONTRASENA` |

Datos de ejemplo para los dos modos de integración (solo con `--demo`):

- **«Aventura de fracciones (API de ejemplo)»**: el prototipo **lee la API** que expone el juego
  ([simulador/api-juego.mjs](simulador/api-juego.mjs), con un formato propio distinto al del prototipo) usando un
  mapeo ya configurado. La primera lectura ocurre unos 30 s después de arrancar y luego cada 15 minutos. Su
  grupo «Matemáticas básicas A1» tiene 4 estudiantes inscritos. Los demás códigos que juegan llegan
  «sin asignar», para demostrar ese flujo.
- **«Videojuego de demostración»**: el juego **envía** sus partidas con la API key `DEMO_API_KEY` del `.env`.
  Su grupo tiene 6 estudiantes (códigos `2200001` a `2200006`). Para cargar partidas simuladas (el simulador
  toma la clave del `.env`):

```bash
node simulador/simular.mjs --partidas 60
```

> **Si ya había levantado una versión anterior en este equipo**, la base de datos existente conserva su
> contraseña (`repositorio`) y los usuarios con las contraseñas antiguas, que eran públicas. Lo más simple es
> empezar de cero con `docker compose down -v` (borra los datos) antes de `docker compose up`. Para conservar
> los datos: ponga en `DB_PASSWORD` la contraseña anterior o cámbiela en PostgreSQL
> (`ALTER USER repositorio PASSWORD '...'`), cambie las contraseñas de los usuarios desde *Usuarios*, regenere
> la API key del videojuego de demostración y vuelva a escribir las credenciales de las APIs configuradas (la
> clave de cifrado cambió). Al arrancar, el backend avisa en su registro (`SEGURIDAD: ...`) de cada cuenta o
> API key que conserve un valor público.

### Despliegue en un servidor

1. `node preparar-entorno.mjs` (sin `--demo`) y ajuste en `.env` la variable `CORS_ORIGENES` con la URL pública.
2. **HTTPS**: con un dominio que apunte al servidor y los puertos 80 y 443 abiertos, defina `DOMINIO` en `.env`
   y arranque con el archivo adicional, que agrega Caddy con certificado automático (Let's Encrypt):
   `docker compose -f docker-compose.yml -f docker-compose.tls.yml up -d --build`. Si la institución ya tiene un
   proxy con TLS, apúntelo al puerto web (`WEB_PUERTO`) y defina `PROXY_CONFIABLE` con su dirección para que el
   prototipo registre la dirección real de cada cliente. Sin HTTPS, las contraseñas, los tokens y las API keys
   viajan en claro.
3. Solo el servidor web queda publicado. El backend (`8080`) y PostgreSQL (`5442`) escuchan únicamente en
   `127.0.0.1`.
4. Si alguna API de videojuego está en la red interna, autorícela en `INTEGRACION_DESTINOS_PRIVADOS`.
5. Guarde una copia del `.env`: sin `APP_CLAVE_CIFRADO` no se pueden recuperar las credenciales de las APIs.
   `node preparar-entorno.mjs --forzar` regenera el archivo conservando esa clave y la contraseña de la base
   de datos.

## Arquitectura

```
 Aplicación web React ──HTTPS/JSON (JWT)──▶ ┌──────────────── Backend Spring Boot ─────────────────┐
                                            │ API web: administración · configuración de modelos   │
                                            │          de informe · generación de informes         │
 API del videojuego ◀──HTTP GET (lectura)───│ Lectura de APIs: programador + mapeo configurable    │
 (contrato mínimo o formato propio)         │                         │                            │
                                            │                         ▼                            │
 Videojuego sin servidor / adaptador ──────▶│ API de recepción (X-API-Key) ─▶ Ingesta común:       │
   (envío, p. ej. Unity)                    │   estudiante o «sin asignar» · descubre variables    │
                                            └──────────────────────────┬────────────────────────────┘
                                                                       ▼
                                                PostgreSQL: modelo relacional + telemetría JSONB
```

Los dos caminos terminan en la misma **ingesta común**
([IngestaService](backend/src/main/java/co/edu/uis/simon/repositorio/telemetria/IngestaService.java)). Esta
guarda la partida, ubica al estudiante (o lo deja «sin asignar») y agrega al esquema del videojuego las
variables nuevas que encuentre. Así, sin importar qué datos entregue cada videojuego, quedan disponibles para
configurar informes.

### Módulos del backend (`backend/src/main/java/co/edu/uis/simon/repositorio`)

| Paquete | Responsabilidad | Casos de uso |
|---|---|---|
| `administracion` | Usuarios, roles, inicio de sesión (JWT) | Iniciar sesión · Gestionar usuarios · Gestionar permisos de acceso |
| `auditoria` | Registro y consulta de acciones | Consultar auditoría de uso |
| `videojuegos` | Videojuegos, API keys y esquema de variables | Gestionar videojuegos serios |
| `grupos` | Grupos académicos, estudiantes y estudiantes sin asignar | Asignar estudiante pendiente a un grupo |
| `telemetria` | Ingesta común, API de recepción, descubrimiento de variables, consulta de partidas | Enviar telemetría de partida |
| `integracion` | Lectura de las APIs de los videojuegos: configuración, mapeo, programador, historial | Sincronizar partidas desde la API del videojuego |
| `informes` | Modelos de informe y generador SQL | Configurar y guardar modelo · Generar y consultar informe |
| `config`, `comun` | Seguridad, OpenAPI, datos iniciales, errores | — |

Cada módulo sigue la arquitectura por capas: **Controller** (REST), **Service** (reglas de negocio,
transacciones) y **Repository** (Spring Data JPA).

### Seguridad

- **Secretos obligatorios**: la clave de los tokens (`JWT_SECRETO`), la de cifrado (`APP_CLAVE_CIFRADO`) y las
  contraseñas iniciales no tienen valor por defecto. El backend comprueba al arrancar, antes de conectarse a la
  base de datos, que existan, tengan la longitud mínima y no sean los valores de ejemplo publicados
  ([VerificacionSecretos](backend/src/main/java/co/edu/uis/simon/repositorio/seguridad/VerificacionSecretos.java)).
- **Usuarios web**: `POST /api/auth/login` devuelve un JWT HS256 (8 h por defecto) con el rol (`ADMIN` o
  `TUTOR`); se valida la firma, la vigencia y el emisor. Las contraseñas se guardan con BCrypt.
- **Límite de intentos de inicio de sesión**
  ([LimitadorIntentos](backend/src/main/java/co/edu/uis/simon/repositorio/seguridad/LimitadorIntentos.java)):
  5 fallos de una cuenta desde una misma dirección en 15 minutos la bloquean temporalmente (respuesta `429`).
  También hay topes por dirección (30) y por cuenta (20), configurables con `LOGIN_*`. La respuesta tarda lo
  mismo exista o no la cuenta, y cada bloqueo queda en la auditoría con la dirección de origen.
- **Videojuegos que envían**: cabecera `X-API-Key`. Solo se guarda el hash SHA-256 de la clave; la clave en
  claro se muestra una sola vez al crearla o regenerarla.
- **APIs de los videojuegos que se leen**: la credencial (clave o token) se guarda cifrada con AES-256-GCM
  (`APP_CLAVE_CIFRADO`) y nunca se devuelve al frontend. Solo el administrador configura las URL. Como el
  servidor hace peticiones a esas URL, se protege contra SSRF
  ([GuardiaDestinos](backend/src/main/java/co/edu/uis/simon/repositorio/integracion/GuardiaDestinos.java)):
  solo se conecta a direcciones públicas (las internas se autorizan una a una en
  `INTEGRACION_DESTINOS_PRIVADOS`), la dirección se comprueba en el momento de conectar, no se siguen
  redirecciones, la página siguiente debe estar en el mismo servidor y la credencial guardada no se envía a un
  servidor distinto de aquel para el que se configuró.
- **Autorización por datos**: el tutor solo ve sus grupos, las partidas de sus estudiantes en el videojuego de
  cada grupo, los videojuegos asignados a sus grupos y sus propios modelos de informe. Un estudiante «sin
  asignar» puede tener partidas de varios videojuegos: al asignarlo a un grupo solo pasan las del videojuego
  de ese grupo, y un tutor solo puede asignar a quien jugó un videojuego suyo.
- **Navegador**: nginx envía `Content-Security-Policy` (sin JavaScript en línea ni recursos externos),
  `X-Frame-Options`, `X-Content-Type-Options` y `Referrer-Policy`. Con `docker-compose.tls.yml` se agrega HSTS.
- **Auditoría**: inicios de sesión (incluidos los fallidos y los bloqueos, con la dirección de origen) y todas
  las operaciones de escritura y de generación de informes quedan en `registro_auditoria`.

## Modelo de datos

La migración [V1__esquema_inicial.sql](backend/src/main/resources/db/migration/V1__esquema_inicial.sql)
implementa el diagrama de clases,
[V2__lectura_api_videojuegos.sql](backend/src/main/resources/db/migration/V2__lectura_api_videojuegos.sql)
agrega la lectura de APIs y
[V3__integridad_de_datos.sql](backend/src/main/resources/db/migration/V3__integridad_de_datos.sql) protege los
datos ante peticiones simultáneas y reintentos (versión del videojuego, unicidad de `partida.id_origen` por
videojuego):

- **Relacional**: `usuario`, `registro_auditoria`, `videojuego`, `grupo_academico`, `estudiante`, `partida`,
  `evento_telemetria`, `plantilla_informe`.
- **JSONB**: `videojuego.esquema_variables`, `partida.metricas_resumen`, `evento_telemetria.datos_evento`,
  `plantilla_informe.configuracion`, `registro_auditoria.detalles`. Tienen índices GIN.

Ajustes respecto al diagrama de clases (conviene reflejarlos en el documento):

1. `registro_auditoria.usuario_id` admite nulos, para registrar intentos de inicio de sesión con correos
   inexistentes.
2. `partida.recibida_el` guarda cuándo llegó la partida al servidor, distinto de cuándo se jugó.
3. `plantilla_informe` tiene `creado_el` y `actualizado_el`.
4. `estudiante` es único por `(grupo_id, codigo_estudiantil)`: el mismo estudiante puede estar en grupos de
   periodos distintos.
5. `estudiante.grupo_id` admite nulos: un estudiante «sin asignar» llegó desde un videojuego sin estar inscrito.
   Sus partidas se guardan, pero no entran en los informes hasta que se asigna a un grupo. Al asignarlo a un grupo
   donde ya existe ese código, las partidas pasan al estudiante inscrito.
6. `partida.origen` (`PUSH` o `API`) y `partida.id_origen` (identificador de la partida en el videojuego).
7. Clases nuevas: `FuenteApi` (`fuente_api`, 1 a 0..1 con `Videojuego`: URL, autenticación, credencial cifrada,
   `mapeo` JSONB, intervalo, cursor de lectura incremental) y `Sincronizacion` (`sincronizacion`, 0..* por
   fuente: historial de cada lectura con sus contadores y errores en JSONB).

## Informes configurables

El tutor configura un **modelo de informe** (`plantilla_informe.configuracion`) a partir del esquema de
variables del videojuego:

```json
{
  "fuente": "EVENTOS",
  "tipoEvento": "respuesta",
  "indicadores": [
    { "agregacion": "CONTEO", "etiqueta": "Respuestas" },
    { "campo": "datos.correcta", "agregacion": "PORCENTAJE_VERDADERO", "etiqueta": "% aciertos" },
    { "campo": "datos.tiempoRespuesta", "agregacion": "PROMEDIO", "etiqueta": "Tiempo promedio (s)" }
  ],
  "agrupacion": { "tipo": "CAMPO", "campo": "datos.tema" },
  "filtros": {
    "grupoIds": [1], "estados": ["COMPLETADA"], "ultimosDias": 30,
    "condiciones": [ { "campo": "datos.nivel", "operador": "MAYOR_IGUAL", "valor": "2" } ]
  },
  "visualizacion": "BARRAS"
}
```

| Elemento | Opciones |
|---|---|
| `fuente` | `PARTIDAS` (una fila por partida) · `EVENTOS` (una fila por evento del `tipoEvento`) |
| `campo` | `duracionSegundos` · `intento` · `metricas.<clave>` · `datos.<clave>` (solo con fuente `EVENTOS`) |
| `agregacion` | `CONTEO`, `CONTEO_DISTINTO`, `SUMA`, `PROMEDIO`, `MINIMO`, `MAXIMO`, `PORCENTAJE_VERDADERO` |
| `agrupacion.tipo` | `NINGUNA`, `ESTUDIANTE`, `GRUPO`, `INTENTO`, `DIA`, `SEMANA`, `MES`, `ESTADO`, `CAMPO` |
| `operador` | `IGUAL`, `DISTINTO`, `MAYOR`, `MAYOR_IGUAL`, `MENOR`, `MENOR_IGUAL`, `CONTIENE` |
| `visualizacion` | `TABLA`, `BARRAS`, `LINEAS`, `TORTA` |

[GeneradorInforme](backend/src/main/java/co/edu/uis/simon/repositorio/informes/GeneradorInforme.java) traduce
el modelo a una consulta SQL **parametrizada**. Las claves JSON se validan con una expresión regular y se pasan
como parámetros, así que el texto que escribe el usuario nunca se concatena en el SQL. Al generar un informe se
pueden cambiar los grupos y el periodo. El resultado se exporta a CSV o se imprime como PDF desde el navegador.

## Integración de un videojuego

Consulte la [guía de integración](docs/integracion-videojuegos.md). Resumen:

1. El administrador registra el videojuego y crea un grupo con su tutor e inscritos (también desde un CSV).
2. **Lectura de la API del videojuego (recomendado)**: en *Videojuegos → Lectura de API* indica la URL, la
   credencial y el intervalo. Si la API sigue el **contrato mínimo** (`GET url?desde=…` responde
   `{ "partidas": [...], "siguiente": … }`) no hay que configurar nada más. Si tiene un formato propio, se
   indica con un **mapeo** dónde está cada dato (`data.sessions`, `player.student_code`, …). El botón
   *Probar* muestra cómo se interpreta la respuesta antes de guardar.
3. **Envío desde el videojuego** (juegos sin servidor o adaptadores): `POST /api/v1/telemetria/partidas` con la
   cabecera `X-API-Key`. Para Unity hay un paquete listo:
   [clientes/unity](clientes/unity/co.edu.uis.simon.telemetria/README.md).
4. Las variables nuevas se agregan solas al esquema. Los estudiantes no inscritos quedan «sin asignar» hasta
   que se asignan en *Grupos y estudiantes*.

### Cambios sugeridos a los diagramas del documento

- **Casos de uso**: el actor *Videojuego serio* pasa a tener dos casos: *Exponer partidas en su API* (el
  prototipo la consulta) y *Enviar telemetría de partida*. El administrador suma *Configurar lectura de la API
  del videojuego* y *Sincronizar partidas*. El tutor y el administrador suman *Asignar estudiante sin asignar
  a un grupo*. El *Programador de sincronización* (tiempo) actúa como actor secundario.
- **Arquitectura**: la flecha entre el videojuego y el backend es ahora bidireccional (lectura de su API y
  envío a la API de recepción). Aparece el módulo *Integración (lectura de APIs)*, que llega a la ingesta común.
- **Clases**: `FuenteApi`, `Sincronizacion` y `MapeoApi` (valor JSON), más los ajustes 5 a 7 de la lista
  anterior.

## Desarrollo local (sin Docker para el código)

```bash
# Base de datos
docker compose up -d db

# Backend (requiere JDK 21: sudo apt install openjdk-21-jdk). Lee los secretos del .env de la raíz
cd backend && ./mvnw spring-boot:run

# Frontend (http://localhost:5180, redirige /api a :8080)
cd frontend && npm install && npm run dev
```

Pruebas del backend: `cd backend && ./mvnw test`. Para probar la lectura de APIs fuera de Docker, ejecute
`node simulador/api-juego.mjs`, agregue `localhost` a `INTEGRACION_DESTINOS_PRIVADOS` en `.env` (las direcciones
locales están bloqueadas por defecto) y configure la URL `http://localhost:4000/api/v2/sessions` (formato propio, cabecera
`X-Game-Token: token-demo-juego`) o `http://localhost:4000/api/partidas` (contrato mínimo, `Bearer
token-demo-estandar`).

## Pruebas

Con el prototipo en ejecución (`docker compose up -d --build`) y los datos de demostración
(`node preparar-entorno.mjs --demo`). Las pruebas leen las credenciales del `.env`:

| Prueba | Comando | Qué verifica |
|---|---|---|
| Humo | `node pruebas/prueba-humo.mjs` | Que los servicios respondan y los tres módulos funcionen de punta a punta |
| Integración | `node pruebas/prueba-integracion.mjs` | El ciclo completo de incorporar un videojuego: tutor, grupo, estudiantes, partidas, informes (con valores calculados conocidos), lectura de API, permisos y auditoría. También la seguridad: destinos internos bloqueados, aislamiento entre videojuegos y límite de intentos de inicio de sesión |
| Unitarias | `sh pruebas/pruebas-unitarias.sh` (Windows: `.\pruebas\pruebas-unitarias.ps1`); con JDK 21 instalado, `cd backend && ./mvnw test` | Generador de informes, mapeo de APIs, descubrimiento de variables, ingesta ante peticiones simultáneas, cifrado, API keys, filtro de destinos (SSRF), cliente de APIs, límite de intentos y verificación de secretos |

La prueba de integración crea sus propios datos con nombres únicos y puede repetirse. Para volver a una base limpia:
`docker compose down -v`.

## Estructura del repositorio

```
backend/     API Spring Boot (código, migraciones Flyway, pruebas)
frontend/    Aplicación React (Vite) y configuración de nginx
simulador/   simular.mjs: juego que envía telemetría · api-juego.mjs: juego que expone su API (Node.js, sin dependencias)
clientes/    Cliente Unity (paquete UPM) para enviar telemetría
pruebas/     Pruebas de humo e integración (Node.js) y script para las unitarias
docs/        Guía de integración para desarrolladores de videojuegos
docker-compose.yml       servicios; docker-compose.tls.yml + Caddyfile agregan HTTPS
preparar-entorno.mjs     genera .env con secretos aleatorios (.env.example documenta las variables)
```
