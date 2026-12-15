import AddIcon from '@mui/icons-material/Add'
import DeleteIcon from '@mui/icons-material/DeleteOutlined'
import { Box, Button, IconButton, MenuItem, Paper, Stack, TextField, Typography } from '@mui/material'

const TIPOS = ['NUMERO', 'TEXTO', 'BOOLEANO']

/** Editor del esquema de variables de un videojuego (métricas de resumen y tipos de evento con sus campos). */
export default function EditorEsquema({ valor, onChange }) {
  const esquema = { metricas: valor?.metricas ?? [], eventos: valor?.eventos ?? [] }
  const set = (cambios) => onChange({ ...esquema, ...cambios })

  const setEvento = (i, cambios) =>
    set({ eventos: esquema.eventos.map((e, j) => (j === i ? { ...e, ...cambios } : e)) })

  return (
    <Stack spacing={2}>
      <Box>
        <Typography variant="subtitle2" gutterBottom>Métricas de resumen de la partida</Typography>
        <ListaVariables
          variables={esquema.metricas}
          onChange={(metricas) => set({ metricas })}
          textoAgregar="Agregar métrica"
        />
      </Box>
      <Box>
        <Typography variant="subtitle2" gutterBottom>Tipos de evento de telemetría</Typography>
        <Stack spacing={1.5}>
          {esquema.eventos.map((ev, i) => (
            <Paper key={i} variant="outlined" sx={{ p: 1.5 }}>
              <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1 }}>
                <TextField size="small" label="Tipo de evento" value={ev.tipo}
                  onChange={(e) => setEvento(i, { tipo: e.target.value })} sx={{ width: 200 }} />
                <TextField size="small" label="Descripción" value={ev.descripcion ?? ''}
                  onChange={(e) => setEvento(i, { descripcion: e.target.value })} sx={{ flex: 1 }} />
                <IconButton aria-label="Quitar evento" onClick={() => set({ eventos: esquema.eventos.filter((_, j) => j !== i) })}>
                  <DeleteIcon />
                </IconButton>
              </Stack>
              <Box sx={{ pl: 2 }}>
                <ListaVariables variables={ev.campos ?? []} onChange={(campos) => setEvento(i, { campos })} textoAgregar="Agregar campo" />
              </Box>
            </Paper>
          ))}
          <Box>
            <Button size="small" startIcon={<AddIcon />}
              onClick={() => set({ eventos: [...esquema.eventos, { tipo: '', descripcion: '', campos: [] }] })}>
              Agregar tipo de evento
            </Button>
          </Box>
        </Stack>
      </Box>
    </Stack>
  )
}

function ListaVariables({ variables, onChange, textoAgregar }) {
  const setVar = (i, cambios) => onChange(variables.map((v, j) => (j === i ? { ...v, ...cambios } : v)))
  return (
    <Stack spacing={1}>
      {variables.map((v, i) => (
        <Stack key={i} direction="row" spacing={1} alignItems="center">
          <TextField size="small" label="Clave" value={v.clave} onChange={(e) => setVar(i, { clave: e.target.value })}
            sx={{ width: 180 }} />
          <TextField size="small" select label="Tipo" value={v.tipo} onChange={(e) => setVar(i, { tipo: e.target.value })}
            sx={{ width: 140 }}>
            {TIPOS.map((t) => <MenuItem key={t} value={t}>{t}</MenuItem>)}
          </TextField>
          <TextField size="small" label="Descripción" value={v.descripcion ?? ''}
            onChange={(e) => setVar(i, { descripcion: e.target.value })} sx={{ flex: 1 }} />
          <IconButton aria-label="Quitar" onClick={() => onChange(variables.filter((_, j) => j !== i))}>
            <DeleteIcon />
          </IconButton>
        </Stack>
      ))}
      <Box>
        <Button size="small" startIcon={<AddIcon />} onClick={() => onChange([...variables, { clave: '', tipo: 'NUMERO', descripcion: '' }])}>
          {textoAgregar}
        </Button>
      </Box>
    </Stack>
  )
}
