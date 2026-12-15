import { CssBaseline, ThemeProvider, createTheme } from '@mui/material'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import App from './App.jsx'
import { ProveedorAuth } from './auth.jsx'
import { ProveedorNotificaciones } from './components/Notificaciones.jsx'

const tema = createTheme({
  // Paleta del Grupo SIMON (simon.uis.edu.co): azul como color principal, azul oscuro en la barra y el texto,
  // y el verde del grupo solo como acento.
  palette: {
    primary: { main: '#3342b4', dark: '#27338b' },
    secondary: { main: '#388e3c' },
    success: { main: '#388e3c' },
    text: { primary: '#1e1e1e' },
    background: { default: '#f4f6fa' },
  },
  shape: { borderRadius: 8 },
  typography: { fontFamily: '"Inter", "Roboto", "Helvetica", "Arial", sans-serif' },
  components: {
    MuiButton: { defaultProps: { disableElevation: true }, styleOverrides: { root: { textTransform: 'none' } } },
    MuiPaper: { defaultProps: { elevation: 0 } },
    MuiAppBar: { styleOverrides: { root: { backgroundColor: '#203260', borderBottom: '3px solid #388e3c' } } },
  },
})

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <ThemeProvider theme={tema}>
      <CssBaseline />
      <BrowserRouter>
        <ProveedorNotificaciones>
          <ProveedorAuth>
            <App />
          </ProveedorAuth>
        </ProveedorNotificaciones>
      </BrowserRouter>
    </ThemeProvider>
  </StrictMode>,
)
