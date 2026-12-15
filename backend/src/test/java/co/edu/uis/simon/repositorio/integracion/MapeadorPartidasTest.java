package co.edu.uis.simon.repositorio.integracion;

import static org.junit.jupiter.api.Assertions.*;

import co.edu.uis.simon.repositorio.telemetria.DescubridorEsquema;
import co.edu.uis.simon.repositorio.telemetria.EstadoPartida;
import co.edu.uis.simon.repositorio.telemetria.PartidaEntrante;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.TipoDato;
import co.edu.uis.simon.repositorio.videojuegos.EsquemaVariables.Variable;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class MapeadorPartidasTest {

    private final JsonMapper json = JsonMapper.builder().build();

    private Object leer(String texto) {
        return json.readValue(texto, Object.class);
    }

    @Test
    void contratoMinimoSinMapeo() {
        Object r = leer("""
                {"partidas": [{
                  "partidaId": "7f1c2a9e-3b4d-4c5e-8f60-718293a4b5c6",
                  "codigoEstudiantil": "2200001",
                  "iniciadaEl": "2026-11-02T10:00:00-05:00",
                  "finalizadaEl": "2026-11-02T10:12:30-05:00",
                  "estado": "COMPLETADA",
                  "metricasResumen": {"puntaje": 850, "aprobado": true},
                  "eventos": [{"tipoEvento": "respuesta", "ocurridoEl": "2026-11-02T10:01:00-05:00",
                               "datosEvento": {"correcta": true, "tema": "fracciones"}}]
                }], "siguiente": null}
                """);
        var res = new MapeadorPartidas(null, 1).mapear(r);
        assertTrue(res.errores().isEmpty(), res.errores().toString());
        PartidaEntrante p = res.partidas().getFirst();
        assertEquals("7f1c2a9e-3b4d-4c5e-8f60-718293a4b5c6", p.partidaId().toString());
        assertEquals("2200001", p.codigoEstudiantil());
        assertEquals(EstadoPartida.COMPLETADA, p.estado());
        assertEquals(850, p.metricas().get("puntaje"));
        assertEquals("respuesta", p.eventos().getFirst().tipoEvento());
        assertEquals(true, p.eventos().getFirst().datos().get("correcta"));
        assertNull(res.siguiente());
    }

    @Test
    void formatoPropioConMapeoYAplanado() {
        Object r = leer("""
                {"data": {"sessions": [{
                  "session_id": "abc-42",
                  "player": {"student_code": 2200007, "name": "Pepa"},
                  "start_time": 1793631600,
                  "end_time": "2026-11-02 10:12:30",
                  "status": "quit",
                  "stats": {"score": 80, "fracciones correctas": 7, "mundo": {"nombre": "Bosque", "nivel": 3},
                            "medallas": ["oro", "plata"]},
                  "log": [{"action": "answer", "at": "2026-11-02T15:01:00Z", "details": {"ok": false, "seconds": 5.2}}]
                }]}}
                """);
        MapeoApi m = new MapeoApi("data.sessions", "session_id", "player.student_code", "player.name", "start_time",
                "end_time", null, "status", List.of("quit"), "stats", "log", "action", "at", "details", "since",
                MapeoApi.TipoPaginacion.PAGINA, "page", null);
        var res = new MapeadorPartidas(m, 5).mapear(r);
        assertTrue(res.errores().isEmpty(), res.errores().toString());
        PartidaEntrante p = res.partidas().getFirst();
        assertEquals("2200007", p.codigoEstudiantil());
        assertEquals("Pepa", p.nombreEstudiante());
        assertEquals("abc-42", p.idOrigen());
        assertEquals(EstadoPartida.ABANDONADA, p.estado());
        assertEquals(OffsetDateTime.parse("2026-11-02T10:00:00-05:00").toInstant(), p.iniciadaEl().toInstant());
        // "2026-11-02 10:12:30" sin zona se interpreta en hora de Colombia
        assertEquals(OffsetDateTime.parse("2026-11-02T10:12:30-05:00").toInstant(), p.finalizadaEl().toInstant());
        Map<String, Object> met = p.metricas();
        assertEquals(80, met.get("score"));
        assertEquals(7, met.get("fracciones_correctas"));
        assertEquals("Bosque", met.get("mundo_nombre"));
        assertEquals(3, met.get("mundo_nivel"));
        assertEquals(2, met.get("medallas_cantidad"));
        // Identificador no UUID: se deriva uno determinístico (misma partida → mismo UUID)
        assertEquals(p.partidaId(), new MapeadorPartidas(m, 5).mapear(r).partidas().getFirst().partidaId());
        assertNotEquals(p.partidaId(), new MapeadorPartidas(m, 6).mapear(r).partidas().getFirst().partidaId());
    }

    @Test
    void capturaTodoConAsterisco() {
        Object r = leer("""
                [{"usuario": "2200001", "inicio": "2026-11-02T10:00:00Z", "puntos": 10, "nivel": "facil", "extra": null}]
                """);
        MapeoApi m = new MapeoApi(null, null, "usuario", null, "inicio", null, null, null, null, "*",
                null, null, null, null, "", MapeoApi.TipoPaginacion.NINGUNA, null, null);
        var res = new MapeadorPartidas(m, 1).mapear(r);
        PartidaEntrante p = res.partidas().getFirst();
        assertEquals(Map.of("puntos", 10, "nivel", "facil"), p.metricas());
        assertTrue(p.idOrigen().startsWith("auto:2200001:"));
    }

    @Test
    void erroresPorPartidaNoDetienenElLote() {
        Object r = leer("""
                {"partidas": [
                  {"codigoEstudiantil": "1", "iniciadaEl": "ayer"},
                  {"iniciadaEl": "2026-11-02T10:00:00Z"},
                  {"codigoEstudiantil": "3", "iniciadaEl": "2026-11-02T10:00:00Z"}
                ]}
                """);
        var res = new MapeadorPartidas(null, 1).mapear(r);
        assertEquals(1, res.partidas().size());
        assertEquals(2, res.errores().size());
        assertEquals(3, res.elementos());
    }

    @Test
    void sinListaEnLaRutaIndicada() {
        var res = new MapeadorPartidas(null, 1).mapear(leer("{\"items\": []}"));
        assertEquals(0, res.partidas().size());
        assertTrue(res.errores().getFirst().contains("partidas"));
    }

    @Test
    void clavesNormalizadas() {
        assertEquals("Tiempo_de_reaccion", MapeadorPartidas.clave("Tiempo de reacción"));
        assertEquals("v_2do_intento", MapeadorPartidas.clave("2do intento"));
        assertNull(MapeadorPartidas.clave("¿?"));
    }

    @Test
    void descubridorAgregaSoloLoNuevo() {
        EsquemaVariables actual = new EsquemaVariables(
                List.of(new Variable("puntaje", TipoDato.NUMERO, "Declarada")), List.of());
        DescubridorEsquema d = new DescubridorEsquema();
        d.observar(new PartidaEntrante(null, null, "1", null, OffsetDateTime.now(), null, null, null,
                Map.of("puntaje", 5, "aprobado", true, "mundo", "Bosque"),
                List.of(new PartidaEntrante.Evento("answer", null, Map.of("ok", true, "seconds", 2.5)))));
        var c = d.combinar(actual);
        assertEquals(5, c.variablesNuevas()); // aprobado, mundo, evento answer, ok, seconds
        assertEquals("Declarada", c.esquema().metricas().getFirst().descripcion());
        var answer = c.esquema().eventos().getFirst();
        assertEquals("answer", answer.tipo());
        assertEquals(2, answer.campos().size());
        assertEquals(0, d.combinar(c.esquema()).variablesNuevas());
    }
}
