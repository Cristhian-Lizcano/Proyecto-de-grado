import {
  Alert, Box, Button, LinearProgress, MenuItem, Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead,
  TablePagination, TableRow, TextField,
} from '@mui/material'
import { useState } from 'react'
import { api, query } from '../api'
import { EncabezadoPagina, Vacio } from '../components/Comunes'
import { useCargar } from '../components/useCargar'
import { formatoFecha } from '../utilidades'

const ACCIONES = [
  'LOGIN', 'LOGIN_FALLIDO', 'CREAR_USUARIO', 'ACTUALIZAR_USUARIO', 'ACTUALIZAR_PERMISOS', 'CAMBIAR_CONTRASENA',
  'CREAR_VIDEOJUEGO', 'ACTUALIZAR_VIDEOJUEGO', 'REGENERAR_API_KEY', 'ELIMINAR_VIDEOJUEGO',
  'CREAR_GRUPO', 'ACTUALIZAR_GRUPO', 'ELIMINAR_GRUPO', 'AGREGAR_ESTUDIANTE', 'IMPORTAR_ESTUDIANTES', 'ELIMINAR_ESTUDIANTE',
  'CREAR_PLANTILLA', 'ACTUALIZAR_PLANTILLA', 'ELIMINAR_PLANTILLA', 'GENERAR_INFORME',
]
const VACIOS = { usuarioId: '', accion: '', desde: '', hasta: '' }

export default function Auditoria() {
  const [filtros, setFiltros] = useState(VACIOS)
  const [aplicados, setAplicados] = useState(VACIOS)
  const [pagina, setPagina] = useState(0)
  const [tamano, setTamano] = useState(25)
  const { datos: usuarios } = useCargar(() => api.get('/usuarios'))
  const { datos, cargando, error } = useCargar(() => api.get('/auditoria' + query({
    ...aplicados,
    desde: aplicados.desde && `${aplicados.desde}T00:00:00-05:00`,
    hasta: aplicados.hasta && `${aplicados.hasta}T23:59:59-05:00`,
    pagina, tamano,
  })), [aplicados, pagina, tamano])

  const campo = (k) => ({ value: filtros[k], onChange: (e) => setFiltros({ ...filtros, [k]: e.target.value }), size: 'small' })

  return (
    <Box>
      <EncabezadoPagina titulo="Auditoría de uso" descripcion="Registro de las acciones realizadas por los usuarios del prototipo." />
      <Paper variant="outlined" component="form" sx={{ p: 2, mb: 2 }}
        onSubmit={(e) => { e.preventDefault(); setPagina(0); setAplicados(filtros) }}>
        <Stack direction="row" spacing={1.5} useFlexGap sx={{ flexWrap: 'wrap' }}>
          <TextField select label="Usuario" sx={{ minWidth: 220 }} {...campo('usuarioId')}>
            <MenuItem value="">Todos</MenuItem>
            {usuarios?.map((u) => <MenuItem key={u.id} value={u.id}>{u.nombreCompleto}</MenuItem>)}
          </TextField>
          <TextField select label="Acción" sx={{ minWidth: 220 }} {...campo('accion')}>
            <MenuItem value="">Todas</MenuItem>
            {ACCIONES.map((a) => <MenuItem key={a} value={a}>{a}</MenuItem>)}
          </TextField>
          <TextField type="date" label="Desde" slotProps={{ inputLabel: { shrink: true } }} {...campo('desde')} />
          <TextField type="date" label="Hasta" slotProps={{ inputLabel: { shrink: true } }} {...campo('hasta')} />
          <Button type="submit" variant="contained">Filtrar</Button>
        </Stack>
      </Paper>
      {cargando && <LinearProgress />}
      {error && <Alert severity="error">{error}</Alert>}
      {datos && (
        <TableContainer component={Paper} variant="outlined">
          {datos.content.length === 0 ? <Vacio>Sin registros.</Vacio> : (
            <Table size="small">
              <TableHead>
                <TableRow><TableCell>Fecha</TableCell><TableCell>Usuario</TableCell><TableCell>Acción</TableCell>
                  <TableCell>Entidad</TableCell><TableCell>Detalles</TableCell></TableRow>
              </TableHead>
              <TableBody>
                {datos.content.map((r) => (
                  <TableRow key={r.id} hover>
                    <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatoFecha(r.registradoEl)}</TableCell>
                    <TableCell>{r.usuarioNombre ?? '(desconocido)'}</TableCell>
                    <TableCell>{r.accion}</TableCell>
                    <TableCell>{r.entidadAfectada}</TableCell>
                    <TableCell sx={{ fontFamily: 'monospace', fontSize: 12 }}>{JSON.stringify(r.detalles)}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
          <TablePagination component="div" count={datos.page.totalElements} page={pagina} rowsPerPage={tamano}
            onPageChange={(_, p) => setPagina(p)} onRowsPerPageChange={(e) => { setTamano(+e.target.value); setPagina(0) }}
            rowsPerPageOptions={[25, 50, 100]} labelRowsPerPage="Filas por página"
            labelDisplayedRows={({ from, to, count }) => `${from}–${to} de ${count}`} />
        </TableContainer>
      )}
    </Box>
  )
}
