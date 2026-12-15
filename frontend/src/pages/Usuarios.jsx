import AddIcon from '@mui/icons-material/Add'
import {
  Alert, Box, Button, Chip, Dialog, DialogActions, DialogContent, DialogTitle, FormControlLabel, IconButton, LinearProgress,
  Menu, MenuItem, Paper, Stack, Switch, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField,
} from '@mui/material'
import MoreVertIcon from '@mui/icons-material/MoreVert'
import { useState } from 'react'
import { api } from '../api'
import { useAuth } from '../auth'
import { EncabezadoPagina } from '../components/Comunes'
import { useNotificar } from '../components/Notificaciones'
import { useCargar } from '../components/useCargar'
import { formatoFecha } from '../utilidades'

const ROLES = { ADMIN: 'Administrador', TUTOR: 'Tutor' }

export default function Usuarios() {
  const notificar = useNotificar()
  const { usuario: yo } = useAuth()
  const { datos, cargando, error, recargar } = useCargar(() => api.get('/usuarios'))
  const [dialogo, setDialogo] = useState(null) // {tipo: 'crear'|'editar'|'permisos'|'contrasena', usuario}
  const [menu, setMenu] = useState(null)

  const cerrar = () => setDialogo(null)
  const ejecutar = async (accion, mensaje) => {
    try {
      await accion()
      notificar(mensaje)
      cerrar()
      recargar()
    } catch (e) {
      notificar(e.message, 'error')
    }
  }

  return (
    <Box>
      <EncabezadoPagina titulo="Usuarios y permisos de acceso"
        descripcion="Administradores y tutores que acceden al prototipo. Los estudiantes no inician sesión: los identifica el videojuego por su código."
        acciones={<Button variant="contained" startIcon={<AddIcon />} onClick={() => setDialogo({ tipo: 'crear' })}>Nuevo usuario</Button>} />
      {cargando && <LinearProgress />}
      {error && <Alert severity="error">{error}</Alert>}
      {datos && (
        <TableContainer component={Paper} variant="outlined">
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Nombre</TableCell><TableCell>Correo</TableCell><TableCell>Rol</TableCell>
                <TableCell>Estado</TableCell><TableCell>Creado</TableCell><TableCell />
              </TableRow>
            </TableHead>
            <TableBody>
              {datos.map((u) => (
                <TableRow key={u.id} hover>
                  <TableCell>{u.nombreCompleto}{u.id === yo.id && <Chip size="small" label="Usted" sx={{ ml: 1 }} />}</TableCell>
                  <TableCell>{u.correoElectronico}</TableCell>
                  <TableCell><Chip size="small" color={u.rol === 'ADMIN' ? 'secondary' : 'default'} label={ROLES[u.rol]} /></TableCell>
                  <TableCell><Chip size="small" color={u.activo ? 'success' : 'default'} variant="outlined" label={u.activo ? 'Activo' : 'Inactivo'} /></TableCell>
                  <TableCell>{formatoFecha(u.creadoEl)}</TableCell>
                  <TableCell align="right">
                    <IconButton size="small" aria-label="Acciones" onClick={(e) => setMenu({ el: e.currentTarget, usuario: u })}><MoreVertIcon /></IconButton>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
      )}
      <Menu anchorEl={menu?.el} open={!!menu} onClose={() => setMenu(null)}>
        {['editar', 'permisos', 'contrasena'].map((t) => (
          <MenuItem key={t} onClick={() => { setDialogo({ tipo: t, usuario: menu.usuario }); setMenu(null) }}>
            {{ editar: 'Editar datos', permisos: 'Permisos de acceso', contrasena: 'Restablecer contraseña' }[t]}
          </MenuItem>
        ))}
      </Menu>
      {dialogo && <DialogoUsuario dialogo={dialogo} onCerrar={cerrar} onGuardar={ejecutar} />}
    </Box>
  )
}

function DialogoUsuario({ dialogo, onCerrar, onGuardar }) {
  const u = dialogo.usuario
  const [f, setF] = useState({
    nombreCompleto: u?.nombreCompleto ?? '', correoElectronico: u?.correoElectronico ?? '', contrasena: '',
    rol: u?.rol ?? 'TUTOR', activo: u?.activo ?? true,
  })
  const campo = (k) => ({ value: f[k], onChange: (e) => setF({ ...f, [k]: e.target.value }), fullWidth: true })

  const config = {
    crear: { titulo: 'Nuevo usuario', guardar: () => onGuardar(() => api.post('/usuarios', f), 'Usuario creado') },
    editar: { titulo: 'Editar usuario', guardar: () => onGuardar(() => api.put(`/usuarios/${u.id}`, f), 'Usuario actualizado') },
    permisos: { titulo: `Permisos de ${u?.nombreCompleto}`, guardar: () => onGuardar(() => api.put(`/usuarios/${u.id}/permisos`, { rol: f.rol, activo: f.activo }), 'Permisos actualizados') },
    contrasena: { titulo: `Contraseña de ${u?.nombreCompleto}`, guardar: () => onGuardar(() => api.put(`/usuarios/${u.id}/contrasena`, { contrasena: f.contrasena }), 'Contraseña restablecida') },
  }[dialogo.tipo]
  const t = dialogo.tipo

  return (
    <Dialog open onClose={onCerrar} fullWidth maxWidth="xs">
      <DialogTitle>{config.titulo}</DialogTitle>
      <DialogContent>
        <Stack spacing={2} sx={{ mt: 1 }}>
          {(t === 'crear' || t === 'editar') && <>
            <TextField label="Nombre completo" {...campo('nombreCompleto')} />
            <TextField label="Correo electrónico" type="email" {...campo('correoElectronico')} />
          </>}
          {(t === 'crear' || t === 'contrasena') &&
            <TextField label="Contraseña" type="password" helperText="Mínimo 8 caracteres" {...campo('contrasena')} />}
          {(t === 'crear' || t === 'permisos') &&
            <TextField select label="Rol" {...campo('rol')}>
              {Object.entries(ROLES).map(([k, v]) => <MenuItem key={k} value={k}>{v}</MenuItem>)}
            </TextField>}
          {t === 'permisos' &&
            <FormControlLabel control={<Switch checked={f.activo} onChange={(e) => setF({ ...f, activo: e.target.checked })} />}
              label={f.activo ? 'Cuenta activa (puede iniciar sesión)' : 'Cuenta inactiva (acceso bloqueado)'} />}
        </Stack>
      </DialogContent>
      <DialogActions>
        <Button onClick={onCerrar}>Cancelar</Button>
        <Button variant="contained" onClick={config.guardar}>Guardar</Button>
      </DialogActions>
    </Dialog>
  )
}
