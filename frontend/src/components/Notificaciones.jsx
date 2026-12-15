import { Alert, Snackbar } from '@mui/material'
import { createContext, useCallback, useContext, useState } from 'react'

const Contexto = createContext(() => {})

export function ProveedorNotificaciones({ children }) {
  const [msg, setMsg] = useState(null)
  const notificar = useCallback((texto, tipo = 'success') => setMsg({ texto, tipo, clave: Date.now() }), [])
  return (
    <Contexto.Provider value={notificar}>
      {children}
      <Snackbar
        key={msg?.clave}
        open={!!msg}
        autoHideDuration={msg?.tipo === 'error' ? 8000 : 4000}
        onClose={() => setMsg(null)}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
      >
        {msg ? (
          <Alert severity={msg.tipo} variant="filled" onClose={() => setMsg(null)} sx={{ maxWidth: 520 }}>
            {msg.texto}
          </Alert>
        ) : undefined}
      </Snackbar>
    </Contexto.Provider>
  )
}

// eslint-disable-next-line react-refresh/only-export-components
export const useNotificar = () => useContext(Contexto)
