import ArrowBackIcon from '@mui/icons-material/ArrowBack'
import AddIcon from '@mui/icons-material/Add'
import AutoFixHighIcon from '@mui/icons-material/AutoFixHigh'
import DeleteIcon from '@mui/icons-material/DeleteOutlined'
import PlayArrowIcon from '@mui/icons-material/PlayArrow'
import ScienceOutlinedIcon from '@mui/icons-material/ScienceOutlined'
import SyncIcon from '@mui/icons-material/Sync'
import {
  Alert, Autocomplete, Box, Button, Card, CardContent, Chip, FormControlLabel, IconButton, LinearProgress, MenuItem, Radio, RadioGroup,
  Stack, Switch, Table, TableBody, TableCell, TableHead, TableRow, TextField, Tooltip, Typography,
} from '@mui/material'
import { useEffect, useState } from 'react'
import { Link as RouterLink, useParams } from 'react-router-dom'
import { api, ErrorApi } from '../api'
import { DialogoConfirmar, EncabezadoPagina, Rejilla, Vacio } from '../components/Comunes'
import { useNotificar } from '../components/Notificaciones'
import { useCargar } from '../components/useCargar'
import { formatoFecha } from '../utilidades'

const AUTENTICACIONES = [
  { valor: 'NINGUNA', etiqueta: 'Ninguna (API pública)' },
  { valor: 'CABECERA', etiqueta: 'Clave en una cabecera (p. ej. X-API-Key)' },
  { valor: 'BEARER', etiqueta: 'Token Bearer (Authorization)' },
]

const PAGINACIONES = [
  { valor: 'NINGUNA', etiqueta: 'Sin paginación (una sola petición)' },
  { valor: 'PAGINA', etiqueta: 'Número de página (1, 2, 3… hasta lista vacía)' },
  { valor: 'SIGUIENTE_URL', etiqueta: 'La respuesta trae la URL de la página siguiente' },
]

/** Campos del mapeo agrupados, con su explicación. Los vacíos usan el contrato mínimo. */
const GRUPOS_MAPEO = [
  {
    titulo: 'Lista de partidas y lectura incremental',
    campos: [
      ['rutaLista', 'Ruta de la lista de partidas', 'Dónde está el arreglo de partidas en la respuesta (p. ej. data.sessions). Si la respuesta ya es un arreglo, cualquier valor sirve.'],
      ['parametroDesde', 'Parámetro «desde»', 'Parámetro de consulta con el que se piden solo las partidas nuevas (fecha ISO). Déjelo vacío si la API no lo admite.'],
      ['parametroPagina', 'Parámetro de página', 'Nombre del parámetro con el número de página.'],
      ['rutaSiguiente', 'Ruta de la página siguiente', 'Dónde viene la URL (o el número) de la página siguiente.'],
    ],
  },
  {
    titulo: 'Datos de la partida',
    campos: [
      ['id', 'Identificador de la partida', 'Evita duplicados al leer varias veces. Si no existe, se deriva del estudiante y la fecha.'],
      ['codigoEstudiantil', 'Código estudiantil', 'Obligatorio. Puede ser anidado: jugador.codigo'],
      ['nombreEstudiante', 'Nombre del estudiante', 'Se usa si el estudiante aún no está inscrito.'],
      ['iniciadaEl', 'Fecha de inicio', 'Acepta ISO-8601, «yyyy-MM-dd HH:mm:ss» (hora de Colombia) o marca Unix.'],
      ['finalizadaEl', 'Fecha de fin', ''],
      ['duracionSegundos', 'Duración en segundos', 'Si no existe, se calcula con las fechas.'],
      ['estado', 'Estado', 'Campo que indica si la partida se terminó o se abandonó.'],
    ],
  },
  {
    titulo: 'Datos libres del videojuego',
    campos: [
      ['metricas', 'Métricas (objeto)', 'Objeto con las métricas de la partida. Use * para tomar todos los demás campos de la partida. Los objetos anidados se aplanan con «_».'],
      ['eventos', 'Eventos (lista)', 'Arreglo con los eventos de la partida.'],
      ['eventoTipo', 'Tipo del evento', 'Campo de cada evento con su tipo (p. ej. action).'],
      ['eventoOcurridoEl', 'Fecha del evento', ''],
      ['eventoDatos', 'Datos del evento', 'Objeto con los datos del evento, o * para tomar todos sus demás campos.'],
    ],
  },
]

/** De qué parte de la respuesta sale cada dato: define la lista de campos que se ofrece para elegir. */
const ALCANCE = {
  rutaLista: 'camposRespuesta', rutaSiguiente: 'camposRespuesta',
  eventoTipo: 'camposEvento', eventoOcurridoEl: 'camposEvento', eventoDatos: 'camposEvento',
  parametroDesde: null, parametroPagina: null,
}
/** Tipos de campo que tiene sentido ofrecer primero para cada dato. */
const TIPOS_PREFERIDOS = {
  rutaLista: ['LISTA'], rutaSiguiente: ['TEXTO', 'NUMERO', 'NULO'], metricas: ['OBJETO'], eventos: ['LISTA'], eventoDatos: ['OBJETO'],
  iniciadaEl: ['FECHA', 'NUMERO'], finalizadaEl: ['FECHA', 'NUMERO'], eventoOcurridoEl: ['FECHA', 'NUMERO'], duracionSegundos: ['NUMERO'],
  metricaAdicional: ['NUMERO', 'BOOLEANO', 'TEXTO'],
  id: ['TEXTO', 'NUMERO'], codigoEstudiantil: ['TEXTO', 'NUMERO'], nombreEstudiante: ['TEXTO'], estado: ['TEXTO', 'BOOLEANO'], eventoTipo: ['TEXTO'],
}
const NOMBRE_TIPO = { TEXTO: 'texto', NUMERO: 'número', FECHA: 'fecha', BOOLEANO: 'sí/no', OBJETO: 'objeto', LISTA: 'lista', NULO: 'vacío' }
const OBLIGATORIOS = ['codigoEstudiantil', 'iniciadaEl']
const TODOS_LOS_DEMAS = { ruta: '*', tipo: 'OBJETO', ejemplo: 'todos los demás campos' }

const VACIA = {
  url: '', tipoAutenticacion: 'NINGUNA', nombreCabecera: '', credencial: '', intervaloMinutos: 60, activa: true,
  usarMapeo: false, mapeo: {},
}

const COLOR_ESTADO = { EXITOSA: 'success', PARCIAL: 'warning', FALLIDA: 'error', EN_CURSO: 'info' }

export default function LecturaApi() {
  const { id } = useParams()
  const notificar = useNotificar()
  const { datos: videojuego } = useCargar(() => api.get(`/videojuegos/${id}`), [id])
  const [fuente, setFuente] = useState(null) // configuración guardada (null = sin configurar)
  const [formActual, setForm] = useState(null)
  const form = formActual
  const [defectos, setDefectos] = useState({})
  const [cargando, setCargando] = useState(true)
  const [ocupado, setOcupado] = useState(null)
  const [prueba, setPrueba] = useState(null)
  const [deteccion, setDeteccion] = useState(null)
  // Campos encontrados en la API: alimentan las listas desplegables aunque no se haya pulsado «Detectar»
  const [campos, setCampos] = useState(null)
  const [confirmar, setConfirmar] = useState(null)
  const historial = useCargar(() => api.get(`/videojuegos/${id}/fuente-api/sincronizaciones`), [id])

  const aplicarFuente = (f) => {
    setFuente(f)
    const mapeo = Object.fromEntries(Object.entries(f.mapeo ?? {}).filter(([, v]) => v !== null && v !== ''))
    setForm({
      url: f.url, tipoAutenticacion: f.tipoAutenticacion, nombreCabecera: f.nombreCabecera ?? '', credencial: '',
      intervaloMinutos: f.intervaloMinutos, activa: f.activa,
      usarMapeo: JSON.stringify(f.mapeo) !== JSON.stringify(f.mapeoEfectivo) || false,
      mapeo: {
        ...mapeo, valoresAbandonada: (f.mapeo?.valoresAbandonada ?? []).join(', '),
        metricasAdicionales: (f.mapeo?.metricasAdicionales ?? []).map((a) => ({ ...a })),
      },
    })
    setDefectos(f.mapeoEfectivo ?? {})
  }

  useEffect(() => {
    let vigente = true
    api.get(`/videojuegos/${id}/fuente-api`)
      .then((f) => {
        if (!vigente) return
        aplicarFuente(f)
        // Una sola consulta a la API del juego, sin cambiar nada del formulario; si falla, se escribe a mano
        api.post(`/videojuegos/${id}/fuente-api/detectar?soloCampos=true`, {
          url: f.url, tipoAutenticacion: f.tipoAutenticacion, nombreCabecera: f.nombreCabecera ?? null, credencial: null,
          intervaloMinutos: f.intervaloMinutos, activa: f.activa, mapeo: null,
        }).then((r) => vigente && r.camposPartida?.length && setCampos(r)).catch(() => {})
      })
      .catch((e) => {
        if (!vigente) return
        if (e instanceof ErrorApi && e.estado === 404) {
          setForm(VACIA)
          setDefectos(CONTRATO)
        } else {
          notificar(e.message, 'error')
        }
      })
      .finally(() => vigente && setCargando(false))
    return () => { vigente = false }
  }, [id, notificar])

  const cuerpo = (form = formActual) => {
    let mapeo = null
    if (form.usarMapeo) {
      mapeo = { ...form.mapeo }
      mapeo.valoresAbandonada = (form.mapeo.valoresAbandonada ?? '').split(',').map((s) => s.trim()).filter(Boolean)
      Object.keys(mapeo).forEach((k) => { if (mapeo[k] === '') mapeo[k] = null })
      mapeo.metricasAdicionales = (form.mapeo.metricasAdicionales ?? [])
        .map((a) => ({ nombre: a.nombre.trim(), ruta: a.ruta.trim() })).filter((a) => a.nombre && a.ruta)
      // Vacío = la API no admite lectura incremental (distinto de null, que usaría «desde»)
      mapeo.parametroDesde = (form.mapeo.parametroDesde ?? '').trim()
    }
    return {
      url: form.url, tipoAutenticacion: form.tipoAutenticacion, nombreCabecera: form.nombreCabecera || null,
      // null = conservar la credencial guardada
      credencial: form.credencial === '' ? (fuente?.credencialConfigurada ? null : '') : form.credencial,
      intervaloMinutos: Number(form.intervaloMinutos) || 60, activa: form.activa, mapeo,
    }
  }

  const ejecutar = async (accion, fn) => {
    setOcupado(accion)
    try {
      await fn()
    } catch (e) {
      notificar(e.message, 'error')
    } finally {
      setOcupado(null)
    }
  }

  const probar = () => ejecutar('probar', async () => {
    setPrueba(await api.post(`/videojuegos/${id}/fuente-api/probar`, cuerpo()))
  })

  /** Consulta la API, propone el mapeo y enseña cómo quedarían las partidas. No guarda nada. */
  const detectar = () => ejecutar('detectar', async () => {
    const r = await api.post(`/videojuegos/${id}/fuente-api/detectar`, cuerpo({ ...form, usarMapeo: false }))
    setPrueba(null)
    if (!r.ok) {
      setDeteccion(r.camposRespuesta?.length ? r : null)
      if (r.camposRespuesta?.length) setForm({ ...form, usarMapeo: true })
      return notificar(r.mensaje, 'warning')
    }
    setDeteccion(r)
    setCampos(r)
    const mapeo = Object.fromEntries(Object.entries(r.mapeo).filter(([, v]) => v !== null && v !== ''))
    // Se conservan los valores de abandono que ya estaban escritos: la muestra puede no traerlos todos
    const yaEscritos = (form.usarMapeo ? form.mapeo.valoresAbandonada ?? '' : '').split(',').map((v) => v.trim()).filter(Boolean)
    mapeo.valoresAbandonada = [...new Set([...(r.mapeo.valoresAbandonada ?? []), ...yaEscritos])].join(', ')
    mapeo.parametroDesde = r.mapeo.parametroDesde ?? ''
    // Las métricas con nombre propio las define el usuario: detectar de nuevo no las borra
    mapeo.metricasAdicionales = form.mapeo.metricasAdicionales ?? []
    // Si todo coincide con el contrato mínimo, no hace falta mapeo
    const esContrato = Object.keys(CONTRATO).filter((k) => !['parametroDesde', 'parametroPagina'].includes(k))
      .every((k) => (r.mapeo[k] ?? CONTRATO[k]) === CONTRATO[k])
      && r.mapeo.paginacion !== 'PAGINA' && ['', 'desde'].includes(mapeo.parametroDesde) && (r.mapeo.valoresAbandonada ?? []).every((v) => v === 'ABANDONADA') && !yaEscritos.length && !mapeo.metricasAdicionales.length
    const nuevo = { ...form, usarMapeo: !esContrato, mapeo: esContrato ? {} : mapeo }
    setForm(nuevo)
    notificar(esContrato ? 'La API cumple el contrato mínimo: no requiere configuración' : r.mensaje,
      r.faltantes.length ? 'warning' : 'success')
    if (!r.faltantes.length) setPrueba(await api.post(`/videojuegos/${id}/fuente-api/probar`, cuerpo(nuevo)))
  })

  const guardar = () => ejecutar('guardar', async () => {
    aplicarFuente(await api.put(`/videojuegos/${id}/fuente-api`, cuerpo()))
    notificar('Configuración guardada')
  })

  const sincronizar = () => ejecutar('sincronizar', async () => {
    const r = await api.post(`/videojuegos/${id}/fuente-api/sincronizar`)
    notificar(r.mensaje, r.estado === 'EXITOSA' ? 'success' : r.estado === 'PARCIAL' ? 'warning' : 'error')
    historial.recargar()
    aplicarFuente(await api.get(`/videojuegos/${id}/fuente-api`))
  })

  const accionConfirmada = () => {
    const tipo = confirmar
    setConfirmar(null)
    ejecutar(tipo, async () => {
      if (tipo === 'reiniciar') {
        aplicarFuente(await api.post(`/videojuegos/${id}/fuente-api/reiniciar`))
        notificar('La próxima lectura pedirá todas las partidas (las ya registradas no se duplican)')
      } else {
        await api.del(`/videojuegos/${id}/fuente-api`)
        setFuente(null)
        setForm(VACIA)
        setDefectos(CONTRATO)
        historial.recargar()
        notificar('Se dejó de leer la API; las partidas ya registradas se conservan')
      }
    })
  }

  const campo = (k) => ({ value: form[k] ?? '', onChange: (e) => setForm({ ...form, [k]: e.target.value }) })
  const campoMapeo = (k) => ({
    value: form.mapeo[k] ?? '',
    onChange: (e) => setForm({ ...form, mapeo: { ...form.mapeo, [k]: e.target.value } }),
  })

  const fijarMapeo = (k, v) => setForm((f) => ({ ...f, mapeo: { ...f.mapeo, [k]: v } }))

  /** Campos detectados que se ofrecen para un dato: primero los del tipo esperado. */
  const opcionesDe = (k) => {
    if (!campos || ALCANCE[k] === null) return []
    const lista = campos[ALCANCE[k] ?? 'camposPartida'] ?? []
    const preferidos = TIPOS_PREFERIDOS[k] ?? []
    const orden = (c) => (preferidos.includes(c.tipo) ? 0 : 1)
    const ordenada = [...lista].sort((a, b) => orden(a) - orden(b))
    return ['metricas', 'eventoDatos'].includes(k) ? [TODOS_LOS_DEMAS, ...ordenada] : ordenada
  }

  const valoresAbandonada = (form?.mapeo.valoresAbandonada ?? '').split(',').map((v) => v.trim()).filter(Boolean)
  const alternarAbandonada = (v) => fijarMapeo('valoresAbandonada',
    (valoresAbandonada.some((x) => x.toLowerCase() === v.toLowerCase())
      ? valoresAbandonada.filter((x) => x.toLowerCase() !== v.toLowerCase()) : [...valoresAbandonada, v]).join(', '))

  /** Valores vistos en el campo elegido como estado (pocos y distintos): se ofrecen para marcar los de abandono. */
  const campoEstado = campos?.camposPartida?.find((c) => c.ruta === form?.mapeo.estado)
  const valoresEstado = campoEstado && campoEstado.valores.length <= 8 ? campoEstado.valores : []

  const adicionales = form?.mapeo.metricasAdicionales ?? []
  const fijarAdicional = (i, cambio) => fijarMapeo('metricasAdicionales', adicionales.map((a, j) => (j === i ? { ...a, ...cambio } : a)))
  /** Nombre con el que quedará registrada la métrica (misma regla que aplica el servidor). */
  const claveDe = (nombre) => {
    const c = nombre.trim().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^A-Za-z0-9_]+/g, '_').replace(/_+/g, '_').replace(/^_|_$/g, '')
    return c && !/^[A-Za-z]/.test(c) ? `v_${c}` : c
  }

  /** Datos obligatorios que la detección no reconoció y que aún no se han elegido. */
  const porElegir = deteccion?.ok ? deteccion.faltantes.filter((k) => !form?.mapeo[k]) : []

  if (cargando || !form) return <LinearProgress />

  return (
    <Box>
      <EncabezadoPagina titulo={`Lectura de API · ${videojuego?.nombre ?? ''}`}
        descripcion="El videojuego expone sus partidas en su propia API y el prototipo las lee periódicamente. Las variables que envíe, sean cuales sean, se registran y se agregan solas al esquema para configurar informes."
        acciones={<Button component={RouterLink} to="/videojuegos" startIcon={<ArrowBackIcon />}>Videojuegos</Button>} />

      {fuente && (
        <Alert severity={fuente.activa ? 'info' : 'warning'} sx={{ mb: 2 }}
          action={
            <Button color="inherit" size="small" startIcon={<SyncIcon />} disabled={!!ocupado} onClick={sincronizar}>
              Sincronizar ahora
            </Button>
          }>
          {fuente.activa ? `Lectura automática cada ${fuente.intervaloMinutos} min.` : 'Lectura automática desactivada.'}{' '}
          Última lectura: {formatoFecha(fuente.ultimaSincronizacionEl) || 'nunca'}.{' '}
          {fuente.cursorDesde ? `Se piden partidas desde ${formatoFecha(fuente.cursorDesde)}.` : 'La próxima lectura pide todas las partidas.'}
        </Alert>
      )}
      {ocupado && <LinearProgress sx={{ mb: 2 }} />}

      <Stack spacing={2}>
        <Card variant="outlined">
          <CardContent>
            <Typography variant="subtitle1" fontWeight={600} gutterBottom>1. Conexión</Typography>
            <Stack spacing={2}>
              <TextField label="URL de la API de partidas" required fullWidth placeholder="https://mijuego.uis.edu.co/api/partidas" {...campo('url')} />
              <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap' }}>
                <TextField select label="Autenticación" sx={{ minWidth: 300, flex: 1 }} {...campo('tipoAutenticacion')}>
                  {AUTENTICACIONES.map((a) => <MenuItem key={a.valor} value={a.valor}>{a.etiqueta}</MenuItem>)}
                </TextField>
                {form.tipoAutenticacion === 'CABECERA' && (
                  <TextField label="Nombre de la cabecera" placeholder="X-API-Key" sx={{ minWidth: 200 }} {...campo('nombreCabecera')} />
                )}
                {form.tipoAutenticacion !== 'NINGUNA' && (
                  <TextField label={form.tipoAutenticacion === 'BEARER' ? 'Token' : 'Clave'} type="password" sx={{ minWidth: 240, flex: 1 }}
                    autoComplete="new-password"
                    helperText={fuente?.credencialConfigurada
                      ? 'Hay una guardada (cifrada). Déjelo vacío para conservarla o escriba otra para cambiarla.'
                      : 'Se guarda cifrada y nunca se vuelve a mostrar'} {...campo('credencial')} />
                )}
              </Box>
              <Box sx={{ display: 'flex', gap: 2, alignItems: 'center', flexWrap: 'wrap' }}>
                <TextField label="Leer cada (minutos)" type="number" sx={{ width: 200 }} slotProps={{ htmlInput: { min: 1 } }} {...campo('intervaloMinutos')} />
                <FormControlLabel label="Lectura automática activa"
                  control={<Switch checked={form.activa} onChange={(e) => setForm({ ...form, activa: e.target.checked })} />} />
              </Box>
            </Stack>
          </CardContent>
        </Card>

        <Card variant="outlined">
          <CardContent>
            <Typography variant="subtitle1" fontWeight={600} gutterBottom>2. Formato de la respuesta</Typography>
            <Alert severity="info" icon={<AutoFixHighIcon />} sx={{ mb: 2 }}
              action={
                <Button variant="contained" size="small" disabled={!form.url || !!ocupado} onClick={detectar} sx={{ whiteSpace: 'nowrap' }}>
                  {ocupado === 'detectar' ? 'Detectando…' : deteccion ? 'Detectar de nuevo' : 'Detectar automáticamente'}
                </Button>
              }>
              No hace falta escribir dónde está cada dato: el prototipo consulta la API, reconoce el formato y le muestra
              cómo quedarían las partidas. Lo que no reconozca se elige de una lista con los campos que encontró.
            </Alert>
            {deteccion && (
              <Alert severity={!deteccion.ok || porElegir.length ? 'warning' : 'success'} sx={{ mb: 2 }}>
                {deteccion.ok && deteccion.faltantes.length > 0 && !porElegir.length
                  ? 'Ya eligió los datos que faltaban. Pulse «Probar conexión y mapeo» para ver cómo quedan las partidas.'
                  : deteccion.mensaje}
                {porElegir.length > 0 && <> Falta: <b>{porElegir.map((k) => ETIQUETAS[k] ?? k).join(', ')}</b>.</>}
              </Alert>
            )}
            <RadioGroup value={form.usarMapeo ? 'mapeo' : 'contrato'} onChange={(e) => setForm({ ...form, usarMapeo: e.target.value === 'mapeo' })}>
              <FormControlLabel value="contrato" control={<Radio />}
                label="La API cumple el contrato mínimo recomendado (no requiere configuración)" />
              <FormControlLabel value="mapeo" control={<Radio />}
                label="La API tiene un formato propio (se detecta automáticamente o se indica dónde está cada dato)" />
            </RadioGroup>
            {!form.usarMapeo && (
              <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }}>
                Contrato: <code>GET url?desde=&lt;ISO&gt;</code> responde <code>{'{ "partidas": [ { partidaId, codigoEstudiantil, iniciadaEl, finalizadaEl, estado, metricasResumen: {…}, eventos: [ { tipoEvento, ocurridoEl, datosEvento: {…} } ] } ], "siguiente": url|null }'}</code>.
                Las métricas y los datos de los eventos son libres. Consulte la guía de integración para más detalle.
              </Typography>
            )}
            {form.usarMapeo && (
              <Stack spacing={2} sx={{ mt: 2 }}>
                <Typography variant="body2" color="text.secondary">
                  {campos
                    ? 'Cada casilla ofrece los campos que se encontraron en la API, con un ejemplo de su valor. Elija uno o escriba la ruta a mano.'
                    : 'Pulse «Detectar automáticamente» para llenar estas casillas y poder elegir de una lista. '}
                  {' '}Las rutas usan puntos para los datos anidados (p. ej. <code>jugador.codigo</code>). Las casillas vacías usan el valor del contrato mínimo, que se muestra en gris.
                </Typography>
                <TextField select label="Paginación" sx={{ maxWidth: 460 }} {...campoMapeo('paginacion')} value={form.mapeo.paginacion ?? ''}>
                  <MenuItem value="">(contrato: URL de la página siguiente)</MenuItem>
                  {PAGINACIONES.map((p) => <MenuItem key={p.valor} value={p.valor}>{p.etiqueta}</MenuItem>)}
                </TextField>
                {GRUPOS_MAPEO.map((g) => (
                  <Box key={g.titulo}>
                    <Typography variant="subtitle2" sx={{ mb: 1 }}>{g.titulo}</Typography>
                    <Rejilla min={260}>
                      {g.campos.map(([k, etiqueta, ayuda]) => (
                        <CampoRuta key={k} etiqueta={etiqueta} ayuda={ayuda} valor={form.mapeo[k] ?? ''} opciones={opcionesDe(k)}
                          onCambio={(v) => fijarMapeo(k, v)}
                          estado={!deteccion?.ok ? null : deteccion.faltantes.includes(k) && !form.mapeo[k] ? 'falta'
                            : deteccion.detectados.includes(k) && (form.mapeo[k] ?? '') === (deteccion.mapeo[k] ?? '') ? 'detectado' : null}
                          obligatorio={OBLIGATORIOS.includes(k)}
                          placeholder={k === 'parametroDesde' ? '(vacío: se pide todo y se descartan las repetidas)' : defectos[k] || CONTRATO[k] || ''} />
                      ))}
                      {g.titulo === 'Datos de la partida' && (
                        <Box>
                          <TextField label="Valores que significan «abandonada»" size="small" placeholder="ABANDONADA" fullWidth
                            helperText="Separados por coma, p. ej. quit, timeout. Los demás cuentan como completada."
                            slotProps={{ inputLabel: { shrink: true } }} {...campoMapeo('valoresAbandonada')} />
                          {valoresEstado.length > 0 && (
                            <Box sx={{ display: 'flex', gap: 0.5, flexWrap: 'wrap', alignItems: 'center', mt: 0.5 }}>
                              <Typography variant="caption" color="text.secondary">Valores vistos en «{form.mapeo.estado}» (pulse los que son abandono):</Typography>
                              {valoresEstado.map((v) => {
                                const activo = valoresAbandonada.some((x) => x.toLowerCase() === v.toLowerCase())
                                return <Chip key={v} size="small" label={v} color={activo ? 'warning' : 'default'}
                                  variant={activo ? 'filled' : 'outlined'} onClick={() => alternarAbandonada(v)} />
                              })}
                            </Box>
                          )}
                        </Box>
                      )}
                    </Rejilla>
                  </Box>
                ))}
                <Box>
                  <Typography variant="subtitle2">Métricas con nombre propio</Typography>
                  <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
                    Todas las métricas del videojuego se registran solas con el nombre que traen en la API. Use esta sección
                    para <b>darle un nombre claro</b> a un dato (p. ej. <code>i_a</code> → «corriente») o para tomar uno que
                    está fuera del objeto de métricas. Quedará disponible en los informes con ese nombre.
                  </Typography>
                  <Stack spacing={1}>
                    {adicionales.map((a, i) => (
                      <Box key={i} sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', sm: '1fr 1fr auto' }, gap: 1, alignItems: 'start' }}>
                        <TextField size="small" label="Nombre de la métrica" placeholder="corriente" value={a.nombre}
                          onChange={(e) => fijarAdicional(i, { nombre: e.target.value })}
                          helperText={a.nombre.trim() && claveDe(a.nombre) !== a.nombre.trim() ? `Se registrará como «${claveDe(a.nombre)}»` : ' '}
                          slotProps={{ inputLabel: { shrink: true }, htmlInput: { maxLength: 60 } }} />
                        <CampoRuta etiqueta="Campo de la API" ayuda={campos ? 'Elija de la lista el campo donde viene ese dato.' : 'Pulse «Detectar automáticamente» para elegir de una lista, o escriba la ruta.'}
                          valor={a.ruta} opciones={opcionesDe('metricaAdicional')} onCambio={(v) => fijarAdicional(i, { ruta: v })}
                          estado={null} placeholder="p. ej. i_a o sensor.corriente" />
                        <IconButton aria-label={`Quitar la métrica ${a.nombre || i + 1}`} sx={{ mt: 0.25 }}
                          onClick={() => fijarMapeo('metricasAdicionales', adicionales.filter((_, j) => j !== i))}>
                          <DeleteIcon fontSize="small" />
                        </IconButton>
                      </Box>
                    ))}
                  </Stack>
                  <Button size="small" startIcon={<AddIcon />} sx={{ mt: adicionales.length ? 0.5 : 0 }} disabled={adicionales.length >= 40}
                    onClick={() => fijarMapeo('metricasAdicionales', [...adicionales, { nombre: '', ruta: '' }])}>
                    Agregar métrica
                  </Button>
                </Box>
              </Stack>
            )}
          </CardContent>
        </Card>

        <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap' }}>
          <Button variant="outlined" startIcon={<ScienceOutlinedIcon />} disabled={!form.url || !!ocupado} onClick={probar}>
            Probar conexión y mapeo
          </Button>
          <Button variant="contained" disabled={!form.url || !!ocupado} onClick={guardar}>Guardar configuración</Button>
          {fuente && (
            <>
              <Button startIcon={<PlayArrowIcon />} disabled={!!ocupado} onClick={sincronizar}>Sincronizar ahora</Button>
              <Tooltip title="La próxima lectura pedirá todas las partidas otra vez (sin duplicar las ya registradas)">
                <span><Button disabled={!!ocupado} onClick={() => setConfirmar('reiniciar')}>Releer desde el inicio</Button></span>
              </Tooltip>
              <Button color="error" disabled={!!ocupado} onClick={() => setConfirmar('eliminar')}>Dejar de leer la API</Button>
            </>
          )}
        </Box>

        {prueba && <ResultadoPrueba prueba={prueba} />}

        <Card variant="outlined">
          <CardContent>
            <Typography variant="subtitle1" fontWeight={600} gutterBottom>Historial de lecturas</Typography>
            {historial.datos?.length === 0 && <Vacio>Todavía no se ha leído la API.</Vacio>}
            {historial.datos?.length > 0 && (
              <Box sx={{ overflowX: 'auto' }}>
                <Table size="small">
                  <TableHead>
                    <TableRow>
                      <TableCell>Fecha</TableCell><TableCell>Estado</TableCell><TableCell>Lanzada por</TableCell>
                      <TableCell align="right">Leídas</TableCell><TableCell align="right">Nuevas</TableCell>
                      <TableCell align="right">Sin asignar</TableCell><TableCell align="right">Con error</TableCell>
                      <TableCell align="right">Variables nuevas</TableCell><TableCell>Detalle</TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {historial.datos.map((s) => (
                      <TableRow key={s.id}>
                        <TableCell sx={{ whiteSpace: 'nowrap' }}>{formatoFecha(s.iniciadaEl)}</TableCell>
                        <TableCell><Chip size="small" label={s.estado} color={COLOR_ESTADO[s.estado]} /></TableCell>
                        <TableCell>{s.usuarioNombre ?? 'Automática'}</TableCell>
                        <TableCell align="right">{s.partidasLeidas}</TableCell>
                        <TableCell align="right">{s.partidasNuevas}</TableCell>
                        <TableCell align="right">{s.partidasSinAsignar}</TableCell>
                        <TableCell align="right">{s.partidasConError}</TableCell>
                        <TableCell align="right">{s.variablesNuevas}</TableCell>
                        <TableCell sx={{ minWidth: 260 }}>
                          <Typography variant="body2">{s.mensaje}</Typography>
                          {s.errores?.slice(0, 3).map((e, i) => (
                            <Typography key={i} variant="caption" color="error" component="div">{e}</Typography>
                          ))}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </Box>
            )}
          </CardContent>
        </Card>
      </Stack>

      <DialogoConfirmar abierto={!!confirmar} peligro={confirmar === 'eliminar'}
        titulo={confirmar === 'eliminar' ? 'Dejar de leer la API' : 'Releer desde el inicio'}
        mensaje={confirmar === 'eliminar'
          ? 'Se eliminará la configuración y el historial de lecturas. Las partidas ya registradas se conservan.'
          : 'La próxima lectura pedirá todas las partidas a la API. Las que ya están registradas no se duplican.'}
        textoConfirmar={confirmar === 'eliminar' ? 'Dejar de leer' : 'Releer'}
        onConfirmar={accionConfirmada} onCancelar={() => setConfirmar(null)} />
    </Box>
  )
}

/** Nombre legible de cada dato del mapeo. */
const ETIQUETAS = Object.fromEntries(GRUPOS_MAPEO.flatMap((g) => g.campos.map(([k, etiqueta]) => [k, etiqueta])))

/**
 * Casilla de un dato del mapeo. Tras detectar el formato ofrece los campos encontrados en la API (ruta, tipo y un
 * ejemplo) para elegir; siempre se puede escribir la ruta a mano.
 */
function CampoRuta({ etiqueta, ayuda, valor, opciones, onCambio, estado, obligatorio, placeholder }) {
  const textoAyuda = estado === 'falta'
    ? <><b>No se reconoció.</b> Elíjalo de la lista. {ayuda}</>
    : estado === 'detectado' ? <><Box component="span" sx={{ color: 'success.main', fontWeight: 600 }}>✓ Detectado.</Box> {ayuda}</>
      : ayuda
  return (
    <Autocomplete freeSolo size="small" options={opciones} value={valor || null} inputValue={valor}
      forcePopupIcon={opciones.length > 0} openOnFocus selectOnFocus handleHomeEndKeys
      getOptionLabel={(o) => (typeof o === 'string' ? o : o.ruta)}
      isOptionEqualToValue={(o, v) => o.ruta === (typeof v === 'string' ? v : v.ruta)}
      filterOptions={(ops, { inputValue }) => {
        const q = inputValue.trim().toLowerCase()
        // Con un valor ya elegido se muestran todas las opciones, para poder cambiarlo sin borrar primero
        if (!q || ops.some((o) => o.ruta === inputValue)) return ops
        return ops.filter((o) => o.ruta.toLowerCase().includes(q) || (o.ejemplo ?? '').toLowerCase().includes(q))
      }}
      onChange={(_, o) => onCambio(o === null ? '' : typeof o === 'string' ? o : o.ruta)}
      onInputChange={(_, texto, motivo) => { if (motivo === 'input' || motivo === 'clear') onCambio(texto) }}
      noOptionsText="Ningún campo coincide"
      renderOption={({ key, ...props }, o) => (
        <Box component="li" key={key} {...props} sx={{ display: 'block !important' }}>
          <Box sx={{ display: 'flex', gap: 1, alignItems: 'baseline', justifyContent: 'space-between' }}>
            <Typography variant="body2" sx={{ fontFamily: 'monospace', wordBreak: 'break-all' }}>{o.ruta}</Typography>
            <Typography variant="caption" color="text.secondary" sx={{ whiteSpace: 'nowrap' }}>{NOMBRE_TIPO[o.tipo] ?? o.tipo}</Typography>
          </Box>
          {o.ejemplo && <Typography variant="caption" color="text.secondary" sx={{ display: 'block', wordBreak: 'break-word' }}>p. ej. {o.ejemplo}</Typography>}
        </Box>
      )}
      renderInput={(params) => (
        <TextField {...params} label={obligatorio ? `${etiqueta} *` : etiqueta} placeholder={placeholder} helperText={textoAyuda}
          error={estado === 'falta'} slotProps={{ ...params.slotProps, inputLabel: { ...params.slotProps?.inputLabel, shrink: true } }} />
      )} />
  )
}

/** Valores del contrato mínimo (para mostrarlos como ayuda antes de guardar). */
const CONTRATO = {
  rutaLista: 'partidas', id: 'partidaId', codigoEstudiantil: 'codigoEstudiantil', nombreEstudiante: 'nombreEstudiante',
  iniciadaEl: 'iniciadaEl', finalizadaEl: 'finalizadaEl', duracionSegundos: 'duracionSegundos', estado: 'estado',
  metricas: 'metricasResumen', eventos: 'eventos', eventoTipo: 'tipoEvento', eventoOcurridoEl: 'ocurridoEl',
  eventoDatos: 'datosEvento', parametroDesde: 'desde', parametroPagina: 'pagina', rutaSiguiente: 'siguiente',
}

function ResultadoPrueba({ prueba }) {
  const variables = prueba.variablesDetectadas
  return (
    <Card variant="outlined">
      <CardContent>
        <Alert severity={prueba.ok ? (prueba.errores.length ? 'warning' : 'success') : 'error'} sx={{ mb: 2 }}>
          <strong>{prueba.mensaje}</strong>
          <div><small>Consulta: {prueba.urlConsultada}{prueba.haySiguientePagina ? ' · hay más páginas' : ''}</small></div>
          {prueba.errores.map((e, i) => <div key={i}><small>{e}</small></div>)}
        </Alert>
        {variables && (variables.metricas.length > 0 || variables.eventos.length > 0) && (
          <Box sx={{ mb: 2 }}>
            <Typography variant="subtitle2" gutterBottom>Variables detectadas (se agregarán solas al esquema)</Typography>
            <Box sx={{ display: 'flex', gap: 0.5, flexWrap: 'wrap', mb: 1 }}>
              {variables.metricas.map((m) => <Chip key={m.clave} size="small" label={`${m.clave} · ${m.tipo.toLowerCase()}`} />)}
            </Box>
            {variables.eventos.map((ev) => (
              <Box key={ev.tipo} sx={{ display: 'flex', gap: 0.5, flexWrap: 'wrap', alignItems: 'center', mb: 0.5 }}>
                <Chip size="small" color="primary" variant="outlined" label={`evento ${ev.tipo}`} />
                {ev.campos.map((c) => <Chip key={c.clave} size="small" variant="outlined" label={`${c.clave} · ${c.tipo.toLowerCase()}`} />)}
              </Box>
            ))}
          </Box>
        )}
        <Rejilla min={340}>
          <Bloque titulo="Primera partida tal como la entrega la API" valor={prueba.muestraOriginal} />
          <Bloque titulo="Cómo la interpreta el prototipo" valor={prueba.muestraNormalizada} />
        </Rejilla>
      </CardContent>
    </Card>
  )
}

function Bloque({ titulo, valor }) {
  if (valor === null || valor === undefined) return null
  return (
    <Box>
      <Typography variant="subtitle2" gutterBottom>{titulo}</Typography>
      <Box component="pre" sx={{ m: 0, p: 1.5, bgcolor: 'grey.100', borderRadius: 1, fontSize: 12, maxHeight: 360, overflow: 'auto' }}>
        {JSON.stringify(valor, null, 2)}
      </Box>
    </Box>
  )
}
