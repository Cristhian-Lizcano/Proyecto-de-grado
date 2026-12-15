package co.edu.uis.simon.repositorio.telemetria;

import static org.junit.jupiter.api.Assertions.*;

import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.TipoDato;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.TipoEvento;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.Variable;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Descubrimiento automático de variables: es lo que permite integrar juegos con datos heterogéneos. */
class DescubridorEsquemaTest {

    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-11-02T10:00:00-05:00");

    private static PartidaEntrante partida(Map<String, Object> metricas, List<PartidaEntrante.Evento> eventos) {
        return new PartidaEntrante(UUID.randomUUID(), null, "2200001", null, AHORA, AHORA.plusMinutes(5), 300,
                EstadoPartida.COMPLETADA, metricas, eventos);
    }

    private static PartidaEntrante.Evento evento(String tipo, Map<String, Object> datos) {
        return new PartidaEntrante.Evento(tipo, AHORA, datos);
    }

    private static Variable buscar(List<Variable> lista, String clave) {
        return lista.stream().filter(v -> v.clave().equals(clave)).findFirst().orElse(null);
    }

    @Test
    void detectaElTipoDeCadaMetrica() {
        var d = new DescubridorEsquema();
        d.observar(partida(Map.of("puntaje", 850, "tiempo", 12.5, "aprobado", true, "nivel", "avanzado"), null));
        EsquemaVariables e = d.comoEsquema();

        assertEquals(4, e.metricas().size());
        assertEquals(TipoDato.NUMERO, buscar(e.metricas(), "puntaje").tipo());
        assertEquals(TipoDato.NUMERO, buscar(e.metricas(), "tiempo").tipo());
        assertEquals(TipoDato.BOOLEANO, buscar(e.metricas(), "aprobado").tipo());
        assertEquals(TipoDato.TEXTO, buscar(e.metricas(), "nivel").tipo());
        assertEquals(DescubridorEsquema.DESCRIPCION_AUTOMATICA, buscar(e.metricas(), "puntaje").descripcion());
    }

    @Test
    void ignoraValoresQueNoSonSimplesYClavesInvalidas() {
        Map<String, Object> metricas = new HashMap<>();
        metricas.put("inventario", List.of("espada", "escudo"));
        metricas.put("posicion", Map.of("x", 1, "y", 2));
        metricas.put("sinValor", null);
        metricas.put("1empiezaConNumero", 5);
        metricas.put("con espacio", 5);
        metricas.put("con.punto", 5);
        metricas.put("x'; DROP TABLE partida;--", 5);
        metricas.put("valida_1", 5);

        var d = new DescubridorEsquema();
        d.observar(partida(metricas, null));
        EsquemaVariables e = d.comoEsquema();

        assertEquals(1, e.metricas().size(), e.metricas().toString());
        assertEquals("valida_1", e.metricas().getFirst().clave());
    }

    @Test
    void elPrimerTipoObservadoSeConserva() {
        var d = new DescubridorEsquema();
        d.observar(partida(Map.of("puntaje", 850), null));
        d.observar(partida(Map.of("puntaje", "ochocientos"), null));

        assertEquals(TipoDato.NUMERO, buscar(d.comoEsquema().metricas(), "puntaje").tipo());
    }

    @Test
    void descubreTiposDeEventoYSusCampos() {
        var d = new DescubridorEsquema();
        d.observar(partida(null, List.of(
                evento("respuesta", Map.of("correcta", true, "tema", "fracciones")),
                evento("respuesta", Map.of("tiempoRespuesta", 4.2)),
                evento("fin_nivel", null),
                evento("tipo invalido", Map.of("dato", 1)))));
        EsquemaVariables e = d.comoEsquema();

        assertEquals(2, e.eventos().size(), e.eventos().toString());
        TipoEvento respuesta = e.eventos().stream().filter(t -> t.tipo().equals("respuesta")).findFirst().orElseThrow();
        assertEquals(3, respuesta.campos().size());
        assertEquals(TipoDato.BOOLEANO, buscar(respuesta.campos(), "correcta").tipo());
        assertEquals(TipoDato.NUMERO, buscar(respuesta.campos(), "tiempoRespuesta").tipo());
        TipoEvento finNivel = e.eventos().stream().filter(t -> t.tipo().equals("fin_nivel")).findFirst().orElseThrow();
        assertTrue(finNivel.campos().isEmpty());
    }

    @Test
    void combinarNoModificaLoDeclaradoYCuentaSoloLoNuevo() {
        var declarado = new EsquemaVariables(
                List.of(new Variable("puntaje", TipoDato.TEXTO, "Puntaje final de la partida")),
                List.of(new TipoEvento("respuesta", "Responde una pregunta",
                        List.of(new Variable("correcta", TipoDato.BOOLEANO, "Si acertó")))));

        var d = new DescubridorEsquema();
        d.observar(partida(Map.of("puntaje", 850, "estrellas", 3), List.of(
                evento("respuesta", Map.of("correcta", true, "tema", "fracciones")),
                evento("pista", Map.of("costo", 10)))));
        var combinacion = d.combinar(declarado);
        EsquemaVariables e = combinacion.esquema();

        // Nuevas: métrica «estrellas», campo «tema», tipo de evento «pista» y su campo «costo».
        assertEquals(4, combinacion.variablesNuevas());

        Variable puntaje = buscar(e.metricas(), "puntaje");
        assertEquals(TipoDato.TEXTO, puntaje.tipo(), "no debe cambiar el tipo declarado");
        assertEquals("Puntaje final de la partida", puntaje.descripcion());
        assertEquals(2, e.metricas().size());

        TipoEvento respuesta = e.eventos().getFirst();
        assertEquals("Responde una pregunta", respuesta.descripcion());
        assertEquals("Si acertó", buscar(respuesta.campos(), "correcta").descripcion());
        assertEquals(DescubridorEsquema.DESCRIPCION_AUTOMATICA, buscar(respuesta.campos(), "tema").descripcion());
        assertEquals("pista", e.eventos().get(1).tipo());

        assertEquals(1, declarado.metricas().size(), "el esquema original no se altera");
    }

    @Test
    void combinarDosVecesNoAgregaNada() {
        var d = new DescubridorEsquema();
        d.observar(partida(Map.of("puntaje", 850), List.of(evento("respuesta", Map.of("correcta", true)))));
        var primera = d.combinar(null);
        var segunda = d.combinar(primera.esquema());

        assertEquals(3, primera.variablesNuevas());
        assertEquals(0, segunda.variablesNuevas());
        assertEquals(primera.esquema(), segunda.esquema());
    }

    @Test
    void respetaElLimiteDeMetricas() {
        Map<String, Object> muchas = new LinkedHashMap<>();
        for (int i = 0; i < DescubridorEsquema.MAX_METRICAS + 50; i++) {
            muchas.put("m" + i, i);
        }
        var d = new DescubridorEsquema();
        d.observar(partida(muchas, null));

        assertEquals(DescubridorEsquema.MAX_METRICAS, d.comoEsquema().metricas().size());
    }

    @Test
    void partidaSinMetricasNiEventosNoFalla() {
        var d = new DescubridorEsquema();
        d.observar(partida(null, null));
        var combinacion = d.combinar(null);

        assertEquals(0, combinacion.variablesNuevas());
        assertTrue(combinacion.esquema().metricas().isEmpty());
        assertTrue(combinacion.esquema().eventos().isEmpty());
    }
}
