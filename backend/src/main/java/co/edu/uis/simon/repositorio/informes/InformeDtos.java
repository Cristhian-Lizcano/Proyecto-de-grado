package co.edu.uis.simon.repositorio.informes;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class InformeDtos {

    private InformeDtos() {
    }

    public record GuardarPlantilla(
            @NotBlank @Size(max = 150) String titulo,
            @NotNull Integer videojuegoId,
            @NotNull @Valid ConfiguracionInforme configuracion) {
    }

    public record PlantillaRespuesta(Integer id, String titulo, Integer videojuegoId, String videojuegoNombre,
                                     Integer tutorId, String tutorNombre, ConfiguracionInforme configuracion,
                                     OffsetDateTime creadoEl, OffsetDateTime actualizadoEl) {
        public static PlantillaRespuesta de(PlantillaInforme p) {
            return new PlantillaRespuesta(p.getId(), p.getTitulo(), p.getVideojuego().getId(),
                    p.getVideojuego().getNombre(), p.getTutor().getId(), p.getTutor().getNombreCompleto(),
                    p.getConfiguracion(), p.getCreadoEl(), p.getActualizadoEl());
        }
    }

    /** Vista previa de un modelo de informe sin guardarlo. */
    public record VistaPrevia(@NotNull Integer videojuegoId, @NotNull @Valid ConfiguracionInforme configuracion) {
    }

    /** Filtros elegidos al momento de generar el informe; reemplazan a los guardados en la plantilla. */
    public record FiltrosEjecucion(List<Integer> grupoIds, LocalDate desde, LocalDate hasta,
                                   @Positive Integer ultimosDias) {
    }

    public record Columna(String clave, String etiqueta, String tipo) {
    }

    public record ResultadoInforme(String titulo, String videojuegoNombre,
                                   ConfiguracionInforme.Visualizacion visualizacion, List<Columna> columnas,
                                   List<Map<String, Object>> filas, OffsetDateTime generadoEl,
                                   ConfiguracionInforme.Filtros filtrosAplicados) {
    }
}
