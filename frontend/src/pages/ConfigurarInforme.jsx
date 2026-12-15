import AddIcon from '@mui/icons-material/Add'
import DeleteIcon from '@mui/icons-material/DeleteOutlined'
import {
  Alert, Box, Button, Checkbox, Divider, IconButton, LinearProgress, ListItemText, MenuItem, Paper, Stack, TextField,
  ToggleButton, ToggleButtonGroup, Typography,
} from '@mui/material'
import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { api } from '../api'
import { EncabezadoPagina } from '../components/Comunes'
import {
  AGREGACIONES, AGRUPACIONES, OPERADORES, VISUALIZACIONES, aFormulario, camposDisponibles, configuracionInicial,
  normalizarConfiguracion,
} from '../components/camposInforme'
import { useNotificar } from '../components/Notificaciones'
import { useCargar } from '../components/useCargar'
import VistaInforme from '../components/VistaInforme'

/** Configurar y guardar un modelo de informe (caso de uso del tutor). */
export default function ConfigurarInforme() {
  const { id } = useParams()
  const navegar = useNavigate()
  const notificar = useNotificar()
  const [titulo, setTitulo] = useState('')
  const [videojuegoId, setVideojuegoId] = useState('')
  const [c, setC] = useState(configuracionInicial)
  const [vista, setVista] = useState(null)
  const [generando, setGenerando] = useState(false)

  const { datos: opciones, cargando, error } = useCargar(async () => {
    const [videojuegos, grupos, plantilla] = await Promise.all([
      api.get('/videojuegos'), api.get('/grupos'), id ? api.get(`/informes/plantillas/${id}`) : null,
    ])
    return { videojuegos, grupos, plantilla }
  }, [id])

  useEffect(() => {
    if (!opciones) return
    if (opciones.plantilla) {
      setTitulo(opciones.plantilla.titulo)
      setVideojuegoId(opciones.plantilla.videojuegoId)
      setC(aFormulario(opciones.plantilla.configuracion))
    } else if (opciones.videojuegos.length === 1) {
      setVideojuegoId(opciones.videojuegos[0].id)
    }
  }, [opciones])

  const videojuego = opciones?.videojuegos.find((v) => v.id === videojuegoId)
  const esquema = videojuego?.esquemaVariables
  const campos = useMemo(() => camposDisponibles(esquema, c.fuente, c.tipoEvento), [esquema, c.fuente, c.tipoEvento])
  const gruposDelJuego = opciones?.grupos.filter((g) => g.videojuegoId === videojuegoId) ?? []

  const set = (cambios) => setC((x) => ({ ...x, ...cambios }))
  const setFiltros = (cambios) => setC((x) => ({ ...x, filtros: { ...x.filtros, ...cambios } }))
  const setIndicador = (i, cambios) => set({ indicadores: c.indicadores.map((x, j) => (j === i ? { ...x, ...cambios } : x)) })
  const setCondicion = (i, cambios) =>
    setFiltros({ condiciones: c.filtros.condiciones.map((x, j) => (j === i ? { ...x, ...cambios } : x)) })

  const camposPara = (agregacion) => {
    const tipos = AGREGACIONES.find((a) => a.valor === agregacion)?.tipos
    return tipos ? campos.filter((x) => tipos.includes(x.tipo)) : campos
  }

  const vistaPrevia = async () => {
    if (!videojuegoId) return notificar('Seleccione un videojuego', 'warning')
    setGenerando(true)
    try {
      setVista(await api.post('/informes/vista-previa', { videojuegoId, configuracion: normalizarConfiguracion(c) }))
    } catch (e) {
      notificar(e.message, 'error')
      setVista(null)
    } finally {
      setGenerando(false)
    }
  }

  const guardar = async () => {
    const cuerpo = { titulo, videojuegoId, configuracion: normalizarConfiguracion(c) }
    try {
      const r = id ? await api.put(`/informes/plantillas/${id}`, cuerpo) : await api.post('/informes/plantillas', cuerpo)
      notificar('Modelo de informe guardado')
      navegar(`/informes/${r.id}`)
    } catch (e) {
      notificar(e.message, 'error')
    }
  }

  if (cargando) return <LinearProgress />
  if (error) return <Alert severity="error">{error}</Alert>
  if (opciones.videojuegos.length === 0) {
    return <Alert severity="info">No tiene videojuegos disponibles. Un administrador debe asignarle un grupo con un videojuego.</Alert>
  }

  return (
    <Box>
      <EncabezadoPagina titulo={id ? 'Configurar modelo de informe' : 'Nuevo modelo de informe'}
        descripcion="Defina qué datos usar, qué indicadores calcular, cómo agruparlos, qué filtrar y cómo visualizarlos."
        acciones={<>
          <Button onClick={() => navegar('/informes')}>Cancelar</Button>
          <Button variant="outlined" onClick={vistaPrevia} disabled={generando}>Vista previa</Button>
          <Button variant="contained" onClick={guardar} disabled={!titulo || !videojuegoId}>Guardar modelo</Button>
        </>} />

      <Stack spacing={2}>
        <Seccion numero="1" titulo="Datos de origen">
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
            <TextField label="Título del informe" required value={titulo} onChange={(e) => setTitulo(e.target.value)} sx={{ flex: 1 }} />
            <TextField select label="Videojuego" required value={videojuegoId} sx={{ minWidth: 260 }}
              onChange={(e) => { setVideojuegoId(e.target.value); setC(configuracionInicial()); setVista(null) }}>
              {opciones.videojuegos.map((v) => <MenuItem key={v.id} value={v.id}>{v.nombre}</MenuItem>)}
            </TextField>
          </Stack>
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} sx={{ mt: 2 }} alignItems={{ md: 'center' }}>
            <ToggleButtonGroup exclusive size="small" value={c.fuente}
              onChange={(_, v) => v && set({ fuente: v, tipoEvento: '', indicadores: [{ campo: '', agregacion: 'CONTEO', etiqueta: v === 'EVENTOS' ? 'Eventos' : 'Partidas' }] })}>
              <ToggleButton value="PARTIDAS">Partidas (métricas de resumen)</ToggleButton>
              <ToggleButton value="EVENTOS">Eventos de telemetría</ToggleButton>
            </ToggleButtonGroup>
            {c.fuente === 'EVENTOS' && (
              <TextField select size="small" label="Tipo de evento" value={c.tipoEvento} sx={{ minWidth: 240 }}
                onChange={(e) => set({ tipoEvento: e.target.value })}
                helperText={esquema?.eventos?.length ? '' : 'El videojuego no declara tipos de evento'}>
                {esquema?.eventos?.map((e) => <MenuItem key={e.tipo} value={e.tipo}>{e.tipo}{e.descripcion ? ` — ${e.descripcion}` : ''}</MenuItem>)}
              </TextField>
            )}
          </Stack>
        </Seccion>

        <Seccion numero="2" titulo="Indicadores">
          <Stack spacing={1.5}>
            {c.indicadores.map((ind, i) => (
              <Stack key={i} direction="row" spacing={1} useFlexGap alignItems="center" sx={{ flexWrap: 'wrap' }}>
                <TextField select size="small" label="Cálculo" value={ind.agregacion} sx={{ minWidth: 260 }}
                  onChange={(e) => {
                    const ag = e.target.value
                    const valido = camposPara(ag).some((x) => x.valor === ind.campo)
                    setIndicador(i, { agregacion: ag, campo: valido ? ind.campo : '' })
                  }}>
                  {AGREGACIONES.map((a) => <MenuItem key={a.valor} value={a.valor}>{a.texto}</MenuItem>)}
                </TextField>
                <TextField select size="small" label="Sobre la variable" value={ind.campo} sx={{ flex: 1, minWidth: 220 }}
                  onChange={(e) => setIndicador(i, { campo: e.target.value })}>
                  {ind.agregacion === 'CONTEO' && <MenuItem value="">{c.fuente === 'EVENTOS' ? '(número de eventos)' : '(número de partidas)'}</MenuItem>}
                  {camposPara(ind.agregacion).map((x) => <MenuItem key={x.valor} value={x.valor}>{x.texto}</MenuItem>)}
                </TextField>
                <TextField size="small" label="Nombre de la columna" value={ind.etiqueta} sx={{ minWidth: 200 }}
                  onChange={(e) => setIndicador(i, { etiqueta: e.target.value })} />
                <IconButton aria-label="Quitar indicador" disabled={c.indicadores.length === 1}
                  onClick={() => set({ indicadores: c.indicadores.filter((_, j) => j !== i) })}><DeleteIcon /></IconButton>
              </Stack>
            ))}
            <Box>
              <Button size="small" startIcon={<AddIcon />} disabled={c.indicadores.length >= 10}
                onClick={() => set({ indicadores: [...c.indicadores, { campo: '', agregacion: 'PROMEDIO', etiqueta: '' }] })}>
                Agregar indicador
              </Button>
            </Box>
          </Stack>
        </Seccion>

        <Seccion numero="3" titulo="Agrupación y visualización">
          <Stack direction="row" spacing={2} useFlexGap alignItems="center" sx={{ flexWrap: 'wrap' }}>
            <TextField select size="small" label="Agrupar resultados" value={c.agrupacion.tipo} sx={{ minWidth: 280 }}
              onChange={(e) => set({ agrupacion: { tipo: e.target.value, campo: '' } })}>
              {AGRUPACIONES.map((a) => <MenuItem key={a.valor} value={a.valor}>{a.texto}</MenuItem>)}
            </TextField>
            {c.agrupacion.tipo === 'CAMPO' && (
              <TextField select size="small" label="Variable" value={c.agrupacion.campo} sx={{ minWidth: 240 }}
                onChange={(e) => set({ agrupacion: { ...c.agrupacion, campo: e.target.value } })}>
                {campos.map((x) => <MenuItem key={x.valor} value={x.valor}>{x.texto}</MenuItem>)}
              </TextField>
            )}
            <ToggleButtonGroup exclusive size="small" value={c.visualizacion} onChange={(_, v) => v && set({ visualizacion: v })}>
              {VISUALIZACIONES.map((v) => <ToggleButton key={v.valor} value={v.valor}>{v.texto}</ToggleButton>)}
            </ToggleButtonGroup>
          </Stack>
          {c.visualizacion === 'TORTA' && c.indicadores.length > 1 && (
            <Typography variant="caption" color="text.secondary">El gráfico de torta usa solo el primer indicador.</Typography>
          )}
        </Seccion>

        <Seccion numero="4" titulo="Filtros predeterminados" subtitulo="Pueden cambiarse al generar el informe.">
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} useFlexGap sx={{ flexWrap: 'wrap' }}>
            <TextField select size="small" label="Grupos" sx={{ minWidth: 240 }}
              slotProps={{ select: { multiple: true, renderValue: (s) => s.length ? `${s.length} grupo(s)` : 'Todos' } }}
              value={c.filtros.grupoIds} onChange={(e) => setFiltros({ grupoIds: e.target.value })}>
              {gruposDelJuego.map((g) => (
                <MenuItem key={g.id} value={g.id}>
                  <Checkbox size="small" checked={c.filtros.grupoIds.includes(g.id)} />
                  <ListItemText primary={`${g.nombre} (${g.periodoAcademico})`} />
                </MenuItem>
              ))}
            </TextField>
            <TextField select size="small" label="Estado de partida" sx={{ minWidth: 200 }}
              slotProps={{ select: { multiple: true, renderValue: (s) => s.length ? s.join(', ') : 'Todos' } }}
              value={c.filtros.estados} onChange={(e) => setFiltros({ estados: e.target.value })}>
              {['COMPLETADA', 'ABANDONADA'].map((s) => (
                <MenuItem key={s} value={s}><Checkbox size="small" checked={c.filtros.estados.includes(s)} />{s}</MenuItem>
              ))}
            </TextField>
            <TextField size="small" type="number" label="Últimos N días" value={c.filtros.ultimosDias} sx={{ width: 150 }}
              onChange={(e) => setFiltros({ ultimosDias: e.target.value, desde: '', hasta: '' })} />
            <TextField size="small" type="date" label="Desde" value={c.filtros.desde} slotProps={{ inputLabel: { shrink: true } }}
              onChange={(e) => setFiltros({ desde: e.target.value, ultimosDias: '' })} />
            <TextField size="small" type="date" label="Hasta" value={c.filtros.hasta} slotProps={{ inputLabel: { shrink: true } }}
              onChange={(e) => setFiltros({ hasta: e.target.value, ultimosDias: '' })} />
          </Stack>
          <Divider sx={{ my: 2 }} />
          <Typography variant="body2" sx={{ mb: 1 }}>Condiciones sobre variables (por ejemplo, nivel ≥ 2):</Typography>
          <Stack spacing={1}>
            {c.filtros.condiciones.map((cond, i) => (
              <Stack key={i} direction="row" spacing={1} useFlexGap alignItems="center" sx={{ flexWrap: 'wrap' }}>
                <TextField select size="small" label="Variable" value={cond.campo} sx={{ minWidth: 240 }}
                  onChange={(e) => setCondicion(i, { campo: e.target.value })}>
                  {campos.map((x) => <MenuItem key={x.valor} value={x.valor}>{x.texto}</MenuItem>)}
                </TextField>
                <TextField select size="small" label="Operador" value={cond.operador} sx={{ width: 120 }}
                  onChange={(e) => setCondicion(i, { operador: e.target.value })}>
                  {OPERADORES.map((o) => <MenuItem key={o.valor} value={o.valor}>{o.texto}</MenuItem>)}
                </TextField>
                <TextField size="small" label="Valor" value={cond.valor} onChange={(e) => setCondicion(i, { valor: e.target.value })} />
                <IconButton aria-label="Quitar condición"
                  onClick={() => setFiltros({ condiciones: c.filtros.condiciones.filter((_, j) => j !== i) })}><DeleteIcon /></IconButton>
              </Stack>
            ))}
            <Box>
              <Button size="small" startIcon={<AddIcon />} disabled={c.filtros.condiciones.length >= 10}
                onClick={() => setFiltros({ condiciones: [...c.filtros.condiciones, { campo: '', operador: 'IGUAL', valor: '' }] })}>
                Agregar condición
              </Button>
            </Box>
          </Stack>
        </Seccion>

        {(generando || vista) && (
          <Paper variant="outlined" sx={{ p: 2 }}>
            <Typography variant="subtitle1" fontWeight={600} gutterBottom>Vista previa</Typography>
            {generando ? <LinearProgress /> : <VistaInforme resultado={vista} />}
          </Paper>
        )}
      </Stack>
    </Box>
  )
}

function Seccion({ numero, titulo, subtitulo, children }) {
  return (
    <Paper variant="outlined" sx={{ p: 2 }}>
      <Typography variant="subtitle1" fontWeight={600}>{numero}. {titulo}</Typography>
      {subtitulo && <Typography variant="caption" color="text.secondary">{subtitulo}</Typography>}
      <Box sx={{ mt: 1.5 }}>{children}</Box>
    </Paper>
  )
}
