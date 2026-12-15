import DownloadIcon from '@mui/icons-material/Download'
import PrintIcon from '@mui/icons-material/Print'
import {
  Alert, Box, Button, Checkbox, Chip, LinearProgress, ListItemText, MenuItem, Paper, Stack, TextField, Typography,
} from '@mui/material'
import { useCallback, useEffect, useState } from 'react'
import { Link as RouterLink, useParams } from 'react-router-dom'
import { api } from '../api'
import { EncabezadoPagina } from '../components/Comunes'
import { AGRUPACIONES } from '../components/camposInforme'
import { useNotificar } from '../components/Notificaciones'
import { useCargar } from '../components/useCargar'
import VistaInforme from '../components/VistaInforme'
import { descargarCsv, formatoFecha } from '../utilidades'

/** Generar y consultar un informe a partir de un modelo (caso de uso del tutor). */
export default function VerInforme() {
  const { id } = useParams()
  const notificar = useNotificar()
  const { datos, cargando, error } = useCargar(async () => {
    const [plantilla, grupos] = await Promise.all([api.get(`/informes/plantillas/${id}`), api.get('/grupos')])
    return { plantilla, grupos }
  }, [id])
  const [filtros, setFiltros] = useState({ grupoIds: [], desde: '', hasta: '', ultimosDias: '' })
  const [resultado, setResultado] = useState(null)
  const [generando, setGenerando] = useState(false)

  const generar = useCallback(async (f) => {
    setGenerando(true)
    try {
      setResultado(await api.post(`/informes/plantillas/${id}/generar`, {
        grupoIds: f.grupoIds.length ? f.grupoIds : null,
        desde: f.desde || null,
        hasta: f.hasta || null,
        ultimosDias: f.ultimosDias ? Number(f.ultimosDias) : null,
      }))
    } catch (e) {
      notificar(e.message, 'error')
    } finally {
      setGenerando(false)
    }
  }, [id, notificar])

  useEffect(() => {
    if (!datos) return
    const f = datos.plantilla.configuracion.filtros ?? {}
    const iniciales = { grupoIds: f.grupoIds ?? [], desde: f.desde ?? '', hasta: f.hasta ?? '', ultimosDias: f.ultimosDias ?? '' }
    setFiltros(iniciales)
    generar(iniciales)
  }, [datos, generar])

  if (cargando) return <LinearProgress />
  if (error) return <Alert severity="error">{error}</Alert>
  const { plantilla, grupos } = datos
  const gruposDelJuego = grupos.filter((g) => g.videojuegoId === plantilla.videojuegoId)
  const set = (c) => setFiltros((x) => ({ ...x, ...c }))
  const agrupacion = AGRUPACIONES.find((a) => a.valor === plantilla.configuracion.agrupacion.tipo)?.texto

  return (
    <Box>
      <EncabezadoPagina titulo={plantilla.titulo}
        descripcion={`${plantilla.videojuegoNombre} · ${agrupacion}`}
        acciones={<Box sx={{ display: 'flex', gap: 1, displayPrint: 'none' }}>
          <Button component={RouterLink} to={`/informes/${id}/editar`}>Configurar modelo</Button>
          <Button startIcon={<DownloadIcon />} disabled={!resultado?.filas.length}
            onClick={() => descargarCsv(plantilla.titulo, resultado.columnas, resultado.filas)}>CSV</Button>
          <Button startIcon={<PrintIcon />} disabled={!resultado} onClick={() => window.print()}>Imprimir / PDF</Button>
        </Box>} />

      <Paper variant="outlined" sx={{ p: 2, mb: 2, displayPrint: 'none' }} component="form"
        onSubmit={(e) => { e.preventDefault(); generar(filtros) }}>
        <Stack direction="row" spacing={1.5} useFlexGap sx={{ flexWrap: 'wrap' }} alignItems="center">
          <TextField select size="small" label="Grupos" sx={{ minWidth: 240 }}
            slotProps={{ select: { multiple: true, renderValue: (s) => s.length ? `${s.length} grupo(s)` : 'Todos' } }}
            value={filtros.grupoIds} onChange={(e) => set({ grupoIds: e.target.value })}>
            {gruposDelJuego.map((g) => (
              <MenuItem key={g.id} value={g.id}>
                <Checkbox size="small" checked={filtros.grupoIds.includes(g.id)} />
                <ListItemText primary={`${g.nombre} (${g.periodoAcademico})`} />
              </MenuItem>
            ))}
          </TextField>
          <TextField size="small" type="number" label="Últimos N días" sx={{ width: 150 }} value={filtros.ultimosDias}
            onChange={(e) => set({ ultimosDias: e.target.value, desde: '', hasta: '' })} />
          <TextField size="small" type="date" label="Desde" slotProps={{ inputLabel: { shrink: true } }} value={filtros.desde}
            onChange={(e) => set({ desde: e.target.value, ultimosDias: '' })} />
          <TextField size="small" type="date" label="Hasta" slotProps={{ inputLabel: { shrink: true } }} value={filtros.hasta}
            onChange={(e) => set({ hasta: e.target.value, ultimosDias: '' })} />
          <Button type="submit" variant="contained" disabled={generando}>Generar informe</Button>
        </Stack>
      </Paper>

      <Paper variant="outlined" sx={{ p: 2 }}>
        {generando && <LinearProgress sx={{ mb: 2 }} />}
        {resultado && (
          <>
            <Stack direction="row" spacing={1} useFlexGap sx={{ mb: 2, flexWrap: 'wrap' }}>
              <Chip size="small" label={`Generado ${formatoFecha(resultado.generadoEl)}`} />
              {resultado.filtrosAplicados?.ultimosDias && <Chip size="small" label={`Últimos ${resultado.filtrosAplicados.ultimosDias} días`} />}
              {resultado.filtrosAplicados?.desde && <Chip size="small" label={`Desde ${resultado.filtrosAplicados.desde}`} />}
              {resultado.filtrosAplicados?.hasta && <Chip size="small" label={`Hasta ${resultado.filtrosAplicados.hasta}`} />}
              {resultado.filtrosAplicados?.grupoIds?.length > 0 && <Chip size="small" label={`${resultado.filtrosAplicados.grupoIds.length} grupo(s)`} />}
              {resultado.filtrosAplicados?.estados?.map((s) => <Chip key={s} size="small" label={s} />)}
              {resultado.filtrosAplicados?.condiciones?.map((c, i) => <Chip key={i} size="small" label={`${c.campo} ${c.operador} ${c.valor}`} />)}
            </Stack>
            <VistaInforme resultado={resultado} />
          </>
        )}
        {!resultado && !generando && <Typography color="text.secondary">Pulse «Generar informe».</Typography>}
      </Paper>
    </Box>
  )
}
