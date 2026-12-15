package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.telemetria.EstadoPartida;
import co.edu.uis.simon.repositorio.telemetria.PartidaEntrante;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Convierte la respuesta JSON (ya leída como Map/List) de la API de un videojuego en partidas normalizadas,
 * aplicando un {@link MapeoApi}. No depende de Spring ni de la base de datos.
 *
 * <p>Tolerante con la heterogeneidad: acepta fechas ISO-8601 con o sin zona horaria, "yyyy-MM-dd HH:mm:ss" y
 * marcas de tiempo Unix (segundos o milisegundos); normaliza las claves (sin tildes ni espacios) y aplana los
 * objetos anidados. Los errores de una partida no impiden leer las demás.
 */
public class MapeadorPartidas {

    public static final ZoneId ZONA_POR_DEFECTO = ZoneId.of("America/Bogota");
    private static final int MAX_PROFUNDIDAD = 4;

    public record Resultado(List<PartidaEntrante> partidas, List<String> errores, List<Object> originales,
                            int elementos, Object siguiente) {
    }

    private final MapeoApi mapeo;
    private final Integer videojuegoId;

    public MapeadorPartidas(MapeoApi mapeo, Integer videojuegoId) {
        this.mapeo = (mapeo == null ? MapeoApi.porDefecto() : mapeo).conDefectos();
        this.videojuegoId = videojuegoId;
    }

    public MapeoApi mapeo() {
        return mapeo;
    }

    public Resultado mapear(Object respuesta) {
        List<String> errores = new ArrayList<>();
        Object lista = respuesta instanceof List<?> ? respuesta : Rutas.obtener(respuesta, mapeo.rutaLista());
        if (!(lista instanceof List<?> elementos)) {
            errores.add("No se encontró una lista de partidas en la ruta '" + mapeo.rutaLista()
                    + "'. Revise el campo «Ruta de la lista» del mapeo.");
            return new Resultado(List.of(), errores, List.of(), 0, null);
        }
        Object siguiente = mapeo.paginacion() == MapeoApi.TipoPaginacion.SIGUIENTE_URL && respuesta instanceof Map<?, ?>
                ? Rutas.obtener(respuesta, mapeo.rutaSiguiente()) : null;

        List<PartidaEntrante> partidas = new ArrayList<>();
        List<Object> originales = new ArrayList<>();
        for (int i = 0; i < elementos.size(); i++) {
            Object elemento = elementos.get(i);
            try {
                partidas.add(mapearPartida(elemento));
                originales.add(elemento);
            } catch (IllegalArgumentException e) {
                errores.add("Partida #" + (i + 1) + ": " + e.getMessage());
            }
        }
        return new Resultado(partidas, errores, originales, elementos.size(), siguiente);
    }

    PartidaEntrante mapearPartida(Object elemento) {
        if (!(elemento instanceof Map<?, ?> obj)) {
            throw new IllegalArgumentException("el elemento no es un objeto JSON");
        }
        String codigo = texto(Rutas.obtener(obj, mapeo.codigoEstudiantil()));
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException("sin código estudiantil en '" + mapeo.codigoEstudiantil() + "'");
        }
        OffsetDateTime inicio = fecha(Rutas.obtener(obj, mapeo.iniciadaEl()), mapeo.iniciadaEl());
        OffsetDateTime fin = fecha(Rutas.obtener(obj, mapeo.finalizadaEl()), mapeo.finalizadaEl());
        Integer duracion = entero(Rutas.obtener(obj, mapeo.duracionSegundos()));
        if (inicio == null && fin != null && duracion != null) inicio = fin.minusSeconds(duracion);
        if (inicio == null) {
            throw new IllegalArgumentException("sin fecha de inicio válida en '" + mapeo.iniciadaEl() + "'");
        }
        if (fin != null && fin.isBefore(inicio)) {
            throw new IllegalArgumentException("la fecha de fin es anterior a la de inicio");
        }

        String idOrigen = texto(Rutas.obtener(obj, mapeo.id()));
        if (idOrigen == null || idOrigen.isBlank()) {
            // Sin identificador: se deriva uno estable de los datos para no duplicar en lecturas siguientes.
            idOrigen = "auto:" + codigo + ":" + inicio.toInstant();
        }
        if (idOrigen.length() > 200) idOrigen = idOrigen.substring(0, 200);

        Object estadoBruto = Rutas.obtener(obj, mapeo.estado());
        EstadoPartida estado = EstadoPartida.COMPLETADA;
        if (estadoBruto != null && mapeo.valoresAbandonada().stream()
                .anyMatch(v -> v.equalsIgnoreCase(String.valueOf(estadoBruto).trim()))) {
            estado = EstadoPartida.ABANDONADA;
        }

        // Rutas usadas por el mapeo: se excluyen de la captura "*" de métricas.
        Set<String> usadas = new HashSet<>();
        for (String r : List.of(mapeo.id(), mapeo.codigoEstudiantil(), mapeo.nombreEstudiante(), mapeo.iniciadaEl(),
                mapeo.finalizadaEl(), mapeo.duracionSegundos(), mapeo.estado(), mapeo.eventos())) {
            usadas.add(r.split("\\.")[0]);
        }
        // Un campo de primer nivel que ya tiene nombre propio no se repite con su nombre original.
        mapeo.metricasAdicionales().stream().map(MapeoApi.MetricaAdicional::ruta)
                .filter(r -> !r.contains(".")).forEach(usadas::add);
        Map<String, Object> metricas = MapeoApi.TODOS.equals(mapeo.metricas())
                ? aplanar(obj, usadas)
                : aplanar(Rutas.obtener(obj, mapeo.metricas()), Set.of());
        for (MapeoApi.MetricaAdicional adicional : mapeo.metricasAdicionales()) {
            String nombre = clave(adicional.nombre());
            Object valor = Rutas.obtener(obj, adicional.ruta());
            if (nombre == null || valor == null) continue;
            if (valor instanceof Number || valor instanceof Boolean || valor instanceof String) {
                metricas.put(nombre, valor);
            } else if (valor instanceof List<?> lista) {
                metricas.put(clave(nombre + "_cantidad"), lista.size());
            } else if (valor instanceof Map<?, ?>) {
                aplanar(valor, Set.of()).forEach((k, v) -> metricas.putIfAbsent(clave(nombre + "_" + k), v));
            }
        }

        List<PartidaEntrante.Evento> eventos = new ArrayList<>();
        if (Rutas.obtener(obj, mapeo.eventos()) instanceof List<?> lista) {
            Set<String> usadasEvento = Set.of(mapeo.eventoTipo().split("\\.")[0], mapeo.eventoOcurridoEl().split("\\.")[0]);
            for (Object ev : lista) {
                if (!(ev instanceof Map<?, ?> e)) continue;
                String tipo = clave(texto(Rutas.obtener(e, mapeo.eventoTipo())));
                if (tipo == null) tipo = "evento";
                OffsetDateTime cuando = fecha(Rutas.obtener(e, mapeo.eventoOcurridoEl()), mapeo.eventoOcurridoEl());
                Map<String, Object> datos = MapeoApi.TODOS.equals(mapeo.eventoDatos())
                        ? aplanar(e, usadasEvento)
                        : aplanar(Rutas.obtener(e, mapeo.eventoDatos()), Set.of());
                eventos.add(new PartidaEntrante.Evento(tipo.length() > 80 ? tipo.substring(0, 80) : tipo,
                        cuando != null ? cuando : inicio, datos));
            }
        }

        return new PartidaEntrante(uuid(idOrigen), idOrigen, codigo.trim(),
                texto(Rutas.obtener(obj, mapeo.nombreEstudiante())), inicio, fin, duracion, estado, metricas, eventos);
    }

    /** UUID del juego si lo es; si no, uno determinístico a partir del videojuego y el id de origen. */
    private UUID uuid(String idOrigen) {
        try {
            return UUID.fromString(idOrigen);
        } catch (IllegalArgumentException e) {
            return UUID.nameUUIDFromBytes(("videojuego:" + videojuegoId + ":" + idOrigen).getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Convierte un objeto en un mapa plano de valores simples con claves válidas para los informes. */
    static Map<String, Object> aplanar(Object valor, Set<String> excluir) {
        Map<String, Object> salida = new LinkedHashMap<>();
        if (valor instanceof Map<?, ?> m) aplanar(m, "", excluir, salida, 0);
        return salida;
    }

    private static void aplanar(Map<?, ?> m, String prefijo, Set<String> excluir, Map<String, Object> salida, int nivel) {
        for (var entrada : m.entrySet()) {
            String nombre = String.valueOf(entrada.getKey());
            if (nivel == 0 && excluir.contains(nombre)) continue;
            String k = clave(prefijo.isEmpty() ? nombre : prefijo + "_" + nombre);
            if (k == null) continue;
            Object v = entrada.getValue();
            if (v instanceof Map<?, ?> hijo) {
                if (nivel < MAX_PROFUNDIDAD) aplanar(hijo, k, Set.of(), salida, nivel + 1);
            } else if (v instanceof List<?> lista) {
                salida.putIfAbsent(k + "_cantidad", lista.size());
            } else if (v instanceof Number || v instanceof Boolean || v instanceof String) {
                salida.putIfAbsent(k, v);
            }
        }
    }

    /** Normaliza una clave: sin tildes, solo letras, números y «_», iniciando con letra, máximo 60 caracteres. */
    static String clave(String texto) {
        if (texto == null) return null;
        String s = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.replaceAll("[^A-Za-z0-9_]+", "_").replaceAll("_+", "_").replaceAll("^_|_$", "");
        if (s.isEmpty()) return null;
        if (!Character.isLetter(s.charAt(0))) s = "v_" + s;
        return s.length() > 60 ? s.substring(0, 60) : s;
    }

    static String texto(Object v) {
        if (v == null || v instanceof Map || v instanceof List) return null;
        if (v instanceof Double d && d == Math.rint(d)) return String.valueOf(d.longValue());
        return String.valueOf(v);
    }

    static Integer entero(Object v) {
        if (v instanceof Number n) return (int) Math.round(n.doubleValue());
        if (v instanceof String s) {
            try {
                return (int) Math.round(Double.parseDouble(s.trim()));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static final DateTimeFormatter LOCAL_CON_ESPACIO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm[:ss][.SSS]");

    /** Interpreta fechas heterogéneas. Lanza error si hay valor pero no se reconoce. */
    static OffsetDateTime fecha(Object v, String ruta) {
        if (v == null) return null;
        if (v instanceof Number n) {
            long x = n.longValue();
            Instant i = x > 100_000_000_000L ? Instant.ofEpochMilli(x) : Instant.ofEpochSecond(x);
            return i.atZone(ZONA_POR_DEFECTO).toOffsetDateTime();
        }
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) return null;
        if (s.matches("\\d{9,13}")) return fecha(Long.parseLong(s), ruta);
        try { return OffsetDateTime.parse(s); } catch (DateTimeParseException ignored) { }
        try { return Instant.parse(s).atZone(ZONA_POR_DEFECTO).toOffsetDateTime(); } catch (DateTimeParseException ignored) { }
        try { return LocalDateTime.parse(s).atZone(ZONA_POR_DEFECTO).toOffsetDateTime(); } catch (DateTimeParseException ignored) { }
        try { return LocalDateTime.parse(s, LOCAL_CON_ESPACIO).atZone(ZONA_POR_DEFECTO).toOffsetDateTime(); } catch (DateTimeParseException ignored) { }
        try { return LocalDate.parse(s).atStartOfDay(ZONA_POR_DEFECTO).toOffsetDateTime(); } catch (DateTimeParseException ignored) { }
        throw new IllegalArgumentException("fecha no reconocida en '" + ruta + "': " + s);
    }

    /** Navegación por rutas con puntos sobre Map/List (p. ej. {@code data.items.0.id}). */
    public static final class Rutas {
        private Rutas() {
        }

        public static Object obtener(Object raiz, String ruta) {
            if (ruta == null || ruta.isBlank()) return raiz;
            Object actual = raiz;
            for (String parte : ruta.split("\\.")) {
                if (actual instanceof Map<?, ?> m) {
                    actual = m.get(parte);
                } else if (actual instanceof List<?> l && parte.matches("\\d+")) {
                    int i = Integer.parseInt(parte);
                    actual = i < l.size() ? l.get(i) : null;
                } else {
                    return null;
                }
                if (actual == null) return null;
            }
            return actual;
        }
    }
}
