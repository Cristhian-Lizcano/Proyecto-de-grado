import { createContext, useContext, useState } from 'react'
import { api, guardarSesion, leerSesion } from './api'

const ContextoAuth = createContext(null)

export function ProveedorAuth({ children }) {
  const [sesion, setSesion] = useState(leerSesion)

  const iniciarSesion = async (correo, contrasena) => {
    const r = await api.post('/auth/login', { correo, contrasena })
    const nueva = { token: r.token, usuario: r.usuario }
    guardarSesion(nueva)
    setSesion(nueva)
    return nueva
  }

  const cerrarSesion = () => {
    guardarSesion(null)
    setSesion(null)
  }

  const usuario = sesion?.usuario ?? null
  const valor = { usuario, esAdmin: usuario?.rol === 'ADMIN', iniciarSesion, cerrarSesion }
  return <ContextoAuth.Provider value={valor}>{children}</ContextoAuth.Provider>
}

// eslint-disable-next-line react-refresh/only-export-components
export const useAuth = () => useContext(ContextoAuth)
