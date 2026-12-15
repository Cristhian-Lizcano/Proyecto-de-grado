import {
  Alert, Box, Button, Stack, Table, TableBody, TableCell, TableHead, TableRow, TextField, Typography,
} from '@mui/material'
import { useState } from 'react'
import { api } from '../api'
import { LIMITE_NOMBRE, formatoFecha } from '../utilidades'
import { Vacio } from './Comunes'
import { useNotificar } from './Notificaciones'

/**
 * Estudiantes que ya jugaron el videojuego del grupo sin estar inscritos. Sus partidas están guardadas, pero no
 * aparecen en los informes hasta asignarlos a un grupo.
 */
export default function SinAsignar({ grupo, pendientes, onCambio }) {
  const notificar = useNotificar()
  const [nombres, setNombres] = useState({})
  const [ocupado, setOcupado] = useState(null)

  const nombreDe = (e) => nombres[e.id] ?? e.nombreCompleto ?? ''

  const enviar = (e) => api.put(`/grupos/estudiantes-sin-asignar/${e.id}`,
    { grupoId: grupo.id, nombreCompleto: nombreDe(e).trim() || undefined })

  const asignar = async (e) => {
    setOcupado(e.id)
    try {
      await enviar(e)
      notificar(`${e.codigoEstudiantil} asignado a ${grupo.nombre}: sus partidas ya cuentan en los informes`)
    } catch (err) {
      notificar(err.message, 'error')
    } finally {
      setOcupado(null)
      onCambio()
    }
  }

  const asignarTodos = async () => {
    setOcupado('todos')
    let hechos = 0
    let ultimoError = null
    for (const e of pendientes) {
      try {
        await enviar(e)
        hechos++
      } catch (err) {
        ultimoError = err.message
      }
    }
    setOcupado(null)
    onCambio()
    if (ultimoError) notificar(`${hechos} asignados; ${pendientes.length - hechos} no se pudieron asignar: ${ultimoError}`, 'warning')
    else notificar(`${hechos} estudiante(s) asignados a ${grupo.nombre}`)
  }

  return (
    <Box>
      <Alert severity="info" icon={false} sx={{ mb: 2 }}>
        <Typography variant="body2" fontWeight={600} gutterBottom>¿Qué es un estudiante sin asignar?</Typography>
        <Typography variant="body2" component="div">
          Es alguien que ya jugó <b>{grupo.videojuegoNombre}</b>, pero cuyo código no está inscrito en ningún grupo de
          ese videojuego. Suele pasar cuando juega antes de ser inscrito o escribe mal su código.
          <Box component="ul" sx={{ pl: 2.5, my: 0.5 }}>
            <li>Sus partidas <b>están guardadas</b>, pero no aparecen en los informes de ningún grupo.</li>
            <li>Si es de este grupo, pulse <b>Asignar</b>: sus partidas empiezan a contar en los informes.</li>
            <li>Si no lo reconoce, déjelo: puede ser de otro grupo o un código mal escrito.</li>
          </Box>
        </Typography>
      </Alert>
      {!pendientes.length && <Vacio>No hay estudiantes sin asignar en este videojuego.</Vacio>}
      {pendientes.length > 0 && (
        <>
          <Stack direction="row" justifyContent="flex-end" sx={{ mb: 1 }}>
            <Button size="small" variant="outlined" disabled={ocupado !== null} onClick={asignarTodos}>
              Asignar los {pendientes.length} a este grupo
            </Button>
          </Stack>
          <Box sx={{ overflowX: 'auto' }}>
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell>Código</TableCell><TableCell sx={{ minWidth: 220 }}>Nombre</TableCell>
                  <TableCell align="right">Partidas</TableCell><TableCell>Última partida</TableCell><TableCell />
                </TableRow>
              </TableHead>
              <TableBody>
                {pendientes.map((e) => (
                  <TableRow key={e.id}>
                    <TableCell sx={{ fontFamily: 'monospace' }}>{e.codigoEstudiantil}</TableCell>
                    <TableCell>
                      <TextField size="small" variant="standard" fullWidth value={nombreDe(e)}
                        onChange={(ev) => setNombres({ ...nombres, [e.id]: ev.target.value })}
                        slotProps={{ htmlInput: { maxLength: LIMITE_NOMBRE, 'aria-label': `Nombre de ${e.codigoEstudiantil}` } }} />
                    </TableCell>
                    <TableCell align="right">{e.cantidadPartidas}</TableCell>
                    <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatoFecha(e.ultimaPartida)}</TableCell>
                    <TableCell align="right">
                      <Button size="small" variant="contained" disabled={ocupado !== null} onClick={() => asignar(e)}>Asignar</Button>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </Box>
          <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
            El nombre es el que reportó el videojuego; puede corregirlo antes de asignar.
          </Typography>
        </>
      )}
    </Box>
  )
}
