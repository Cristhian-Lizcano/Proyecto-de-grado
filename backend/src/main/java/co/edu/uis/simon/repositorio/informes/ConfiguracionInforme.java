package co.edu.uis.simon.repositorio.informes;

import co.edu.uis.simon.repositorio.telemetria.EstadoPartida;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * Modelo configurable de informe. Se guarda como JSON en {@code plantilla_informe.configuracion} y el
 * {@link GeneradorInforme} lo traduce a una consulta SQL parametrizada sobre la telemetría.
 *
 * <p>Referencias a campos ({@code campo}):
 * <ul>
 *   <li>{@code duracionSegundos} – duración de la partida</li>
 *   <li>{@code intento} – número de intento del estudiante en el videojuego (1, 2, 3...)</li>
 *   <li>{@code metricas.<clave>} – métrica de resumen de la partida (JSONB)</li>
 *   <li>{@code datos.<clave>} – dato de un evento (solo con fuente EVENTOS)</li>
 * </ul>
 */
public record ConfiguracionInforme(
        @NotNull Fuente fuente,
        String tipoEvento,
        @NotEmpty @Size(max = 10) @Valid List<Indicador> indicadores,
        @NotNull @Valid Agrupacion agrupacion,
        @Valid Filtros filtros,
        @NotNull Visualizacion visualizacion) {

    public enum Fuente { PARTIDAS, EVENTOS }

    public enum Agregacion { CONTEO, CONTEO_DISTINTO, SUMA, PROMEDIO, MINIMO, MAXIMO, PORCENTAJE_VERDADERO }

    public enum TipoAgrupacion { NINGUNA, ESTUDIANTE, GRUPO, DIA, SEMANA, MES, ESTADO, INTENTO, CAMPO }

    public enum Visualizacion { TABLA, BARRAS, LINEAS, TORTA }

    public enum Operador { IGUAL, DISTINTO, MAYOR, MAYOR_IGUAL, MENOR, MENOR_IGUAL, CONTIENE }

    public record Indicador(String campo, @NotNull Agregacion agregacion, @Size(max = 80) String etiqueta) {
    }

    public record Agrupacion(@NotNull TipoAgrupacion tipo, String campo) {
    }

    public record Condicion(@NotNull String campo, @NotNull Operador operador, @NotNull String valor) {
    }

    public record Filtros(
            List<Integer> grupoIds,
            List<EstadoPartida> estados,
            LocalDate desde,
            LocalDate hasta,
            @Positive Integer ultimosDias,
            @Size(max = 10) @Valid List<Condicion> condiciones) {

        public static Filtros vacios() {
            return new Filtros(null, null, null, null, null, null);
        }
    }

    public Filtros filtrosOVacios() {
        return filtros == null ? Filtros.vacios() : filtros;
    }
}
