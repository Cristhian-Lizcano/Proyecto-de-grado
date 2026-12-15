package co.edu.uis.simon.repositorio.videojuegos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.ArrayList;
import java.util.List;

/**
 * Describe las variables que un videojuego envía en su telemetría. Es la base sobre la que el tutor
 * configura los informes: el sistema no impone un esquema único, cada videojuego declara el suyo.
 *
 * <pre>
 * {
 *   "metricas": [ {"clave": "puntaje", "tipo": "NUMERO", "descripcion": "Puntaje final"} ],
 *   "eventos":  [ {"tipo": "respuesta", "descripcion": "Responde una pregunta",
 *                  "campos": [ {"clave": "correcta", "tipo": "BOOLEANO"} ] } ]
 * }
 * </pre>
 */
public record EsquemaVariables(@Valid List<Variable> metricas, @Valid List<TipoEvento> eventos) {

    public static final String PATRON_CLAVE = "^[A-Za-z][A-Za-z0-9_]{0,59}$";

    public EsquemaVariables {
        metricas = metricas == null ? new ArrayList<>() : metricas;
        eventos = eventos == null ? new ArrayList<>() : eventos;
    }

    public static EsquemaVariables vacio() {
        return new EsquemaVariables(null, null);
    }

    public enum TipoDato { NUMERO, TEXTO, BOOLEANO }

    public record Variable(
            @NotBlank @Pattern(regexp = PATRON_CLAVE, message = "solo letras, números y _; debe iniciar con letra") String clave,
            @NotNull TipoDato tipo,
            String descripcion) {
    }

    public record TipoEvento(
            @NotBlank @Pattern(regexp = PATRON_CLAVE, message = "solo letras, números y _; debe iniciar con letra") String tipo,
            String descripcion,
            @Valid List<Variable> campos) {
        public TipoEvento {
            campos = campos == null ? new ArrayList<>() : campos;
        }
    }
}
