# Guía de integración de videojuegos serios

Esta guía es para el equipo que desarrolla un videojuego serio y quiere que sus partidas lleguen al prototipo de
seguimiento. Hay dos modos, y un mismo videojuego puede usar los dos:

| Modo | Quién inicia | Cuándo usarlo |
|---|---|---|
| **A. Lectura de la API del videojuego** (recomendado) | El prototipo consulta periódicamente la API que expone el juego | El juego tiene servidor o backend propio |
| **B. Envío desde el videojuego** | El juego envía cada partida a la API de recepción del prototipo | El juego no tiene servidor (juego de escritorio o móvil, Unity), o se usa un adaptador |

En los dos modos **los datos de cada videojuego son libres**: el prototipo guarda las métricas y los eventos que
lleguen, sean cuales sean, en columnas JSONB. Las variables nuevas se agregan solas al esquema del videojuego
(marcadas «Detectada automáticamente»), y así aparecen de inmediato al configurar informes.

## 1. Pasos comunes (los hace el administrador)

1. **Registrar el videojuego** en *Administración → Videojuegos serios*.
2. **Crear un grupo académico** con su tutor y el videojuego, e **inscribir a los estudiantes** con su código
   estudiantil.
3. Si llega una partida de un código que no está inscrito, **la partida se guarda igual** y el estudiante
   queda **«sin asignar»**. Se ve en *Grupos y estudiantes → Estudiantes sin asignar*. Allí el administrador o el
   tutor lo asigna a un grupo, o basta con inscribirlo con el mismo código. Desde ese momento sus partidas
   aparecen en los informes del grupo; mientras tanto no se incluyen en ningún informe.

---

## 2. Modo A: el videojuego expone su API y el prototipo la lee

### 2.1 Configuración en el prototipo

En *Videojuegos serios → Lectura de API* el administrador indica:

- **URL** de la API de partidas (http o https).
- **Autenticación**: ninguna, una clave en una cabecera (p. ej. `X-API-Key`) o un token `Bearer`. La credencial
  se guarda **cifrada** (AES-256-GCM) y nunca se vuelve a mostrar.
- **Intervalo**: cada cuántos minutos se lee la API. También existe el botón **Sincronizar ahora**.
- **Formato**: el *contrato mínimo* (sin configurar nada) o un *mapeo* para APIs con formato propio.

El botón **Probar conexión y mapeo** consulta la primera página sin guardar nada. Muestra la primera partida tal
como la entrega la API, cómo la interpreta el prototipo y qué variables se detectarían.

Reglas de seguridad que debe cumplir la API (protegen al prototipo de ser usado para alcanzar su red interna):

- **Dirección pública.** Solo se leen servidores con dirección pública de Internet. Si la API está en la red
  interna de la institución (direcciones `10.x`, `172.16–31.x`, `192.168.x`, `localhost`…), quien opera el
  prototipo debe autorizarla en la variable `INTEGRACION_DESTINOS_PRIVADOS` (nombre del servidor, IP o rango).
- **Sin redirecciones.** Si la API responde con una redirección (3xx) no se sigue: configure la URL definitiva.
- **Paginación en el mismo servidor.** La URL de `siguiente` debe apuntar al mismo esquema, servidor y puerto
  que la URL configurada.
- **Credencial ligada al servidor.** Si se cambia la URL a otro servidor hay que escribir de nuevo la credencial.
- La URL no admite usuario y contraseña incrustados (`https://usuario:clave@…`), cada respuesta puede pesar
  hasta 20 MB y debe llegar en menos de 60 segundos.

### 2.2 Contrato mínimo recomendado

Si la API del juego sigue este contrato, no hace falta configurar el mapeo:

```http
GET <url>?desde=2026-12-01T00:00:00Z
Authorization: Bearer <token>          (o la cabecera que se configure)
```

```json
{
  "partidas": [
    {
      "partidaId": "8d3c1a4e-6f0b-4b7e-9a51-2f1d3c7e9b10",
      "codigoEstudiantil": "2200001",
      "nombreEstudiante": "Ana María Rojas",
      "iniciadaEl": "2026-12-14T10:00:00-05:00",
      "finalizadaEl": "2026-12-14T10:12:30-05:00",
      "duracionSegundos": 750,
      "estado": "COMPLETADA",
      "metricasResumen": { "puntaje": 1800, "nivelMaximo": 3, "aprobado": true },
      "eventos": [
        { "tipoEvento": "respuesta", "ocurridoEl": "2026-12-14T10:00:09-05:00",
          "datosEvento": { "tema": "celula", "correcta": true, "tiempoRespuesta": 7.8 } }
      ]
    }
  ],
  "siguiente": "/api/partidas?desde=2026-12-01T00:00:00Z&pagina=2"
}
```

| Campo | Obligatorio | Descripción |
|---|---|---|
| `partidaId` | Recomendado | Identificador estable de la partida en el juego (UUID u otro texto). Evita duplicados al leer varias veces. |
| `codigoEstudiantil` | Sí | Código con el que el estudiante está (o estará) inscrito. |
| `nombreEstudiante` | No | Se usa para mostrar al estudiante mientras está «sin asignar». |
| `iniciadaEl` | Sí | Fecha ISO-8601. También se aceptan `yyyy-MM-dd HH:mm:ss` (hora de Colombia) y marcas Unix. |
| `finalizadaEl`, `duracionSegundos` | No | La duración se calcula con las fechas si no viene. |
| `estado` | No | `ABANDONADA` o cualquier otro valor, que se toma como completada. |
| `metricasResumen` | No | Objeto **libre**: números, textos y booleanos. Los objetos anidados se aplanan (`mundo.nombre` pasa a `mundo_nombre`) y las listas se cuentan (`medallas_cantidad`). |
| `eventos` | No | Lista con `tipoEvento`, `ocurridoEl` y `datosEvento` **libre**. |
| `siguiente` | No | URL (relativa o absoluta) de la página siguiente, o `null` en la última. |

**Lectura incremental**: el prototipo envía `desde` con la fecha de la partida más reciente que ya leyó. La API
debe devolver las partidas que terminaron después de esa fecha. Si las devuelve repetidas no pasa nada: las
partidas ya registradas se reconocen por su identificador y no se duplican. Si la API no admite `desde`, se
deja vacío ese campo del mapeo y se pide todo en cada lectura.

El punto de lectura solo avanza cuando no deja partidas atrás:

- Si la lectura falla a medias (la API deja de responder, un error del servidor), la siguiente retoma desde el
  mismo punto.
- Cada lectura procesa como máximo 10 000 partidas o 100 páginas. Si la API tiene más, la siguiente lectura
  continúa donde quedó, siempre que la API entregue las partidas **ordenadas de la más antigua a la más
  reciente**. Si no las ordena, las que excedan el límite no se pueden leer.
- Las partidas rechazadas por sus datos (p. ej. sin código de estudiante) quedan en el historial de la lectura y
  no se reintentan solas: tras corregir el mapeo, use «Reiniciar lectura» para volver a leerlas.

### 2.3 Mapeo para APIs con formato propio

**Detección automática.** No hace falta escribir el mapeo a mano. En la pantalla «Lectura de API», el botón
**Detectar automáticamente** consulta la API, reconoce dónde está cada dato por el nombre del campo (en español o
inglés) y por la forma de su valor, y muestra cómo quedarían las partidas antes de guardar. También averigua la
paginación y, probando los nombres habituales (`since`, `desde`, `from`, `after`), el parámetro para pedir solo
las partidas nuevas.

Si la API usa nombres que no se pueden reconocer (por ejemplo `f1`, `x_val`), cada casilla del mapeo ofrece la
lista de campos encontrados, con su tipo y un valor de ejemplo, para elegir el correcto. Siempre se puede
escribir la ruta a mano. La detección no guarda nada: solo llena el formulario.

**Métricas con nombre propio.** Todas las métricas del videojuego se registran solas con el nombre que traen en la
API. Si un dato tiene un nombre poco claro (por ejemplo `i_a`) o está fuera del objeto de métricas, en la sección
«Métricas con nombre propio» se agrega una fila con el nombre deseado («corriente») y el campo de la API donde
viene. Queda disponible en los informes con ese nombre. En el mapeo se guarda como
`"metricasAdicionales": [ { "nombre": "corriente", "ruta": "i_a" } ]`.

Si el juego ya tiene una API con otra forma, no hay que cambiarla. Se indica **dónde está cada dato** con rutas
separadas por puntos. Ejemplo real: la API de ejemplo [simulador/api-juego.mjs](../simulador/api-juego.mjs).

```json
{ "data": { "sessions": [ {
    "session_id": "FRAC-00042",
    "player": { "student_code": 2200001, "name": "Ana María Rojas" },
    "start_time": 1797265375,
    "end_time": "2026-12-14 10:12:30",
    "status": "quit",
    "stats": { "score": 800, "fracciones correctas": 7, "world": { "name": "Bosque", "difficulty": 2 } },
    "log": [ { "action": "answer", "at": "2026-12-14T15:01:00Z", "details": { "topic": "suma", "ok": true, "seconds": 5.2 } } ]
} ], "page": 1, "total_pages": 5 } }
```

| Campo del mapeo | Valor para este ejemplo | Valor del contrato mínimo |
|---|---|---|
| Ruta de la lista | `data.sessions` | `partidas` |
| Identificador | `session_id` | `partidaId` |
| Código estudiantil | `player.student_code` | `codigoEstudiantil` |
| Nombre del estudiante | `player.name` | `nombreEstudiante` |
| Fecha de inicio / fin | `start_time` / `end_time` | `iniciadaEl` / `finalizadaEl` |
| Estado / valores de abandono | `status` / `quit, timeout` | `estado` / `ABANDONADA` |
| Métricas | `stats` (o `*` para tomar todos los demás campos de la partida) | `metricasResumen` |
| Eventos / tipo / fecha / datos | `log` / `action` / `at` / `details` | `eventos` / `tipoEvento` / `ocurridoEl` / `datosEvento` |
| Paginación | Número de página, parámetro `page` | URL siguiente en `siguiente` |
| Parámetro «desde» | `since` | `desde` |

Con ese mapeo, el prototipo descubre solo las variables `score`, `fracciones_correctas`, `world_name`,
`world_difficulty` y el evento `answer` con `topic`, `ok` y `seconds`. Todas quedan disponibles para los
informes (p. ej. «% de `ok` por estudiante» o «promedio de `seconds` por `topic`»).

### 2.4 Resultado de cada lectura

Cada lectura queda en el **historial** con su estado (`EXITOSA`, `PARCIAL` o `FALLIDA`), el número de partidas
leídas, nuevas, ya registradas, con error y de estudiantes sin asignar, las variables nuevas y los primeros
errores. Una partida con datos inválidos (p. ej. sin código o con una fecha irreconocible) **no detiene** la
lectura de las demás. Las lecturas manuales quedan también en la auditoría (`SINCRONIZAR_API`).

Límites por lectura: 100 páginas, 10 000 partidas y 20 MB por respuesta. Tiempo de espera: 30 s por petición.

---

## 3. Modo B: el videojuego envía sus partidas

### 3.1 Credencial

En *Videojuegos serios → API key* se genera la clave. Se muestra **una sola vez** y el prototipo guarda solo su
hash SHA-256. Guárdela de forma segura (no la publique en un repositorio).

Las peticiones se envían a la **dirección pública de la aplicación web** (la misma que abren los tutores, por
ejemplo `https://seguimiento.ejemplo.edu.co/api/v1/telemetria/...`). El puerto directo del backend (`8080`) solo
se publica en el propio servidor, para pruebas. Use siempre `https` en producción: la API key viaja en cada
petición.

### 3.2 Verificar la conexión

```http
GET /api/v1/telemetria/ping
X-API-Key: <api-key>
```

Respuesta `200`: nombre del videojuego y su esquema de variables. Con una clave inválida responde `401`.

### 3.3 Enviar una partida

```http
POST /api/v1/telemetria/partidas
Content-Type: application/json
X-API-Key: <api-key>
```

El cuerpo usa los mismos campos del contrato mínimo (sección 2.2) de **una** partida, con dos diferencias:
`estado` es obligatorio (`COMPLETADA` o `ABANDONADA`) y `partidaId`, si se envía, debe ser un UUID.

Si el juego no envía `partidaId`, el prototipo deduce el identificador del estudiante y del instante de inicio:
reenviar la misma partida tampoco la duplica, pero dos partidas del mismo estudiante que empiecen en el mismo
instante se toman como una sola. Por eso se recomienda enviar siempre `partidaId`.

### 3.4 Respuestas

| Código | Significado |
|---|---|
| `201` | Partida registrada. `estudianteSinAsignar` indica si el código no estaba inscrito. `advertencias` avisa de las variables nuevas agregadas al esquema. |
| `200` | La partida (mismo `partidaId`) ya existía: reintento seguro, también si los envíos llegan a la vez. |
| `400` | JSON inválido o campos obligatorios ausentes. |
| `401` | API key ausente o inválida. |
| `422` | Una variable **ya declarada** llegó con otro tipo (p. ej. `"puntaje": "alto"`). |

Los errores usan el formato RFC 7807 (`application/problem+json`) con el motivo en `detail`.

### 3.5 Clientes

**Unity (C#)**: use el paquete [clientes/unity/co.edu.uis.simon.telemetria](../clientes/unity/co.edu.uis.simon.telemetria/README.md).
Arma el JSON con Newtonsoft (`JsonUtility` no admite los diccionarios libres de métricas y eventos), guarda cada
partida en disco antes de enviarla, reintenta si no hay conexión y envía como `ABANDONADA` la partida de un juego
que se cierra a la mitad.

```csharp
var sesion = ClienteTelemetria.Instancia.IniciarPartida(codigoEstudiantil);
sesion.Evento("respuesta", new { nivel = 1, tema = "celula", correcta = true, tiempoRespuesta = 4.2 });
sesion.SumarMetrica("aciertos");
ClienteTelemetria.Instancia.FinalizarPartida(EstadoPartida.Completada);
```

**JavaScript (juego web)**:

```js
await fetch('https://servidor/api/v1/telemetria/partidas', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json', 'X-API-Key': API_KEY },
  body: JSON.stringify(partida),
})
```

[simulador/simular.mjs](../simulador/simular.mjs) es un ejemplo de cliente completo.

## 4. Recomendaciones para los dos modos

- Use un identificador de partida estable: permite reintentar o releer sin duplicar.
- Prefiera claves sin espacios ni tildes (`tiempoRespuesta`). Si las trae, el prototipo las normaliza
  (`fracciones correctas` → `fracciones_correctas`).
- Mantenga los tipos estables: un número siempre como número y un booleano como `true`/`false`. El tipo de cada
  variable se fija la primera vez que se detecta, y el administrador puede ajustarlo en el esquema.
