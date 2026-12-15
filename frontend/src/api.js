// Cliente HTTP de la API web. Añade el token JWT y traduce los errores (RFC 7807) a mensajes legibles.

const CLAVE_SESION = 'sesion'

export function leerSesion() {
  try {
    return JSON.parse(localStorage.getItem(CLAVE_SESION))
  } catch {
    return null
  }
}

export function guardarSesion(sesion) {
  if (sesion) localStorage.setItem(CLAVE_SESION, JSON.stringify(sesion))
  else localStorage.removeItem(CLAVE_SESION)
}

export class ErrorApi extends Error {
  constructor(estado, mensaje, errores) {
    super(mensaje)
    this.estado = estado
    this.errores = errores
  }
}

async function peticion(metodo, ruta, cuerpo) {
  const sesion = leerSesion()
  const headers = {}
  if (cuerpo !== undefined) headers['Content-Type'] = 'application/json'
  if (sesion?.token) headers.Authorization = `Bearer ${sesion.token}`

  const res = await fetch(`/api${ruta}`, {
    method: metodo,
    headers,
    body: cuerpo !== undefined ? JSON.stringify(cuerpo) : undefined,
  })

  if (res.status === 401 && sesion?.token && !ruta.startsWith('/auth/login')) {
    guardarSesion(null)
    window.location.href = '/login?expirada=1'
    throw new ErrorApi(401, 'La sesión expiró')
  }
  if (res.status === 204) return null
  const texto = await res.text()
  const datos = texto ? JSON.parse(texto) : null
  if (!res.ok) {
    let mensaje = datos?.detail || datos?.title || `Error ${res.status}`
    if (datos?.errores) {
      mensaje += ': ' + Object.entries(datos.errores).map(([c, m]) => `${c} ${m}`).join('; ')
    }
    throw new ErrorApi(res.status, mensaje, datos?.errores)
  }
  return datos
}

export const api = {
  get: (ruta) => peticion('GET', ruta),
  post: (ruta, cuerpo = {}) => peticion('POST', ruta, cuerpo),
  put: (ruta, cuerpo = {}) => peticion('PUT', ruta, cuerpo),
  del: (ruta) => peticion('DELETE', ruta),
}

/** Construye una cadena de consulta omitiendo valores vacíos. */
export function query(params) {
  const p = new URLSearchParams()
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') p.append(k, v)
  })
  const s = p.toString()
  return s ? `?${s}` : ''
}
