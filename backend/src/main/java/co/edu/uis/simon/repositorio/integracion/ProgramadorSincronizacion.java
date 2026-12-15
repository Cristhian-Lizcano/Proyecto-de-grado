package co.edu.uis.simon.repositorio.integracion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Lee periódicamente las APIs activas según el intervalo configurado en cada una. */
@Component
@ConditionalOnProperty(name = "app.sincronizacion.habilitada", havingValue = "true", matchIfMissing = true)
public class ProgramadorSincronizacion {

    private static final Logger log = LoggerFactory.getLogger(ProgramadorSincronizacion.class);
    private final SincronizacionService servicio;

    public ProgramadorSincronizacion(SincronizacionService servicio) {
        this.servicio = servicio;
    }

    @Scheduled(initialDelayString = "${app.sincronizacion.retraso-inicial:PT30S}",
            fixedDelayString = "${app.sincronizacion.revision:PT1M}")
    public void revisar() {
        for (Integer videojuegoId : servicio.pendientesDeSincronizar()) {
            try {
                servicio.sincronizar(videojuegoId, null);
            } catch (RuntimeException e) {
                log.warn("No se pudo sincronizar el videojuego {}: {}", videojuegoId, e.getMessage());
            }
        }
    }
}
