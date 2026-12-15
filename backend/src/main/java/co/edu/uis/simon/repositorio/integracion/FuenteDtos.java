package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.integracion.FuenteApi.TipoAutenticacion;
import co.edu.uis.simon.repositorio.telemetria.PartidaEntrante;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class FuenteDtos {

    private FuenteDtos() {
    }

    public record GuardarFuente(
            @NotBlank @Size(max = 500) @Schema(example = "https://juego.uis.edu.co/api/partidas") String url,
            @NotNull TipoAutenticacion tipoAutenticacion,
            @Size(max = 100) String nombreCabecera,
            @Schema(description = "Nulo: conservar la actual. Vacío: eliminarla.") String credencial,
            MapeoApi mapeo,
            @Min(1) @Max(10080) Integer intervaloMinutos,
            Boolean activa) {
    }

    public record FuenteRespuesta(Integer id, Integer videojuegoId, String url, TipoAutenticacion tipoAutenticacion,
                                  String nombreCabecera, boolean credencialConfigurada, MapeoApi mapeo,
                                  MapeoApi mapeoEfectivo, Integer intervaloMinutos, Boolean activa,
                                  OffsetDateTime cursorDesde, OffsetDateTime ultimaSincronizacionEl) {
    }

    public record SincronizacionRespuesta(Long id, OffsetDateTime iniciadaEl, OffsetDateTime finalizadaEl,
                                          Sincronizacion.Estado estado, String usuarioNombre, int paginasLeidas,
                                          int partidasLeidas, int partidasNuevas, int partidasExistentes,
                                          int partidasConError, int partidasSinAsignar, int variablesNuevas,
                                          String mensaje, List<String> errores) {
    }

    public record ResumenFuente(Integer videojuegoId, String url, Boolean activa, Integer intervaloMinutos,
                                OffsetDateTime ultimaSincronizacionEl, Sincronizacion.Estado ultimoEstado,
                                String ultimoMensaje) {
    }

    /**
     * Resultado de detectar el formato de la API: el mapeo propuesto y los campos encontrados, para elegir de una
     * lista lo que no se haya reconocido. No guarda nada.
     */
    public record DeteccionFuente(boolean ok, String mensaje, String urlConsultada, MapeoApi mapeo,
                                  List<String> detectados, List<String> faltantes,
                                  List<DetectorMapeo.Campo> camposRespuesta, List<DetectorMapeo.Campo> camposPartida,
                                  List<DetectorMapeo.Campo> camposEvento, List<String> valoresEstado,
                                  int partidasAnalizadas) {
    }

    /** Resultado de probar la conexión y el mapeo sin guardar nada. */
    public record PruebaFuente(boolean ok, String mensaje, String urlConsultada, int elementosEncontrados,
                               int partidasValidas, List<String> errores, Object muestraOriginal,
                               PartidaEntrante muestraNormalizada, EsquemaVariables variablesDetectadas,
                               boolean haySiguientePagina) {
    }
}
