import { useCallback, useEffect, useState } from 'react'

/** Carga datos asíncronos y expone { datos, cargando, error, recargar }. */
export function useCargar(funcion, dependencias = []) {
  const [estado, setEstado] = useState({ datos: null, cargando: true, error: null })
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const cargar = useCallback(funcion, dependencias)

  const recargar = useCallback(async () => {
    setEstado((e) => ({ ...e, cargando: true, error: null }))
    try {
      const datos = await cargar()
      setEstado({ datos, cargando: false, error: null })
    } catch (error) {
      setEstado({ datos: null, cargando: false, error: error.message })
    }
  }, [cargar])

  useEffect(() => {
    recargar()
  }, [recargar])

  return { ...estado, recargar }
}
