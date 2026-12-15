// Carga las variables del archivo .env de la raíz del repositorio (sin reemplazar las ya definidas), para que
// las pruebas usen las mismas credenciales con las que se levantó el prototipo.
import { existsSync, readFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

export function cargarEntorno() {
  const ruta = join(dirname(fileURLToPath(import.meta.url)), '..', '.env')
  if (!existsSync(ruta)) return false
  for (const linea of readFileSync(ruta, 'utf8').split(/\r?\n/)) {
    const m = linea.match(/^\s*([A-Z_][A-Z0-9_]*)\s*=\s*(.*)\s*$/)
    if (m && process.env[m[1]] === undefined) process.env[m[1]] = m[2]
  }
  return true
}

/** Devuelve la variable o termina con un mensaje claro si falta. */
export function requerida(...nombres) {
  for (const n of nombres) {
    if (process.env[n]) return process.env[n]
  }
  console.error(`Falta la variable ${nombres.join(' o ')}. Genere el entorno de demostración con:\n`
    + '  node preparar-entorno.mjs --demo\ny levante el prototipo (docker compose up -d --build).')
  process.exit(2)
}
