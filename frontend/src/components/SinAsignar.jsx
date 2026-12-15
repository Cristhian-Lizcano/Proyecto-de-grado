import {
  Alert, Box, Button, Card, CardContent, MenuItem, Table, TableBody, TableCell, TableHead, TableRow, TextField, Typography,
} from '@mui/material'
import { useState } from 'react'
import { api } from '../api'
import { formatoFecha } from '../utilidades'
import { useNotificar } from './Notificaciones'
import { useCargar } from './useCargar'

/**
 * Estudiantes cuyas partidas llegaron desde un videojuego sin estar inscritos en un grupo. Sus partidas quedan
 * guardadas pero no aparecen en los informes hasta asignarlos a un grupo.
 */
export default function SinAsignar({ grupos, onCambio }) {
  const notificar = useNotificar()
  const { datos, recargar } = useCargar(() => api.get('/grupos/estudiantes-sin-asignar'))
  const [destino, setDestino] = useState({})
  const [ocupado, setOcupado] = useState(null)

  if (!datos?.length) return null

  const opciones = (e) => {
    // Primero los grupos que usan alguno de los videojuegos que jugó el estudiante
    const propios = grupos.filter((g) => e.videojuegoIds.includes(g.videojuegoId))
    return propios.length ? propios : grupos
  }

  const asignar = async (e) => {
    const grupoId = destino[e.id] ?? opciones(e)[0]?.id
    if (!grupoId) return
    setOcupado(e.id)
    try {
      await api.put(`/grupos/estudiantes-sin-asignar/${e.id}`, { grupoId })
      notificar(`${e.codigoEstudiantil} asignado: sus ${e.cantidadPartidas} partida(s) ya aparecen en los informes del grupo`)
      recargar()
      onCambio?.()
    } catch (err) {
      notificar(err.message, 'error')
    } finally {
      setOcupado(null)
    }
  }

  return (
    <Card variant="outlined" sx={{ mb: 2, borderColor: 'warning.main' }}>
      <CardContent>
        <Typography variant="subtitle1" fontWeight={600}>Estudiantes sin asignar ({datos.length})</Typography>
        <Alert severity="warning" sx={{ my: 1 }}>
          Llegaron partidas de estos estudiantes, pero no están inscritos en un grupo del videojuego. Sus partidas están
          guardadas y aparecerán en los informes en cuanto los asigne a un grupo (también ocurre al inscribirlos con el mismo código).
        </Alert>
        <Box sx={{ overflowX: 'auto' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Código</TableCell><TableCell>Nombre reportado</TableCell><TableCell>Videojuego(s)</TableCell>
                <TableCell align="right">Partidas</TableCell><TableCell>Última</TableCell><TableCell sx={{ minWidth: 300 }}>Asignar a</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {datos.map((e) => {
                const lista = opciones(e)
                return (
                  <TableRow key={e.id}>
                    <TableCell>{e.codigoEstudiantil}</TableCell>
                    <TableCell>{e.nombreCompleto}</TableCell>
                    <TableCell>{e.videojuegos ?? '—'}</TableCell>
                    <TableCell align="right">{e.cantidadPartidas}</TableCell>
                    <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatoFecha(e.ultimaPartida)}</TableCell>
                    <TableCell>
                      <Box sx={{ display: 'flex', gap: 1 }}>
                        <TextField select size="small" sx={{ flex: 1, minWidth: 180 }} value={destino[e.id] ?? lista[0]?.id ?? ''}
                          onChange={(ev) => setDestino({ ...destino, [e.id]: ev.target.value })} disabled={!lista.length}>
                          {lista.map((g) => <MenuItem key={g.id} value={g.id}>{g.nombre} ({g.periodoAcademico})</MenuItem>)}
                        </TextField>
                        <Button size="small" variant="outlined" disabled={!lista.length || ocupado === e.id} onClick={() => asignar(e)}>Asignar</Button>
                      </Box>
                    </TableCell>
                  </TableRow>
                )
              })}
            </TableBody>
          </Table>
        </Box>
      </CardContent>
    </Card>
  )
}
