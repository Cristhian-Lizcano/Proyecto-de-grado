package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.integracion.MapeadorPartidas.Rutas;
import co.edu.uis.simon.repositorio.integracion.MapeoApi.TipoPaginacion;
import java.net.URI;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.ToIntFunction;

/**
 * Propone un {@link MapeoApi} a partir de una respuesta real de la API de un videojuego, para que quien la
 * configura no tenga que escribir a mano dónde está cada dato.
 *
 * <p>Reconoce cada dato por el nombre del campo (en español o inglés) y por la forma de su valor. Además lista
 * todos los campos que encontró, con un ejemplo, para que lo que no se reconozca se pueda elegir de una lista.
 * No depende de Spring ni de la base de datos; las consultas extra que necesita las hace por una {@link Sonda}.</p>
 */
public final class DetectorMapeo {

    private static final int MAX_MUESTRAS = 25;
    private static final int MAX_PROFUNDIDAD = 3;
    private static final int MAX_CAMPOS = 150;
    private static final int MAX_EJEMPLO = 60;
    /** Nombres habituales del parámetro para pedir solo lo nuevo; se prueban en este orden. */
    private static final List<String> PARAMETROS_DESDE = List.of("since", "desde", "from", "after");

    private DetectorMapeo() {
    }

    /** Consulta adicional a la API (para averiguar qué parámetro filtra por fecha). Nulo si falla. */
    public interface Sonda {
        Object consultar(String url);
    }

    /**
     * Campo encontrado en la respuesta: su ruta, su tipo, un valor de ejemplo y los valores distintos vistos
     * (hasta 12), que sirven para decir cuáles significan «abandonada» si se elige como estado.
     */
    public record Campo(String ruta, String tipo, String ejemplo, List<String> valores) {
    }

    /**
     * @param mapeo              mapeo propuesto; los datos no reconocidos quedan nulos
     * @param detectados         nombres de los datos del mapeo que se reconocieron
     * @param faltantes          datos obligatorios que no se reconocieron
     * @param camposRespuesta    campos del sobre de la respuesta (lista de partidas, paginación)
     * @param camposPartida      campos de cada partida
     * @param camposEvento       campos de cada evento
     * @param valoresEstado      valores distintos vistos en el campo de estado
     * @param partidasAnalizadas cuántas partidas se examinaron; -1 si no se encontró la lista
     */
    public record Resultado(MapeoApi mapeo, List<String> detectados, List<String> faltantes,
                            List<Campo> camposRespuesta, List<Campo> camposPartida, List<Campo> camposEvento,
                            List<String> valoresEstado, int partidasAnalizadas) {
    }

    /** Lo que se sabe de un campo tras ver varias muestras. */
    private static final class Info {
        final String ruta;
        final List<String> hoja;
        final List<String> todos;
        final int nivel;
        String tipo = "NULO";
        Object muestra;
        boolean listaDeObjetos;
        final Set<String> valores = new LinkedHashSet<>();

        Info(String ruta) {
            this.ruta = ruta;
            String[] partes = ruta.split("\\.");
            this.nivel = partes.length;
            this.hoja = tokens(partes[partes.length - 1]);
            this.todos = tokens(ruta);
        }

        String compacto() {
            return String.join("", hoja);
        }

        boolean hoja(String... palabras) {
            return Arrays.stream(palabras).anyMatch(hoja::contains);
        }

        boolean ruta(String... palabras) {
            return Arrays.stream(palabras).anyMatch(todos::contains);
        }

        boolean escalar() {
            return tipo.equals("TEXTO") || tipo.equals("NUMERO");
        }

        /** Fecha reconocible: texto con forma de fecha o número en el rango de una marca Unix. */
        boolean fechaPosible() {
            if (tipo.equals("FECHA")) return true;
            if (muestra instanceof Number n) return epocaPlausible(n.longValue());
            return muestra instanceof String s && s.matches("\\d{9,13}") && epocaPlausible(Long.parseLong(s));
        }

        Campo campo() {
            return new Campo(ruta, tipo, ejemplo(muestra), List.copyOf(valores));
        }
    }

    public static Resultado detectar(Object respuesta, String url, Sonda sonda) {
        List<String> detectados = new ArrayList<>();
        Map<String, Info> sobre = new LinkedHashMap<>();
        if (respuesta instanceof Map<?, ?> m) recorrer(m, "", 1, MAX_PROFUNDIDAD, sobre);

        // ---- Lista de partidas
        String rutaLista = null;
        List<?> lista = null;
        if (respuesta instanceof List<?> l) {
            lista = l;
            detectados.add("rutaLista");
        } else {
            Info mejor = mejor(sobre.values(), i -> !i.tipo.equals("LISTA") ? 0
                    : (i.listaDeObjetos ? 60 : 5)
                    + (i.hoja("partidas", "sessions", "sesiones", "games", "juegos", "matches", "plays", "attempts",
                    "intentos", "records", "registros", "results", "resultados", "items", "data", "datos", "rows") ? 30 : 0)
                    - i.nivel);
            if (mejor != null) {
                rutaLista = mejor.ruta;
                lista = Rutas.obtener(respuesta, rutaLista) instanceof List<?> l ? l : null;
                detectados.add("rutaLista");
            }
        }
        List<Campo> camposRespuesta = sobre.values().stream().map(Info::campo).toList();
        if (lista == null) {
            return new Resultado(vacio(), detectados, List.of("rutaLista"), camposRespuesta,
                    List.of(), List.of(), List.of(), -1);
        }

        // ---- Paginación
        TipoPaginacion paginacion = TipoPaginacion.NINGUNA;
        String rutaSiguiente = null;
        String parametroPagina = null;
        String paginaEnUrl = parametroDeUrl(url, "page", "pagina", "p", "pag");
        Info siguiente = mejor(sobre.values(), i -> i.hoja("next", "siguiente") && !i.tipo.equals("OBJETO")
                && !i.tipo.equals("LISTA") && !i.tipo.equals("BOOLEANO") ? 10 - i.nivel : 0);
        Info pagina = mejor(sobre.values(), i -> i.tipo.equals("NUMERO") && i.hoja("page", "pagina", "pages", "paginas")
                ? 10 - i.nivel + (i.hoja.size() == 1 ? 2 : 0) : 0);
        if (siguiente != null) {
            paginacion = TipoPaginacion.SIGUIENTE_URL;
            rutaSiguiente = siguiente.ruta;
            detectados.addAll(List.of("paginacion", "rutaSiguiente"));
            if (siguiente.muestra instanceof Number) parametroPagina = paginaEnUrl != null ? paginaEnUrl : "page";
        } else if (pagina != null || paginaEnUrl != null) {
            paginacion = TipoPaginacion.PAGINA;
            parametroPagina = paginaEnUrl != null ? paginaEnUrl
                    : pagina.hoja("pagina", "paginas") ? "pagina" : "page";
            detectados.addAll(List.of("paginacion", "parametroPagina"));
        } else {
            detectados.add("paginacion");
        }

        // ---- Campos de la partida
        Map<String, Info> partida = new LinkedHashMap<>();
        int analizadas = 0;
        for (Object elemento : lista) {
            if (analizadas >= MAX_MUESTRAS) break;
            if (elemento instanceof Map<?, ?> m) {
                recorrer(m, "", 1, MAX_PROFUNDIDAD, partida);
                analizadas++;
            }
        }
        Collection<Info> campos = partida.values();
        Set<Info> usados = new HashSet<>();

        Info codigo = elegir(campos, usados, i -> {
            if (!i.escalar()) return 0;
            boolean estudiante = i.ruta("student", "estudiante", "estudiantil", "alumno");
            boolean jugador = i.ruta("player", "jugador", "user", "usuario", "participant", "participante");
            boolean identifica = i.hoja("code", "codigo", "cod", "id", "number", "numero", "num", "documento", "doc", "identificacion");
            if (Set.of("codigoestudiantil", "studentcode", "codigoestudiante", "studentid", "codigoalumno").contains(i.compacto())) return 100;
            if (estudiante && identifica) return 95;
            if (i.hoja("matricula", "enrollment")) return 80;
            if (jugador && identifica) return 70;
            if (i.hoja.equals(List.of("codigo")) || i.hoja.equals(List.of("code"))) return 65;
            if (i.hoja.size() == 1 && i.hoja("student", "estudiante", "alumno", "player", "jugador", "user", "usuario", "username")) return 45;
            return 0;
        });
        Info nombre = elegir(campos, usados, i -> {
            if (!i.tipo.equals("TEXTO")) return 0;
            boolean esNombre = i.hoja("name", "nombre", "nombres", "fullname", "displayname")
                    || Set.of("nombrecompleto", "nombreestudiante", "studentname", "playername").contains(i.compacto());
            if (!esNombre) return 0;
            if (i.ruta("student", "estudiante", "alumno", "player", "jugador", "user", "usuario", "participant")) return 95;
            return i.nivel == 1 ? 50 : 0;
        });
        Info id = elegir(campos, usados, i -> {
            if (!i.escalar()) return 0;
            boolean identificador = i.hoja("id", "uuid", "guid", "identificador");
            if (!identificador) return 0;
            if (i.hoja("session", "sesion", "partida", "game", "juego", "match", "play", "run", "attempt", "intento", "record", "registro")) return 100;
            if (i.nivel == 1 && i.hoja.size() == 1) return 90;
            return i.nivel == 1 ? 50 : 0;
        });
        Info inicio = elegir(campos, usados, i -> {
            if (!i.fechaPosible()) return 0;
            if (i.hoja("start", "started", "starts", "inicio", "iniciada", "iniciado", "begin", "began", "comienzo")) return 100;
            if (esFin(i) || i.hoja("updated", "modified", "actualizada", "actualizado")) return 0;
            if (i.hoja("created", "creada", "creado", "fecha", "date", "timestamp", "datetime", "played", "jugada", "ts", "time", "hora", "when")) return 50;
            return i.tipo.equals("FECHA") ? 20 : 0;
        });
        Info fin = elegir(campos, usados, i -> i.fechaPosible() && esFin(i) ? 100 : 0);
        Info duracion = elegir(campos, usados, i -> {
            if (!i.tipo.equals("NUMERO") || i.hoja("ms", "millis", "milisegundos", "milliseconds", "minutes", "minutos", "min")) return 0;
            if (i.hoja("duration", "duracion", "elapsed", "seconds", "segundos", "secs", "playtime")) return 100;
            return i.hoja("time", "tiempo") && !i.fechaPosible() ? 50 : 0;
        });
        Info estado = elegir(campos, usados, i -> {
            if (i.tipo.equals("TEXTO")) {
                if (i.hoja("status", "estado", "state", "outcome")) return 100 - i.nivel;
                return i.hoja("result", "resultado") ? 60 - i.nivel : 0;
            }
            if (i.tipo.equals("BOOLEANO")) return terminada(i) || abandonada(i) ? 80 - i.nivel : 0;
            return 0;
        });
        Info metricas = elegir(campos, usados, i -> i.tipo.equals("OBJETO") && i.nivel == 1
                && (i.hoja("stats", "statistics", "metrics", "metricas", "estadisticas", "scores", "puntajes", "summary",
                "resumen", "results", "resultados", "performance", "desempeno") || i.compacto().equals("metricasresumen")) ? 100 : 0);
        long listasDeObjetos = campos.stream().filter(i -> i.listaDeObjetos).count();
        Info eventos = elegir(campos, usados, i -> {
            if (!i.listaDeObjetos) return 0;
            if (i.hoja("events", "eventos", "log", "logs", "actions", "acciones", "history", "historial", "timeline", "steps",
                    "pasos", "interactions", "interacciones", "moves", "answers", "respuestas", "attempts", "intentos")) return 100 - i.nivel;
            return listasDeObjetos == 1 ? 60 : 0;
        });

        List<String> abandonadas = null;
        List<String> valoresEstado = List.of();
        if (estado != null) {
            valoresEstado = List.copyOf(estado.valores);
            if (estado.tipo.equals("BOOLEANO")) {
                abandonadas = List.of(terminada(estado) ? "false" : "true");
            } else {
                List<String> vistos = estado.valores.stream().filter(DetectorMapeo::significaAbandono).toList();
                if (!vistos.isEmpty()) abandonadas = vistos;
            }
        }

        // ---- Campos de los eventos
        Map<String, Info> evento = new LinkedHashMap<>();
        Info tipoEvento = null, fechaEvento = null, datosEvento = null;
        if (eventos != null) {
            int vistos = 0;
            for (Object elemento : lista) {
                if (vistos >= MAX_MUESTRAS * 4) break;
                if (Rutas.obtener(elemento, eventos.ruta) instanceof List<?> evs) {
                    for (Object ev : evs) {
                        if (ev instanceof Map<?, ?> m && vistos++ < MAX_MUESTRAS * 4) recorrer(m, "", 1, 2, evento);
                    }
                }
            }
            Set<Info> usadosEvento = new HashSet<>();
            tipoEvento = elegir(evento.values(), usadosEvento, i -> i.tipo.equals("TEXTO") && i.nivel == 1
                    && i.hoja("type", "tipo", "action", "accion", "event", "evento", "kind", "name", "nombre", "category", "categoria") ? 100 : 0);
            fechaEvento = elegir(evento.values(), usadosEvento, i -> {
                if (!i.fechaPosible() || i.nivel > 1) return 0;
                if (i.hoja("at", "time", "timestamp", "fecha", "date", "ocurrido", "occurred", "when", "ts", "datetime", "hora", "created")) return 100;
                return i.tipo.equals("FECHA") ? 40 : 0;
            });
            datosEvento = elegir(evento.values(), usadosEvento, i -> i.tipo.equals("OBJETO") && i.nivel == 1
                    && (i.hoja("details", "detalles", "data", "datos", "payload", "props", "properties", "params", "parametros",
                    "info", "attributes", "atributos") || i.compacto().equals("datosevento")) ? 100 : 0);
        }

        // ---- Lectura incremental: qué parámetro filtra por fecha
        String desde = parametroDeUrl(url, "since", "desde", "from", "after", "updated", "start", "fecha");
        if (desde == null && !lista.isEmpty() && sonda != null) desde = sondearDesde(url, rutaLista, sonda);
        if (desde != null) detectados.add("parametroDesde");

        Map<String, Info> elegidos = new LinkedHashMap<>();
        elegidos.put("id", id);
        elegidos.put("codigoEstudiantil", codigo);
        elegidos.put("nombreEstudiante", nombre);
        elegidos.put("iniciadaEl", inicio);
        elegidos.put("finalizadaEl", fin);
        elegidos.put("duracionSegundos", duracion);
        elegidos.put("estado", estado);
        elegidos.put("eventos", eventos);
        elegidos.put("eventoTipo", tipoEvento);
        elegidos.put("eventoOcurridoEl", fechaEvento);
        elegidos.forEach((k, v) -> { if (v != null) detectados.add(k); });
        // Métricas y datos del evento siempre quedan resueltos: si no hay un objeto dedicado, se toma todo lo demás.
        detectados.add("metricas");
        if (eventos != null) detectados.add("eventoDatos");
        if (abandonadas != null) detectados.add("valoresAbandonada");

        List<String> faltantes = new ArrayList<>();
        if (analizadas > 0) {
            if (codigo == null) faltantes.add("codigoEstudiantil");
            if (inicio == null && !(fin != null && duracion != null)) faltantes.add("iniciadaEl");
        }

        MapeoApi mapeo = new MapeoApi(rutaLista, ruta(id), ruta(codigo), ruta(nombre), ruta(inicio), ruta(fin),
                ruta(duracion), ruta(estado), abandonadas, metricas != null ? metricas.ruta : MapeoApi.TODOS,
                ruta(eventos), ruta(tipoEvento), ruta(fechaEvento),
                eventos == null ? null : datosEvento != null ? datosEvento.ruta : MapeoApi.TODOS,
                desde == null ? "" : desde, paginacion, parametroPagina, rutaSiguiente);
        return new Resultado(mapeo, detectados, faltantes, camposRespuesta,
                campos.stream().map(Info::campo).toList(), evento.values().stream().map(Info::campo).toList(),
                valoresEstado, analizadas);
    }

    private static MapeoApi vacio() {
        return new MapeoApi(null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null);
    }

    /**
     * Prueba los nombres habituales del parámetro de fecha pidiendo partidas posteriores a una fecha futura: el que
     * deja la lista vacía es el que la API entiende. Devuelve nulo si ninguno funciona.
     */
    private static String sondearDesde(String url, String rutaLista, Sonda sonda) {
        String futuro = OffsetDateTime.now().plusYears(10).withNano(0).toInstant().toString();
        for (String nombre : PARAMETROS_DESDE) {
            Object r = sonda.consultar(ClienteApiJuegos.conParametro(url, nombre, futuro));
            Object l = r instanceof List<?> ? r : Rutas.obtener(r, rutaLista);
            if (l instanceof List<?> filtrada && filtrada.isEmpty()) return nombre;
        }
        return null;
    }

    // ------------------------------------------------------------------ Recorrido de la respuesta

    private static void recorrer(Map<?, ?> m, String prefijo, int nivel, int maximo, Map<String, Info> salida) {
        for (var entrada : m.entrySet()) {
            String nombre = String.valueOf(entrada.getKey());
            // Las rutas usan el punto como separador: un campo con punto en el nombre no se podría señalar.
            if (nombre.isBlank() || nombre.contains(".")) continue;
            String ruta = prefijo.isEmpty() ? nombre : prefijo + "." + nombre;
            Info info = salida.get(ruta);
            if (info == null) {
                if (salida.size() >= MAX_CAMPOS) continue;
                info = new Info(ruta);
                salida.put(ruta, info);
            }
            Object v = entrada.getValue();
            if (v == null) continue;
            if (info.muestra == null) {
                info.muestra = v;
                info.tipo = tipo(v);
            }
            if (v instanceof Map<?, ?> hijo) {
                if (nivel < maximo) recorrer(hijo, ruta, nivel + 1, maximo, salida);
            } else if (v instanceof List<?> l) {
                if (!l.isEmpty() && l.getFirst() instanceof Map) info.listaDeObjetos = true;
            } else if (info.valores.size() < 12) {
                info.valores.add(MapeadorPartidas.texto(v));
            }
        }
    }

    private static String tipo(Object v) {
        if (v instanceof Map) return "OBJETO";
        if (v instanceof List) return "LISTA";
        if (v instanceof Boolean) return "BOOLEANO";
        if (v instanceof Number) return "NUMERO";
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || s.matches("-?\\d+([.,]\\d+)?")) return "TEXTO";
        try {
            return MapeadorPartidas.fecha(s, "") != null ? "FECHA" : "TEXTO";
        } catch (IllegalArgumentException e) {
            return "TEXTO";
        }
    }

    private static String ejemplo(Object v) {
        if (v == null) return null;
        if (v instanceof Map<?, ?> m) return m.size() + (m.size() == 1 ? " campo" : " campos");
        if (v instanceof List<?> l) return l.size() + (l.size() == 1 ? " elemento" : " elementos");
        String s = MapeadorPartidas.texto(v);
        return s.length() > MAX_EJEMPLO ? s.substring(0, MAX_EJEMPLO) + "…" : s;
    }

    /** Entre el año 2000 y el 2100, en segundos o en milisegundos. */
    private static boolean epocaPlausible(long x) {
        return (x >= 946_684_800L && x <= 4_102_444_800L) || (x >= 946_684_800_000L && x <= 4_102_444_800_000L);
    }

    private static boolean esFin(Info i) {
        return i.hoja("end", "ended", "ends", "fin", "final", "finalizada", "finalizado", "finalizo", "finish", "finished",
                "termino", "terminada", "terminado", "completed", "completada");
    }

    private static boolean terminada(Info i) {
        return i.hoja("completed", "complete", "completada", "finished", "terminada", "finalizada", "done");
    }

    private static boolean abandonada(Info i) {
        return i.hoja("abandoned", "abandonada", "quit", "cancelled", "canceled", "cancelada");
    }

    private static boolean significaAbandono(String valor) {
        String v = String.join("", tokens(valor));
        return v.matches(".*(aband|quit|timeout|cancel|incomplet|unfinish|inconclus|interrump|abort|expir|dropped|sinterminar).*")
                || v.equals("left") || v.equals("exit");
    }

    // ------------------------------------------------------------------ Utilidades

    private static String ruta(Info i) {
        return i == null ? null : i.ruta;
    }

    /** El candidato con mayor puntaje positivo; en empate, el menos anidado y luego el primero. */
    private static Info mejor(Collection<Info> candidatos, ToIntFunction<Info> puntaje) {
        Info mejor = null;
        int maximo = 0;
        for (Info i : candidatos) {
            int p = puntaje.applyAsInt(i);
            if (p > maximo || (p == maximo && p > 0 && mejor != null && i.nivel < mejor.nivel)) {
                mejor = i;
                maximo = p;
            }
        }
        return mejor;
    }

    /** Como {@link #mejor}, pero sin repetir un campo ya asignado a otro dato. */
    private static Info elegir(Collection<Info> candidatos, Set<Info> usados, ToIntFunction<Info> puntaje) {
        Info i = mejor(candidatos, c -> usados.contains(c) ? 0 : puntaje.applyAsInt(c));
        if (i != null) usados.add(i);
        return i;
    }

    /** Palabras de un nombre de campo: separa por símbolos y por mayúsculas (studentCode → student, code). */
    static List<String> tokens(String texto) {
        String s = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
        return Arrays.stream(s.split("[^a-z0-9]+")).filter(t -> !t.isEmpty()).toList();
    }

    /** Nombre del primer parámetro de consulta de la URL que contenga alguna de las palabras. */
    private static String parametroDeUrl(String url, String... palabras) {
        try {
            String consulta = URI.create(url).getRawQuery();
            if (consulta == null) return null;
            for (String par : consulta.split("&")) {
                String nombre = par.split("=", 2)[0];
                List<String> t = tokens(nombre);
                if (Arrays.stream(palabras).anyMatch(t::contains)) return nombre;
            }
        } catch (IllegalArgumentException ignored) {
            // URL no interpretable: simplemente no se deduce nada de ella
        }
        return null;
    }
}
