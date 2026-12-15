import { Box, Button, Dialog, DialogActions, DialogContent, DialogContentText, DialogTitle, Typography } from '@mui/material'

export function EncabezadoPagina({ titulo, descripcion, acciones }) {
  return (
    <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 2, mb: 3, flexWrap: 'wrap' }}>
      <Box sx={{ flex: 1, minWidth: 240 }}>
        <Typography variant="h5" component="h1" fontWeight={600}>{titulo}</Typography>
        {descripcion && <Typography color="text.secondary" variant="body2" sx={{ mt: 0.5 }}>{descripcion}</Typography>}
      </Box>
      {acciones && <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap' }}>{acciones}</Box>}
    </Box>
  )
}

export function DialogoConfirmar({ abierto, titulo, mensaje, textoConfirmar = 'Confirmar', peligro, onConfirmar, onCancelar }) {
  return (
    <Dialog open={abierto} onClose={onCancelar}>
      <DialogTitle>{titulo}</DialogTitle>
      <DialogContent>
        <DialogContentText>{mensaje}</DialogContentText>
      </DialogContent>
      <DialogActions>
        <Button onClick={onCancelar}>Cancelar</Button>
        <Button onClick={onConfirmar} variant="contained" color={peligro ? 'error' : 'primary'}>{textoConfirmar}</Button>
      </DialogActions>
    </Dialog>
  )
}

export function Vacio({ children }) {
  return (
    <Box sx={{ py: 6, textAlign: 'center', color: 'text.secondary' }}>
      <Typography variant="body2">{children}</Typography>
    </Box>
  )
}

/** Rejilla adaptable simple basada en CSS grid. */
export function Rejilla({ min = 220, gap = 2, children, sx }) {
  return (
    <Box sx={{ display: 'grid', gridTemplateColumns: `repeat(auto-fill, minmax(${min}px, 1fr))`, gap, ...sx }}>
      {children}
    </Box>
  )
}
