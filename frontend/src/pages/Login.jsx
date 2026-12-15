import { Alert, Box, Button, Paper, Stack, TextField, Typography } from '@mui/material'
import { useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../auth'

export default function Login() {
  const { usuario, iniciarSesion } = useAuth()
  const navegar = useNavigate()
  const [params] = useSearchParams()
  const [correo, setCorreo] = useState('')
  const [contrasena, setContrasena] = useState('')
  const [error, setError] = useState(params.get('expirada') ? 'La sesión expiró. Inicie sesión de nuevo.' : '')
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

  return (
    <Box sx={{ minHeight: '100vh', display: 'grid', placeItems: 'center', p: 2,
      background: 'linear-gradient(135deg, #203260 0%, #3342b4 70%, #388e3c 130%)' }}>
      <Paper component="form" onSubmit={enviar} sx={{ p: 4, width: '100%', maxWidth: 400 }} elevation={3}>
        <Stack spacing={2.5}>
          <Box>
            <Typography variant="h5" fontWeight={700}>Seguimiento de videojuegos serios</Typography>
            <Typography variant="body2" color="text.secondary">
              Escuela de Ingeniería de Sistemas e Informática · UIS
            </Typography>
          </Box>
          {error && <Alert severity="error">{error}</Alert>}
          <TextField label="Correo electrónico" type="email" value={correo} onChange={(e) => setCorreo(e.target.value)}
            required autoFocus autoComplete="username" />
          <TextField label="Contraseña" type="password" value={contrasena} onChange={(e) => setContrasena(e.target.value)}
            required autoComplete="current-password" />
          <Button type="submit" variant="contained" size="large" disabled={cargando}>
            {cargando ? 'Ingresando…' : 'Iniciar sesión'}
          </Button>
        </Stack>
      </Paper>
    </Box>
  )
}
