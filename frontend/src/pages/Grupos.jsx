import AddIcon from '@mui/icons-material/Add'
import DeleteIcon from '@mui/icons-material/DeleteOutlined'
import EditIcon from '@mui/icons-material/EditOutlined'
import GroupsIcon from '@mui/icons-material/GroupsOutlined'
import PersonAddIcon from '@mui/icons-material/PersonAddAlt1'
import SearchIcon from '@mui/icons-material/Search'
import GameIcon from '@mui/icons-material/SportsEsportsOutlined'
import {
  Alert, Box, Button, Card, CardActionArea, Chip, Dialog, DialogActions, DialogContent, DialogContentText, DialogTitle,
  IconButton, InputAdornment, LinearProgress, MenuItem, Paper, Stack, Tab, Table, TableBody, TableCell, TableHead, TableRow,
  Tabs, TextField, Tooltip, Typography,
} from '@mui/material'
import { useEffect, useMemo, useState } from 'react'
import { api } from '../api'
import { useAuth } from '../auth'
import { DialogoConfirmar, EncabezadoPagina, Vacio } from '../components/Comunes'
import InscribirEstudiantes from '../components/InscribirEstudiantes'
import { useNotificar } from '../components/Notificaciones'
import SinAsignar from '../components/SinAsignar'
import { useCargar } from '../components/useCargar'
import { LIMITE_CODIGO, LIMITE_NOMBRE, formatoFecha } from '../utilidades'

const sinTildes = (t) => (t ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase()

export default function Grupos() {
  const { esAdmin } = useAuth()
  const notificar = useNotificar()
  const { datos: grupos, cargando, error, recargar: recargarGrupos } = useCargar(() => api.get('/grupos'))
  const { datos: sinAsignar, recargar: recargarPendientes } = useCargar(() => api.get('/grupos/estudiantes-sin-asignar'))
  const [seleccionado, setSeleccionado] = useState(null)
  const [pestana, setPestana] = useState('estudiantes')
  const [busqueda, setBusqueda] = useState('')
  const [editando, setEditando] = useState(null)
  const [confirmar, setConfirmar] = useState(null)

  const recargar = () => { recargarGrupos(); recargarPendientes() }

  useEffect(() => {
    if (grupos?.length && !grupos.some((g) => g.id === seleccionado)) setSeleccionado(grupos[0].id)
  }, [grupos, seleccionado])

  const grupo = grupos?.find((g) => g.id === seleccionado)

  /** Pendientes que jugaron el videojuego de un grupo: son los que ese grupo puede recibir. */
  const pendientesDe = (g) => (sinAsignar ?? []).filter((e) => e.videojuegoIds.includes(g.videojuegoId))
  const pendientes = grupo ? pendientesDe(grupo) : []

  /** Videojuegos con partidas pendientes que no tienen ningún grupo donde asignarlas. */
  const juegosSinGrupo = useMemo(() => {
    if (!grupos || !sinAsignar) return []
    const conGrupo = new Set(grupos.map((g) => g.videojuegoId))
    const huerfanos = sinAsignar.filter((e) => e.videojuegoIds.length && !e.videojuegoIds.some((id) => conGrupo.has(id)))
    return [...new Set(huerfanos.flatMap((e) => (e.videojuegos ?? '').split(', ')).filter(Boolean))]
  }, [grupos, sinAsignar])

  const visibles = (grupos ?? []).filter((g) => {
    const q = sinTildes(busqueda.trim())
    return !q || [g.nombre, g.periodoAcademico, g.videojuegoNombre, g.tutorNombre].some((t) => sinTildes(t).includes(q))
  })

  const elegir = (id) => {
    setSeleccionado(id)
    setPestana('estudiantes')
  }

  const guardarGrupo = async (g) => {
    try {
      const cuerpo = { nombre: g.nombre, periodoAcademico: g.periodoAcademico, tutorId: g.tutorId, videojuegoId: g.videojuegoId }
      const r = g.id ? await api.put(`/grupos/${g.id}`, cuerpo) : await api.post('/grupos', cuerpo)
      notificar(g.id ? 'Grupo actualizado' : 'Grupo creado. Ahora inscriba a sus estudiantes')
      setEditando(null)
      elegir(r.id)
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
        descripcion="Elija un grupo para ver e inscribir a sus estudiantes. El videojuego reconoce a cada estudiante por su código estudiantil."
        acciones={esAdmin && <Button variant="contained" startIcon={<AddIcon />}
          onClick={() => setEditando({ nombre: '', periodoAcademico: '', tutorId: '', videojuegoId: '' })}>Nuevo grupo</Button>} />
      {cargando && !grupos && <LinearProgress />}
      {error && <Alert severity="error">{error}</Alert>}
      {esAdmin && juegosSinGrupo.length > 0 && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          Hay partidas guardadas de <b>{juegosSinGrupo.join(', ')}</b> sin ningún grupo donde asignarlas. Cree un grupo
          con ese videojuego para que su tutor pueda verlas.
        </Alert>
      )}
      {grupos?.length === 0 && <Vacio>{esAdmin ? 'No hay grupos. Cree uno con «Nuevo grupo» para empezar.' : 'No tiene grupos asignados. Solicítelo al administrador.'}</Vacio>}
      {grupos?.length > 0 && (
        <>
          {grupos.length > 6 && (
            <TextField size="small" placeholder="Buscar grupo, periodo o videojuego" value={busqueda} sx={{ mb: 2, width: { xs: '100%', sm: 340 } }}
              onChange={(e) => setBusqueda(e.target.value)}
              slotProps={{ input: { startAdornment: <InputAdornment position="start"><SearchIcon fontSize="small" /></InputAdornment> },
                htmlInput: { 'aria-label': 'Buscar grupo' } }} />
          )}
          <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(260px, 1fr))', gap: 2, mb: 3 }}>
            {visibles.map((g) => (
              <TarjetaGrupo key={g.id} grupo={g} activo={g.id === seleccionado} verTutor={esAdmin}
                pendientes={pendientesDe(g).length} onClick={() => elegir(g.id)} />
            ))}
          </Box>
          {!visibles.length && <Vacio>Ningún grupo coincide con la búsqueda.</Vacio>}
          {grupo && (
            <Paper variant="outlined">
              <Stack direction="row" alignItems="flex-start" spacing={1} sx={{ p: 2, pb: 1, flexWrap: 'wrap' }}>
                <Box sx={{ flex: 1, minWidth: 220 }}>
                  <Typography variant="h6" component="h2">{grupo.nombre}</Typography>
                  <Typography variant="body2" color="text.secondary">
                    Periodo {grupo.periodoAcademico} · {grupo.videojuegoNombre} · Tutor: {grupo.tutorNombre}
                  </Typography>
                </Box>
                {esAdmin && <>
                  <Button size="small" startIcon={<EditIcon />} onClick={() => setEditando(grupo)}>Editar grupo</Button>
                  <Button size="small" color="error" startIcon={<DeleteIcon />} onClick={() => setConfirmar(grupo)}>Eliminar</Button>
                </>}
              </Stack>
              <Tabs value={pestana} onChange={(_, v) => setPestana(v)} sx={{ px: 2, borderBottom: 1, borderColor: 'divider' }}>
                <Tab value="estudiantes" label={`Estudiantes (${grupo.cantidadEstudiantes})`} />
                <Tab value="pendientes" label={
                  <Stack direction="row" spacing={1} alignItems="center">
                    <span>Sin asignar</span>
                    {pendientes.length > 0 && <Chip size="small" color="warning" label={pendientes.length} />}
                  </Stack>} />
              </Tabs>
              <Box sx={{ p: 2 }}>
                {pestana === 'estudiantes' && (
                  <Estudiantes key={grupo.id} grupo={grupo} pendientes={pendientes} onCambio={recargar}
                    onVerPendientes={() => setPestana('pendientes')} />
                )}
                {pestana === 'pendientes' && <SinAsignar key={grupo.id} grupo={grupo} pendientes={pendientes} onCambio={recargar} />}
              </Box>
            </Paper>
          )}
        </>
      )}
      {editando && <DialogoGrupo inicial={editando} onCerrar={() => setEditando(null)} onGuardar={guardarGrupo} />}
      <DialogoConfirmar abierto={!!confirmar} peligro titulo="Eliminar grupo" textoConfirmar="Eliminar"
        mensaje={`Se eliminará «${confirmar?.nombre}» con sus estudiantes. Solo es posible si no hay partidas registradas.`}
        onConfirmar={eliminarGrupo} onCancelar={() => setConfirmar(null)} />
    </Box>
  )
}

function TarjetaGrupo({ grupo, activo, verTutor, pendientes, onClick }) {
  return (
    <Card variant="outlined" sx={{ borderColor: activo ? 'primary.main' : 'divider', borderWidth: activo ? 2 : 1, m: activo ? 0 : '1px' }}>
      <CardActionArea onClick={onClick} aria-pressed={activo} sx={{ p: 2, height: '100%', display: 'block' }}>
        <Stack direction="row" spacing={1} alignItems="flex-start" justifyContent="space-between">
          <Typography variant="subtitle1" fontWeight={600} sx={{ lineHeight: 1.3 }}>{grupo.nombre}</Typography>
          <Chip size="small" label={grupo.periodoAcademico} />
        </Stack>
        <Stack direction="row" spacing={0.75} alignItems="center" sx={{ mt: 1, color: 'text.secondary' }}>
          <GameIcon sx={{ fontSize: 18 }} />
          <Typography variant="body2" noWrap>{grupo.videojuegoNombre}</Typography>
        </Stack>
        {verTutor && <Typography variant="body2" color="text.secondary" noWrap sx={{ mt: 0.5 }}>Tutor: {grupo.tutorNombre}</Typography>}
        <Stack direction="row" spacing={1} alignItems="center" sx={{ mt: 1.5, flexWrap: 'wrap', rowGap: 0.5 }}>
          <Stack direction="row" spacing={0.75} alignItems="center">
            <GroupsIcon sx={{ fontSize: 18 }} color="action" />
            <Typography variant="body2">{grupo.cantidadEstudiantes} estudiante{grupo.cantidadEstudiantes === 1 ? '' : 's'}</Typography>
          </Stack>
          {pendientes > 0 && <Chip size="small" color="warning" variant="outlined" label={`${pendientes} sin asignar`} />}
        </Stack>
      </CardActionArea>
    </Card>
  )
}

function Estudiantes({ grupo, pendientes, onCambio, onVerPendientes }) {
  const notificar = useNotificar()
  const { datos, cargando, error, recargar } = useCargar(() => api.get(`/grupos/${grupo.id}/estudiantes`), [grupo.id])
  const [busqueda, setBusqueda] = useState('')
  const [inscribiendo, setInscribiendo] = useState(false)
  const [editando, setEditando] = useState(null)
  const [retirando, setRetirando] = useState(null)

  const actualizar = () => { recargar(); onCambio() }

  const q = sinTildes(busqueda.trim())
  const visibles = (datos ?? []).filter((e) => !q || sinTildes(e.nombreCompleto).includes(q) || e.codigoEstudiantil.toLowerCase().includes(q))

  const retirar = async () => {
    const est = retirando
    setRetirando(null)
    try {
      await api.del(`/grupos/${grupo.id}/estudiantes/${est.id}`)
      notificar(`${est.nombreCompleto} fue retirado del grupo`)
      actualizar()
    } catch (err) {
      notificar(err.message, 'error')
    }
  }

  const guardar = async (est) => {
    try {
      await api.put(`/grupos/${grupo.id}/estudiantes/${est.id}`,
        { codigoEstudiantil: est.codigoEstudiantil.trim(), nombreCompleto: est.nombreCompleto.trim() })
      notificar('Estudiante actualizado')
      setEditando(null)
      actualizar()
    } catch (err) {
      notificar(err.message, 'error')
    }
  }

  return (
    <Box>
      {pendientes.length > 0 && (
        <Alert severity="warning" sx={{ mb: 2 }} action={<Button color="inherit" size="small" onClick={onVerPendientes}>Revisar</Button>}>
          {pendientes.length === 1 ? 'Hay 1 estudiante que ya jugó' : `Hay ${pendientes.length} estudiantes que ya jugaron`} este
          videojuego sin estar inscrito{pendientes.length === 1 ? '' : 's'}. Sus partidas no aparecen en los informes hasta asignarlos.
        </Alert>
      )}
      {error && <Alert severity="error">{error}</Alert>}
      {cargando && !datos && <LinearProgress />}
      {datos?.length === 0 && (
        <Box sx={{ py: 5, textAlign: 'center' }}>
          <Typography variant="subtitle1" fontWeight={600}>Este grupo aún no tiene estudiantes</Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5, mb: 2, maxWidth: 520, mx: 'auto' }}>
            Inscríbalos pegando la lista del curso desde Excel, subiendo un archivo o uno a uno. Solo necesita el código
            estudiantil y el nombre.
          </Typography>
          <Button variant="contained" startIcon={<PersonAddIcon />} onClick={() => setInscribiendo(true)}>Inscribir estudiantes</Button>
        </Box>
      )}
      {datos?.length > 0 && (
        <>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} alignItems={{ sm: 'center' }} sx={{ mb: 1.5 }}>
            <TextField size="small" placeholder="Buscar por nombre o código" value={busqueda} sx={{ width: { xs: '100%', sm: 300 } }}
              onChange={(e) => setBusqueda(e.target.value)}
              slotProps={{ input: { startAdornment: <InputAdornment position="start"><SearchIcon fontSize="small" /></InputAdornment> },
                htmlInput: { 'aria-label': 'Buscar estudiante' } }} />
            <Typography variant="body2" color="text.secondary" sx={{ flex: 1 }}>
              {q ? `${visibles.length} de ${datos.length}` : ''}
            </Typography>
            <Button variant="contained" startIcon={<PersonAddIcon />} onClick={() => setInscribiendo(true)}>Inscribir estudiantes</Button>
          </Stack>
          <Box sx={{ overflowX: 'auto' }}>
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell>Código</TableCell><TableCell>Nombre</TableCell><TableCell align="right">Partidas</TableCell>
                  <TableCell>Última partida</TableCell><TableCell />
                </TableRow>
              </TableHead>
              <TableBody>
                {visibles.map((e) => (
                  <TableRow key={e.id} hover>
                    <TableCell sx={{ fontFamily: 'monospace' }}>{e.codigoEstudiantil}</TableCell>
                    <TableCell>{e.nombreCompleto}</TableCell>
                    <TableCell align="right">{e.cantidadPartidas}</TableCell>
                    <TableCell sx={{ whiteSpace: 'nowrap', color: e.ultimaPartida ? undefined : 'text.secondary' }}>
                      {e.ultimaPartida ? formatoFecha(e.ultimaPartida) : 'Aún no ha jugado'}
                    </TableCell>
                    <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                      <Tooltip title="Corregir nombre o código">
                        <IconButton size="small" aria-label={`Editar a ${e.nombreCompleto}`} onClick={() => setEditando(e)}><EditIcon fontSize="small" /></IconButton>
                      </Tooltip>
                      <Tooltip title="Retirar del grupo">
                        <IconButton size="small" aria-label={`Retirar a ${e.nombreCompleto}`} onClick={() => setRetirando(e)}><DeleteIcon fontSize="small" /></IconButton>
                      </Tooltip>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </Box>
          {!visibles.length && <Vacio>Ningún estudiante coincide con «{busqueda.trim()}».</Vacio>}
        </>
      )}
      {inscribiendo && (
        <InscribirEstudiantes grupo={grupo} inscritos={datos ?? []} pendientes={pendientes}
          onCerrar={() => setInscribiendo(false)} onCambio={actualizar} />
      )}
      {editando && <DialogoEstudiante inicial={editando} otros={(datos ?? []).filter((e) => e.id !== editando.id)}
        onCerrar={() => setEditando(null)} onGuardar={guardar} />}
      <DialogoConfirmar abierto={!!retirando && retirando.cantidadPartidas === 0} peligro titulo="Retirar estudiante"
        textoConfirmar="Retirar" mensaje={`${retirando?.nombreCompleto} (${retirando?.codigoEstudiantil}) saldrá de «${grupo.nombre}». Puede volver a inscribirlo después.`}
        onConfirmar={retirar} onCancelar={() => setRetirando(null)} />
      <Dialog open={!!retirando && retirando.cantidadPartidas > 0} onClose={() => setRetirando(null)}>
        <DialogTitle>No se puede retirar</DialogTitle>
        <DialogContent>
          <DialogContentText>
            {retirando?.nombreCompleto} tiene {retirando?.cantidadPartidas} partida(s) registradas, que hacen parte de los
            informes del grupo. Si el nombre o el código están mal, use «Editar».
          </DialogContentText>
        </DialogContent>
        <DialogActions><Button variant="contained" onClick={() => setRetirando(null)}>Entendido</Button></DialogActions>
      </Dialog>
    </Box>
  )
}

function DialogoEstudiante({ inicial, otros, onCerrar, onGuardar }) {
  const [e, setE] = useState(inicial)
  const codigo = e.codigoEstudiantil.trim()
  const repetido = otros.some((o) => o.codigoEstudiantil === codigo)
  const cambiaCodigo = codigo !== inicial.codigoEstudiantil
  const valido = codigo && e.nombreCompleto.trim() && !repetido
  return (
    <Dialog open onClose={onCerrar} maxWidth="xs" fullWidth>
      <DialogTitle>Editar estudiante</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }} component="form" id="form-estudiante"
          onSubmit={(ev) => { ev.preventDefault(); if (valido) onGuardar(e) }}>
          <TextField label="Nombre completo" fullWidth autoFocus value={e.nombreCompleto}
            onChange={(ev) => setE({ ...e, nombreCompleto: ev.target.value })} slotProps={{ htmlInput: { maxLength: LIMITE_NOMBRE } }} />
          <TextField label="Código estudiantil" fullWidth value={e.codigoEstudiantil} error={repetido}
            helperText={repetido ? 'Otro estudiante del grupo ya tiene ese código' : 'Debe ser el que el estudiante escribe en el videojuego'}
            onChange={(ev) => setE({ ...e, codigoEstudiantil: ev.target.value })} slotProps={{ htmlInput: { maxLength: LIMITE_CODIGO } }} />
          {cambiaCodigo && inicial.cantidadPartidas > 0 && !repetido && (
            <Alert severity="info">
              Sus {inicial.cantidadPartidas} partida(s) se conservan. Las próximas deben llegar con el código nuevo para sumarse a este estudiante.
            </Alert>
          )}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onCerrar}>Cancelar</Button>
        <Button type="submit" form="form-estudiante" variant="contained" disabled={!valido}>Guardar</Button>
      </DialogActions>
    </Dialog>
  )
}

function DialogoGrupo({ inicial, onCerrar, onGuardar }) {
  const [g, setG] = useState(inicial)
  const { datos } = useCargar(async () => {
    const [tutores, videojuegos] = await Promise.all([api.get('/usuarios/tutores'), api.get('/videojuegos')])
    return { tutores, videojuegos }
  })
  const campo = (k) => ({ value: g[k] ?? '', onChange: (e) => setG({ ...g, [k]: e.target.value }), fullWidth: true })
  const completo = g.nombre?.trim() && g.periodoAcademico?.trim() && g.tutorId && g.videojuegoId
  return (
    <Dialog open onClose={onCerrar} maxWidth="xs" fullWidth>
      <DialogTitle>{g.id ? 'Editar grupo' : 'Nuevo grupo'}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          <TextField label="Nombre" placeholder="Matemáticas básicas A1" autoFocus {...campo('nombre')} />
          <TextField label="Periodo académico" placeholder="2026-2" {...campo('periodoAcademico')} />
          <TextField select label="Tutor" {...campo('tutorId')} helperText={datos?.tutores.length === 0 ? 'Primero cree un usuario con rol Tutor' : ''}>
            {datos?.tutores.map((t) => <MenuItem key={t.id} value={t.id}>{t.nombreCompleto}</MenuItem>)}
          </TextField>
          <TextField select label="Videojuego" {...campo('videojuegoId')}
            helperText="Las partidas de este videojuego son las que verá el tutor en los informes del grupo">
            {datos?.videojuegos.map((v) => <MenuItem key={v.id} value={v.id}>{v.nombre}</MenuItem>)}
          </TextField>
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onCerrar}>Cancelar</Button>
        <Button variant="contained" disabled={!completo} onClick={() => onGuardar(g)}>Guardar</Button>
      </DialogActions>
    </Dialog>
  )
}
