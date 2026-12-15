package co.edu.uis.simon.repositorio.telemetria;

import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Contratos de datos JSON de la API de recepción de telemetría y de la consulta de partidas. */
public final class TelemetriaDtos {

    private TelemetriaDtos() {
    }

    @Schema(description = "Partida enviada por un videojuego serio al finalizar (o abandonar) una sesión de juego")
    public record RegistrarPartida(
            @Schema(description = "UUID generado por el juego. Si se reenvía la misma partida no se duplica")
            UUID partidaId,
            @NotBlank @Size(max = 30) @Schema(example = "2191050") String codigoEstudiantil,
            @Size(max = 150) @Schema(description = "Opcional: se usa si el estudiante aún no está inscrito")
            String nombreEstudiante,
            @NotNull @Schema(example = "2026-12-14T10:00:00-05:00") OffsetDateTime iniciadaEl,
            @Schema(example = "2026-12-14T10:12:30-05:00") OffsetDateTime finalizadaEl,
            @PositiveOrZero Integer duracionSegundos,
            @NotNull EstadoPartida estado,
            @Schema(description = "Métricas agregadas de la partida, libres según el esquema del videojuego",
                    example = "{\"puntaje\": 850, \"nivelMaximo\": 3, \"aprobado\": true}")
            Map<String, Object> metricasResumen,
            @Size(max = 10000) @Valid List<EventoEntrada> eventos) {
    }

    public record EventoEntrada(
            @NotBlank @Size(max = 80) @Schema(example = "respuesta") String tipoEvento,
            @NotNull OffsetDateTime ocurridoEl,
            @Schema(example = "{\"nivel\": 1, \"correcta\": true, \"tiempoRespuesta\": 4.2}")
            Map<String, Object> datosEvento) {
    }

    public record PartidaRegistrada(UUID partidaId, boolean yaRegistrada, int eventosRegistrados,
                                    boolean estudianteSinAsignar, List<String> advertencias) {
    }

    public record InfoVideojuego(Integer videojuegoId, String nombre, EsquemaVariables esquemaVariables) {
    }

    public record PartidaResumen(UUID id, Integer estudianteId, String codigoEstudiantil, String estudianteNombre,
                                 Integer grupoId, String grupoNombre, Integer videojuegoId, String videojuegoNombre,
                                 OffsetDateTime iniciadaEl, OffsetDateTime finalizadaEl, Integer duracionSegundos,
                                 EstadoPartida estado, Map<String, Object> metricasResumen, long cantidadEventos,
                                 OrigenPartida origen, String idOrigen) {
    }

    public record EventoRespuesta(Long id, String tipoEvento, OffsetDateTime ocurridoEl, Map<String, Object> datosEvento) {
    }

    public record PartidaDetalle(PartidaResumen partida, List<EventoRespuesta> eventos) {
    }
}
