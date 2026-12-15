#!/usr/bin/env node
// Genera el archivo .env con secretos aleatorios. Sin él (o con valores de ejemplo) el prototipo no arranca.
//
// Uso:
//   node preparar-entorno.mjs            instalación normal (sin datos de demostración)
//   node preparar-entorno.mjs --demo     además crea el tutor, los videojuegos y el juego de ejemplo
//   node preparar-entorno.mjs --forzar   reemplaza un .env existente (conserva la contraseña de la base de
//                                        datos y la clave de cifrado, que ya están en uso)
//
// Requiere Node.js 18+. No tiene dependencias.

import { randomBytes, randomInt } from 'node:crypto'
import { existsSync, readFileSync, writeFileSync, chmodSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const raiz = dirname(fileURLToPath(import.meta.url))
const ruta = join(raiz, '.env')
const opciones = new Set(process.argv.slice(2))
const desconocidas = [...opciones].filter((o) => !['--demo', '--forzar'].includes(o))
if (desconocidas.length) {
  console.error(`Opción desconocida: ${desconocidas.join(', ')}\nUso: node preparar-entorno.mjs [--demo] [--forzar]`)
  process.exit(2)
}
const demo = opciones.has('--demo')

function leerEnv(archivo) {
  const valores = {}
  for (const linea of readFileSync(archivo, 'utf8').split(/\r?\n/)) {
    const m = linea.match(/^\s*([A-Z_][A-Z0-9_]*)\s*=\s*(.*)\s*$/)
    if (m) valores[m[1]] = m[2]
  }
  return valores
}

let anterior = {}
if (existsSync(ruta)) {
  if (!opciones.has('--forzar')) {
    console.error('Ya existe un archivo .env y no se modificó.\n'
      + 'Para generarlo de nuevo: node preparar-entorno.mjs --forzar' + (demo ? ' --demo' : ''))
    process.exit(1)
  }
  anterior = leerEnv(ruta)
}

// Solo letras y números: los valores se pueden pegar en cualquier parte sin escaparlos.
const ALFABETO = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
const aleatorio = (n) => Array.from({ length: n }, () => ALFABETO[randomInt(ALFABETO.length)]).join('')
const contrasena = () => [aleatorio(5), aleatorio(5), aleatorio(5)].join('-')
const utilizable = (v, minimo) => typeof v === 'string' && v.length >= minimo && !/cambiar|desarrollo/.test(v)

const valores = {
  // Estos dos se conservan al regenerar: la base de datos ya se creó con esa contraseña y las credenciales
  // de las APIs de los videojuegos ya están cifradas con esa clave.
  DB_PASSWORD: utilizable(anterior.DB_PASSWORD, 8) ? anterior.DB_PASSWORD : randomBytes(24).toString('hex'),
  APP_CLAVE_CIFRADO: utilizable(anterior.APP_CLAVE_CIFRADO, 32) ? anterior.APP_CLAVE_CIFRADO : aleatorio(48),
  JWT_SECRETO: aleatorio(64),
  ADMIN_CORREO: anterior.ADMIN_CORREO || 'admin@uis.edu.co',
  ADMIN_CONTRASENA: utilizable(anterior.ADMIN_CONTRASENA, 8) ? anterior.ADMIN_CONTRASENA : contrasena(),
}
const conservados = ['DB_PASSWORD', 'APP_CLAVE_CIFRADO', 'ADMIN_CONTRASENA'].filter((k) => valores[k] === anterior[k])

const lineas = [
  '# Generado por preparar-entorno.mjs. NO lo suba al repositorio ni lo comparta: contiene los secretos.',
  '',
  '# Contraseña de PostgreSQL. Se fija al crear la base de datos: si la cambia después, cámbiela también en',
  '# PostgreSQL (ALTER USER repositorio PASSWORD \'...\') o el backend no podrá conectarse.',
  `DB_PASSWORD=${valores.DB_PASSWORD}`,
  '',
  '# Firma de los tokens de sesión. Cambiarla cierra todas las sesiones abiertas.',
  `JWT_SECRETO=${valores.JWT_SECRETO}`,
  '',
  '# Cifra las credenciales de las APIs de los videojuegos. Si la cambia, hay que escribirlas de nuevo.',
  `APP_CLAVE_CIFRADO=${valores.APP_CLAVE_CIFRADO}`,
  '',
  '# Administrador inicial: solo se crea la primera vez, con la base de datos vacía.',
  `ADMIN_CORREO=${valores.ADMIN_CORREO}`,
  `ADMIN_CONTRASENA=${valores.ADMIN_CONTRASENA}`,
  '',
  '# Orígenes desde los que el navegador puede usar la API (la URL pública de la aplicación web).',
  `CORS_ORIGENES=${anterior.CORS_ORIGENES || 'http://localhost:8081,http://localhost:5180'}`,
  '',
  '# Servidores internos cuya API se permite leer: nombres, IP o rangos CIDR separados por comas.',
  '# Vacío = solo direcciones públicas de Internet (protección contra SSRF).',
]

let tutor = null
if (demo) {
  tutor = utilizable(anterior.DEMO_TUTOR_CONTRASENA, 8) ? anterior.DEMO_TUTOR_CONTRASENA : contrasena()
  const apiKey = utilizable(anterior.DEMO_API_KEY, 24) ? anterior.DEMO_API_KEY : `vjs_demo_${randomBytes(18).toString('hex')}`
  const permitidos = new Set((anterior.INTEGRACION_DESTINOS_PRIVADOS || '').split(',').map((s) => s.trim()).filter(Boolean))
  permitidos.add('juego-demo')
  lineas.push(
    `INTEGRACION_DESTINOS_PRIVADOS=${[...permitidos].join(',')}`,
    '',
    '# --- Datos de demostración (no usar con datos reales) ---',
    'DEMO_HABILITADO=true',
    '# Tutor de demostración: tutor@uis.edu.co',
    `DEMO_TUTOR_CONTRASENA=${tutor}`,
    '# API key del «Videojuego de demostración» (la usan simulador/simular.mjs y las pruebas)',
    `DEMO_API_KEY=${apiKey}`,
    '# API del juego de ejemplo (servicio juego-demo, que arranca con el perfil «demo»)',
    'DEMO_URL_API_JUEGO=http://juego-demo:4000/api/v2/sessions',
    'COMPOSE_PROFILES=demo',
    '# Las pruebas automáticas fallan a propósito varios inicios de sesión: en demostración se amplía el tope',
    '# por dirección para poder repetirlas (el límite por cuenta sigue en 5).',
    'LOGIN_MAX_FALLOS_IP=300',
  )
} else {
  lineas.push(`INTEGRACION_DESTINOS_PRIVADOS=${anterior.INTEGRACION_DESTINOS_PRIVADOS || ''}`, '', 'DEMO_HABILITADO=false')
}
lineas.push(
  '',
  '# Lectura automática de las APIs de los videojuegos (true/false)',
  `SINCRONIZACION_HABILITADA=${anterior.SINCRONIZACION_HABILITADA || 'true'}`,
  '',
  '# Puertos publicados en este equipo',
  `WEB_PUERTO=${anterior.WEB_PUERTO || '8081'}`,
  `BACKEND_PUERTO=${anterior.BACKEND_PUERTO || '8080'}`,
  `DB_PUERTO=${anterior.DB_PUERTO || '5442'}`,
)
for (const clave of ['DOMINIO', 'WEB_BIND', 'BACKEND_BIND', 'SWAGGER_HABILITADO', 'JUEGO_DEMO_PUERTO', 'PROXY_CONFIABLE']) {
  if (anterior[clave]) lineas.push(`${clave}=${anterior[clave]}`)
}

writeFileSync(ruta, lineas.join('\n') + '\n', { mode: 0o600 })
try { chmodSync(ruta, 0o600) } catch { /* Windows: los permisos POSIX no aplican */ }

console.log(`Archivo .env ${Object.keys(anterior).length ? 'regenerado' : 'creado'} en ${ruta}`)
if (conservados.length) console.log(`Se conservaron del .env anterior: ${conservados.join(', ')}`)
console.log('\nAcceso inicial (se crea con la base de datos vacía; guárdelo en un lugar seguro):')
console.log(`  Administrador: ${valores.ADMIN_CORREO}  /  ${valores.ADMIN_CONTRASENA}`)
if (tutor) console.log(`  Tutor demo:    tutor@uis.edu.co  /  ${tutor}`)
console.log('\nSiguiente paso: docker compose up -d --build')
if (!Object.keys(anterior).length) {
  console.log('\nSi ya había levantado el prototipo antes en este equipo, la base de datos existente conserva su '
    + 'contraseña y sus usuarios anteriores.\nPara empezar de cero: docker compose down -v (borra los datos).')
}
