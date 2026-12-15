import AddIcon from '@mui/icons-material/Add'
import CheckIcon from '@mui/icons-material/CheckCircleOutlined'
import DownloadIcon from '@mui/icons-material/DownloadOutlined'
import UploadIcon from '@mui/icons-material/UploadFile'
import {
  Alert, Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, Stack, Tab, Table, TableBody, TableCell,
  TableContainer, TableHead, TableRow, Tabs, TextField, Typography,
} from '@mui/material'
import { useMemo, useRef, useState } from 'react'
import { api } from '../api'
import { LIMITE_CODIGO, LIMITE_NOMBRE, analizarListaEstudiantes, descargarCsv, leerArchivoTexto } from '../utilidades'
import { useNotificar } from './Notificaciones'

const EJEMPLO = '2200001\tAna María Rojas\n2200002\tCarlos Andrés Pérez'

/**
 * Ventana para inscribir estudiantes en un grupo: pegando la lista del curso, subiendo un archivo o uno a uno.
 * En las dos primeras se revisa cada fila antes de guardar, para que el tutor vea qué entra y qué se omite.
 */
export default function InscribirEstudiantes({ grupo, inscritos, pendientes, onCerrar, onCambio }) {
  const notificar = useNotificar()
  const [modo, setModo] = useState('pegar')
  const [texto, setTexto] = useState('')
  const [archivo, setArchivo] = useState(null)
  const [guardando, setGuardando] = useState(false)
  const [huboCambios, setHuboCambios] = useState(false)

  const codigosInscritos = useMemo(() => inscritos.map((e) => e.codigoEstudiantil), [inscritos])
  const filas = useMemo(() => analizarListaEstudiantes(texto, codigosInscritos), [texto, codigosInscritos])
  const listas = filas.filter((f) => f.estado === 'ok')

  /** Partidas que ya habían llegado de esos códigos y que quedarán en el grupo al inscribirlos. */
  const partidasPendientes = (codigos) => pendientes
    .filter((p) => codigos.includes(p.codigoEstudiantil))
    .reduce((suma, p) => suma + p.cantidadPartidas, 0)

  const cerrar = () => {
    if (huboCambios) onCambio()
    onCerrar()
  }

  const cambiarModo = (_, nuevo) => {
    setModo(nuevo)
    setTexto('')
    setArchivo(null)
  }

  const elegirArchivo = async (e) => {
    const f = e.target.files?.[0]
    e.target.value = ''
    if (!f) return
    if (f.size > 1024 * 1024) return notificar('El archivo es demasiado grande (máximo 1 MB)', 'warning')
    try {
      setTexto(await leerArchivoTexto(f))
      setArchivo(f.name)
    } catch {
      notificar('No se pudo leer el archivo', 'error')
    }
  }

  const descargarPlantilla = () => descargarCsv('plantilla-estudiantes',
    [{ clave: 'codigo', etiqueta: 'codigo' }, { clave: 'nombre', etiqueta: 'nombre completo' }],
    [{ codigo: '2200001', nombre: 'Ana María Rojas' }, { codigo: '2200002', nombre: 'Carlos Andrés Pérez' }])

  const importar = async () => {
    setGuardando(true)
    try {
      const estudiantes = listas.map(({ codigoEstudiantil, nombreCompleto }) => ({ codigoEstudiantil, nombreCompleto }))
      const r = await api.post(`/grupos/${grupo.id}/estudiantes/importar`, { estudiantes })
      const recuperadas = partidasPendientes(estudiantes.map((e) => e.codigoEstudiantil))
      notificar(`${r.creados} estudiante(s) inscritos en ${grupo.nombre}`
        + (r.omitidos ? `, ${r.omitidos} omitidos por duplicados` : '')
        + (recuperadas ? `. Se recuperaron ${recuperadas} partida(s) que ya habían llegado` : ''))
      onCambio()
      onCerrar()
    } catch (err) {
      notificar(err.message, 'error')
    } finally {
      setGuardando(false)
    }
  }

  return (
    <Dialog open onClose={guardando ? undefined : cerrar} maxWidth="md" fullWidth>
      <DialogTitle sx={{ pb: 0 }}>
        Inscribir estudiantes
        <Typography variant="body2" color="text.secondary">{grupo.nombre} · {grupo.videojuegoNombre}</Typography>
      </DialogTitle>
      <Tabs value={modo} onChange={cambiarModo} sx={{ px: 3, borderBottom: 1, borderColor: 'divider' }}>
        <Tab value="pegar" label="Pegar lista" />
        <Tab value="archivo" label="Subir archivo" />
        <Tab value="uno" label="Uno a uno" />
      </Tabs>
      <DialogContent sx={{ minHeight: 360 }}>
        {modo === 'pegar' && (
          <Stack spacing={2}>
            <Typography variant="body2" color="text.secondary">
              Copie del Excel del curso las columnas de <b>código</b> y <b>nombre</b> y péguelas aquí: una fila por estudiante.
            </Typography>
            <TextField multiline minRows={5} maxRows={10} fullWidth autoFocus value={texto} placeholder={EJEMPLO}
              onChange={(e) => setTexto(e.target.value)} label="Lista de estudiantes"
              slotProps={{ input: { sx: { fontFamily: 'monospace', fontSize: 13 } }, inputLabel: { shrink: true } }} />
            <Revision filas={filas} />
          </Stack>
        )}
        {modo === 'archivo' && (
          <Stack spacing={2}>
            <Typography variant="body2" color="text.secondary">
              Suba un archivo CSV con dos columnas: <b>código</b> y <b>nombre completo</b>. Puede crearlo en Excel con
              «Guardar como → CSV». Si no tiene uno, descargue la plantilla y llénela.
            </Typography>
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} alignItems={{ sm: 'center' }}>
              <Button component="label" variant="outlined" startIcon={<UploadIcon />}>
                {archivo ? 'Elegir otro archivo' : 'Elegir archivo'}
                <input hidden type="file" accept=".csv,.txt,text/csv,text/plain" onChange={elegirArchivo} />
              </Button>
              <Button startIcon={<DownloadIcon />} onClick={descargarPlantilla}>Descargar plantilla</Button>
              {archivo && <Typography variant="body2" color="text.secondary" sx={{ wordBreak: 'break-all' }}>{archivo}</Typography>}
            </Stack>
            {archivo && !filas.length && <Alert severity="warning">El archivo no tiene filas con código y nombre.</Alert>}
            <Revision filas={filas} />
          </Stack>
        )}
        {modo === 'uno' && (
          <UnoAUno grupo={grupo} codigosInscritos={codigosInscritos} partidasPendientes={partidasPendientes}
            onInscrito={() => setHuboCambios(true)} />
        )}
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={cerrar} disabled={guardando}>{modo === 'uno' ? 'Cerrar' : 'Cancelar'}</Button>
        {modo !== 'uno' && (
          <Button variant="contained" disabled={!listas.length || guardando} onClick={importar}>
            {listas.length ? `Inscribir ${listas.length} estudiante${listas.length === 1 ? '' : 's'}` : 'Inscribir'}
          </Button>
        )}
      </DialogActions>
    </Dialog>
  )
}

/** Vista previa de la lista: qué filas se inscriben y cuáles se omiten, con el motivo. */
function Revision({ filas }) {
  if (!filas.length) return null
  const listas = filas.filter((f) => f.estado === 'ok').length
  const omitidas = filas.length - listas
  return (
    <Box>
      <Stack direction="row" spacing={1} sx={{ mb: 1, flexWrap: 'wrap' }} alignItems="center">
        <Typography variant="subtitle2">Revisión</Typography>
        <Chip size="small" color="success" variant="outlined" label={`${listas} para inscribir`} />
        {omitidas > 0 && <Chip size="small" color="warning" variant="outlined" label={`${omitidas} se omiten`} />}
      </Stack>
      <TableContainer sx={{ maxHeight: 260, border: 1, borderColor: 'divider', borderRadius: 1 }}>
        <Table size="small" stickyHeader>
          <TableHead>
            <TableRow>
              <TableCell>Código</TableCell><TableCell>Nombre</TableCell><TableCell>Estado</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {filas.map((f) => (
              <TableRow key={f.linea} sx={f.estado === 'ok' ? undefined : { bgcolor: 'action.hover' }}>
                <TableCell sx={{ fontFamily: 'monospace' }}>{f.codigoEstudiantil || '—'}</TableCell>
                <TableCell>{f.nombreCompleto || '—'}</TableCell>
                <TableCell sx={{ whiteSpace: 'nowrap' }}>
                  {f.estado === 'ok'
                    ? <Typography variant="body2" color="success.main">Se inscribe</Typography>
                    : <Typography variant="body2" color={f.estado === 'error' ? 'error.main' : 'warning.dark'}>Se omite: {f.motivo}</Typography>}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>
    </Box>
  )
}

/** Inscripción de un estudiante a la vez; la ventana queda abierta para seguir con el siguiente. */
function UnoAUno({ grupo, codigosInscritos, partidasPendientes, onInscrito }) {
  const notificar = useNotificar()
  const [nuevo, setNuevo] = useState({ codigoEstudiantil: '', nombreCompleto: '' })
  const [agregados, setAgregados] = useState([])
  const [guardando, setGuardando] = useState(false)
  const campoCodigo = useRef(null)

  const codigo = nuevo.codigoEstudiantil.trim()
  const repetido = !!codigo && (codigosInscritos.includes(codigo) || agregados.some((a) => a.codigoEstudiantil === codigo))

  const agregar = async (e) => {
    e.preventDefault()
    if (repetido) return
    setGuardando(true)
    try {
      const r = await api.post(`/grupos/${grupo.id}/estudiantes`, { codigoEstudiantil: codigo, nombreCompleto: nuevo.nombreCompleto.trim() })
      setAgregados((a) => [{ ...r, recuperadas: partidasPendientes([codigo]) }, ...a])
      setNuevo({ codigoEstudiantil: '', nombreCompleto: '' })
      onInscrito()
      campoCodigo.current?.focus()
    } catch (err) {
      notificar(err.message, 'error')
    } finally {
      setGuardando(false)
    }
  }

  return (
    <Stack spacing={2}>
      <Typography variant="body2" color="text.secondary">
        El <b>código estudiantil</b> debe ser el mismo que el estudiante escribe en el videojuego: con él se reconocen sus partidas.
      </Typography>
      <Stack component="form" onSubmit={agregar} direction={{ xs: 'column', sm: 'row' }} spacing={1} alignItems="flex-start">
        <TextField size="small" label="Código estudiantil" required autoFocus inputRef={campoCodigo} value={nuevo.codigoEstudiantil}
          onChange={(e) => setNuevo({ ...nuevo, codigoEstudiantil: e.target.value })} error={repetido}
          helperText={repetido ? 'Ya está inscrito en el grupo' : ' '} sx={{ width: { sm: 200 } }}
          slotProps={{ htmlInput: { maxLength: LIMITE_CODIGO } }} />
        <TextField size="small" label="Nombre completo" required sx={{ flex: 1, width: { xs: '100%', sm: 'auto' } }}
          value={nuevo.nombreCompleto} onChange={(e) => setNuevo({ ...nuevo, nombreCompleto: e.target.value })}
          helperText=" " slotProps={{ htmlInput: { maxLength: LIMITE_NOMBRE } }} />
        <Button type="submit" variant="contained" startIcon={<AddIcon />} disabled={guardando || repetido} sx={{ height: 40 }}>Inscribir</Button>
      </Stack>
      {agregados.length > 0 && (
        <Box>
          <Typography variant="subtitle2" sx={{ mb: 0.5 }}>Inscritos ahora ({agregados.length})</Typography>
          <Stack spacing={0.5}>
            {agregados.map((a) => (
              <Stack key={a.id} direction="row" spacing={1} alignItems="center">
                <CheckIcon fontSize="small" color="success" />
                <Typography variant="body2">
                  <Box component="span" sx={{ fontFamily: 'monospace' }}>{a.codigoEstudiantil}</Box> · {a.nombreCompleto}
                  {a.recuperadas > 0 && <Box component="span" sx={{ color: 'text.secondary' }}> — se recuperaron {a.recuperadas} partida(s)</Box>}
                </Typography>
              </Stack>
            ))}
          </Stack>
        </Box>
      )}
    </Stack>
  )
}
