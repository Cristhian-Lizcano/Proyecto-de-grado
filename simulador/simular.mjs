#!/usr/bin/env node
// Simulador de un videojuego serio: genera partidas con telemetría y las envía a la API de recepción.
// Sirve como "adaptador autorizado" de ejemplo y para pruebas de integración y carga.
//
// Uso:
//   node simulador/simular.mjs [--url http://localhost:8080] [--api-key KEY] [--partidas 40]
//                              [--codigos 2200001,2200002] [--dias 21]
//
// Requiere Node.js 18+ (usa fetch y crypto.randomUUID nativos). No tiene dependencias.

import { readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const args = Object.fromEntries(
  process.argv.slice(2).reduce((acc, a, i, arr) => {
    if (a.startsWith('--')) acc.push([a.slice(2), arr[i + 1]?.startsWith('--') ? 'true' : arr[i + 1]])
    return acc
  }, []),
)

// La API key de demostración se toma del .env de la raíz (DEMO_API_KEY) si no se indica otra.
function claveDelEnv() {
  try {
    const ruta = join(dirname(fileURLToPath(import.meta.url)), '..', '.env')
    return readFileSync(ruta, 'utf8').match(/^DEMO_API_KEY=(.+)$/m)?.[1]?.trim()
  } catch {
    return undefined
  }
}

const URL_BASE = args.url ?? process.env.API_URL ?? 'http://localhost:8080'
const API_KEY = args['api-key'] ?? process.env.API_KEY ?? process.env.DEMO_API_KEY ?? claveDelEnv()
if (!API_KEY) {
  console.error('Falta la API key del videojuego: use --api-key KEY, la variable API_KEY, o genere el entorno de '
    + 'demostración con «node preparar-entorno.mjs --demo».')
  process.exit(2)
}
const PARTIDAS = Number(args.partidas ?? 40)
const DIAS = Number(args.dias ?? 21)
const CODIGOS = (args.codigos ?? '2200001,2200002,2200003,2200004,2200005,2200006').split(',')

const TEMAS = ['celula', 'tejidos', 'sistema_nervioso', 'sistema_oseo', 'circulacion']
const PREGUNTAS_POR_NIVEL = 5
const NIVELES = 3

const azar = (min, max) => min + Math.random() * (max - min)
const redondear = (n, d = 1) => Math.round(n * 10 ** d) / 10 ** d

// Cada estudiante tiene una habilidad base y mejora con los intentos (efecto de aprendizaje).
const habilidad = Object.fromEntries(CODIGOS.map((c) => [c, azar(0.45, 0.8)]))
const intentos = Object.fromEntries(CODIGOS.map((c) => [c, 0]))

function generarPartida(codigo) {
  intentos[codigo] += 1
  const prob = Math.min(0.95, habilidad[codigo] + 0.04 * (intentos[codigo] - 1))
  let t = Date.now() - azar(0, DIAS) * 86_400_000
  const iniciadaEl = new Date(t)
  const eventos = []
  let aciertos = 0
  let errores = 0
  let puntaje = 0
  let nivelMaximo = 0
  const abandona = Math.random() < 0.12

  for (let nivel = 1; nivel <= NIVELES; nivel++) {
    nivelMaximo = nivel
    eventos.push({ tipoEvento: 'inicio_nivel', ocurridoEl: new Date(t).toISOString(), datosEvento: { nivel } })
    let puntajeNivel = 0
    for (let p = 1; p <= PREGUNTAS_POR_NIVEL; p++) {
      const tiempoRespuesta = redondear(azar(2, 15 - nivel * 2 * prob))
      t += tiempoRespuesta * 1000
      const correcta = Math.random() < prob - (nivel - 1) * 0.08
      correcta ? aciertos++ : errores++
      if (correcta) puntajeNivel += 100 * nivel
      eventos.push({
        tipoEvento: 'respuesta',
        ocurridoEl: new Date(t).toISOString(),
        datosEvento: {
          nivel, pregunta: `N${nivel}-P${p}`, tema: TEMAS[(nivel + p) % TEMAS.length], correcta, tiempoRespuesta,
        },
      })
    }
    puntaje += puntajeNivel
    t += 2000
    eventos.push({ tipoEvento: 'fin_nivel', ocurridoEl: new Date(t).toISOString(), datosEvento: { nivel, puntaje: puntajeNivel } })
    if (abandona && nivel === 2) break
  }

  const finalizadaEl = new Date(t)
  return {
    partidaId: crypto.randomUUID(),
    codigoEstudiantil: codigo,
    iniciadaEl: iniciadaEl.toISOString(),
    finalizadaEl: finalizadaEl.toISOString(),
    estado: abandona ? 'ABANDONADA' : 'COMPLETADA',
    metricasResumen: { puntaje, nivelMaximo, aciertos, errores, aprobado: !abandona && puntaje >= 1800 },
    eventos,
  }
}

async function enviar(partida) {
  const res = await fetch(`${URL_BASE}/api/v1/telemetria/partidas`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-API-Key': API_KEY },
    body: JSON.stringify(partida),
  })
  const cuerpo = await res.json().catch(() => ({}))
  return { estado: res.status, cuerpo }
}

const ping = await fetch(`${URL_BASE}/api/v1/telemetria/ping`, { headers: { 'X-API-Key': API_KEY } })
if (!ping.ok) {
  console.error(`No se pudo verificar la API key (${ping.status}). ¿Backend activo en ${URL_BASE}?`)
  process.exit(1)
}
const info = await ping.json()
console.log(`Conectado como «${info.nombre}». Enviando ${PARTIDAS} partidas…`)

let ok = 0
for (let i = 0; i < PARTIDAS; i++) {
  const codigo = CODIGOS[i % CODIGOS.length]
  const { estado, cuerpo } = await enviar(generarPartida(codigo))
  if (estado === 201) {
    ok++
    if (cuerpo.advertencias?.length) console.warn('  advertencias:', cuerpo.advertencias.join('; '))
  } else {
    console.error(`  partida de ${codigo}: HTTP ${estado} — ${cuerpo.detail ?? JSON.stringify(cuerpo)}`)
  }
}
console.log(`Listo: ${ok}/${PARTIDAS} partidas registradas.`)
