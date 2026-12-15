import { Box, Paper, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Typography } from '@mui/material'
import {
  Bar, BarChart, CartesianGrid, Cell, Legend, Line, LineChart, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts'
import { formatoNumero } from '../utilidades'
import { Vacio } from './Comunes'

const COLORES = ['#3342b4', '#388e3c', '#e8710a', '#c43b8e', '#7c4dff', '#d93025', '#0b8bb5', '#9e7c0c']

/** Renderiza el resultado de un informe: gráfico según la visualización elegida + tabla de datos. */
export default function VistaInforme({ resultado, alto = 360 }) {
  if (!resultado) return null
  const { columnas, filas, visualizacion } = resultado
  if (!filas?.length) return <Vacio>No hay datos que cumplan los filtros del informe.</Vacio>
  const indicadores = columnas.filter((c) => c.clave !== 'grupo')

  return (
    <Box>
      {visualizacion !== 'TABLA' && (
        <Box sx={{ width: '100%', height: alto, mb: 3 }}>
          <ResponsiveContainer>{grafico(visualizacion, filas, indicadores)}</ResponsiveContainer>
        </Box>
      )}
      <TablaInforme columnas={columnas} filas={filas} />
    </Box>
  )
}

const recortar = (t) => (typeof t === 'string' && t.length > 22 ? `${t.slice(0, 21)}…` : t)

function grafico(tipo, filas, indicadores) {
  const inclinar = filas.length > 3 || filas.some((f) => String(f.grupo).length > 14)
  const ejes = [
    <CartesianGrid key="g" strokeDasharray="3 3" />,
    <XAxis key="x" dataKey="grupo" tick={{ fontSize: 12 }} interval={0} angle={inclinar ? -30 : 0}
      textAnchor={inclinar ? 'end' : 'middle'} height={inclinar ? 110 : 30} tickFormatter={recortar} />,
    <YAxis key="y" tickFormatter={formatoNumero} />,
    <Tooltip key="t" formatter={(v) => formatoNumero(v)} />,
    <Legend key="l" />,
  ]
  if (tipo === 'LINEAS') {
    return (
      <LineChart data={filas}>
        {ejes}
        {indicadores.map((c, i) => (
          <Line key={c.clave} type="monotone" dataKey={c.clave} name={c.etiqueta} stroke={COLORES[i % COLORES.length]} strokeWidth={2} />
        ))}
      </LineChart>
    )
  }
  if (tipo === 'TORTA') {
    const ind = indicadores[0]
    return (
      <PieChart>
        <Tooltip formatter={(v) => formatoNumero(v)} />
        <Legend />
        <Pie data={filas} dataKey={ind.clave} nameKey="grupo" outerRadius="80%" label={(e) => formatoNumero(e.value)}>
          {filas.map((_, i) => <Cell key={i} fill={COLORES[i % COLORES.length]} />)}
        </Pie>
      </PieChart>
    )
  }
  return (
    <BarChart data={filas}>
      {ejes}
      {indicadores.map((c, i) => (
        <Bar key={c.clave} dataKey={c.clave} name={c.etiqueta} fill={COLORES[i % COLORES.length]} />
      ))}
    </BarChart>
  )
}

export function TablaInforme({ columnas, filas }) {
  return (
    <TableContainer component={Paper} variant="outlined">
      <Table size="small">
        <TableHead>
          <TableRow>
            {columnas.map((c) => (
              <TableCell key={c.clave} align={c.tipo === 'numero' ? 'right' : 'left'} sx={{ fontWeight: 600 }}>
                {c.etiqueta}
              </TableCell>
            ))}
          </TableRow>
        </TableHead>
        <TableBody>
          {filas.map((f, i) => (
            <TableRow key={i} hover>
              {columnas.map((c) => (
                <TableCell key={c.clave} align={c.tipo === 'numero' ? 'right' : 'left'}>
                  {c.tipo === 'numero' ? formatoNumero(f[c.clave]) : f[c.clave]}
                </TableCell>
              ))}
            </TableRow>
          ))}
        </TableBody>
      </Table>
      <Typography variant="caption" color="text.secondary" sx={{ display: 'block', p: 1 }}>
        {filas.length} fila(s)
      </Typography>
    </TableContainer>
  )
}
