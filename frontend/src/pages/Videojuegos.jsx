import AddIcon from '@mui/icons-material/Add'
import ContentCopyIcon from '@mui/icons-material/ContentCopy'
import {
  Alert, Box, Button, Card, CardActions, CardContent, Chip, Dialog, DialogActions, DialogContent, DialogTitle, Divider,
  IconButton, InputAdornment, LinearProgress, Stack, TextField, Typography,
} from '@mui/material'
import { useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import { api } from '../api'
import { DialogoConfirmar, EncabezadoPagina, Rejilla, Vacio } from '../components/Comunes'
import EditorEsquema from '../components/EditorEsquema'
import { useNotificar } from '../components/Notificaciones'
import { useCargar } from '../components/useCargar'
import { formatoFecha } from '../utilidades'

export default function Videojuegos() {
  const notificar = useNotificar()
  const { datos, cargando, error, recargar } = useCargar(() => api.get('/videojuegos'))
  const { datos: fuentes } = useCargar(() => api.get('/fuentes-api'))
  const fuenteDe = (id) => fuentes?.find((f) => f.videojuegoId === id)
  const [editando, setEditando] = useState(null)
  const [apiKey, setApiKey] = useState(null)
  const [confirmar, setConfirmar] = useState(null)

  const guardar = async (v) => {
    try {
      const cuerpo = { nombre: v.nombre, descripcion: v.descripcion, areaConocimiento: v.areaConocimiento, esquemaVariables: v.esquemaVariables, version: v.version }
      if (v.id) {
        await api.put(`/videojuegos/${v.id}`, cuerpo)
        notificar('Videojuego actualizado')
      } else {
        const r = await api.post('/videojuegos', cuerpo)
        setApiKey({ nombre: r.videojuego.nombre, clave: r.apiKey })
      }
      setEditando(null)
      recargar()
    } catch (e) {
      notificar(e.message, 'error')
      // 409: el videojuego cambió mientras se editaba; se recarga para que al reabrirlo esté al día.
      if (e.estado === 409) recargar()
    }
  }

  const accionConfirmada = async () => {
    const { tipo, v } = confirmar
    setConfirmar(null)
    try {
      if (tipo === 'regenerar') {
        const r = await api.post(`/videojuegos/${v.id}/api-key`)
        setApiKey({ nombre: v.nombre, clave: r.apiKey })
      } else {
        await api.del(`/videojuegos/${v.id}`)
        notificar('Videojuego eliminado')
        recargar()
      }
    } catch (e) {
      notificar(e.message, 'error')
    }
  }

  return (
    <Box>
      <EncabezadoPagina titulo="Videojuegos serios"
        descripcion="Las partidas llegan de dos formas: el prototipo lee la API que expone el videojuego (recomendado) o el videojuego las envía con su API key. Las variables que lleguen se agregan solas al esquema, que es la base para configurar los informes."
        acciones={<Button variant="contained" startIcon={<AddIcon />} onClick={() => setEditando({ nombre: '', descripcion: '', areaConocimiento: '', esquemaVariables: { metricas: [], eventos: [] } })}>Registrar videojuego</Button>} />
      {cargando && <LinearProgress />}
      {error && <Alert severity="error">{error}</Alert>}
      {datos?.length === 0 && <Vacio>No hay videojuegos registrados.</Vacio>}
      <Rejilla min={320}>
        {datos?.map((v) => (
          <Card key={v.id} variant="outlined" sx={{ display: 'flex', flexDirection: 'column' }}>
            <CardContent sx={{ flex: 1 }}>
              <Typography variant="h6">{v.nombre}</Typography>
              {v.areaConocimiento && <Chip size="small" label={v.areaConocimiento} sx={{ mb: 1 }} />}
              <Typography variant="body2" color="text.secondary" sx={{ mb: 1.5 }}>{v.descripcion || 'Sin descripción'}</Typography>
              <Divider sx={{ mb: 1 }} />
              <Typography variant="caption" color="text.secondary" component="div">
                {v.esquemaVariables.metricas.length} métricas · {v.esquemaVariables.eventos.length} tipos de evento
              </Typography>
              <Typography variant="caption" color="text.secondary" component="div">
                ID {v.id} · Registrado {formatoFecha(v.creadoEl)} por {v.creadorNombre}
              </Typography>
              <EstadoLectura fuente={fuenteDe(v.id)} />
            </CardContent>
            <CardActions sx={{ flexWrap: 'wrap', '& .MuiButton-root': { whiteSpace: 'nowrap' } }}>
              <Button size="small" component={RouterLink} to={`/videojuegos/${v.id}/api`}>Lectura de API</Button>
              <Button size="small" onClick={() => setEditando(v)}>Editar y esquema</Button>
              <Button size="small" onClick={() => setConfirmar({ tipo: 'regenerar', v })}>API key</Button>
              <Button size="small" color="error" onClick={() => setConfirmar({ tipo: 'eliminar', v })}>Eliminar</Button>
            </CardActions>
          </Card>
        ))}
      </Rejilla>

      {editando && <DialogoVideojuego inicial={editando} onCerrar={() => setEditando(null)} onGuardar={guardar} />}

      <Dialog open={!!apiKey} onClose={() => setApiKey(null)} maxWidth="sm" fullWidth>
        <DialogTitle>API key de «{apiKey?.nombre}»</DialogTitle>
        <DialogContent>
          <Alert severity="warning" sx={{ mb: 2 }}>
            Copie la clave ahora: por seguridad solo se guarda su hash y no se volverá a mostrar.
          </Alert>
          <TextField fullWidth value={apiKey?.clave ?? ''} slotProps={{
            input: {
              readOnly: true, sx: { fontFamily: 'monospace' },
              endAdornment: (
                <InputAdornment position="end">
                  <IconButton aria-label="Copiar" onClick={() => { navigator.clipboard?.writeText(apiKey.clave); notificar('Copiada') }}>
                    <ContentCopyIcon />
                  </IconButton>
                </InputAdornment>
              ),
            },
          }} />
          <Typography variant="body2" sx={{ mt: 2 }}>
            El videojuego debe enviarla en la cabecera <code>X-API-Key</code> a <code>POST /api/v1/telemetria/partidas</code>.
          </Typography>
        </DialogContent>
        <DialogActions><Button variant="contained" onClick={() => setApiKey(null)}>Entendido</Button></DialogActions>
      </Dialog>

      <DialogoConfirmar abierto={!!confirmar} peligro
        titulo={confirmar?.tipo === 'regenerar' ? 'Regenerar API key' : 'Eliminar videojuego'}
        mensaje={confirmar?.tipo === 'regenerar'
          ? `La clave actual de «${confirmar?.v.nombre}» dejará de funcionar de inmediato. Deberá configurar la nueva en el videojuego.`
          : `Se eliminará «${confirmar?.v.nombre}». Solo es posible si no tiene grupos, partidas ni informes asociados.`}
        textoConfirmar={confirmar?.tipo === 'regenerar' ? 'Regenerar' : 'Eliminar'}
        onConfirmar={accionConfirmada} onCancelar={() => setConfirmar(null)} />
    </Box>
  )
}

const COLOR_LECTURA = { EXITOSA: 'success', PARCIAL: 'warning', FALLIDA: 'error', EN_CURSO: 'info' }

function EstadoLectura({ fuente }) {
  if (!fuente) {
    return <Typography variant="caption" color="text.secondary" component="div" sx={{ mt: 1 }}>Sin lectura de API (solo recepción con API key)</Typography>
  }
  return (
    <Box sx={{ mt: 1, display: 'flex', gap: 0.5, alignItems: 'center', flexWrap: 'wrap' }}>
      <Chip size="small" variant="outlined" color={fuente.activa ? 'primary' : 'default'}
        label={fuente.activa ? `Lee su API cada ${fuente.intervaloMinutos} min` : 'Lectura de API pausada'} />
      {fuente.ultimoEstado && <Chip size="small" color={COLOR_LECTURA[fuente.ultimoEstado]} label={`Última: ${fuente.ultimoEstado.toLowerCase()}`} />}
    </Box>
  )
}

function DialogoVideojuego({ inicial, onCerrar, onGuardar }) {
  const [v, setV] = useState(inicial)
  const campo = (k) => ({ value: v[k] ?? '', onChange: (e) => setV({ ...v, [k]: e.target.value }), fullWidth: true })
  return (
    <Dialog open onClose={onCerrar} maxWidth="md" fullWidth>
      <DialogTitle>{v.id ? 'Editar videojuego' : 'Registrar videojuego'}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          <TextField label="Nombre" required {...campo('nombre')} />
          <TextField label="Área de conocimiento" {...campo('areaConocimiento')} />
          <TextField label="Descripción" multiline minRows={2} {...campo('descripcion')} />
          <Divider />
          <Typography variant="subtitle1" fontWeight={600}>Esquema de variables</Typography>
          <Typography variant="body2" color="text.secondary">
            Declare las métricas y eventos que envía el videojuego. Las claves solo admiten letras, números y «_».
            Las variables nuevas que lleguen del videojuego se agregan solas (marcadas «Detectada automáticamente»);
            aquí puede describirlas o declararlas de antemano.
          </Typography>
          <EditorEsquema valor={v.esquemaVariables} onChange={(esquemaVariables) => setV({ ...v, esquemaVariables })} />
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onCerrar}>Cancelar</Button>
        <Button variant="contained" onClick={() => onGuardar(v)}>Guardar</Button>
      </DialogActions>
    </Dialog>
  )
}
