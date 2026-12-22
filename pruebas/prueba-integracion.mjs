#!/usr/bin/env node
// Prueba de integración: recorre el ciclo completo de incorporar un videojuego nuevo, como lo haría
// la Escuela con un juego real. Crea sus propios datos (tutor, videojuego, grupo, estudiantes y partidas)
// con nombres únicos, así que puede repetirse sin interferir con ejecuciones anteriores.
//
//   administrador crea tutor → registra videojuego → crea grupo → importa estudiantes
//   → el juego envía partidas → el tutor consulta e informa → asigna al estudiante pendiente
//   → se regenera la API key → se configura y lee la API del juego → se retiran permisos
//
// Uso: node pruebas/prueba-integracion.mjs [--url http://localhost:8080] [--url-juego http://juego-demo:4000]
// Requiere Node.js 18+ y el prototipo en ejecución con los datos de demostración
// (node preparar-entorno.mjs --demo). Las credenciales se leen del archivo .env.

import { cargarEntorno, requerida } from './entorno.mjs'

cargarEntorno()

const arg = (n, d) => {
  const i = process.argv.indexOf(`--${n}`)
  return i > 0 ? process.argv[i + 1] : d
}
const API = arg('url', 'http://localhost:8080')
// URL del juego de ejemplo tal como la ve el backend (dentro de la red de Docker).
const URL_JUEGO = arg('url-juego', 'http://juego-demo:4000')
const ADMIN = { correo: process.env.ADMIN_CORREO ?? 'admin@uis.edu.co', contrasena: requerida('ADMIN_CONTRASENA') }
const TUTOR_DEMO = { correo: process.env.TUTOR_CORREO ?? 'tutor@uis.edu.co', contrasena: requerida('TUTOR_CONTRASENA', 'DEMO_TUTOR_CONTRASENA') }

const sello = Date.now().toString(36)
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

async function pedir(metodo, ruta, { token, apiKey, cuerpo } = {}) {
  const cabeceras = {}
  if (cuerpo !== undefined) cabeceras['Content-Type'] = 'application/json'
  if (token) cabeceras.Authorization = `Bearer ${token}`
  if (apiKey) cabeceras['X-API-Key'] = apiKey
  const r = await fetch(API + ruta, { method: metodo, headers: cabeceras, body: cuerpo === undefined ? undefined : JSON.stringify(cuerpo) })
  const texto = await r.text()
  let json = null
  try { json = texto ? JSON.parse(texto) : null } catch { /* no es JSON */ }
  return { estado: r.status, json, texto }
}
const corto = (r) => `${r.estado} ${r.texto.slice(0, 300)}`
const exito = (r) => r.estado >= 200 && r.estado < 300
const rechazo = (r) => r.estado >= 400 && r.estado < 500
const lista = (j) => (Array.isArray(j) ? j : j?.content ?? [])
const total = (j) => j?.page?.totalElements ?? lista(j).length

async function entrar(credenciales) {
  const r = await pedir('POST', '/api/auth/login', { cuerpo: credenciales })
  return { r, token: r.json?.token, usuario: r.json?.usuario }
}

function partida(codigo, { puntaje, estado = 'COMPLETADA', minutosAtras = 30, nombre } = {}) {
  const inicio = Date.now() - minutosAtras * 60_000
  return {
    partidaId: crypto.randomUUID(),
    codigoEstudiantil: codigo,
    nombreEstudiante: nombre,
    iniciadaEl: new Date(inicio).toISOString(),
    finalizadaEl: new Date(inicio + 240_000).toISOString(),
    estado,
    metricasResumen: { cosechas: puntaje, agua_usada: 12.5, certificado: puntaje >= 50, cultivo: 'tomate' },
    eventos: [
      { tipoEvento: 'decision', ocurridoEl: new Date(inicio + 60_000).toISOString(), datosEvento: { etapa: 'siembra', acertada: true, costo: 120 } },
      { tipoEvento: 'decision', ocurridoEl: new Date(inicio + 120_000).toISOString(), datosEvento: { etapa: 'riego', acertada: puntaje >= 50, costo: 80 } },
      { tipoEvento: 'fin_ciclo', ocurridoEl: new Date(inicio + 230_000).toISOString(), datosEvento: { ganancia: puntaje * 10 } },
    ],
  }
}

async function main() {
  console.log('\n1. El administrador crea un tutor')
  const { r: rAdmin, token: admin, usuario: usuarioAdmin } = await entrar(ADMIN)
  comprobar('inicio de sesión del administrador', exito(rAdmin) && !!admin, corto(rAdmin))
  const { token: tutorDemo } = await entrar(TUTOR_DEMO)

  const tutorNuevo = { correo: `tutor.${sello}@uis.edu.co`, contrasena: `Prueba-${crypto.randomUUID().slice(0, 12)}` }
  const datosTutor = { nombreCompleto: `Tutor de prueba ${sello}`, correoElectronico: tutorNuevo.correo, contrasena: tutorNuevo.contrasena, rol: 'TUTOR' }
  let r = await pedir('POST', '/api/usuarios', { token: admin, cuerpo: { ...datosTutor, contrasena: 'corta' } })
  comprobar('contraseña de menos de 8 caracteres → 400', r.estado === 400, corto(r))
  r = await pedir('POST', '/api/usuarios', { token: admin, cuerpo: { ...datosTutor, correoElectronico: 'no-es-un-correo' } })
  comprobar('correo inválido → 400', r.estado === 400, corto(r))
  r = await pedir('POST', '/api/usuarios', { token: admin, cuerpo: datosTutor })
  comprobar('crear tutor', exito(r) && r.json?.rol === 'TUTOR', corto(r))
  const idTutor = r.json?.id
  comprobar('la respuesta no incluye la contraseña', !r.texto.toLowerCase().includes('contrasena') && !r.texto.includes(tutorNuevo.contrasena))
  r = await pedir('POST', '/api/usuarios', { token: admin, cuerpo: datosTutor })
  comprobar('correo repetido → 409', r.estado === 409, corto(r))
  let { r: rTutor, token: tutor } = await entrar(tutorNuevo)
  comprobar('el tutor nuevo inicia sesión', exito(rTutor) && !!tutor, corto(rTutor))
  r = await pedir('GET', '/api/auth/yo', { token: tutor })
  comprobar('«yo» devuelve al tutor autenticado', r.json?.correoElectronico === tutorNuevo.correo, corto(r))

  console.log('\n2. El administrador registra el videojuego')
  const datosJuego = {
    nombre: `Gestión agrícola de prueba ${sello}`,
    descripcion: 'Videojuego creado por la prueba de integración',
    areaConocimiento: 'Agroindustria',
    esquemaVariables: { metricas: [{ clave: 'cosechas', tipo: 'NUMERO', descripcion: 'Cosechas logradas' }], eventos: [] },
  }
  r = await pedir('POST', '/api/videojuegos', { token: tutor, cuerpo: datosJuego })
  comprobar('un tutor no puede registrar videojuegos → 403', r.estado === 403, corto(r))
  r = await pedir('POST', '/api/videojuegos', {
    token: admin,
    cuerpo: { ...datosJuego, esquemaVariables: { metricas: [{ clave: 'con espacio', tipo: 'NUMERO' }], eventos: [] } },
  })
  comprobar('clave de variable inválida → 400', r.estado === 400, corto(r))
  r = await pedir('POST', '/api/videojuegos', {
    token: admin,
    cuerpo: { ...datosJuego, esquemaVariables: { metricas: [{ clave: 'a', tipo: 'NUMERO' }, { clave: 'a', tipo: 'TEXTO' }], eventos: [] } },
  })
  comprobar('métrica duplicada en el esquema → 400', r.estado === 400, corto(r))
  r = await pedir('POST', '/api/videojuegos', { token: admin, cuerpo: datosJuego })
  comprobar('registrar videojuego devuelve su API key', r.estado === 201 && r.json?.apiKey?.startsWith('vjs_'), corto(r))
  const idJuego = r.json?.videojuego?.id
  let apiKey = r.json?.apiKey
  r = await pedir('GET', `/api/videojuegos/${idJuego}`, { token: admin })
  comprobar('la API key no vuelve a mostrarse', exito(r) && !r.texto.includes(apiKey), corto(r))
  r = await pedir('GET', '/api/v1/telemetria/ping', { apiKey })
  comprobar('el juego se identifica con su API key', exito(r) && r.json?.videojuegoId === idJuego, corto(r))

  console.log('\n3. Grupo y estudiantes')
  const datosGrupo = { nombre: `Grupo de prueba ${sello}`, periodoAcademico: '2026-2', tutorId: idTutor, videojuegoId: idJuego }
  r = await pedir('POST', '/api/grupos', { token: tutor, cuerpo: datosGrupo })
  comprobar('un tutor no puede crear grupos → 403', r.estado === 403, corto(r))
  r = await pedir('POST', '/api/grupos', { token: admin, cuerpo: { ...datosGrupo, tutorId: usuarioAdmin?.id } })
  comprobar('el tutor del grupo debe tener rol TUTOR → 400', r.estado === 400, corto(r))
  r = await pedir('POST', '/api/grupos', { token: admin, cuerpo: datosGrupo })
  comprobar('crear grupo', r.estado === 201 && !!r.json?.id, corto(r))
  const idGrupo = r.json?.id
  const c = (n) => `T${sello}${n}`.slice(0, 30)
  const inscritos = [
    { codigoEstudiantil: c(1), nombreCompleto: 'Estudiante Uno' },
    { codigoEstudiantil: c(2), nombreCompleto: 'Estudiante Dos' },
    { codigoEstudiantil: c(3), nombreCompleto: 'Estudiante Tres' },
  ]
  r = await pedir('POST', `/api/grupos/${idGrupo}/estudiantes/importar`, { token: tutor, cuerpo: { estudiantes: inscritos } })
  comprobar('importar 3 estudiantes', exito(r) && r.json?.creados === 3 && r.json?.omitidos === 0, corto(r))
  r = await pedir('POST', `/api/grupos/${idGrupo}/estudiantes/importar`, {
    token: tutor,
    cuerpo: { estudiantes: [...inscritos.slice(0, 2), { codigoEstudiantil: c(4), nombreCompleto: 'Estudiante Cuatro' }] },
  })
  comprobar('reimportar omite los que ya estaban', exito(r) && r.json?.creados === 1 && r.json?.omitidos === 2, corto(r))
  r = await pedir('POST', `/api/grupos/${idGrupo}/estudiantes`, { token: tutor, cuerpo: inscritos[0] })
  comprobar('inscribir un código repetido → 409', r.estado === 409, corto(r))
  r = await pedir('GET', `/api/grupos/${idGrupo}/estudiantes`, { token: tutor })
  comprobar('el grupo queda con 4 estudiantes', exito(r) && lista(r.json).length === 4, corto(r))
  const idCuatro = lista(r.json).find((e) => e.codigoEstudiantil === c(4))?.id
  r = await pedir('DELETE', `/api/grupos/${idGrupo}/estudiantes/${idCuatro}`, { token: tutor })
  comprobar('retirar un estudiante sin partidas', r.estado === 204, corto(r))

  console.log('\n4. Aislamiento entre tutores')
  r = await pedir('GET', '/api/grupos', { token: tutor })
  comprobar('el tutor nuevo solo ve su grupo', exito(r) && lista(r.json).length === 1 && lista(r.json)[0].id === idGrupo, corto(r))
  r = await pedir('GET', `/api/grupos/${idGrupo}/estudiantes`, { token: tutorDemo })
  comprobar('otro tutor no ve los estudiantes del grupo → 403', r.estado === 403, corto(r))
  r = await pedir('GET', `/api/videojuegos/${idJuego}`, { token: tutorDemo })
  comprobar('otro tutor no ve el videojuego → 403', r.estado === 403, corto(r))
  r = await pedir('GET', '/api/videojuegos', { token: tutor })
  comprobar('el tutor nuevo solo ve su videojuego', exito(r) && lista(r.json).length === 1 && lista(r.json)[0].id === idJuego, corto(r))

  console.log('\n5. El videojuego envía partidas')
  const pendiente = c(9)
  const envios = [
    partida(c(1), { puntaje: 80, minutosAtras: 120 }),
    partida(c(1), { puntaje: 90, minutosAtras: 60 }),
    partida(c(2), { puntaje: 40, minutosAtras: 50 }),
    partida(c(2), { puntaje: 20, estado: 'ABANDONADA', minutosAtras: 40 }),
    partida(pendiente, { puntaje: 70, minutosAtras: 20, nombre: 'Estudiante Pendiente' }),
  ]
  const respuestas = []
  for (const p of envios) respuestas.push(await pedir('POST', '/api/v1/telemetria/partidas', { apiKey, cuerpo: p }))
  comprobar('las 5 partidas se registran', respuestas.every(exito), respuestas.map((x) => x.estado).join(','))
  comprobar('cada partida registra sus 3 eventos', respuestas.every((x) => x.json?.eventosRegistrados === 3), corto(respuestas[0]))
  comprobar('las de inscritos no quedan «sin asignar»', respuestas.slice(0, 4).every((x) => x.json?.estudianteSinAsignar === false))
  comprobar('la del no inscrito queda «sin asignar»', respuestas[4].json?.estudianteSinAsignar === true, corto(respuestas[4]))
  r = await pedir('POST', '/api/v1/telemetria/partidas', { apiKey, cuerpo: envios[0] })
  comprobar('reenviar una partida la reconoce como ya registrada', exito(r) && r.json?.yaRegistrada === true, corto(r))
  r = await pedir('POST', '/api/v1/telemetria/partidas', {
    apiKey,
    cuerpo: { ...partida(c(1), { puntaje: 1 }), eventos: [{ tipoEvento: 'decision', datosEvento: {} }] },
  })
  comprobar('evento sin fecha → 400', r.estado === 400, corto(r))
  r = await pedir('GET', `/api/videojuegos/${idJuego}`, { token: admin })
  const esquema = r.json?.esquemaVariables
  const claves = (esquema?.metricas ?? []).map((m) => m.clave)
  comprobar('las métricas nuevas se agregan al esquema', ['cosechas', 'agua_usada', 'certificado', 'cultivo'].every((k) => claves.includes(k)), claves.join(','))
  comprobar('la descripción declarada se conserva', esquema?.metricas?.find((m) => m.clave === 'cosechas')?.descripcion === 'Cosechas logradas')
  comprobar('se detecta el tipo de cada métrica',
    esquema?.metricas?.find((m) => m.clave === 'certificado')?.tipo === 'BOOLEANO' && esquema?.metricas?.find((m) => m.clave === 'cultivo')?.tipo === 'TEXTO')
  comprobar('se descubren los tipos de evento', ['decision', 'fin_ciclo'].every((t) => esquema?.eventos?.some((e) => e.tipo === t)),
    JSON.stringify(esquema?.eventos).slice(0, 200))

  console.log('\n6. El tutor consulta las partidas')
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}`, { token: admin })
  comprobar('el administrador ve las 5 partidas', exito(r) && total(r.json) === 5, corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}`, { token: tutor })
  comprobar('el tutor ve las 5 partidas: las de sus inscritos y la pendiente de su videojuego', exito(r) && total(r.json) === 5, corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}&grupoId=${idGrupo}`, { token: tutor })
  comprobar('filtro por grupo (4 partidas de inscritos)', exito(r) && total(r.json) === 4, corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}&sinAsignar=true`, { token: tutor })
  comprobar('el tutor ve la partida del estudiante sin asignar', exito(r) && total(r.json) === 1 && lista(r.json)[0].codigoEstudiantil === pendiente, corto(r))
  r = await pedir('GET', `/api/partidas/${envios[4].partidaId}`, { token: tutor })
  comprobar('el tutor abre el detalle de la partida sin asignar', exito(r) && r.json?.eventos?.length === 3, corto(r))
  r = await pedir('GET', `/api/partidas/${envios[4].partidaId}`, { token: tutorDemo })
  comprobar('otro tutor no puede abrir la partida sin asignar → 403', r.estado === 403, corto(r))
  r = await pedir('GET', '/api/partidas?sinAsignar=true&tamano=200', { token: tutorDemo })
  comprobar('otro tutor no ve partidas sin asignar de este videojuego', exito(r) && !lista(r.json).some((x) => x.videojuegoId === idJuego), corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}&codigoEstudiantil=${c(1)}`, { token: tutor })
  comprobar('filtro por código estudiantil', exito(r) && total(r.json) === 2, corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}&estado=ABANDONADA`, { token: tutor })
  comprobar('filtro por estado', exito(r) && total(r.json) === 1, corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}&sinAsignar=true`, { token: admin })
  comprobar('filtro de partidas sin asignar', exito(r) && total(r.json) === 1, corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}&tamano=2`, { token: admin })
  comprobar('paginación', exito(r) && lista(r.json).length === 2 && total(r.json) === 5, corto(r))
  r = await pedir('GET', `/api/partidas/${envios[0].partidaId}`, { token: tutor })
  comprobar('detalle de una partida con sus eventos', exito(r) && r.json?.eventos?.length === 3 && r.json?.partida?.metricasResumen?.cosechas === 80, corto(r))
  r = await pedir('GET', `/api/partidas/${envios[0].partidaId}`, { token: tutorDemo })
  comprobar('otro tutor no puede abrir la partida', rechazo(r), corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}`, { token: tutorDemo })
  comprobar('otro tutor no obtiene partidas de este videojuego', rechazo(r) || total(r.json) === 0, corto(r))

  console.log('\n7. Informe y asignación del estudiante pendiente')
  const config = {
    fuente: 'PARTIDAS',
    indicadores: [
      { agregacion: 'CONTEO', etiqueta: 'Partidas' },
      { campo: 'metricas.cosechas', agregacion: 'PROMEDIO', etiqueta: 'Cosechas promedio' },
      { campo: 'metricas.cosechas', agregacion: 'MAXIMO', etiqueta: 'Mejor cosecha' },
      { campo: 'metricas.certificado', agregacion: 'PORCENTAJE_VERDADERO', etiqueta: '% certificados' },
    ],
    agrupacion: { tipo: 'ESTUDIANTE' },
    visualizacion: 'TABLA',
  }
  const valores = (fila) => Object.values(fila).map(Number)
  r = await pedir('POST', '/api/informes/vista-previa', { token: tutor, cuerpo: { videojuegoId: idJuego, configuracion: config } })
  comprobar('el informe solo incluye a los 2 inscritos con partidas', exito(r) && r.json?.filas?.length === 2, corto(r))
  const filaUno = r.json?.filas?.find((f) => JSON.stringify(f).includes(c(1)))
  comprobar('los cálculos son correctos (2 partidas, promedio 85, máximo 90, 100 %)',
    !!filaUno && [2, 85, 90, 100].every((v) => valores(filaUno).includes(v)), JSON.stringify(filaUno))
  const filaDos = r.json?.filas?.find((f) => JSON.stringify(f).includes(c(2)))
  comprobar('el segundo estudiante promedia 30 con 0 % certificados',
    !!filaDos && [2, 30, 40, 0].every((v) => valores(filaDos).includes(v)), JSON.stringify(filaDos))
  r = await pedir('POST', '/api/informes/vista-previa', {
    token: tutor,
    cuerpo: { videojuegoId: idJuego, configuracion: { ...config, filtros: { estados: ['COMPLETADA'] }, agrupacion: { tipo: 'NINGUNA' } } },
  })
  comprobar('filtro por estado en el informe (3 completadas)', exito(r) && valores(r.json?.filas?.[0] ?? {}).includes(3), corto(r))
  r = await pedir('POST', '/api/informes/vista-previa', {
    token: tutor,
    cuerpo: {
      videojuegoId: idJuego,
      configuracion: {
        fuente: 'EVENTOS', tipoEvento: 'decision',
        indicadores: [{ agregacion: 'CONTEO', etiqueta: 'Decisiones' }, { campo: 'datos.acertada', agregacion: 'PORCENTAJE_VERDADERO', etiqueta: '% acertadas' }],
        agrupacion: { tipo: 'CAMPO', campo: 'datos.etapa' }, visualizacion: 'BARRAS',
      },
    },
  })
  const riego = r.json?.filas?.find((f) => JSON.stringify(f).includes('riego'))
  comprobar('informe de eventos por etapa (riego: 4 decisiones, 50 % acertadas)', !!riego && [4, 50].every((v) => valores(riego).includes(v)), corto(r))
  r = await pedir('POST', '/api/informes/vista-previa', { token: tutorDemo, cuerpo: { videojuegoId: idJuego, configuracion: config } })
  comprobar('otro tutor no puede generar informes de este videojuego', rechazo(r), corto(r))

  r = await pedir('GET', '/api/grupos/estudiantes-sin-asignar', { token: tutor })
  const sinAsignar = lista(r.json).find((e) => e.codigoEstudiantil === pendiente)
  comprobar('el tutor ve al estudiante pendiente con su partida', !!sinAsignar && sinAsignar.cantidadPartidas === 1, corto(r))
  r = await pedir('GET', '/api/grupos/estudiantes-sin-asignar', { token: tutorDemo })
  comprobar('otro tutor no ve a ese estudiante pendiente', exito(r) && !lista(r.json).some((e) => e.codigoEstudiantil === pendiente), corto(r))
  r = await pedir('PUT', `/api/grupos/estudiantes-sin-asignar/${sinAsignar?.id}`, { token: tutor, cuerpo: { grupoId: idGrupo, nombreCompleto: 'Estudiante Nueve' } })
  comprobar('asignar el estudiante pendiente al grupo', exito(r) && r.json?.grupoId === idGrupo, corto(r))
  r = await pedir('POST', '/api/informes/vista-previa', { token: tutor, cuerpo: { videojuegoId: idJuego, configuracion: config } })
  comprobar('tras asignarlo, sus partidas entran al informe (3 estudiantes)', exito(r) && r.json?.filas?.length === 3, corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}&sinAsignar=true`, { token: admin })
  comprobar('ya no quedan partidas sin asignar', exito(r) && total(r.json) === 0, corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}`, { token: tutor })
  comprobar('el tutor sigue viendo las 5 partidas', exito(r) && total(r.json) === 5, corto(r))

  r = await pedir('POST', '/api/informes/plantillas', { token: tutor, cuerpo: { titulo: `Informe de prueba ${sello}`, videojuegoId: idJuego, configuracion: config } })
  comprobar('guardar el modelo de informe', r.estado === 201, corto(r))
  const idPlantilla = r.json?.id
  r = await pedir('GET', `/api/informes/plantillas/${idPlantilla}`, { token: tutorDemo })
  comprobar('otro tutor no puede abrir el modelo', rechazo(r), corto(r))
  r = await pedir('PUT', `/api/informes/plantillas/${idPlantilla}`, {
    token: tutor, cuerpo: { titulo: `Informe de prueba ${sello} (editado)`, videojuegoId: idJuego, configuracion: { ...config, visualizacion: 'BARRAS' } },
  })
  comprobar('modificar el modelo', exito(r) && r.json?.configuracion?.visualizacion === 'BARRAS', corto(r))
  // Dos días atrás: así la fecha es anterior a hoy sin importar la zona horaria.
  const antes = new Date(Date.now() - 2 * 86_400_000).toISOString().slice(0, 10)
  r = await pedir('POST', `/api/informes/plantillas/${idPlantilla}/generar`, { token: tutor, cuerpo: { hasta: antes } })
  comprobar('generar con un periodo sin partidas devuelve cero filas', exito(r) && r.json?.filas?.length === 0, corto(r))
  r = await pedir('POST', `/api/informes/plantillas/${idPlantilla}/generar`, { token: tutor, cuerpo: { grupoIds: [idGrupo], ultimosDias: 7 } })
  comprobar('generar filtrando por grupo y últimos días', exito(r) && r.json?.filas?.length === 3, corto(r))

  console.log('\n8. Reglas de eliminación y API key')
  r = await pedir('DELETE', `/api/grupos/${idGrupo}`, { token: admin })
  comprobar('no se elimina un grupo con partidas', rechazo(r), corto(r))
  r = await pedir('DELETE', `/api/videojuegos/${idJuego}`, { token: admin })
  comprobar('no se elimina un videojuego con grupos y partidas', rechazo(r), corto(r))
  r = await pedir('POST', `/api/videojuegos/${idJuego}/api-key`, { token: admin })
  comprobar('regenerar la API key', exito(r) && !!r.json?.apiKey && r.json.apiKey !== apiKey, corto(r))
  const apiKeyAnterior = apiKey
  apiKey = r.json?.apiKey
  r = await pedir('GET', '/api/v1/telemetria/ping', { apiKey: apiKeyAnterior })
  comprobar('la API key anterior deja de funcionar → 401', r.estado === 401, corto(r))
  r = await pedir('GET', '/api/v1/telemetria/ping', { apiKey })
  comprobar('la API key nueva funciona', exito(r), corto(r))

  console.log('\n9. Lectura de la API del videojuego (contrato mínimo)')
  const fuente = { url: `${URL_JUEGO}/api/partidas`, tipoAutenticacion: 'BEARER', credencial: 'token-demo-estandar', intervaloMinutos: 60, activa: false }
  r = await pedir('POST', `/api/videojuegos/${idJuego}/fuente-api/probar`, { token: admin, cuerpo: { ...fuente, credencial: 'token-incorrecto' } })
  comprobar('probar con credencial incorrecta informa el error', exito(r) ? r.json?.ok === false : rechazo(r), corto(r))
  r = await pedir('POST', `/api/videojuegos/${idJuego}/fuente-api/probar`, { token: admin, cuerpo: fuente })
  comprobar('probar la API del juego sin guardar', exito(r) && r.json?.ok === true && r.json?.partidasValidas > 0, corto(r))
  r = await pedir('GET', `/api/videojuegos/${idJuego}/fuente-api`, { token: admin })
  comprobar('probar no guarda la configuración → 404', r.estado === 404, corto(r))
  r = await pedir('PUT', `/api/videojuegos/${idJuego}/fuente-api`, { token: tutor, cuerpo: fuente })
  comprobar('un tutor no puede configurar la lectura → 403', r.estado === 403, corto(r))
  r = await pedir('PUT', `/api/videojuegos/${idJuego}/fuente-api`, { token: admin, cuerpo: fuente })
  comprobar('guardar la configuración', exito(r) && r.json?.credencialConfigurada === true, corto(r))
  comprobar('la credencial nunca se devuelve', !r.texto.includes('token-demo-estandar'), r.texto.slice(0, 200))
  r = await pedir('POST', `/api/videojuegos/${idJuego}/fuente-api/sincronizar`, { token: admin })
  // El juego de ejemplo entrega casi siempre los mismos identificadores: en una ejecución repetida, los que otra
  // ejecución ya registró con otro videojuego deben rechazarse (no mezclarse) y el resto entrar como nuevos.
  const leidas = r.json?.partidasNuevas ?? 0
  const lectura = r.json ?? {}
  comprobar('la primera lectura procesa todas las partidas (nuevas, o rechazadas si son de otro videojuego)',
    exito(r) && lectura.partidasLeidas > 0 && leidas + lectura.partidasExistentes + lectura.partidasConError === lectura.partidasLeidas
      && (leidas > 0 || lectura.partidasConError > 0), corto(r))
  r = await pedir('POST', `/api/videojuegos/${idJuego}/fuente-api/sincronizar`, { token: admin })
  comprobar('segunda lectura no duplica partidas', exito(r) && r.json?.partidasNuevas === 0, corto(r))
  r = await pedir('POST', `/api/videojuegos/${idJuego}/fuente-api/reiniciar`, { token: admin })
  comprobar('reiniciar la lectura incremental', exito(r) && r.json?.cursorDesde == null, corto(r))
  r = await pedir('POST', `/api/videojuegos/${idJuego}/fuente-api/sincronizar`, { token: admin })
  comprobar('releer todo reconoce las partidas existentes', exito(r) && r.json?.partidasNuevas === 0 && r.json?.partidasExistentes >= leidas, corto(r))
  r = await pedir('GET', `/api/videojuegos/${idJuego}/fuente-api/sincronizaciones`, { token: admin })
  comprobar('el historial guarda las 3 lecturas', exito(r) && lista(r.json).length === 3, corto(r))
  r = await pedir('PUT', `/api/videojuegos/${idJuego}/fuente-api`, { token: admin, cuerpo: { ...fuente, url: `${URL_JUEGO}/ruta-que-no-existe`, credencial: null } })
  r = await pedir('POST', `/api/videojuegos/${idJuego}/fuente-api/sincronizar`, { token: admin })
  comprobar('una API caída queda registrada como lectura fallida', (exito(r) && r.json?.estado !== 'EXITOSA') || r.estado >= 400, corto(r))
  r = await pedir('DELETE', `/api/videojuegos/${idJuego}/fuente-api`, { token: admin })
  comprobar('quitar la lectura de API', r.estado === 204, corto(r))
  r = await pedir('GET', `/api/partidas?videojuegoId=${idJuego}`, { token: admin })
  comprobar('las partidas leídas se conservan', exito(r) && total(r.json) === 5 + leidas, corto(r))

  console.log('\n10. Seguridad: destinos de la lectura de API y aislamiento entre videojuegos')
  const probarUrl = (url, extra = {}) => pedir('POST', `/api/videojuegos/${idJuego}/fuente-api/probar`,
    { token: admin, cuerpo: { url, tipoAutenticacion: 'NINGUNA', intervaloMinutos: 60, activa: false, ...extra } })
  for (const url of ['http://127.0.0.1:8080/actuator/health', 'http://localhost:8080/actuator/health',
    'http://[::1]:8080/actuator/health', 'http://169.254.169.254/latest/meta-data/', 'http://10.0.0.1/']) {
    r = await probarUrl(url)
    comprobar(`no se puede leer una dirección interna (${new URL(url).host}) → 400`, r.estado === 400 && /interna|reservada/.test(r.texto), corto(r))
  }
  r = await probarUrl('http://db:5432/')
  comprobar('la base de datos no es alcanzable desde la lectura de API', r.estado === 400 || r.json?.ok === false, corto(r))
  r = await probarUrl('https://usuario:clave@juego.uis.edu.co/api')
  comprobar('URL con usuario y contraseña incrustados → 400', r.estado === 400, corto(r))
  r = await probarUrl(`${URL_JUEGO}/api/partidas`, { tipoAutenticacion: 'CABECERA', nombreCabecera: 'Host', credencial: 'x' })
  comprobar('cabecera reservada para la credencial → 400', r.estado === 400, corto(r))
  r = await probarUrl(`${URL_JUEGO}/api/partidas`, { tipoAutenticacion: 'BEARER', credencial: 'x\r\nX-Otra: 1' })
  comprobar('credencial con saltos de línea → 400', r.estado === 400, corto(r))
  r = await pedir('PUT', `/api/videojuegos/${idJuego}/fuente-api`, { token: admin, cuerpo: fuente })
  comprobar('se guarda de nuevo la API con su credencial', exito(r) && r.json?.credencialConfigurada === true, corto(r))
  r = await probarUrl('https://otro-servidor.invalid/api', { tipoAutenticacion: 'BEARER', credencial: null })
  comprobar('probar otro servidor no reutiliza la credencial guardada → 400', r.estado === 400 && r.texto.includes('otro servidor'), corto(r))
  r = await pedir('PUT', `/api/videojuegos/${idJuego}/fuente-api`, { token: admin, cuerpo: { ...fuente, url: 'https://otro-servidor.invalid/api', credencial: null } })
  comprobar('cambiar de servidor exige escribir de nuevo la credencial → 400', r.estado === 400, corto(r))
  r = await pedir('DELETE', `/api/videojuegos/${idJuego}/fuente-api`, { token: admin })
  comprobar('se quita la API configurada', r.estado === 204, corto(r))

  r = await pedir('POST', '/api/videojuegos', { token: admin, cuerpo: { ...datosJuego, nombre: `Otro videojuego de prueba ${sello}` } })
  comprobar('registrar un segundo videojuego (de otro tutor)', r.estado === 201 && !!r.json?.apiKey, corto(r))
  const idOtroJuego = r.json?.videojuego?.id
  const apiKeyOtro = r.json?.apiKey
  const soloOtro = c(7)
  const enAmbos = c(8)
  const partidaAjena = partida(soloOtro, { puntaje: 55, nombre: 'Jugador del otro videojuego' })
  const partidaAjenaDeAmbos = partida(enAmbos, { puntaje: 65 })
  r = await pedir('POST', '/api/v1/telemetria/partidas', { apiKey: apiKeyOtro, cuerpo: partidaAjena })
  const r2 = await pedir('POST', '/api/v1/telemetria/partidas', { apiKey: apiKeyOtro, cuerpo: partidaAjenaDeAmbos })
  const r3 = await pedir('POST', '/api/v1/telemetria/partidas', { apiKey, cuerpo: partida(enAmbos, { puntaje: 75 }) })
  comprobar('llegan partidas sin asignar a los dos videojuegos', [r, r2, r3].every((x) => exito(x) && x.json?.estudianteSinAsignar === true), corto(r))
  r = await pedir('GET', '/api/grupos/estudiantes-sin-asignar', { token: admin })
  const idSoloOtro = lista(r.json).find((e) => e.codigoEstudiantil === soloOtro)?.id
  const pendienteAmbos = lista(r.json).find((e) => e.codigoEstudiantil === enAmbos)
  comprobar('el administrador ve a ambos pendientes con todas sus partidas', !!idSoloOtro && pendienteAmbos?.cantidadPartidas === 2, corto(r))
  r = await pedir('GET', '/api/grupos/estudiantes-sin-asignar', { token: tutor })
  const vistoPorTutor = lista(r.json).find((e) => e.codigoEstudiantil === enAmbos)
  comprobar('el tutor no ve al pendiente que solo jugó otro videojuego', exito(r) && !lista(r.json).some((e) => e.codigoEstudiantil === soloOtro), corto(r))
  comprobar('del que jugó ambos, el tutor solo ve la partida de su videojuego',
    vistoPorTutor?.cantidadPartidas === 1 && vistoPorTutor.videojuegoIds?.length === 1 && vistoPorTutor.videojuegoIds[0] === idJuego, JSON.stringify(vistoPorTutor))
  r = await pedir('PUT', `/api/grupos/estudiantes-sin-asignar/${idSoloOtro}`, { token: tutor, cuerpo: { grupoId: idGrupo } })
  comprobar('el tutor no puede asignarse a un estudiante de otro videojuego → 404', r.estado === 404, corto(r))
  r = await pedir('PUT', `/api/grupos/estudiantes-sin-asignar/${idSoloOtro}`, { token: admin, cuerpo: { grupoId: idGrupo } })
  comprobar('ni el administrador lo asigna a un grupo de un videojuego que no jugó → 409', r.estado === 409, corto(r))
  r = await pedir('PUT', `/api/grupos/estudiantes-sin-asignar/${pendienteAmbos?.id}`, { token: tutor, cuerpo: { grupoId: idGrupo, nombreCompleto: 'Estudiante Ocho' } })
  comprobar('el tutor asigna al que jugó su videojuego', exito(r) && r.json?.grupoId === idGrupo, corto(r))
  r = await pedir('GET', `/api/partidas?codigoEstudiantil=${enAmbos}`, { token: tutor })
  comprobar('tras asignarlo, el tutor solo ve su partida de su videojuego', exito(r) && total(r.json) === 1 && lista(r.json)[0].videojuegoId === idJuego, corto(r))
  r = await pedir('GET', `/api/partidas/${partidaAjenaDeAmbos.partidaId}`, { token: tutor })
  comprobar('y no puede abrir la partida del otro videojuego → 403', r.estado === 403, corto(r))
  r = await pedir('GET', '/api/grupos/estudiantes-sin-asignar', { token: admin })
  const restante = lista(r.json).find((e) => e.codigoEstudiantil === enAmbos)
  comprobar('la partida del otro videojuego sigue pendiente', restante?.cantidadPartidas === 1 && restante.videojuegoIds?.[0] === idOtroJuego, JSON.stringify(restante))
  r = await pedir('GET', `/api/grupos/${idGrupo}/estudiantes`, { token: tutor })
  comprobar('el grupo tiene una sola vez al estudiante asignado', exito(r) && lista(r.json).filter((e) => e.codigoEstudiantil === enAmbos).length === 1, corto(r))

  console.log('\n11. Permisos de acceso y auditoría')
  r = await pedir('PUT', `/api/usuarios/${usuarioAdmin?.id}/permisos`, { token: admin, cuerpo: { rol: 'ADMIN', activo: false } })
  comprobar('el administrador no puede desactivarse a sí mismo → 400', r.estado === 400, corto(r))
  r = await pedir('PUT', `/api/usuarios/${idTutor}/contrasena`, { token: tutor, cuerpo: { contrasena: 'OtraClave-12345' } })
  comprobar('un tutor no puede cambiar contraseñas → 403', r.estado === 403, corto(r))
  const nueva = `Nueva-${crypto.randomUUID().slice(0, 12)}`
  r = await pedir('PUT', `/api/usuarios/${idTutor}/contrasena`, { token: admin, cuerpo: { contrasena: nueva } })
  comprobar('el administrador cambia la contraseña del tutor', exito(r), corto(r))
  comprobar('la contraseña anterior deja de servir', (await entrar(tutorNuevo)).r.estado === 401)
  comprobar('la contraseña nueva sirve', exito((await entrar({ correo: tutorNuevo.correo, contrasena: nueva })).r))
  r = await pedir('PUT', `/api/usuarios/${idTutor}/permisos`, { token: admin, cuerpo: { rol: 'TUTOR', activo: false } })
  comprobar('desactivar la cuenta del tutor', exito(r) && r.json?.activo === false, corto(r))
  comprobar('una cuenta desactivada no inicia sesión → 401', (await entrar({ correo: tutorNuevo.correo, contrasena: nueva })).r.estado === 401)
  r = await pedir('GET', '/api/grupos', { token: tutor })
  comprobar('el token de una cuenta desactivada deja de servir', r.estado === 401 || r.estado === 403, corto(r))
  r = await pedir('GET', '/api/auditoria?tamano=200', { token: admin })
  const acciones = new Set(lista(r.json).map((a) => a.accion))
  comprobar('la auditoría registra las acciones realizadas', exito(r) && acciones.size >= 8, [...acciones].join(', '))
  console.log(`        ${[...acciones].join(', ')}`)
  r = await pedir('GET', '/api/auditoria', { token: tutorDemo })
  comprobar('un tutor no consulta la auditoría → 403', r.estado === 403, corto(r))

  console.log('\n12. Límite de intentos de inicio de sesión')
  const fantasma = { correo: `nadie-${sello}@uis.edu.co`, contrasena: 'no-es-la-clave' }
  const intentos = []
  for (let i = 0; i < 5; i++) intentos.push((await entrar(fantasma)).r.estado)
  comprobar('los primeros intentos fallidos responden 401', intentos.every((e) => e === 401), intentos.join(','))
  r = (await entrar(fantasma)).r
  comprobar('al sexto intento la cuenta queda bloqueada temporalmente → 429', r.estado === 429 && /Intente de nuevo/.test(r.texto), corto(r))
  comprobar('el bloqueo no afecta a las demás cuentas', exito((await entrar(ADMIN)).r))
  r = await pedir('GET', '/api/auditoria?accion=LOGIN_BLOQUEADO&tamano=5', { token: admin })
  comprobar('el bloqueo queda en la auditoría con la dirección de origen', exito(r) && lista(r.json).some((a) => a.detalles?.correo === fantasma.correo && !!a.detalles?.ip), corto(r))

  console.log('\n13. Integridad de datos ante reintentos y peticiones simultáneas')
  r = await pedir('POST', '/api/videojuegos', { token: admin, cuerpo: { nombre: `Juego simultáneo ${sello}`, descripcion: '', areaConocimiento: '' } })
  const idSimul = r.json?.videojuego?.id
  const keySimul = r.json?.apiKey
  comprobar('registrar un videojuego para las pruebas de simultaneidad', r.estado === 201 && !!keySimul, corto(r))
  const enviar = (cuerpo) => pedir('POST', '/api/v1/telemetria/partidas', { apiKey: keySimul, cuerpo })
  const cuenta = (rs) => rs.reduce((a, x) => ({ ...a, [x.estado]: (a[x.estado] ?? 0) + 1 }), {})

  const repetida = partida(`SIM-${sello}`, { puntaje: 70 })
  let respuestasSimul = await Promise.all(Array.from({ length: 12 }, () => enviar(repetida)))
  let conteo = cuenta(respuestasSimul)
  comprobar('la misma partida enviada 12 veces a la vez: un 201 y el resto 200', conteo[201] === 1 && conteo[200] === 11, JSON.stringify(conteo))
  r = await pedir('GET', `/api/partidas/${repetida.partidaId}`, { token: admin })
  comprobar('y sus eventos quedan una sola vez', exito(r) && r.json?.eventos?.length === repetida.eventos.length, corto(r))

  respuestasSimul = await Promise.all(Array.from({ length: 12 }, (_, i) => {
    const p = partida(`SIMN-${sello}`, { puntaje: 60, minutosAtras: 100 + i })
    p.metricasResumen = { [`variable_${i}`]: i }
    return enviar(p)
  }))
  conteo = cuenta(respuestasSimul)
  comprobar('12 partidas simultáneas de un estudiante aún no registrado: todas 201', conteo[201] === 12, JSON.stringify(conteo))
  r = await pedir('GET', `/api/videojuegos/${idSimul}`, { token: admin })
  const clavesSimul = (r.json?.esquemaVariables?.metricas ?? []).map((m) => m.clave)
  comprobar('el esquema conserva las variables de las 12 (ninguna ingesta borra las de otra)',
    Array.from({ length: 12 }, (_, i) => `variable_${i}`).every((k) => clavesSimul.includes(k)), clavesSimul.join(','))

  const sinId = partida(`SIM-${sello}`, { puntaje: 55, minutosAtras: 500 })
  delete sinId.partidaId
  const primera = await enviar(sinId)
  const segunda = await enviar(sinId)
  comprobar('sin partidaId, reenviar la misma partida no la duplica → 201 y luego 200',
    primera.estado === 201 && segunda.estado === 200 && primera.json?.partidaId === segunda.json?.partidaId, `${corto(primera)} | ${corto(segunda)}`)

  const editado = { nombre: `Juego simultáneo ${sello}`, descripcion: 'editado', areaConocimiento: '', esquemaVariables: r.json?.esquemaVariables }
  const versionVista = r.json?.version
  await enviar({ ...partida(`SIM-${sello}`, { puntaje: 80, minutosAtras: 700 }), metricasResumen: { variable_tardia: 1 } })
  r = await pedir('PUT', `/api/videojuegos/${idSimul}`, { token: admin, cuerpo: { ...editado, version: versionVista } })
  comprobar('editar un videojuego que cambió entretanto no borra las variables nuevas → 409', r.estado === 409, corto(r))
  r = await pedir('GET', `/api/videojuegos/${idSimul}`, { token: admin })
  comprobar('la variable que llegó durante la edición sigue en el esquema',
    (r.json?.esquemaVariables?.metricas ?? []).some((m) => m.clave === 'variable_tardia'), corto(r))
  r = await pedir('PUT', `/api/videojuegos/${idSimul}`, { token: admin, cuerpo: { ...editado, esquemaVariables: r.json?.esquemaVariables, version: r.json?.version } })
  comprobar('con la versión actual sí se guarda', exito(r) && r.json?.descripcion === 'editado', corto(r))

  console.log('\n14. Peticiones mal formadas')
  r = await pedir('GET', '/api/partidas/esto-no-es-un-uuid', { token: admin })
  comprobar('identificador de partida mal formado → 400', r.estado === 400, corto(r))
  r = await pedir('GET', '/api/videojuegos/abc', { token: admin })
  comprobar('identificador no numérico → 400', r.estado === 400, corto(r))
  r = await pedir('GET', '/api/partidas?pagina=x', { token: admin })
  comprobar('parámetro con tipo incorrecto → 400', r.estado === 400, corto(r))
  r = await pedir('GET', `/api/ruta-inexistente-${sello}`, { token: admin })
  comprobar('ruta inexistente → 404', r.estado === 404, corto(r))
  r = await pedir('DELETE', '/api/auth/login', { token: admin })
  comprobar('método no permitido → 405', r.estado === 405, corto(r))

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
