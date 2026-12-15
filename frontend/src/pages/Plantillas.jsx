import AddIcon from '@mui/icons-material/Add'
import {
  Alert, Box, Button, Card, CardActions, CardContent, Chip, LinearProgress, Stack, Typography,
} from '@mui/material'
import { useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import { api } from '../api'
import { useAuth } from '../auth'
import { DialogoConfirmar, EncabezadoPagina, Rejilla, Vacio } from '../components/Comunes'
import { AGRUPACIONES, VISUALIZACIONES } from '../components/camposInforme'
import { useNotificar } from '../components/Notificaciones'
import { useCargar } from '../components/useCargar'
import { formatoFecha } from '../utilidades'

export default function Plantillas() {
  const { esAdmin } = useAuth()
  const notificar = useNotificar()
  const { datos, cargando, error, recargar } = useCargar(() => api.get('/informes/plantillas'))
  const [eliminar, setEliminar] = useState(null)

  const confirmarEliminar = async () => {
    const p = eliminar
    setEliminar(null)
    try {
      await api.del(`/informes/plantillas/${p.id}`)
      notificar('Modelo de informe eliminado')
      recargar()
    } catch (e) {
      notificar(e.message, 'error')
    }
  }

  return (
    <Box>
      <EncabezadoPagina titulo="Informes de seguimiento"
        descripcion="Modelos de informe configurables: elija los datos, indicadores, agrupación, filtros y visualización según las variables de cada videojuego."
        acciones={<Button variant="contained" startIcon={<AddIcon />} component={RouterLink} to="/informes/nuevo">Nuevo modelo</Button>} />
      {cargando && <LinearProgress />}
      {error && <Alert severity="error">{error}</Alert>}
      {datos?.length === 0 && <Vacio>No hay modelos de informe. Cree el primero con «Nuevo modelo».</Vacio>}
      <Rejilla min={300}>
        {datos?.map((p) => (
          <Card key={p.id} variant="outlined" sx={{ display: 'flex', flexDirection: 'column' }}>
            <CardContent sx={{ flex: 1 }}>
              <Typography variant="h6" gutterBottom>{p.titulo}</Typography>
              <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: 'wrap', mb: 1 }}>
                <Chip size="small" color="primary" variant="outlined" label={p.videojuegoNombre} />
                <Chip size="small" label={VISUALIZACIONES.find((v) => v.valor === p.configuracion.visualizacion)?.texto} />
                <Chip size="small" label={AGRUPACIONES.find((a) => a.valor === p.configuracion.agrupacion.tipo)?.texto} />
              </Stack>
              <Typography variant="caption" color="text.secondary" component="div">
                {p.configuracion.indicadores.length} indicador(es) · fuente {p.configuracion.fuente.toLowerCase()}
                {p.configuracion.tipoEvento ? ` (${p.configuracion.tipoEvento})` : ''}
              </Typography>
              <Typography variant="caption" color="text.secondary" component="div">
                Actualizado {formatoFecha(p.actualizadoEl)}{esAdmin ? ` · ${p.tutorNombre}` : ''}
              </Typography>
            </CardContent>
            <CardActions>
              <Button size="small" variant="contained" component={RouterLink} to={`/informes/${p.id}`}>Generar</Button>
              <Button size="small" component={RouterLink} to={`/informes/${p.id}/editar`}>Configurar</Button>
              <Button size="small" color="error" onClick={() => setEliminar(p)}>Eliminar</Button>
            </CardActions>
          </Card>
        ))}
      </Rejilla>
      <DialogoConfirmar abierto={!!eliminar} peligro titulo="Eliminar modelo de informe" textoConfirmar="Eliminar"
        mensaje={`Se eliminará «${eliminar?.titulo}». Los datos de las partidas no se ven afectados.`}
        onConfirmar={confirmarEliminar} onCancelar={() => setEliminar(null)} />
    </Box>
  )
}
