package co.edu.uis.simon.repositorio.integracion;

import static org.junit.jupiter.api.Assertions.*;

import co.edu.uis.simon.repositorio.integracion.MapeoApi.TipoPaginacion;
import co.edu.uis.simon.repositorio.telemetria.EstadoPartida;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class DetectorMapeoTest {

    private final JsonMapper json = JsonMapper.builder().build();

    private Object leer(String texto) {
        return json.readValue(texto, Object.class);
    }

    private static final String FORMATO_PROPIO = """
            {"data": {"page": 1, "total_pages": 3, "sessions": [
              {"session_id": "FRAC-00001", "player": {"student_code": 2200001, "name": "Ana María Rojas"},
               "start_time": 1793631600, "end_time": "2026-11-02 10:12:30", "status": "done",
               "stats": {"score": 800, "stars": 3, "world": {"name": "Bosque", "difficulty": 2}},
               "log": [{"action": "answer", "at": "2026-11-02T15:01:00Z", "details": {"ok": true, "seconds": 4.5}}]},
              {"session_id": "FRAC-00002", "player": {"student_code": 2200002, "name": "Carlos Pérez"},
               "start_time": 1793635200, "end_time": "2026-11-02 11:05:00", "status": "quit",
               "stats": {"score": 100, "stars": 0, "world": {"name": "Desierto", "difficulty": 1}},
               "log": [{"action": "enter_world", "at": "2026-11-02T16:00:00Z", "details": {"world": "Desierto"}}]}
            ]}}
            """;

    @Test
    void reconoceUnFormatoPropioEnIngles() {
        Object respuesta = leer(FORMATO_PROPIO);
        List<String> sondeos = new ArrayList<>();
        var r = DetectorMapeo.detectar(respuesta, "https://juego.example/api/v2/sessions", url -> {
            sondeos.add(url);
            // Solo «since» filtra: con una fecha futura la lista queda vacía
            return url.contains("since=") ? leer("{\"data\": {\"sessions\": []}}") : respuesta;
        });
        MapeoApi m = r.mapeo();
        assertEquals("data.sessions", m.rutaLista());
        assertEquals("session_id", m.id());
        assertEquals("player.student_code", m.codigoEstudiantil());
        assertEquals("player.name", m.nombreEstudiante());
        assertEquals("start_time", m.iniciadaEl());
        assertEquals("end_time", m.finalizadaEl());
        assertEquals("status", m.estado());
        assertEquals(List.of("quit"), m.valoresAbandonada());
        assertEquals("stats", m.metricas());
        assertEquals("log", m.eventos());
        assertEquals("action", m.eventoTipo());
        assertEquals("at", m.eventoOcurridoEl());
        assertEquals("details", m.eventoDatos());
        assertEquals(TipoPaginacion.PAGINA, m.paginacion());
        assertEquals("page", m.parametroPagina());
        assertEquals("since", m.parametroDesde());
        assertTrue(r.faltantes().isEmpty(), r.faltantes().toString());
        assertEquals(List.of("done", "quit"), r.valoresEstado());
        assertEquals(2, r.partidasAnalizadas());
        assertEquals(1, sondeos.size(), "deja de sondear en cuanto encuentra el parámetro");

        // El mapeo propuesto sirve tal cual para leer las partidas
        var res = new MapeadorPartidas(m, 1).mapear(respuesta);
        assertTrue(res.errores().isEmpty(), res.errores().toString());
        assertEquals(2, res.partidas().size());
        assertEquals("2200001", res.partidas().getFirst().codigoEstudiantil());
        assertEquals(EstadoPartida.ABANDONADA, res.partidas().get(1).estado());
    }

    @Test
    void reconoceElContratoMinimo() {
        var r = DetectorMapeo.detectar(leer("""
                {"partidas": [{"partidaId": "7f1c2a9e-3b4d-4c5e-8f60-718293a4b5c6", "codigoEstudiantil": "2200001",
                  "nombreEstudiante": "Ana", "iniciadaEl": "2026-11-02T10:00:00-05:00",
                  "finalizadaEl": "2026-11-02T10:12:30-05:00", "duracionSegundos": 750, "estado": "ABANDONADA",
                  "metricasResumen": {"puntaje": 850},
                  "eventos": [{"tipoEvento": "respuesta", "ocurridoEl": "2026-11-02T10:01:00-05:00", "datosEvento": {"ok": true}}]
                }], "siguiente": null}
                """), "https://juego.example/api/partidas?desde=2026-01-01T00:00:00Z", null);
        MapeoApi m = r.mapeo();
        MapeoApi d = MapeoApi.porDefecto();
        assertEquals(d.rutaLista(), m.rutaLista());
        assertEquals(d.id(), m.id());
        assertEquals(d.codigoEstudiantil(), m.codigoEstudiantil());
        assertEquals(d.nombreEstudiante(), m.nombreEstudiante());
        assertEquals(d.iniciadaEl(), m.iniciadaEl());
        assertEquals(d.finalizadaEl(), m.finalizadaEl());
        assertEquals(d.duracionSegundos(), m.duracionSegundos());
        assertEquals(d.estado(), m.estado());
        assertEquals(d.metricas(), m.metricas());
        assertEquals(d.eventos(), m.eventos());
        assertEquals(d.eventoTipo(), m.eventoTipo());
        assertEquals(d.eventoOcurridoEl(), m.eventoOcurridoEl());
        assertEquals(d.eventoDatos(), m.eventoDatos());
        assertEquals(TipoPaginacion.SIGUIENTE_URL, m.paginacion());
        assertEquals("siguiente", m.rutaSiguiente());
        assertEquals("desde", m.parametroDesde(), "se toma de la URL configurada");
    }

    @Test
    void conNombresIrreconociblesListaLosCamposParaElegir() {
        var r = DetectorMapeo.detectar(leer("""
                [{"f1": "A-77", "f2": "x9", "f3": 12, "extra": {"v": 1}},
                 {"f1": "A-78", "f2": "x8", "f3": 15, "extra": {"v": 2}}]
                """), "https://juego.example/datos", url -> null);
        assertNull(r.mapeo().rutaLista(), "la respuesta ya es la lista");
        assertNull(r.mapeo().codigoEstudiantil());
        assertEquals(List.of("codigoEstudiantil", "iniciadaEl"), r.faltantes());
        assertEquals(MapeoApi.TODOS, r.mapeo().metricas());
        assertEquals("", r.mapeo().parametroDesde(), "sin parámetro de fecha: se lee todo y se descartan las repetidas");
        assertEquals(TipoPaginacion.NINGUNA, r.mapeo().paginacion());
        Map<String, String> tipos = new java.util.HashMap<>();
        r.camposPartida().forEach(c -> tipos.put(c.ruta(), c.tipo()));
        assertEquals(Map.of("f1", "TEXTO", "f2", "TEXTO", "f3", "NUMERO", "extra", "OBJETO", "extra.v", "NUMERO"), tipos);
        assertEquals("A-77", r.camposPartida().getFirst().ejemplo());
    }

    @Test
    void sinListaDePartidasNoProponeNada() {
        var r = DetectorMapeo.detectar(leer("{\"mensaje\": \"hola\", \"version\": 2}"), "https://juego.example/", null);
        assertEquals(-1, r.partidasAnalizadas());
        assertEquals(List.of("rutaLista"), r.faltantes());
        assertEquals(2, r.camposRespuesta().size());
    }

    @Test
    void unBooleanoDeTerminadaSirveComoEstado() {
        var r = DetectorMapeo.detectar(leer("""
                {"results": [{"id": 5, "userId": "2200001", "createdAt": "2026-11-02T10:00:00Z", "completed": false,
                              "durationMs": 90000, "elapsedSeconds": 90}], "next": "https://juego.example/r?cursor=abc"}
                """), "https://juego.example/r", url -> null);
        MapeoApi m = r.mapeo();
        assertEquals("results", m.rutaLista());
        assertEquals("id", m.id());
        assertEquals("userId", m.codigoEstudiantil());
        assertEquals("createdAt", m.iniciadaEl());
        assertEquals("completed", m.estado());
        assertEquals(List.of("false"), m.valoresAbandonada());
        assertEquals("elapsedSeconds", m.duracionSegundos(), "no toma la duración en milisegundos");
        assertEquals(TipoPaginacion.SIGUIENTE_URL, m.paginacion());
        assertEquals("next", m.rutaSiguiente());
        var res = new MapeadorPartidas(m, 1).mapear(leer("""
                {"results": [{"id": 5, "userId": "2200001", "createdAt": "2026-11-02T10:00:00Z", "completed": false}]}
                """));
        assertEquals(EstadoPartida.ABANDONADA, res.partidas().getFirst().estado());
    }

    @Test
    void separaLasPalabrasDeLosNombres() {
        assertEquals(List.of("student", "code"), DetectorMapeo.tokens("studentCode"));
        assertEquals(List.of("codigo", "estudiantil"), DetectorMapeo.tokens("Código_Estudiantil"));
        assertEquals(List.of("start", "time"), DetectorMapeo.tokens("start-time"));
    }
}
