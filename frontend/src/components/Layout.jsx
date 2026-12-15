import AssessmentIcon from '@mui/icons-material/Assessment'
import DashboardIcon from '@mui/icons-material/Dashboard'
import GroupsIcon from '@mui/icons-material/Groups'
import HistoryIcon from '@mui/icons-material/History'
import LogoutIcon from '@mui/icons-material/Logout'
import MenuIcon from '@mui/icons-material/Menu'
import PeopleIcon from '@mui/icons-material/ManageAccounts'
import SportsEsportsIcon from '@mui/icons-material/SportsEsports'
import TimelineIcon from '@mui/icons-material/Timeline'
import {
  AppBar, Box, Chip, Divider, Drawer, IconButton, List, ListItemButton, ListItemIcon, ListItemText, ListSubheader,
  Toolbar, Tooltip, Typography, useMediaQuery,
} from '@mui/material'
import { useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth'

const ANCHO = 248

const MENU_GENERAL = [
  { a: '/', texto: 'Inicio', icono: <DashboardIcon />, fin: true },
  { a: '/partidas', texto: 'Resultados de partidas', icono: <TimelineIcon /> },
  { a: '/informes', texto: 'Informes', icono: <AssessmentIcon /> },
  { a: '/grupos', texto: 'Grupos y estudiantes', icono: <GroupsIcon /> },
]
const MENU_ADMIN = [
  { a: '/videojuegos', texto: 'Videojuegos serios', icono: <SportsEsportsIcon /> },
  { a: '/usuarios', texto: 'Usuarios y permisos', icono: <PeopleIcon /> },
  { a: '/auditoria', texto: 'Auditoría de uso', icono: <HistoryIcon /> },
]

export default function Layout() {
  const { usuario, esAdmin, cerrarSesion } = useAuth()
  const navegar = useNavigate()
  const escritorio = useMediaQuery('(min-width:900px)')
  const [abierto, setAbierto] = useState(false)

  const item = (m) => (
    <ListItemButton key={m.a} component={NavLink} to={m.a} end={m.fin} onClick={() => setAbierto(false)}
      sx={{ borderRadius: 1, mx: 1, '&.active': { bgcolor: 'primary.main', color: '#fff', '& .MuiListItemIcon-root': { color: '#fff' } } }}>
      <ListItemIcon sx={{ minWidth: 38 }}>{m.icono}</ListItemIcon>
      <ListItemText primary={m.texto} />
    </ListItemButton>
  )

  const menu = (
    <Box sx={{ py: 1 }}>
      <List dense>{MENU_GENERAL.map(item)}</List>
      {esAdmin && (
        <>
          <Divider sx={{ my: 1 }} />
          <List dense subheader={<ListSubheader sx={{ bgcolor: 'transparent' }}>Administración</ListSubheader>}>
            {MENU_ADMIN.map(item)}
          </List>
        </>
      )}
    </Box>
  )

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh' }}>
      <AppBar position="fixed" sx={{ zIndex: (t) => t.zIndex.drawer + 1, displayPrint: "none" }}>
        <Toolbar>
          {!escritorio && (
            <IconButton color="inherit" edge="start" onClick={() => setAbierto(!abierto)} sx={{ mr: 1 }} aria-label="Menú">
              <MenuIcon />
            </IconButton>
          )}
          <Typography variant="h6" sx={{ flex: 1, fontSize: { xs: 16, sm: 20 } }} noWrap>
            Seguimiento de videojuegos serios
          </Typography>
          <Box sx={{ display: { xs: 'none', sm: 'flex' }, alignItems: 'center', gap: 1, mr: 1 }}>
            <Typography variant="body2">{usuario?.nombreCompleto}</Typography>
            <Chip size="small" label={usuario?.rol === 'ADMIN' ? 'Administrador' : 'Tutor'}
              sx={{ bgcolor: 'rgba(255,255,255,.2)', color: '#fff' }} />
          </Box>
          <Tooltip title="Cerrar sesión">
            <IconButton color="inherit" onClick={() => { cerrarSesion(); navegar('/login') }} aria-label="Cerrar sesión">
              <LogoutIcon />
            </IconButton>
          </Tooltip>
        </Toolbar>
      </AppBar>
      <Drawer variant={escritorio ? 'permanent' : 'temporary'} open={escritorio || abierto} onClose={() => setAbierto(false)}
        sx={{ width: ANCHO, flexShrink: 0, displayPrint: "none", '& .MuiDrawer-paper': { width: ANCHO, boxSizing: 'border-box' } }}>
        <Toolbar />
        {menu}
      </Drawer>
      <Box component="main" sx={{ flex: 1, minWidth: 0, p: { xs: 2, md: 3 } }}>
        <Toolbar />
        <Outlet />
      </Box>
    </Box>
  )
}
