#!/usr/bin/env node
/**
 * API de ejemplo de un videojuego serio ("Aventura de fracciones"), para probar la lectura de APIs del prototipo.
 * Sin dependencias: node simulador/api-juego.mjs [--puerto 4000]
 *
 * Expone las mismas partidas en dos formatos:
 *
 *  1. Formato propio del juego (distinto al del prototipo; se lee con un MAPEO):
 *       GET /api/v2/sessions?since=<ISO>&page=<n>      cabecera X-Game-Token: token-demo-juego
 *       { "data": { "sessions": [ { "session_id", "player": {student_code, name}, "start_time" (Unix s),
 *                                   "end_time" ("yyyy-MM-dd HH:mm:ss", hora de Colombia), "status" (done|quit),
 *                                   "stats": {...}, "log": [ {action, at, details: {...}} ] } ],
 *                   "page", "total_pages" } }
 *
 *  2. Contrato mínimo recomendado (se lee SIN mapeo):
 *       GET /api/partidas?desde=<ISO>&pagina=<n>          cabecera Authorization: Bearer token-demo-estandar
 *       { "partidas": [ { partidaId, codigoEstudiantil, nombreEstudiante, iniciadaEl, finalizadaEl,
 *                         duracionSegundos, estado, metricasResumen, eventos: [{tipoEvento, ocurridoEl, datosEvento}] } ],
 *         "siguiente": "<url de la página siguiente>" | null }
 *
 *  3. Nombres irreconocibles (para probar la detección automática cuando no puede adivinar; sin autenticación):
 *       GET /api/raro?t_min=<ISO>&pg=<n>
 *       { "ok": true, "res": { "lst": [ { "k", "u" (código), "nm" (nombre), "t0" y "t1" (Unix s),
 *                                         "st" (1 = terminada, 2 = abandonada), "pts", "ok_n", "tot_n",
 *                                         "ev": [ {c, t, x: {...}} ] } ], "pg", "pgs" } }
 *     La detección reconoce la lista y poco más: el resto se elige de la lista de campos encontrados.
 *
 * Las partidas son determinísticas: una cada 4 horas durante los últimos 20 días, y siguen apareciendo partidas
 * nuevas con el paso del tiempo (útil para ver la lectura incremental).
 */
import http from 'node:http';
import { createHash } from 'node:crypto';

const args = Object.fromEntries(process.argv.slice(2).reduce((acc, v, i, arr) =>
  v.startsWith('--') ? [...acc, [v.slice(2), arr[i + 1]]] : acc, []));
const PUERTO = Number(args.puerto ?? process.env.PUERTO ?? 4000);
const TOKEN_PROPIO = 'token-demo-juego';
const TOKEN_ESTANDAR = 'token-demo-estandar';
const POR_PAGINA = 25;
const INTERVALO_MS = 4 * 3600 * 1000;
const INICIO = Math.floor((Date.now() - 20 * 24 * 3600 * 1000) / INTERVALO_MS) * INTERVALO_MS;

// 2200005-2200006 no están en el grupo de este juego y 2200099-2200100 no existen: llegan "sin asignar".
const JUGADORES = [
  ['2200001', 'Ana María Rojas'], ['2200002', 'Carlos Andrés Pérez'], ['2200003', 'Laura Sofía Gómez'],
  ['2200004', 'Juan David Martínez'], ['2200005', 'Valentina Torres'], ['2200006', 'Santiago Herrera'],
  ['2200099', 'Mateo Rincón'], ['2200100', 'Isabella Cárdenas'],
];
const MUNDOS = ['Bosque', 'Desierto', 'Montaña'];
const TEMAS = ['equivalentes', 'suma', 'resta', 'comparacion'];

/** Generador pseudoaleatorio con semilla: la misma partida siempre produce los mismos datos. */
function aleatorio(semilla) {
  let s = semilla >>> 0;
  return () => ((s = (s * 1664525 + 1013904223) >>> 0) / 2 ** 32);
}

function partida(n) {
  const r = aleatorio(n * 7919 + 17);
  const [codigo, nombre] = JUGADORES[n % JUGADORES.length];
  const intento = Math.floor(n / JUGADORES.length);
  const inicio = INICIO + n * INTERVALO_MS + Math.floor(r() * 3600) * 1000;
  const habilidad = Math.min(0.95, 0.45 + intento * 0.03 + r() * 0.2);
  const abandono = r() < 0.12;
  const preguntas = abandono ? 2 + Math.floor(r() * 4) : 8 + Math.floor(r() * 5);
  let t = inicio, correctas = 0, pistas = 0;
  const log = [{ action: 'enter_world', at: new Date(t).toISOString(), details: { world: MUNDOS[n % 3] } }];
  for (let i = 0; i < preguntas; i++) {
    const ok = r() < habilidad;
    const segundos = Math.round((4 + r() * 20) * 10) / 10;
    if (r() < 0.2) pistas++;
    correctas += ok ? 1 : 0;
    t += segundos * 1000 + 2000;
    log.push({ action: 'answer', at: new Date(t).toISOString(),
      details: { fraction: `${1 + Math.floor(r() * 5)}/${6 + Math.floor(r() * 4)}`, topic: TEMAS[i % 4], ok, seconds: segundos } });
  }
  const fin = t + 5000;
  return {
    n, codigo, nombre, inicio, fin, abandono, log,
    stats: {
      score: correctas * 100 - pistas * 20,
      'fracciones correctas': correctas,
      'preguntas respondidas': preguntas,
      hints_used: pistas,
      stars: abandono ? 0 : correctas >= preguntas * 0.8 ? 3 : correctas >= preguntas * 0.6 ? 2 : 1,
      world: { name: MUNDOS[n % 3], difficulty: 1 + (intento % 3) },
    },
  };
}

/** Partidas ya terminadas (n tal que su fin ya pasó), filtradas por fecha. */
function partidasDesde(desde) {
  const lista = [];
  const ahora = Date.now();
  for (let n = 0; ; n++) {
    const p = partida(n);
    if (p.inicio > ahora) break;
    if (p.fin > ahora) continue;
    if (desde && p.fin <= desde) continue;
    lista.push(p);
  }
  return lista;
}

const fechaColombia = (ms) => new Date(ms - 5 * 3600 * 1000).toISOString().slice(0, 19).replace('T', ' ');

function formatoPropio(p) {
  return {
    session_id: `FRAC-${String(p.n).padStart(5, '0')}`,
    player: { student_code: Number(p.codigo), name: p.nombre },
    start_time: Math.floor(p.inicio / 1000),
    end_time: fechaColombia(p.fin),
    status: p.abandono ? 'quit' : 'done',
    stats: p.stats,
    log: p.log,
  };
}

/** Mismas partidas con nombres de campo que no dicen nada: obligan a elegir cada dato a mano. */
function formatoRaro(p) {
  return {
    k: `R-${String(p.n).padStart(5, '0')}`,
    u: p.codigo,
    nm: p.nombre,
    t0: Math.floor(p.inicio / 1000),
    t1: Math.floor(p.fin / 1000),
    st: p.abandono ? 2 : 1,
    pts: p.stats.score,
    ok_n: p.stats['fracciones correctas'],
    tot_n: p.stats['preguntas respondidas'],
    ev: p.log.map((e) => ({ c: e.action, t: Math.floor(Date.parse(e.at) / 1000), x: e.details })),
  };
}

/** UUID estable por partida (el mismo en cada consulta y tras reiniciar la API). */
function uuid(n) {
  const h = createHash('md5').update(`aventura-fracciones-${n}`).digest('hex');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-3${h.slice(13, 16)}-a${h.slice(17, 20)}-${h.slice(20, 32)}`;
}

function formatoEstandar(p) {
  return {
    partidaId: uuid(p.n),
    codigoEstudiantil: p.codigo,
    nombreEstudiante: p.nombre,
    iniciadaEl: new Date(p.inicio).toISOString(),
    finalizadaEl: new Date(p.fin).toISOString(),
    duracionSegundos: Math.round((p.fin - p.inicio) / 1000),
    estado: p.abandono ? 'ABANDONADA' : 'COMPLETADA',
    metricasResumen: { puntaje: p.stats.score, correctas: p.stats['fracciones correctas'], estrellas: p.stats.stars },
    eventos: p.log.map((e) => ({ tipoEvento: e.action, ocurridoEl: e.at, datosEvento: e.details })),
  };
}

function responder(res, estado, cuerpo) {
  res.writeHead(estado, { 'Content-Type': 'application/json; charset=utf-8' });
  res.end(JSON.stringify(cuerpo));
}

function fecha(valor) {
  if (!valor) return null;
  const t = Date.parse(valor);
  return Number.isNaN(t) ? undefined : t;
}

const servidor = http.createServer((req, res) => {
  const url = new URL(req.url, `http://${req.headers.host}`);
  console.log(new Date().toISOString(), req.method, url.pathname + url.search);

  if (url.pathname === '/salud') return responder(res, 200, { estado: 'ok' });

  if (url.pathname === '/api/v2/sessions') {
    if (req.headers['x-game-token'] !== TOKEN_PROPIO) return responder(res, 401, { error: 'invalid token' });
    const desde = fecha(url.searchParams.get('since'));
    if (desde === undefined) return responder(res, 400, { error: 'invalid since' });
    const pagina = Math.max(1, Number(url.searchParams.get('page') ?? 1));
    const todas = partidasDesde(desde);
    const sesiones = todas.slice((pagina - 1) * POR_PAGINA, pagina * POR_PAGINA).map(formatoPropio);
    return responder(res, 200, {
      data: { sessions: sesiones, page: pagina, total_pages: Math.ceil(todas.length / POR_PAGINA) },
    });
  }

  if (url.pathname === '/api/partidas') {
    if (req.headers.authorization !== `Bearer ${TOKEN_ESTANDAR}`) return responder(res, 401, { error: 'No autorizado' });
    const desde = fecha(url.searchParams.get('desde'));
    if (desde === undefined) return responder(res, 400, { error: 'desde inválido' });
    const pagina = Math.max(1, Number(url.searchParams.get('pagina') ?? 1));
    const todas = partidasDesde(desde);
    const hay = pagina * POR_PAGINA < todas.length;
    const siguiente = new URL(url);
    siguiente.searchParams.set('pagina', String(pagina + 1));
    return responder(res, 200, {
      partidas: todas.slice((pagina - 1) * POR_PAGINA, pagina * POR_PAGINA).map(formatoEstandar),
      siguiente: hay ? siguiente.pathname + siguiente.search : null,
    });
  }

  if (url.pathname === '/api/raro') {
    const desde = fecha(url.searchParams.get('t_min'));
    if (desde === undefined) return responder(res, 400, { error: 'bad t_min' });
    const pagina = Math.max(1, Number(url.searchParams.get('pg') ?? 1));
    const todas = partidasDesde(desde);
    return responder(res, 200, {
      ok: true,
      res: { lst: todas.slice((pagina - 1) * POR_PAGINA, pagina * POR_PAGINA).map(formatoRaro),
        pg: pagina, pgs: Math.ceil(todas.length / POR_PAGINA) },
    });
  }

  responder(res, 404, { error: 'Ruta no encontrada' });
});

servidor.listen(PUERTO, () => {
  console.log(`API de ejemplo del videojuego en http://localhost:${PUERTO}`);
  console.log(`  Formato propio:   GET /api/v2/sessions   (X-Game-Token: ${TOKEN_PROPIO})`);
  console.log(`  Contrato mínimo:  GET /api/partidas      (Authorization: Bearer ${TOKEN_ESTANDAR})`);
  console.log('  Nombres raros:    GET /api/raro          (sin autenticación)');
});
