import AssessmentIcon from '@mui/icons-material/Assessment'
import GroupsIcon from '@mui/icons-material/Groups'
import LockOutlinedIcon from '@mui/icons-material/LockOutlined'
import MailOutlineIcon from '@mui/icons-material/EmailOutlined'
import SportsEsportsIcon from '@mui/icons-material/SportsEsports'
import VisibilityIcon from '@mui/icons-material/VisibilityOutlined'
import VisibilityOffIcon from '@mui/icons-material/VisibilityOffOutlined'
import {
  Alert, Box, Button, CircularProgress, IconButton, InputAdornment, Stack, TextField, Typography,
} from '@mui/material'
import { useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../auth'

const AZUL_OSCURO = '#203260'
const AZUL = '#3342b4'
const VERDE = '#388e3c'

const VENTAJAS = [
  { icono: SportsEsportsIcon, titulo: 'Integración de videojuegos', texto: 'Reúne en un solo lugar las partidas de cada videojuego serio.' },
  { icono: AssessmentIcon, titulo: 'Informes configurables', texto: 'Elija los indicadores, filtros y gráficos que necesita.' },
  { icono: GroupsIcon, titulo: 'Seguimiento por grupo', texto: 'Consulte el avance de sus estudiantes partida a partida.' },
]

/** Emblema de la aplicación: barras de un informe dentro de un recuadro. */
function Emblema({ tamano = 44, fondo = '#fff', barras = AZUL, acento = VERDE }) {
  return (
    <svg width={tamano} height={tamano} viewBox="0 0 44 44" role="img" aria-label="Seguimiento de videojuegos serios">
      <rect width="44" height="44" rx="11" fill={fondo} />
      <rect x="10" y="23" width="6" height="11" rx="2" fill={barras} />
      <rect x="19" y="16" width="6" height="18" rx="2" fill={barras} />
      <rect x="28" y="10" width="6" height="24" rx="2" fill={acento} />
    </svg>
  )
}

/** Panel institucional que acompaña al formulario en pantallas anchas. */
function PanelPresentacion() {
  return (
    <Box sx={{
      display: { xs: 'none', md: 'flex' }, flexDirection: 'column', justifyContent: 'space-between',
      position: 'relative', overflow: 'hidden', color: '#fff', p: { md: 6, lg: 8 },
      background: `linear-gradient(160deg, ${AZUL_OSCURO} 0%, #27338b 100%)`,
    }}>
      {/* Círculos decorativos */}
      <Box aria-hidden sx={{ position: 'absolute', width: 420, height: 420, borderRadius: '50%', right: -160, top: -140,
        border: '1px solid rgba(255,255,255,.12)' }} />
      <Box aria-hidden sx={{ position: 'absolute', width: 300, height: 300, borderRadius: '50%', right: -100, top: -80,
        bgcolor: 'rgba(255,255,255,.05)' }} />
      <Box aria-hidden sx={{ position: 'absolute', width: 260, height: 260, borderRadius: '50%', left: -120, bottom: -130,
        bgcolor: 'rgba(56,142,60,.28)' }} />

      <Stack direction="row" spacing={1.5} alignItems="center" sx={{ position: 'relative' }}>
        <Emblema />
        <Box>
          <Typography fontWeight={700} lineHeight={1.2}>Grupo de Investigación SIMON</Typography>
          <Typography variant="body2" sx={{ opacity: 0.75 }}>Universidad Industrial de Santander</Typography>
        </Box>
      </Stack>

      <Box sx={{ position: 'relative', maxWidth: 480, py: 6 }}>
        <Typography component="h1" sx={{ fontSize: { md: 34, lg: 40 }, fontWeight: 700, lineHeight: 1.15, letterSpacing: '-0.02em' }}>
          Seguimiento de videojuegos serios
        </Typography>
        <Box sx={{ width: 56, height: 4, borderRadius: 2, bgcolor: VERDE, my: 3 }} />
        <Typography sx={{ opacity: 0.85, fontSize: 17, lineHeight: 1.6 }}>
          Convierta los datos de las partidas en información útil para acompañar el aprendizaje de sus estudiantes.
        </Typography>

        <Stack spacing={2.5} sx={{ mt: 5 }}>
          {VENTAJAS.map(({ icono: Icono, titulo, texto }) => (
            <Stack key={titulo} direction="row" spacing={2} alignItems="flex-start">
              <Box sx={{ width: 40, height: 40, borderRadius: 2, display: 'grid', placeItems: 'center', flexShrink: 0,
                bgcolor: 'rgba(255,255,255,.1)', border: '1px solid rgba(255,255,255,.14)' }}>
                <Icono fontSize="small" />
              </Box>
              <Box>
                <Typography fontWeight={600}>{titulo}</Typography>
                <Typography variant="body2" sx={{ opacity: 0.75 }}>{texto}</Typography>
              </Box>
            </Stack>
          ))}
        </Stack>
      </Box>

      <Typography variant="body2" sx={{ position: 'relative', opacity: 0.6 }}>
        Escuela de Ingeniería de Sistemas e Informática
      </Typography>
    </Box>
  )
}

export default function Login() {
  const { usuario, iniciarSesion } = useAuth()
  const navegar = useNavigate()
  const [params] = useSearchParams()
  const [correo, setCorreo] = useState('')
  const [contrasena, setContrasena] = useState('')
  const [verContrasena, setVerContrasena] = useState(false)
  const expirada = Boolean(params.get('expirada'))
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(false)

  if (usuario) return <Navigate to="/" replace />

  const enviar = async (e) => {
    e.preventDefault()
    setCargando(true)
    setError('')
    try {
      await iniciarSesion(correo, contrasena)
      navegar('/')
    } catch (err) {
      setError(err.message)
    } finally {
      setCargando(false)
    }
  }

  const campo = { '& .MuiOutlinedInput-root': { borderRadius: 2, bgcolor: '#fff' } }

  return (
    <Box sx={{ minHeight: '100vh', display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1.1fr 1fr' }, bgcolor: '#f4f6fa' }}>
      <PanelPresentacion />

      <Box sx={{ display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', p: { xs: 3, sm: 6 } }}>
        <Box component="form" onSubmit={enviar} sx={{ width: '100%', maxWidth: 400 }}>
          {/* En pantallas angostas el panel institucional no se muestra: el emblema identifica la aplicación. */}
          <Stack direction="row" spacing={1.5} alignItems="center" sx={{ display: { xs: 'flex', md: 'none' }, mb: 4 }}>
            <Emblema fondo={AZUL_OSCURO} barras="#fff" acento="#7bd17f" />
            <Box>
              <Typography fontWeight={700} lineHeight={1.2}>Seguimiento de videojuegos serios</Typography>
              <Typography variant="body2" color="text.secondary">Grupo SIMON · UIS</Typography>
            </Box>
          </Stack>

          <Typography component="h2" sx={{ fontSize: 28, fontWeight: 700, letterSpacing: '-0.01em', color: AZUL_OSCURO }}>
            Iniciar sesión
          </Typography>
          <Typography color="text.secondary" sx={{ mt: 0.5, mb: 4 }}>
            Ingrese con su cuenta de tutor o administrador.
          </Typography>

          <Stack spacing={2.5}>
            {expirada && !error && <Alert severity="info" sx={{ borderRadius: 2 }}>La sesión expiró. Inicie sesión de nuevo.</Alert>}
            {error && <Alert severity="error" sx={{ borderRadius: 2 }}>{error}</Alert>}

            <TextField label="Correo electrónico" type="email" value={correo} onChange={(e) => setCorreo(e.target.value)}
              required autoFocus autoComplete="username" placeholder="nombre@uis.edu.co" sx={campo}
              slotProps={{
                input: { startAdornment: <InputAdornment position="start"><MailOutlineIcon fontSize="small" color="action" /></InputAdornment> },
              }} />

            <TextField label="Contraseña" type={verContrasena ? 'text' : 'password'} value={contrasena}
              onChange={(e) => setContrasena(e.target.value)} required autoComplete="current-password" sx={campo}
              slotProps={{
                input: {
                  startAdornment: <InputAdornment position="start"><LockOutlinedIcon fontSize="small" color="action" /></InputAdornment>,
                  endAdornment: (
                    <InputAdornment position="end">
                      <IconButton edge="end" onClick={() => setVerContrasena((v) => !v)}
                        aria-label={verContrasena ? 'Ocultar contraseña' : 'Mostrar contraseña'}>
                        {verContrasena ? <VisibilityOffIcon fontSize="small" /> : <VisibilityIcon fontSize="small" />}
                      </IconButton>
                    </InputAdornment>
                  ),
                },
              }} />

            <Button type="submit" variant="contained" size="large" disabled={cargando}
              startIcon={cargando ? <CircularProgress size={18} color="inherit" /> : null}
              sx={{ py: 1.4, borderRadius: 2, fontWeight: 600, fontSize: 16 }}>
              {cargando ? 'Ingresando…' : 'Iniciar sesión'}
            </Button>
          </Stack>

          <Typography variant="body2" color="text.secondary" sx={{ mt: 4, pt: 3, borderTop: '1px solid', borderColor: 'divider' }}>
            ¿No tiene cuenta u olvidó su contraseña? Solicítela al administrador del sistema.
            Los estudiantes no necesitan ingresar: el videojuego los identifica por su código.
          </Typography>
        </Box>
      </Box>
    </Box>
  )
}
