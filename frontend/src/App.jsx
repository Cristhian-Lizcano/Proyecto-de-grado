import { Navigate, Route, Routes } from 'react-router-dom'
import { useAuth } from './auth'
import Layout from './components/Layout'
import Auditoria from './pages/Auditoria'
import ConfigurarInforme from './pages/ConfigurarInforme'
import Grupos from './pages/Grupos'
import Inicio from './pages/Inicio'
import LecturaApi from './pages/LecturaApi'
import Login from './pages/Login'
import Partidas from './pages/Partidas'
import Plantillas from './pages/Plantillas'
import Usuarios from './pages/Usuarios'
import VerInforme from './pages/VerInforme'
import Videojuegos from './pages/Videojuegos'

function Protegida({ soloAdmin, children }) {
  const { usuario, esAdmin } = useAuth()
  if (!usuario) return <Navigate to="/login" replace />
  if (soloAdmin && !esAdmin) return <Navigate to="/" replace />
  return children
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route element={<Protegida><Layout /></Protegida>}>
        <Route index element={<Inicio />} />
        <Route path="partidas" element={<Partidas />} />
        <Route path="grupos" element={<Grupos />} />
        <Route path="informes" element={<Plantillas />} />
        <Route path="informes/nuevo" element={<ConfigurarInforme />} />
        <Route path="informes/:id/editar" element={<ConfigurarInforme />} />
        <Route path="informes/:id" element={<VerInforme />} />
        <Route path="videojuegos" element={<Protegida soloAdmin><Videojuegos /></Protegida>} />
        <Route path="videojuegos/:id/api" element={<Protegida soloAdmin><LecturaApi /></Protegida>} />
        <Route path="usuarios" element={<Protegida soloAdmin><Usuarios /></Protegida>} />
        <Route path="auditoria" element={<Protegida soloAdmin><Auditoria /></Protegida>} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
