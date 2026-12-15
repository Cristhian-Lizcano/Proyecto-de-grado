// Opciones de configuración de informes derivadas del esquema de variables de cada videojuego.

export const AGREGACIONES = [
  { valor: 'CONTEO', texto: 'Cantidad (conteo)', tipos: null },
  { valor: 'CONTEO_DISTINTO', texto: 'Cantidad de valores distintos', tipos: ['NUMERO', 'TEXTO', 'BOOLEANO'] },
  { valor: 'PROMEDIO', texto: 'Promedio', tipos: ['NUMERO'] },
  { valor: 'SUMA', texto: 'Suma', tipos: ['NUMERO'] },
  { valor: 'MINIMO', texto: 'Mínimo', tipos: ['NUMERO'] },
  { valor: 'MAXIMO', texto: 'Máximo', tipos: ['NUMERO'] },
  { valor: 'PORCENTAJE_VERDADERO', texto: '% de verdaderos (aciertos, aprobados…)', tipos: ['BOOLEANO'] },
]

export const AGRUPACIONES = [
  { valor: 'NINGUNA', texto: 'Sin agrupar (total)' },
  { valor: 'ESTUDIANTE', texto: 'Por estudiante' },
  { valor: 'GRUPO', texto: 'Por grupo académico' },
  { valor: 'INTENTO', texto: 'Por número de intento' },
  { valor: 'DIA', texto: 'Por día' },
  { valor: 'SEMANA', texto: 'Por semana' },
  { valor: 'MES', texto: 'Por mes' },
  { valor: 'ESTADO', texto: 'Por estado de la partida' },
  { valor: 'CAMPO', texto: 'Por el valor de una variable del juego' },
]

export const OPERADORES = [
  { valor: 'IGUAL', texto: '=' }, { valor: 'DISTINTO', texto: '≠' }, { valor: 'MAYOR', texto: '>' },
  { valor: 'MAYOR_IGUAL', texto: '≥' }, { valor: 'MENOR', texto: '<' }, { valor: 'MENOR_IGUAL', texto: '≤' },
  { valor: 'CONTIENE', texto: 'contiene' },
]

export const VISUALIZACIONES = [
  { valor: 'TABLA', texto: 'Tabla' }, { valor: 'BARRAS', texto: 'Barras' },
  { valor: 'LINEAS', texto: 'Líneas' }, { valor: 'TORTA', texto: 'Torta' },
]

// Las variables descubiertas solas no tienen descripción propia: se muestran por su clave para poder distinguirlas.
const DESCRIPCION_AUTOMATICA = 'Detectada automáticamente'
const nombreVariable = (v) => (v.descripcion && v.descripcion !== DESCRIPCION_AUTOMATICA ? v.descripcion : v.clave)

/** Campos disponibles para indicadores, agrupación y filtros, según fuente y tipo de evento. */
export function camposDisponibles(esquema, fuente, tipoEvento) {
  const campos = [
    { valor: 'duracionSegundos', texto: 'Duración de la partida (s)', tipo: 'NUMERO' },
    { valor: 'intento', texto: 'Número de intento', tipo: 'NUMERO' },
    ...(esquema?.metricas ?? []).map((m) => ({
      valor: `metricas.${m.clave}`, texto: `Métrica: ${nombreVariable(m)}`, tipo: m.tipo,
    })),
  ]
  if (fuente === 'EVENTOS') {
    const ev = esquema?.eventos?.find((e) => e.tipo === tipoEvento)
    ;(ev?.campos ?? []).forEach((c) =>
      campos.push({ valor: `datos.${c.clave}`, texto: `Evento: ${nombreVariable(c)}`, tipo: c.tipo }),
    )
  }
  return campos
}

export const configuracionInicial = () => ({
  fuente: 'PARTIDAS',
  tipoEvento: '',
  indicadores: [{ campo: '', agregacion: 'CONTEO', etiqueta: 'Partidas' }],
  agrupacion: { tipo: 'ESTUDIANTE', campo: '' },
  filtros: { grupoIds: [], estados: [], desde: '', hasta: '', ultimosDias: '', condiciones: [] },
  visualizacion: 'BARRAS',
})

/** Limpia la configuración del formulario para enviarla a la API (vacíos → null). */
export function normalizarConfiguracion(c) {
  const f = c.filtros ?? {}
  const vacio = (v) => (v === '' || v === undefined ? null : v)
  return {
    fuente: c.fuente,
    tipoEvento: c.fuente === 'EVENTOS' ? vacio(c.tipoEvento) : null,
    indicadores: c.indicadores.map((i) => ({ campo: vacio(i.campo), agregacion: i.agregacion, etiqueta: vacio(i.etiqueta) })),
    agrupacion: { tipo: c.agrupacion.tipo, campo: c.agrupacion.tipo === 'CAMPO' ? vacio(c.agrupacion.campo) : null },
    filtros: {
      grupoIds: f.grupoIds?.length ? f.grupoIds : null,
      estados: f.estados?.length ? f.estados : null,
      desde: vacio(f.desde),
      hasta: vacio(f.hasta),
      ultimosDias: f.ultimosDias ? Number(f.ultimosDias) : null,
      condiciones: (f.condiciones ?? []).filter((x) => x.campo && x.valor !== '').map((x) => ({ ...x, valor: String(x.valor) })),
    },
    visualizacion: c.visualizacion,
  }
}

/** Convierte una configuración guardada al formato del formulario (null → ''). */
export function aFormulario(c) {
  const base = configuracionInicial()
  const f = c.filtros ?? {}
  return {
    ...base,
    ...c,
    tipoEvento: c.tipoEvento ?? '',
    indicadores: c.indicadores.map((i) => ({ campo: i.campo ?? '', agregacion: i.agregacion, etiqueta: i.etiqueta ?? '' })),
    agrupacion: { tipo: c.agrupacion.tipo, campo: c.agrupacion.campo ?? '' },
    filtros: {
      grupoIds: f.grupoIds ?? [], estados: f.estados ?? [], desde: f.desde ?? '', hasta: f.hasta ?? '',
      ultimosDias: f.ultimosDias ?? '', condiciones: f.condiciones ?? [],
    },
  }
}
