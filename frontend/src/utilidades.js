export const formatoFecha = (iso) =>
  iso ? new Date(iso).toLocaleString('es-CO', { dateStyle: 'medium', timeStyle: 'short' }) : '—'

export const formatoDuracion = (seg) => {
  if (seg === null || seg === undefined) return '—'
  const m = Math.floor(seg / 60)
  const s = seg % 60
  return m ? `${m} min ${s} s` : `${s} s`
}

export const formatoNumero = (v) =>
  v === null || v === undefined ? '—' : Number(v).toLocaleString('es-CO', { maximumFractionDigits: 2 })

/** Convierte filas a CSV (separador ';' para que Excel en español lo abra bien). */
export function descargarCsv(nombre, columnas, filas) {
  const esc = (v) => {
    if (v === null || v === undefined) return ''
    const s = typeof v === 'number' ? String(v).replace('.', ',') : String(v)
    return /[;"\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s
  }
  const lineas = [columnas.map((c) => esc(c.etiqueta)).join(';')]
  filas.forEach((f) => lineas.push(columnas.map((c) => esc(f[c.clave])).join(';')))
  const blob = new Blob(['﻿' + lineas.join('\n')], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `${nombre.replace(/[^\w\-áéíóúñ ]/gi, '_')}.csv`
  a.click()
  URL.revokeObjectURL(url)
}

export const LIMITE_CODIGO = 30
export const LIMITE_NOMBRE = 150

/** Parte una línea en [código, nombre]. Acepta lo que sale de Excel (tabulador), CSV (; o ,) o «código nombre». */
function partirLinea(linea) {
  const limpiar = (x) => x.trim().replace(/^"|"$/g, '').trim()
  let partes
  if (linea.includes('\t')) partes = linea.split('\t')
  else if (linea.includes(';')) partes = linea.split(';')
  else if (linea.includes(',')) partes = [linea.slice(0, linea.indexOf(',')), linea.slice(linea.indexOf(',') + 1)]
  else {
    const m = linea.match(/^(\S+)\s+(.*)$/)
    partes = m ? [m[1], m[2]] : [linea]
  }
  const [codigo, ...resto] = partes.map(limpiar)
  return [codigo ?? '', resto.filter(Boolean).join(' ').replace(/\s+/g, ' ')]
}

/**
 * Revisa una lista de estudiantes pegada o leída de un archivo, una fila por estudiante.
 * Devuelve cada fila con su estado: «ok» (se puede inscribir) o el motivo por el que se omite.
 *
 * @param texto lista en bruto
 * @param inscritos códigos que ya están en el grupo
 */
export function analizarListaEstudiantes(texto, inscritos = []) {
  const yaInscritos = new Set(inscritos)
  const vistos = new Set()
  const filas = []
  ;(texto ?? '').split(/\r?\n/).forEach((bruta, i) => {
    const linea = bruta.replace(/^\uFEFF/, '').trim()
    if (!linea) return
    const [codigoEstudiantil, nombreCompleto] = partirLinea(linea)
    // Encabezado típico («código;nombre»): se ignora en silencio
    if (!filas.length && !/\d/.test(codigoEstudiantil) && /c[oó]d|nombre|estudiante/i.test(linea)) return
    let estado = 'ok'
    let motivo = ''
    if (!codigoEstudiantil) [estado, motivo] = ['error', 'Falta el código']
    else if (!nombreCompleto) [estado, motivo] = ['error', 'Falta el nombre']
    else if (codigoEstudiantil.length > LIMITE_CODIGO) [estado, motivo] = ['error', `El código supera ${LIMITE_CODIGO} caracteres`]
    else if (nombreCompleto.length > LIMITE_NOMBRE) [estado, motivo] = ['error', `El nombre supera ${LIMITE_NOMBRE} caracteres`]
    else if (vistos.has(codigoEstudiantil)) [estado, motivo] = ['repetido', 'Código repetido en la lista']
    else if (yaInscritos.has(codigoEstudiantil)) [estado, motivo] = ['inscrito', 'Ya está inscrito en el grupo']
    if (estado === 'ok') vistos.add(codigoEstudiantil)
    filas.push({ linea: i + 1, codigoEstudiantil, nombreCompleto, estado, motivo })
  })
  return filas
}

/** Lee un archivo de texto. Excel suele guardar los CSV en Windows-1252: si no es UTF-8 válido, se lee así. */
export async function leerArchivoTexto(archivo) {
  const bytes = await archivo.arrayBuffer()
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes)
  } catch {
    return new TextDecoder('windows-1252').decode(bytes)
  }
}
