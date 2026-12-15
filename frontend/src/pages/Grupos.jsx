import AddIcon from '@mui/icons-material/Add'
import DeleteIcon from '@mui/icons-material/DeleteOutlined'
import UploadIcon from '@mui/icons-material/UploadFile'
import {
  Alert, Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, IconButton, LinearProgress, List,
  ListItemButton, ListItemText, MenuItem, Paper, Stack, Table, TableBody, TableCell, TableHead, TableRow, TextField, Typography,
} from '@mui/material'
import { useEffect, useState } from 'react'
import { api } from '../api'
import { useAuth } from '../auth'
import { DialogoConfirmar, EncabezadoPagina, Vacio } from '../components/Comunes'
import { useNotificar } from '../components/Notificaciones'
import SinAsignar from '../components/SinAsignar'
import { useCargar } from '../components/useCargar'
import { leerCsvEstudiantes } from '../utilidades'

export default function Grupos() {
  const { esAdmin } = useAuth()
  const notificar = useNotificar()
  const { datos: grupos, cargando, error, recargar } = useCargar(() => api.get('/grupos'))
  const [seleccionado, setSeleccionado] = useState(null)
  const [editando, setEditando] = useState(null)
  const [confirmar, setConfirmar] = useState(null)

  useEffect(() => {
    if (grupos?.length && !grupos.some((g) => g.id === seleccionado)) setSeleccionado(grupos[0].id)
  }, [grupos, seleccionado])

  const grupo = grupos?.find((g) => g.id === seleccionado)

  const guardarGrupo = async (g) => {
    try {
      const cuerpo = { nombre: g.nombre, periodoAcademico: g.periodoAcademico, tutorId: g.tutorId, videojuegoId: g.videojuegoId }
      const r = g.id ? await api.put(`/grupos/${g.id}`, cuerpo) : await api.post('/grupos', cuerpo)
      notificar(g.id ? 'Grupo actualizado' : 'Grupo creado')
      setEditando(null)
      setSeleccionado(r.id)
      recargar()
    } catch (e) {
      notificar(e.message, 'error')
    }
  }

  const eliminarGrupo = async () => {
    const g = confirmar
    setConfirmar(null)
    try {
      await api.del(`/grupos/${g.id}`)
      notificar('Grupo eliminado')
      recargar()
    } catch (e) {
      notificar(e.message, 'error')
    }
  }

  return (
    <Box>
      <EncabezadoPagina titulo="Grupos y estudiantes"
        descripcion="Cada grupo académico tiene un tutor y un videojuego asignado. El videojuego identifica al estudiante por su código estudiantil; si llega un código que no está inscrito, la partida se guarda y el estudiante queda «sin asignar»."
        acciones={esAdmin && <Button variant="contained" startIcon={<AddIcon />}
          onClick={() => setEditando({ nombre: '', periodoAcademico: '', tutorId: '', videojuegoId: '' })}>Nuevo grupo</Button>} />
      {cargando && <LinearProgress />}
      {error && <Alert severity="error">{error}</Alert>}
      {grupos && <SinAsignar key={grupos.map((g) => g.cantidadEstudiantes).join()} grupos={grupos} onCambio={recargar} />}
      {grupos?.length === 0 && <Vacio>{esAdmin ? 'No hay grupos. Cree uno para empezar.' : 'No tiene grupos asignados. Solicítelo al administrador.'}</Vacio>}
      {grupos?.length > 0 && (
        <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: '300px 1fr' }, gap: 2 }}>
          <Paper variant="outlined">
            <List dense>
              {grupos.map((g) => (
                <ListItemButton key={g.id} selected={g.id === seleccionado} onClick={() => setSeleccionado(g.id)}>
                  <ListItemText primary={`${g.nombre} (${g.periodoAcademico})`}
                    secondary={`${g.videojuegoNombre} · ${g.cantidadEstudiantes} estudiantes`} />
                </ListItemButton>
              ))}
            </List>
          </Paper>
          {grupo && (
            <Paper variant="outlined" sx={{ p: 2 }}>
              <Stack direction="row" alignItems="flex-start" spacing={1} sx={{ mb: 2, flexWrap: 'wrap' }}>
                <Box sx={{ flex: 1 }}>
                  <Typography variant="h6">{grupo.nombre}</Typography>
                  <Stack direction="row" spacing={1} sx={{ mt: 0.5, flexWrap: 'wrap' }}>
                    <Chip size="small" label={`Periodo ${grupo.periodoAcademico}`} />
                    <Chip size="small" label={`Tutor: ${grupo.tutorNombre}`} />
                    <Chip size="small" color="primary" variant="outlined" label={grupo.videojuegoNombre} />
                  </Stack>
                </Box>
                {esAdmin && <>
                  <Button size="small" onClick={() => setEditando(grupo)}>Editar</Button>
                  <Button size="small" color="error" onClick={() => setConfirmar(grupo)}>Eliminar</Button>
                </>}
              </Stack>
              <Estudiantes grupo={grupo} onCambio={recargar} />
            </Paper>
          )}
        </Box>
      )}
      {editando && <DialogoGrupo inicial={editando} onCerrar={() => setEditando(null)} onGuardar={guardarGrupo} />}
      <DialogoConfirmar abierto={!!confirmar} peligro titulo="Eliminar grupo" textoConfirmar="Eliminar"
        mensaje={`Se eliminará «${confirmar?.nombre}» con sus estudiantes. Solo es posible si no hay partidas registradas.`}
        onConfirmar={eliminarGrupo} onCancelar={() => setConfirmar(null)} />
    </Box>
  )
}

function Estudiantes({ grupo, onCambio }) {
  const notificar = useNotificar()
  const { datos, cargando, recargar } = useCargar(() => api.get(`/grupos/${grupo.id}/estudiantes`), [grupo.id])
  const [nuevo, setNuevo] = useState({ codigoEstudiantil: '', nombreCompleto: '' })
  const [csv, setCsv] = useState(null)

  const actualizar = () => { recargar(); onCambio() }

  const agregar = async (e) => {
    e.preventDefault()
    try {
      await api.post(`/grupos/${grupo.id}/estudiantes`, nuevo)
      setNuevo({ codigoEstudiantil: '', nombreCompleto: '' })
      notificar('Estudiante inscrito')
      actualizar()
    } catch (err) {
      notificar(err.message, 'error')
    }
  }

  const quitar = async (est) => {
    try {
      await api.del(`/grupos/${grupo.id}/estudiantes/${est.id}`)
      notificar('Estudiante retirado')
      actualizar()
    } catch (err) {
      notificar(err.message, 'error')
    }
  }

  const importar = async () => {
    const estudiantes = leerCsvEstudiantes(csv)
    if (!estudiantes.length) return notificar('No se encontraron filas válidas (código;nombre)', 'warning')
    try {
      const r = await api.post(`/grupos/${grupo.id}/estudiantes/importar`, { estudiantes })
      notificar(`${r.creados} inscritos, ${r.omitidos} omitidos (duplicados)`)
      setCsv(null)
      actualizar()
    } catch (err) {
      notificar(err.message, 'error')
    }
  }

  const leerArchivo = (e) => {
    const f = e.target.files?.[0]
    if (f) f.text().then(setCsv)
    e.target.value = ''
  }

  return (
    <Box>
      <Stack component="form" onSubmit={agregar} direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ mb: 2 }}>
        <TextField size="small" label="Código estudiantil" required value={nuevo.codigoEstudiantil}
          onChange={(e) => setNuevo({ ...nuevo, codigoEstudiantil: e.target.value })} />
        <TextField size="small" label="Nombre completo" required sx={{ flex: 1 }} value={nuevo.nombreCompleto}
          onChange={(e) => setNuevo({ ...nuevo, nombreCompleto: e.target.value })} />
        <Button type="submit" variant="contained" startIcon={<AddIcon />}>Inscribir</Button>
        <Button component="label" startIcon={<UploadIcon />}>
          CSV<input hidden type="file" accept=".csv,.txt" onChange={leerArchivo} />
        </Button>
      </Stack>
      {cargando && <LinearProgress />}
      {datos?.length === 0 && <Vacio>El grupo no tiene estudiantes inscritos.</Vacio>}
      {datos?.length > 0 && (
        <Table size="small">
          <TableHead><TableRow><TableCell>Código</TableCell><TableCell>Nombre</TableCell><TableCell /></TableRow></TableHead>
          <TableBody>
            {datos.map((e) => (
              <TableRow key={e.id} hover>
                <TableCell sx={{ fontFamily: 'monospace' }}>{e.codigoEstudiantil}</TableCell>
                <TableCell>{e.nombreCompleto}</TableCell>
                <TableCell align="right">
                  <IconButton size="small" aria-label="Retirar" onClick={() => quitar(e)}><DeleteIcon fontSize="small" /></IconButton>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      <Dialog open={csv !== null} onClose={() => setCsv(null)} maxWidth="sm" fullWidth>
        <DialogTitle>Importar estudiantes</DialogTitle>
        <DialogContent>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
            Una fila por estudiante: <code>código;nombre completo</code>. Se omiten encabezados y duplicados.
          </Typography>
          <TextField multiline minRows={8} fullWidth value={csv ?? ''} onChange={(e) => setCsv(e.target.value)}
            slotProps={{ input: { sx: { fontFamily: 'monospace', fontSize: 13 } } }} />
          <Typography variant="caption">{leerCsvEstudiantes(csv ?? '').length} fila(s) válidas</Typography>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setCsv(null)}>Cancelar</Button>
          <Button variant="contained" onClick={importar}>Importar</Button>
        </DialogActions>
      </Dialog>
    </Box>
  )
}

function DialogoGrupo({ inicial, onCerrar, onGuardar }) {
  const [g, setG] = useState(inicial)
  const { datos } = useCargar(async () => {
    const [tutores, videojuegos] = await Promise.all([api.get('/usuarios/tutores'), api.get('/videojuegos')])
    return { tutores, videojuegos }
  })
  const campo = (k) => ({ value: g[k] ?? '', onChange: (e) => setG({ ...g, [k]: e.target.value }), fullWidth: true })
  return (
    <Dialog open onClose={onCerrar} maxWidth="xs" fullWidth>
      <DialogTitle>{g.id ? 'Editar grupo' : 'Nuevo grupo'}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          <TextField label="Nombre" {...campo('nombre')} />
          <TextField label="Periodo académico" placeholder="2026-2" {...campo('periodoAcademico')} />
          <TextField select label="Tutor" {...campo('tutorId')} helperText={datos?.tutores.length === 0 ? 'Primero cree un usuario con rol Tutor' : ''}>
            {datos?.tutores.map((t) => <MenuItem key={t.id} value={t.id}>{t.nombreCompleto}</MenuItem>)}
          </TextField>
          <TextField select label="Videojuego" {...campo('videojuegoId')}>
            {datos?.videojuegos.map((v) => <MenuItem key={v.id} value={v.id}>{v.nombre}</MenuItem>)}
          </TextField>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onCerrar}>Cancelar</Button>
        <Button variant="contained" onClick={() => onGuardar(g)}>Guardar</Button>
      </DialogActions>
    </Dialog>
  )
}
