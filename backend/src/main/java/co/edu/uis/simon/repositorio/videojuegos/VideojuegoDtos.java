package co.edu.uis.simon.repositorio.videojuegos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

public final class VideojuegoDtos {

    private VideojuegoDtos() {
    }

    public record GuardarVideojuego(
            @NotBlank @Size(max = 150) String nombre,
            @Size(max = 2000) String descripcion,
            @Size(max = 100) String areaConocimiento,
            @Valid EsquemaVariables esquemaVariables,
            /** Versión que se estaba editando; si el videojuego cambió entretanto, no se sobrescribe. Opcional. */
            Long version) {
    }

    public record VideojuegoRespuesta(Integer id, String nombre, String descripcion, String areaConocimiento,
                                      EsquemaVariables esquemaVariables, String creadorNombre,
                                      OffsetDateTime creadoEl, long version) {
        public static VideojuegoRespuesta de(Videojuego v) {
            return new VideojuegoRespuesta(v.getId(), v.getNombre(), v.getDescripcion(), v.getAreaConocimiento(),
                    v.getEsquemaVariables(), v.getCreador().getNombreCompleto(), v.getCreadoEl(), v.getVersion());
        }
    }

    /** Respuesta que incluye la API key en claro: se entrega una única vez. */
    public record VideojuegoConApiKey(VideojuegoRespuesta videojuego, String apiKey) {
    }
}
