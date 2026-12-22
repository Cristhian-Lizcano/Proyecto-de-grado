#!/usr/bin/env node
// Prueba de humo de punta a punta contra el prototipo en ejecución (docker compose up).
// Recorre los tres módulos: administración, integración (envío y lectura de API) e informes.
//
// Uso: node pruebas/prueba-humo.mjs [--url http://localhost:8080] [--web http://localhost:8081]
// Requiere Node.js 18+. No tiene dependencias. Usa los usuarios y la API key de demostración, que lee del
// archivo .env (generado con: node preparar-entorno.mjs --demo).

import { cargarEntorno, requerida } from './entorno.mjs'

cargarEntorno()

const arg = (n, d) => {
  const i = process.argv.indexOf(`--${n}`)
  return i > 0 ? process.argv[i + 1] : d
}
const API = arg('url', 'http://localhost:8080')
const WEB = arg('web', 'http://localhost:8081')
const ADMIN = { correo: process.env.ADMIN_CORREO ?? 'admin@uis.edu.co', contrasena: requerida('ADMIN_CONTRASENA') }
const TUTOR = { correo: process.env.TUTOR_CORREO ?? 'tutor@uis.edu.co', contrasena: requerida('TUTOR_CONTRASENA', 'DEMO_TUTOR_CONTRASENA') }
const API_KEY = requerida('API_KEY', 'DEMO_API_KEY')

let ok = 0
const fallos = []
function comprobar(nombre, condicion, detalle = '') {
  if (condicion) {
    ok++
    console.log(`  ok    ${nombre}`)
  } else {
    fallos.push(nombre)
    console.log(`  FALLA ${nombre} ${detalle ? '→ ' + detalle : ''}`)
  }
}

async function pedir(metodo, ruta, { token, apiKey, cuerpo, base = API } = {}) {
  const cabeceras = {}
  if (cuerpo !== undefined) cabeceras['Content-Type'] = 'application/json'
  if (token) cabeceras.Authorization = `Bearer ${token}`
  if (apiKey) cabeceras['X-API-Key'] = apiKey
  const r = await fetch(base + ruta, { method: metodo, headers: cabeceras, body: cuerpo === undefined ? undefined : JSON.stringify(cuerpo) })
  const texto = await r.text()
  let json = null
  try { json = texto ? JSON.parse(texto) : null } catch { /* no es JSON */ }
  return { estado: r.status, json, texto }
}
const corto = (r) => `${r.estado} ${r.texto.slice(0, 300)}`
const lista = (j) => (Array.isArray(j) ? j : j?.content ?? j?.contenido ?? j?.partidas ?? j?.elementos ?? [])

async function main() {
  console.log('\n1. Disponibilidad')
  let r = await pedir('GET', '/actuator/health')
  comprobar('backend saludable', r.estado === 200 && r.json?.status === 'UP', corto(r))
  r = await pedir('GET', '/v3/api-docs')
  comprobar('documentación OpenAPI', r.estado === 200 && !!r.json?.paths, corto(r))
  r = await pedir('GET', '/', { base: WEB })
  comprobar('la aplicación web responde', r.estado === 200 && r.texto.includes('<div id="root"'), corto(r))
  r = await pedir('GET', '/api/v1/telemetria/ping', { base: WEB, apiKey: API_KEY })
  comprobar('nginx redirige /api al backend', r.estado === 200, corto(r))

  console.log('\n2. Administración y seguridad')
  r = await pedir('POST', '/api/auth/login', { cuerpo: { correo: ADMIN.correo, contrasena: 'incorrecta' } })
  comprobar('login con contraseña incorrecta → 401', r.estado === 401, corto(r))
  r = await pedir('POST', '/api/auth/login', { cuerpo: ADMIN })
  comprobar('login de administrador', r.estado === 200 && !!r.json?.token, corto(r))
  const admin = r.json?.token
  r = await pedir('POST', '/api/auth/login', { cuerpo: TUTOR })
  comprobar('login de tutor', r.estado === 200 && !!r.json?.token, corto(r))
  const tutor = r.json?.token
  r = await pedir('GET', '/api/usuarios')
  comprobar('sin token → 401', r.estado === 401, corto(r))
  r = await pedir('GET', '/api/usuarios', { token: tutor })
  comprobar('el tutor no puede listar usuarios → 403', r.estado === 403, corto(r))
  r = await pedir('GET', '/api/usuarios', { token: admin })
  comprobar('el administrador lista usuarios', r.estado === 200 && lista(r.json).length >= 2, corto(r))
  r = await pedir('GET', '/api/auditoria', { token: admin })
  comprobar('auditoría registra los inicios de sesión', r.estado === 200 && JSON.stringify(r.json).includes('LOGIN_FALLIDO'), corto(r))

  console.log('\n3. Videojuegos y grupos')
  r = await pedir('GET', '/api/videojuegos', { token: admin })
  const juegos = lista(r.json)
  comprobar('hay videojuegos registrados', r.estado === 200 && juegos.length >= 1, corto(r))
  r = await pedir('GET', '/api/fuentes-api', { token: admin })
  const fuentes = lista(r.json)
  // La fuente de demostración es la que lee el juego de ejemplo; puede haber otras creadas a mano.
  const idJuegoApi = (fuentes.find((f) => f.activa !== false && /\/api\/v2\/sessions/.test(f.url ?? ''))
    ?? fuentes.find((f) => f.activa !== false) ?? fuentes[0])?.videojuegoId
  // El videojuego de demostración es el que se identifica con la API key de demostración.
  r = await pedir('GET', '/api/v1/telemetria/ping', { apiKey: API_KEY })
  const juegoPush = juegos.find((j) => j.id === r.json?.videojuegoId)
  comprobar('la API key de demostración identifica a su videojuego', !!juegoPush, corto(r))
  r = await pedir('GET', '/api/grupos', { token: tutor })
  const grupos = lista(r.json)
  comprobar('el tutor ve sus grupos', r.estado === 200 && grupos.length >= 1, corto(r))

  console.log('\n4. Envío de telemetría (videojuego → prototipo)')
  r = await pedir('GET', '/api/v1/telemetria/ping', { apiKey: 'clave-invalida' })
  comprobar('API key inválida → 401', r.estado === 401, corto(r))
  const ahora = Date.now()
  const partida = (codigo, extra = {}) => ({
    partidaId: crypto.randomUUID(),
    codigoEstudiantil: codigo,
    iniciadaEl: new Date(ahora - 600_000).toISOString(),
    finalizadaEl: new Date(ahora - 300_000).toISOString(),
    estado: 'COMPLETADA',
    metricasResumen: { puntaje: 1500, aciertos: 10, errores: 5, nivelMaximo: 3, aprobado: false, ...extra },
    eventos: [
      { tipoEvento: 'respuesta', ocurridoEl: new Date(ahora - 500_000).toISOString(), datosEvento: { nivel: 1, tema: 'celula', correcta: true, tiempoRespuesta: 4.2 } },
      { tipoEvento: 'respuesta', ocurridoEl: new Date(ahora - 400_000).toISOString(), datosEvento: { nivel: 1, tema: 'tejidos', correcta: false, tiempoRespuesta: 8.1 } },
    ],
  })
  const p1 = partida('2200001')
  r = await pedir('POST', '/api/v1/telemetria/partidas', { apiKey: API_KEY, cuerpo: p1 })
  comprobar('partida de un estudiante inscrito aceptada', r.estado >= 200 && r.estado < 300, corto(r))
  r = await pedir('POST', '/api/v1/telemetria/partidas', { apiKey: API_KEY, cuerpo: p1 })
  comprobar('reenvío de la misma partida no falla (idempotente)', r.estado >= 200 && r.estado < 300, corto(r))
  const variableNueva = `variablePrueba${ahora % 100000}`
  const codigoNuevo = `99${ahora % 100000}`
  r = await pedir('POST', '/api/v1/telemetria/partidas', { apiKey: API_KEY, cuerpo: partida(codigoNuevo, { [variableNueva]: 7 }) })
  comprobar('partida de un estudiante no inscrito aceptada', r.estado >= 200 && r.estado < 300, corto(r))
  r = await pedir('POST', '/api/v1/telemetria/partidas', { apiKey: API_KEY, cuerpo: { codigoEstudiantil: '' } })
  comprobar('partida inválida → 400', r.estado === 400, corto(r))
  r = await pedir('GET', '/api/grupos/estudiantes-sin-asignar', { token: admin })
  comprobar('el estudiante no inscrito queda «sin asignar»', r.estado === 200 && JSON.stringify(r.json).includes(codigoNuevo), corto(r))
  r = await pedir('GET', `/api/videojuegos/${juegoPush?.id}`, { token: admin })
  comprobar('la variable nueva se agrega al esquema', r.estado === 200 && JSON.stringify(r.json).includes(variableNueva), corto(r))
  r = await pedir('GET', '/api/partidas', { token: tutor })
  comprobar('el tutor consulta partidas', r.estado === 200 && lista(r.json).length >= 1, corto(r))

  console.log('\n5. Lectura de la API del videojuego (prototipo → videojuego)')
  comprobar('hay una fuente de API configurada', !!idJuegoApi, JSON.stringify(fuentes).slice(0, 200))
  if (idJuegoApi) {
    r = await pedir('POST', `/api/videojuegos/${idJuegoApi}/fuente-api/sincronizar`, { token: admin })
    comprobar('sincronización manual', r.estado >= 200 && r.estado < 300, corto(r))
    console.log(`        ${r.texto.slice(0, 260)}`)
    r = await pedir('GET', `/api/videojuegos/${idJuegoApi}/fuente-api/sincronizaciones`, { token: admin })
    comprobar('historial de sincronizaciones', r.estado === 200 && lista(r.json).length >= 1, corto(r))
    r = await pedir('GET', `/api/partidas?videojuegoId=${idJuegoApi}`, { token: admin })
    comprobar('las partidas leídas quedan guardadas', r.estado === 200 && lista(r.json).length >= 1, corto(r))
    r = await pedir('POST', `/api/videojuegos/${idJuegoApi}/fuente-api/sincronizar`, { token: tutor })
    comprobar('el tutor no puede sincronizar → 403', r.estado === 403, corto(r))
  }

  console.log('\n6. Informes configurables')
  const config = {
    fuente: 'EVENTOS',
    tipoEvento: 'respuesta',
    indicadores: [
      { agregacion: 'CONTEO', etiqueta: 'Respuestas' },
      { campo: 'datos.correcta', agregacion: 'PORCENTAJE_VERDADERO', etiqueta: '% aciertos' },
      { campo: 'datos.tiempoRespuesta', agregacion: 'PROMEDIO', etiqueta: 'Tiempo promedio (s)' },
    ],
    agrupacion: { tipo: 'CAMPO', campo: 'datos.tema' },
    filtros: { ultimosDias: 60 },
    visualizacion: 'BARRAS',
  }
  r = await pedir('POST', '/api/informes/vista-previa', { token: tutor, cuerpo: { videojuegoId: juegoPush?.id, configuracion: config } })
  comprobar('vista previa por tema (eventos)', r.estado === 200 && r.json?.filas?.length >= 1, corto(r))
  if (r.json?.filas) console.log(`        ${JSON.stringify(r.json.filas.slice(0, 2))}`)
  for (const tipo of ['NINGUNA', 'ESTUDIANTE', 'GRUPO', 'INTENTO', 'DIA', 'SEMANA', 'MES', 'ESTADO']) {
    const c = {
      fuente: 'PARTIDAS',
      indicadores: [
        { agregacion: 'CONTEO', etiqueta: 'Partidas' },
        { campo: 'metricas.puntaje', agregacion: 'PROMEDIO', etiqueta: 'Puntaje promedio' },
        { campo: 'duracionSegundos', agregacion: 'MAXIMO', etiqueta: 'Duración máxima' },
        { campo: 'metricas.aprobado', agregacion: 'PORCENTAJE_VERDADERO', etiqueta: '% aprobados' },
      ],
      agrupacion: { tipo },
      filtros: { condiciones: [{ campo: 'metricas.puntaje', operador: 'MAYOR_IGUAL', valor: '0' }] },
      visualizacion: 'TABLA',
    }
    r = await pedir('POST', '/api/informes/vista-previa', { token: tutor, cuerpo: { videojuegoId: juegoPush?.id, configuracion: c } })
    comprobar(`informe de partidas agrupado por ${tipo}`, r.estado === 200 && r.json?.filas?.length >= 1, corto(r))
  }
  r = await pedir('POST', '/api/informes/vista-previa', {
    token: tutor,
    cuerpo: { videojuegoId: juegoPush?.id, configuracion: { ...config, agrupacion: { tipo: 'CAMPO', campo: "datos.tema'; DROP TABLE partida;--" } } },
  })
  comprobar('campo malicioso rechazado → 400', r.estado === 400, corto(r))
  r = await pedir('POST', '/api/informes/plantillas', { token: tutor, cuerpo: { titulo: 'Prueba de humo', videojuegoId: juegoPush?.id, configuracion: config } })
  comprobar('guardar modelo de informe', r.estado === 201 && !!r.json?.id, corto(r))
  const idPlantilla = r.json?.id
  if (idPlantilla) {
    r = await pedir('POST', `/api/informes/plantillas/${idPlantilla}/generar`, { token: tutor, cuerpo: { ultimosDias: 30 } })
    comprobar('generar informe desde el modelo', r.estado === 200 && Array.isArray(r.json?.filas), corto(r))
    r = await pedir('POST', `/api/informes/plantillas/${idPlantilla}/generar`, { token: tutor })
    comprobar('generar informe sin cuerpo', r.estado === 200, corto(r))
    r = await pedir('DELETE', `/api/informes/plantillas/${idPlantilla}`, { token: tutor })
    comprobar('eliminar modelo de informe', r.estado === 204, corto(r))
  }

  console.log(`\nResultado: ${ok} correctas, ${fallos.length} con fallas`)
  if (fallos.length) {
    fallos.forEach((f) => console.log(`  - ${f}`))
    process.exit(1)
  }
}

main().catch((e) => {
  console.error('Error inesperado:', e)
  process.exit(2)
})
