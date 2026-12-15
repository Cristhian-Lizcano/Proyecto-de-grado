package co.edu.uis.simon.repositorio.telemetria;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Partida normalizada, independiente de cómo llegó (enviada por el juego o leída de su API).
 * Es el formato común que almacena el prototipo; los datos variables van en mapas libres.
 */
public record PartidaEntrante(
        UUID partidaId,
        String idOrigen,
        String codigoEstudiantil,
        String nombreEstudiante,
        OffsetDateTime iniciadaEl,
        OffsetDateTime finalizadaEl,
        Integer duracionSegundos,
        EstadoPartida estado,
        Map<String, Object> metricas,
        List<Evento> eventos) {

    public record Evento(String tipoEvento, OffsetDateTime ocurridoEl, Map<String, Object> datos) {
    }
}
