import { Alert, Box, Button, Card, CardActionArea, CardContent, LinearProgress, Paper, Typography } from '@mui/material'
import { Link as RouterLink } from 'react-router-dom'
import { api } from '../api'
import { useAuth } from '../auth'
import { EncabezadoPagina, Rejilla, Vacio } from '../components/Comunes'
import { useCargar } from '../components/useCargar'
import { formatoFecha } from '../utilidades'

export default function Inicio() {
  const { usuario, esAdmin } = useAuth()
  const { datos, cargando, error } = useCargar(async () => {
    const [videojuegos, grupos, plantillas, partidas] = await Promise.all([
      api.get('/videojuegos'), api.get('/grupos'), api.get('/informes/plantillas'), api.get('/partidas?tamano=8'),
    ])
    return { videojuegos, grupos, plantillas, partidas }
  })

  const tarjetas = datos && [
    { titulo: 'Videojuegos', valor: datos.videojuegos.length, a: esAdmin ? '/videojuegos' : '/grupos' },
    { titulo: 'Grupos', valor: datos.grupos.length, a: '/grupos' },
    { titulo: 'Estudiantes', valor: datos.grupos.reduce((s, g) => s + g.cantidadEstudiantes, 0), a: '/grupos' },
    { titulo: 'Partidas registradas', valor: datos.partidas.page.totalElements, a: '/partidas' },
    { titulo: 'Modelos de informe', valor: datos.plantillas.length, a: '/informes' },
  ]

  return (
    <Box>
      <EncabezadoPagina titulo={`Hola, ${usuario?.nombreCompleto?.split(' ')[0] ?? ''}`}
        descripcion="Resumen de la información disponible para el seguimiento de los estudiantes."
        acciones={<Button variant="contained" component={RouterLink} to="/informes/nuevo">Configurar informe</Button>} />
      {cargando && <LinearProgress />}
      {error && <Alert severity="error">{error}</Alert>}
      {datos && (
        <>
          <Rejilla min={180} sx={{ mb: 3 }}>
            {tarjetas.map((t) => (
              <Card key={t.titulo} variant="outlined">
                <CardActionArea component={RouterLink} to={t.a}>
                  <CardContent>
                    <Typography variant="body2" color="text.secondary">{t.titulo}</Typography>
                    <Typography variant="h4" fontWeight={700}>{t.valor}</Typography>
                  </CardContent>
                </CardActionArea>
              </Card>
            ))}
          </Rejilla>
          <Rejilla min={340}>
            <Paper variant="outlined" sx={{ p: 2 }}>
              <Typography variant="subtitle1" fontWeight={600} gutterBottom>Últimas partidas recibidas</Typography>
              {datos.partidas.content.length === 0 && <Vacio>Aún no hay partidas. Ejecute el simulador o integre un videojuego.</Vacio>}
              {datos.partidas.content.map((p) => (
                <Box key={p.id} sx={{ display: 'flex', justifyContent: 'space-between', py: 0.75, borderBottom: '1px solid', borderColor: 'divider' }}>
                  <Box>
                    <Typography variant="body2">{p.estudianteNombre}</Typography>
                    <Typography variant="caption" color="text.secondary">{p.videojuegoNombre}</Typography>
                  </Box>
                  <Typography variant="caption" color="text.secondary">{formatoFecha(p.iniciadaEl)}</Typography>
                </Box>
              ))}
            </Paper>
            <Paper variant="outlined" sx={{ p: 2 }}>
              <Typography variant="subtitle1" fontWeight={600} gutterBottom>Mis modelos de informe</Typography>
              {datos.plantillas.length === 0 && <Vacio>Todavía no ha configurado modelos de informe.</Vacio>}
              {datos.plantillas.slice(0, 8).map((p) => (
                <Box key={p.id} component={RouterLink} to={`/informes/${p.id}`}
                  sx={{ display: 'block', py: 0.75, color: 'inherit', textDecoration: 'none', borderBottom: '1px solid', borderColor: 'divider', '&:hover': { color: 'primary.main' } }}>
                  <Typography variant="body2">{p.titulo}</Typography>
                  <Typography variant="caption" color="text.secondary">{p.videojuegoNombre}</Typography>
                </Box>
              ))}
            </Paper>
          </Rejilla>
        </>
      )}
    </Box>
  )
}
