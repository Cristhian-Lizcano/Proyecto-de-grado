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

/** Lee un CSV simple "codigo;nombre" o "codigo,nombre" (con o sin encabezado). */
export function leerCsvEstudiantes(texto) {
  return texto
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean)
    .map((l) => l.split(/[;,\t]/).map((x) => x.trim().replace(/^"|"$/g, '')))
    .filter((c) => c.length >= 2 && /\d/.test(c[0]))
    .map(([codigoEstudiantil, ...resto]) => ({ codigoEstudiantil, nombreCompleto: resto.join(' ').trim() }))
}
