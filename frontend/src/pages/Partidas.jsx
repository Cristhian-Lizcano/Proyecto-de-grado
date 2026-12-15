import {
  Alert, Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, LinearProgress, MenuItem, Paper, Stack, Table,
  TableBody, TableCell, TableContainer, TableHead, TablePagination, TableRow, TextField, Tooltip, Typography,
} from '@mui/material'
import { useState } from 'react'
import { api, query } from '../api'
import { EncabezadoPagina, Vacio } from '../components/Comunes'
import { useCargar } from '../components/useCargar'
import { formatoDuracion, formatoFecha } from '../utilidades'

const FILTROS_INICIALES = { videojuegoId: '', grupoId: '', codigoEstudiantil: '', estado: '', sinAsignar: '', desde: '', hasta: '' }
const fechaIso = (d, fin) => (d ? `${d}T${fin ? '23:59:59' : '00:00:00'}-05:00` : '')

export default function Partidas() {
  const [filtros, setFiltros] = useState(FILTROS_INICIALES)
  const [aplicados, setAplicados] = useState(FILTROS_INICIALES)
  const [pagina, setPagina] = useState(0)
  const [tamano, setTamano] = useState(25)
  const [detalle, setDetalle] = useState(null)

  const { datos: opciones } = useCargar(async () => {
    const [videojuegos, grupos] = await Promise.all([api.get('/videojuegos'), api.get('/grupos')])
    return { videojuegos, grupos }
  })
  const { datos, cargando, error } = useCargar(
    () => api.get('/partidas' + query({
      ...aplicados, desde: fechaIso(aplicados.desde), hasta: fechaIso(aplicados.hasta, true), pagina, tamano,
    })),
    [aplicados, pagina, tamano],
  )

  const campo = (k) => ({ value: filtros[k], onChange: (e) => setFiltros({ ...filtros, [k]: e.target.value }), size: 'small' })
  const buscar = (e) => { e.preventDefault(); setPagina(0); setAplicados(filtros) }

  return (
    <Box>
      <EncabezadoPagina titulo="Resultados de partidas" descripcion="Partidas leídas de las APIs de los videojuegos o enviadas por ellos, con su telemetría detallada." />
      <Paper variant="outlined" component="form" onSubmit={buscar} sx={{ p: 2, mb: 2 }}>
        <Stack direction="row" spacing={1.5} useFlexGap sx={{ flexWrap: 'wrap' }}>
          <TextField select label="Videojuego" sx={{ minWidth: 200 }} {...campo('videojuegoId')}>
            <MenuItem value="">Todos</MenuItem>
            {opciones?.videojuegos.map((v) => <MenuItem key={v.id} value={v.id}>{v.nombre}</MenuItem>)}
          </TextField>
          <TextField select label="Grupo" sx={{ minWidth: 200 }} {...campo('grupoId')}>
            <MenuItem value="">Todos</MenuItem>
            {opciones?.grupos.map((g) => <MenuItem key={g.id} value={g.id}>{g.nombre} ({g.periodoAcademico})</MenuItem>)}
          </TextField>
          <TextField select label="Inscripción" sx={{ minWidth: 170 }} {...campo('sinAsignar')}>
            <MenuItem value="">Todas</MenuItem>
            <MenuItem value="true">Solo sin asignar</MenuItem>
          </TextField>
          <TextField label="Código estudiantil" {...campo('codigoEstudiantil')} />
          <TextField select label="Estado" sx={{ minWidth: 150 }} {...campo('estado')}>
            <MenuItem value="">Todos</MenuItem>
            <MenuItem value="COMPLETADA">Completada</MenuItem>
            <MenuItem value="ABANDONADA">Abandonada</MenuItem>
          </TextField>
          <TextField type="date" label="Desde" slotProps={{ inputLabel: { shrink: true } }} {...campo('desde')} />
          <TextField type="date" label="Hasta" slotProps={{ inputLabel: { shrink: true } }} {...campo('hasta')} />
          <Button type="submit" variant="contained">Buscar</Button>
          <Button onClick={() => { setFiltros(FILTROS_INICIALES); setAplicados(FILTROS_INICIALES); setPagina(0) }}>Limpiar</Button>
        </Stack>
      </Paper>
      {cargando && <LinearProgress />}
      {error && <Alert severity="error">{error}</Alert>}
      {datos && (
        <TableContainer component={Paper} variant="outlined">
          {datos.content.length === 0 ? <Vacio>No hay partidas con esos filtros.</Vacio> : (
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell>Inicio</TableCell><TableCell>Estudiante</TableCell><TableCell>Grupo</TableCell>
                  <TableCell>Videojuego</TableCell><TableCell>Duración</TableCell><TableCell>Estado</TableCell>
                  <TableCell>Métricas</TableCell><TableCell align="right">Eventos</TableCell><TableCell>Origen</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {datos.content.map((p) => (
                  <TableRow key={p.id} hover sx={{ cursor: 'pointer' }} onClick={() => setDetalle(p.id)}>
                    <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatoFecha(p.iniciadaEl)}</TableCell>
                    <TableCell>{p.estudianteNombre}<Typography variant="caption" display="block" color="text.secondary">{p.codigoEstudiantil}</Typography></TableCell>
                    <TableCell>{p.grupoNombre ?? <Chip size="small" color="warning" label="Sin asignar" />}</TableCell>
                    <TableCell>{p.videojuegoNombre}</TableCell>
                    <TableCell>{formatoDuracion(p.duracionSegundos)}</TableCell>
                    <TableCell><Chip size="small" color={p.estado === 'COMPLETADA' ? 'success' : 'warning'} variant="outlined" label={p.estado} /></TableCell>
                    <TableCell><Metricas valores={p.metricasResumen} max={3} /></TableCell>
                    <TableCell align="right">{p.cantidadEventos}</TableCell>
                    <TableCell>
                      <Tooltip title={p.origen === 'API' ? `Leída de la API del videojuego (id ${p.idOrigen})` : 'Enviada por el videojuego con su API key'}>
                        <Chip size="small" variant="outlined" label={p.origen === 'API' ? 'API' : 'Envío'} />
                      </Tooltip>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
          <TablePagination component="div" count={datos.page.totalElements} page={pagina} rowsPerPage={tamano}
            onPageChange={(_, p) => setPagina(p)} onRowsPerPageChange={(e) => { setTamano(+e.target.value); setPagina(0) }}
            rowsPerPageOptions={[10, 25, 50, 100]} labelRowsPerPage="Filas por página"
            labelDisplayedRows={({ from, to, count }) => `${from}–${to} de ${count}`} />
        </TableContainer>
      )}
      {detalle && <DetallePartida id={detalle} onCerrar={() => setDetalle(null)} />}
    </Box>
  )
}

function Metricas({ valores, max }) {
  const entradas = Object.entries(valores ?? {})
  return (
    <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: 'wrap' }}>
      {entradas.slice(0, max ?? entradas.length).map(([k, v]) => <Chip key={k} size="small" label={`${k}: ${String(v)}`} />)}
      {max && entradas.length > max && <Chip size="small" variant="outlined" label={`+${entradas.length - max}`} />}
    </Stack>
  )
}

function DetallePartida({ id, onCerrar }) {
  const { datos, cargando, error } = useCargar(() => api.get(`/partidas/${id}`), [id])
  const p = datos?.partida
  return (
    <Dialog open onClose={onCerrar} maxWidth="md" fullWidth>
      <DialogTitle>Detalle de partida</DialogTitle>
      <DialogContent dividers>
        {cargando && <LinearProgress />}
        {error && <Alert severity="error">{error}</Alert>}
        {p && (
          <Stack spacing={2}>
            <Box>
              <Typography variant="subtitle1" fontWeight={600}>{p.estudianteNombre} ({p.codigoEstudiantil})</Typography>
              <Typography variant="body2" color="text.secondary">
                {p.videojuegoNombre} · {p.grupoNombre ?? 'Sin grupo asignado'} · {formatoFecha(p.iniciadaEl)} → {formatoFecha(p.finalizadaEl)} · {formatoDuracion(p.duracionSegundos)} · {p.estado}
              </Typography>
              <Typography variant="caption" color="text.secondary" sx={{ fontFamily: 'monospace' }}>{p.id}</Typography>
            </Box>
            <Box>
              <Typography variant="subtitle2" gutterBottom>Métricas de resumen</Typography>
              <Metricas valores={p.metricasResumen} />
            </Box>
            <Box>
              <Typography variant="subtitle2" gutterBottom>Eventos de telemetría ({datos.eventos.length})</Typography>
              {datos.eventos.length === 0 ? <Vacio>La partida no incluye eventos.</Vacio> : (
                <Table size="small">
                  <TableHead><TableRow><TableCell>Momento</TableCell><TableCell>Tipo</TableCell><TableCell>Datos</TableCell></TableRow></TableHead>
                  <TableBody>
                    {datos.eventos.map((e) => (
                      <TableRow key={e.id}>
                        <TableCell sx={{ whiteSpace: 'nowrap' }}>{new Date(e.ocurridoEl).toLocaleTimeString('es-CO')}</TableCell>
                        <TableCell><Chip size="small" label={e.tipoEvento} /></TableCell>
                        <TableCell sx={{ fontFamily: 'monospace', fontSize: 12 }}>{JSON.stringify(e.datosEvento)}</TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              )}
            </Box>
          </Stack>
        )}
      </DialogContent>
      <DialogActions><Button onClick={onCerrar}>Cerrar</Button></DialogActions>
    </Dialog>
  )
}
