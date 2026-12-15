package co.edu.uis.simon.repositorio.telemetria;

import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.TipoDato;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.TipoEvento;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.Variable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Descubre automáticamente las variables (métricas y campos de eventos) que envía un videojuego y las agrega a su
 * esquema. Así, sin importar qué datos entregue cada juego, quedan disponibles para configurar informes.
 */
public class DescubridorEsquema {

    public static final String DESCRIPCION_AUTOMATICA = "Detectada automáticamente";
    static final int MAX_METRICAS = 300;
    static final int MAX_TIPOS_EVENTO = 100;
    static final int MAX_CAMPOS_EVENTO = 100;
    private static final Pattern CLAVE = Pattern.compile(EsquemaVariables.PATRON_CLAVE);

    private final Map<String, TipoDato> metricas = new LinkedHashMap<>();
    private final Map<String, Map<String, TipoDato>> eventos = new LinkedHashMap<>();

    public void observar(PartidaEntrante p) {
        if (p.metricas() != null) {
            p.metricas().forEach((k, v) -> registrar(metricas, k, v, MAX_METRICAS));
        }
        if (p.eventos() != null) {
            for (PartidaEntrante.Evento e : p.eventos()) {
                if (!CLAVE.matcher(e.tipoEvento()).matches()) continue;
                if (!eventos.containsKey(e.tipoEvento()) && eventos.size() >= MAX_TIPOS_EVENTO) continue;
                Map<String, TipoDato> campos = eventos.computeIfAbsent(e.tipoEvento(), t -> new LinkedHashMap<>());
                if (e.datos() != null) e.datos().forEach((k, v) -> registrar(campos, k, v, MAX_CAMPOS_EVENTO));
            }
        }
    }

    private static void registrar(Map<String, TipoDato> destino, String clave, Object valor, int maximo) {
        TipoDato tipo = tipoDe(valor);
        if (tipo == null || !CLAVE.matcher(clave).matches()) return;
        if (!destino.containsKey(clave) && destino.size() >= maximo) return;
        destino.putIfAbsent(clave, tipo);
    }

    static TipoDato tipoDe(Object valor) {
        if (valor instanceof Number) return TipoDato.NUMERO;
        if (valor instanceof Boolean) return TipoDato.BOOLEANO;
        if (valor instanceof String) return TipoDato.TEXTO;
        return null;
    }

    /** Esquema con lo observado (sin repetir ni modificar lo ya declarado). */
    public EsquemaVariables comoEsquema() {
        return combinar(EsquemaVariables.vacio()).esquema();
    }

    public record Combinacion(EsquemaVariables esquema, int variablesNuevas) {
    }

    /** Agrega al esquema actual las variables observadas que no estaban declaradas. */
    public Combinacion combinar(EsquemaVariables actual) {
        EsquemaVariables base = actual == null ? EsquemaVariables.vacio() : actual;
        int nuevas = 0;

        List<Variable> listaMetricas = new ArrayList<>(base.metricas());
        Set<String> existentes = listaMetricas.stream().map(Variable::clave).collect(Collectors.toSet());
        for (var m : metricas.entrySet()) {
            if (existentes.contains(m.getKey()) || listaMetricas.size() >= MAX_METRICAS) continue;
            listaMetricas.add(new Variable(m.getKey(), m.getValue(), DESCRIPCION_AUTOMATICA));
            nuevas++;
        }

        List<TipoEvento> listaEventos = new ArrayList<>();
        Set<String> tiposVistos = new java.util.HashSet<>();
        for (TipoEvento t : base.eventos()) {
            tiposVistos.add(t.tipo());
            Map<String, TipoDato> observados = eventos.get(t.tipo());
            List<Variable> campos = new ArrayList<>(t.campos());
            if (observados != null) {
                Set<String> clavesCampo = campos.stream().map(Variable::clave).collect(Collectors.toSet());
                for (var c : observados.entrySet()) {
                    if (clavesCampo.contains(c.getKey()) || campos.size() >= MAX_CAMPOS_EVENTO) continue;
                    campos.add(new Variable(c.getKey(), c.getValue(), DESCRIPCION_AUTOMATICA));
                    nuevas++;
                }
            }
            listaEventos.add(new TipoEvento(t.tipo(), t.descripcion(), campos));
        }
        for (var e : eventos.entrySet()) {
            if (tiposVistos.contains(e.getKey()) || listaEventos.size() >= MAX_TIPOS_EVENTO) continue;
            List<Variable> campos = e.getValue().entrySet().stream()
                    .map(c -> new Variable(c.getKey(), c.getValue(), DESCRIPCION_AUTOMATICA))
                    .collect(Collectors.toCollection(ArrayList::new));
            listaEventos.add(new TipoEvento(e.getKey(), DESCRIPCION_AUTOMATICA, campos));
            nuevas += 1 + campos.size();
        }
        return new Combinacion(new EsquemaVariables(listaMetricas, listaEventos), nuevas);
    }
}
