package co.edu.uis.simon.repositorio.informes;

import co.edu.uis.simon.repositorio.comun.ReglaNegocioException;
import co.edu.uis.simon.repositorio.informes.ConfiguracionInforme.*;
import co.edu.uis.simon.repositorio.informes.InformeDtos.Columna;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Traduce un {@link ConfiguracionInforme} a una consulta SQL sobre las tablas relacionales y las columnas JSONB.
 *
 * <p>Seguridad: ningún valor proporcionado por el usuario se concatena en el SQL. Las claves JSON se validan
 * con una expresión regular y se pasan como parámetros ({@code ->> :k0}); los valores de los filtros también son
 * parámetros. Solo se concatenan fragmentos SQL fijos elegidos a partir de enumeraciones.
 */
@Component
public class GeneradorInforme {

    public static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final Pattern CLAVE = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,59}$");
    private static final int LIMITE_FILAS = 1000;

    private final NamedParameterJdbcTemplate jdbc;

    public GeneradorInforme(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Resultado(List<Columna> columnas, List<Map<String, Object>> filas, Filtros filtrosAplicados) {
    }

    /** Valida la coherencia del modelo (sin ejecutarlo). Lanza {@link ReglaNegocioException} si no es válido. */
    public void validar(ConfiguracionInforme c) {
        new Consulta(c, null, null).construir();
    }

    public Resultado ejecutar(ConfiguracionInforme c, Integer videojuegoId, Integer tutorId) {
        Consulta consulta = new Consulta(c, videojuegoId, tutorId);
        String sql = consulta.construir();
        List<Map<String, Object>> filas = jdbc.query(sql, consulta.params, (rs, i) -> {
            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("grupo", rs.getString("etiqueta"));
            for (int k = 0; k < c.indicadores().size(); k++) {
                BigDecimal v = rs.getBigDecimal("i" + k);
                fila.put("i" + k, v == null ? null : v.setScale(2, RoundingMode.HALF_UP).doubleValue());
            }
            return fila;
        });
        List<Columna> columnas = new ArrayList<>();
        columnas.add(new Columna("grupo", etiquetaAgrupacion(c.agrupacion()), "texto"));
        for (int k = 0; k < c.indicadores().size(); k++) {
            columnas.add(new Columna("i" + k, etiquetaIndicador(c.indicadores().get(k)), "numero"));
        }
        return new Resultado(columnas, filas, c.filtrosOVacios());
    }

    // ------------------------------------------------------------------------------------------------------

    /** Construcción de una consulta concreta: acumula fragmentos SQL fijos y parámetros. */
    private static final class Consulta {
        private final ConfiguracionInforme c;
        private final Integer videojuegoId;
        private final Integer tutorId;
        private final MapSqlParameterSource params = new MapSqlParameterSource();
        private int contador = 0;

        Consulta(ConfiguracionInforme c, Integer videojuegoId, Integer tutorId) {
            this.c = c;
            this.videojuegoId = videojuegoId;
            this.tutorId = tutorId;
        }

        boolean eventos() {
            return c.fuente() == Fuente.EVENTOS;
        }

        String construir() {
            if (eventos() && (c.tipoEvento() == null || c.tipoEvento().isBlank())) {
                throw new ReglaNegocioException("Con fuente EVENTOS debe indicar el tipo de evento");
            }

            String fechaBase = eventos() ? "ev.ocurrido_el" : "p.iniciada_el";
            String[] agrupacion = agrupacion(fechaBase); // [etiqueta, orden]

            StringBuilder select = new StringBuilder("SELECT ")
                    .append(agrupacion[0]).append(" AS etiqueta, ")
                    .append(agrupacion[1]).append(" AS orden");
            for (int k = 0; k < c.indicadores().size(); k++) {
                select.append(", ").append(agregado(c.indicadores().get(k))).append(" AS i").append(k);
            }

            StringBuilder sql = new StringBuilder(select)
                    .append("\nFROM (SELECT pa.*, row_number() OVER (PARTITION BY pa.estudiante_id, pa.videojuego_id")
                    .append(" ORDER BY pa.iniciada_el) AS intento FROM partida pa) p")
                    .append("\nJOIN estudiante e ON e.id = p.estudiante_id")
                    .append("\nJOIN grupo_academico g ON g.id = e.grupo_id"); // excluye estudiantes sin asignar
            if (eventos()) {
                sql.append("\nJOIN evento_telemetria ev ON ev.partida_id = p.id AND ev.tipo_evento = :tipoEvento");
                params.addValue("tipoEvento", c.tipoEvento().trim());
            }
            sql.append("\nWHERE p.videojuego_id = :videojuegoId");
            params.addValue("videojuegoId", videojuegoId);
            if (tutorId != null) {
                sql.append(" AND g.tutor_id = :tutorId");
                params.addValue("tutorId", tutorId);
            }
            filtros(sql, fechaBase);

            if (c.agrupacion().tipo() != TipoAgrupacion.NINGUNA) {
                // Se agrupa por posición: las claves JSON son parámetros y PostgreSQL no reconoce como
                // iguales dos expresiones con parámetros distintos ($1 en SELECT, $5 en GROUP BY).
                sql.append("\nGROUP BY 1, 2\nORDER BY 2 NULLS LAST, 1");
            }
            sql.append("\nLIMIT ").append(LIMITE_FILAS);
            return sql.toString();
        }

        private String[] agrupacion(String fechaBase) {
            String fechaLocal = "(" + fechaBase + " AT TIME ZONE 'America/Bogota')";
            return switch (c.agrupacion().tipo()) {
                case NINGUNA -> new String[]{"'Total'", "1"};
                case ESTUDIANTE -> new String[]{"e.codigo_estudiantil || ' - ' || e.nombre_completo", "e.nombre_completo"};
                case GRUPO -> new String[]{"g.nombre || ' (' || g.periodo_academico || ')'", "g.nombre"};
                case DIA -> new String[]{"to_char(" + fechaLocal + ", 'YYYY-MM-DD')", "date_trunc('day', " + fechaLocal + ")"};
                case SEMANA -> new String[]{"to_char(" + fechaLocal + ", 'IYYY-\"S\"IW')", "date_trunc('week', " + fechaLocal + ")"};
                case MES -> new String[]{"to_char(" + fechaLocal + ", 'YYYY-MM')", "date_trunc('month', " + fechaLocal + ")"};
                case ESTADO -> new String[]{"p.estado", "p.estado"};
                case INTENTO -> new String[]{"'Intento ' || p.intento", "p.intento"};
                case CAMPO -> {
                    if (c.agrupacion().campo() == null || c.agrupacion().campo().isBlank()) {
                        throw new ReglaNegocioException("La agrupación por CAMPO requiere indicar el campo");
                    }
                    String texto = textoCampo(c.agrupacion().campo());
                    yield new String[]{"COALESCE(" + texto + ", '(sin valor)')", "a_numero(" + texto + ")"};
                }
            };
        }

        private String agregado(Indicador ind) {
            String campo = ind.campo() == null || ind.campo().isBlank() ? null : ind.campo().trim();
            return switch (ind.agregacion()) {
                case CONTEO -> campo == null
                        ? (eventos() ? "COUNT(*)" : "COUNT(DISTINCT p.id)")
                        : "COUNT(" + textoCampo(campo) + ")";
                case CONTEO_DISTINTO -> "COUNT(DISTINCT " + textoCampo(requerido(campo, ind)) + ")";
                case SUMA -> "SUM(" + numeroCampo(requerido(campo, ind)) + ")";
                case PROMEDIO -> "AVG(" + numeroCampo(requerido(campo, ind)) + ")";
                case MINIMO -> "MIN(" + numeroCampo(requerido(campo, ind)) + ")";
                case MAXIMO -> "MAX(" + numeroCampo(requerido(campo, ind)) + ")";
                case PORCENTAJE_VERDADERO -> {
                    String t = textoCampo(requerido(campo, ind));
                    yield "100.0 * AVG(CASE WHEN " + t + " IN ('true','1') THEN 1 WHEN " + t
                            + " IN ('false','0') THEN 0 END)";
                }
            };
        }

        private void filtros(StringBuilder sql, String fechaBase) {
            Filtros f = c.filtrosOVacios();
            if (f.grupoIds() != null && !f.grupoIds().isEmpty()) {
                sql.append(" AND g.id IN (:grupoIds)");
                params.addValue("grupoIds", f.grupoIds());
            }
            if (f.estados() != null && !f.estados().isEmpty()) {
                sql.append(" AND p.estado IN (:estados)");
                params.addValue("estados", f.estados().stream().map(Enum::name).toList());
            }
            LocalDate desde = f.desde();
            if (f.ultimosDias() != null) {
                desde = LocalDate.now(ZONA).minusDays(f.ultimosDias() - 1L);
            }
            if (desde != null) {
                sql.append(" AND ").append(fechaBase).append(" >= :desde");
                params.addValue("desde", desde.atStartOfDay(ZONA).toOffsetDateTime());
            }
            if (f.hasta() != null) {
                sql.append(" AND ").append(fechaBase).append(" < :hasta");
                params.addValue("hasta", f.hasta().plusDays(1).atStartOfDay(ZONA).toOffsetDateTime());
            }
            if (f.condiciones() != null) {
                for (Condicion cond : f.condiciones()) {
                    String nombre = "v" + (contador++);
                    String valor = cond.valor().trim();
                    BigDecimal numero = aNumero(valor);
                    String texto = textoCampo(cond.campo());
                    switch (cond.operador()) {
                        case IGUAL, DISTINTO -> {
                            String op = cond.operador() == Operador.IGUAL ? "=" : "IS DISTINCT FROM";
                            if (numero != null) {
                                sql.append(" AND a_numero(").append(texto).append(") ").append(op).append(" :").append(nombre);
                                params.addValue(nombre, numero);
                            } else {
                                sql.append(" AND ").append(texto).append(" ").append(op).append(" :").append(nombre);
                                params.addValue(nombre, valor);
                            }
                        }
                        case CONTIENE -> {
                            sql.append(" AND ").append(texto).append(" ILIKE :").append(nombre);
                            params.addValue(nombre, "%" + valor.replace("%", "\\%").replace("_", "\\_") + "%");
                        }
                        default -> {
                            if (numero == null) {
                                throw new ReglaNegocioException("El filtro sobre '" + cond.campo()
                                        + "' con operador " + cond.operador() + " requiere un valor numérico");
                            }
                            String op = switch (cond.operador()) {
                                case MAYOR -> ">";
                                case MAYOR_IGUAL -> ">=";
                                case MENOR -> "<";
                                default -> "<=";
                            };
                            sql.append(" AND a_numero(").append(texto).append(") ").append(op).append(" :").append(nombre);
                            params.addValue(nombre, numero);
                        }
                    }
                }
            }
        }

        /** Expresión SQL de texto para un campo. */
        private String textoCampo(String campo) {
            if ("duracionSegundos".equals(campo)) return "p.duracion_segundos::text";
            if ("intento".equals(campo)) return "p.intento::text";
            if (campo.startsWith("metricas.")) {
                return "(p.metricas_resumen ->> :" + clave(campo.substring("metricas.".length())) + ")";
            }
            if (campo.startsWith("datos.")) {
                if (!eventos()) {
                    throw new ReglaNegocioException("Los campos 'datos.*' solo están disponibles con fuente EVENTOS");
                }
                return "(ev.datos_evento ->> :" + clave(campo.substring("datos.".length())) + ")";
            }
            throw new ReglaNegocioException("Campo no reconocido: '" + campo
                    + "'. Use duracionSegundos, intento, metricas.<clave> o datos.<clave>");
        }

        /** Expresión SQL numérica (tolerante a valores no numéricos) para un campo. */
        private String numeroCampo(String campo) {
            if ("duracionSegundos".equals(campo)) return "p.duracion_segundos::numeric";
            if ("intento".equals(campo)) return "p.intento::numeric";
            return "a_numero(" + textoCampo(campo) + ")";
        }

        /** Registra una clave JSON validada como parámetro y devuelve su nombre. */
        private String clave(String clave) {
            if (!CLAVE.matcher(clave).matches()) {
                throw new ReglaNegocioException("Clave de campo inválida: '" + clave + "'");
            }
            String nombre = "k" + (contador++);
            params.addValue(nombre, clave);
            return nombre;
        }

        private String requerido(String campo, Indicador ind) {
            if (campo == null) {
                throw new ReglaNegocioException("La agregación " + ind.agregacion() + " requiere indicar un campo");
            }
            return campo;
        }

        private static BigDecimal aNumero(String valor) {
            try {
                return new BigDecimal(valor);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    // ------------------------------------------------------------------------------------------------------

    static String etiquetaIndicador(Indicador ind) {
        if (ind.etiqueta() != null && !ind.etiqueta().isBlank()) {
            return ind.etiqueta();
        }
        String agregacion = switch (ind.agregacion()) {
            case CONTEO -> "Cantidad";
            case CONTEO_DISTINTO -> "Valores distintos";
            case SUMA -> "Suma";
            case PROMEDIO -> "Promedio";
            case MINIMO -> "Mínimo";
            case MAXIMO -> "Máximo";
            case PORCENTAJE_VERDADERO -> "% verdadero";
        };
        return ind.campo() == null || ind.campo().isBlank() ? agregacion : agregacion + " de " + ind.campo();
    }

    static String etiquetaAgrupacion(Agrupacion a) {
        return switch (a.tipo()) {
            case NINGUNA -> "Resumen";
            case ESTUDIANTE -> "Estudiante";
            case GRUPO -> "Grupo";
            case DIA -> "Día";
            case SEMANA -> "Semana";
            case MES -> "Mes";
            case ESTADO -> "Estado";
            case INTENTO -> "Intento";
            case CAMPO -> a.campo();
        };
    }

    static OffsetDateTime ahora() {
        return OffsetDateTime.now(ZONA);
    }
}
