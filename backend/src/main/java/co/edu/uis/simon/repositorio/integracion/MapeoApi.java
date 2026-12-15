package co.edu.uis.simon.repositorio.integracion;

import java.util.List;

/**
 * Cómo leer la respuesta JSON de la API de un videojuego. Cada valor es una ruta con puntos
 * (p. ej. {@code jugador.codigo} o {@code data.sesiones}). Los campos vacíos usan el <b>contrato mínimo
 * recomendado</b>, que coincide con el formato de la API de recepción del prototipo.
 *
 * <p>En {@code metricas} y {@code eventoDatos} el valor {@code *} toma todos los demás campos simples del objeto
 * (los objetos anidados se aplanan con «_»). Así se registran los datos sin importar cuáles envíe cada juego.
 */
public record MapeoApi(
        String rutaLista,
        String id,
        String codigoEstudiantil,
        String nombreEstudiante,
        String iniciadaEl,
        String finalizadaEl,
        String duracionSegundos,
        String estado,
        List<String> valoresAbandonada,
        String metricas,
        String eventos,
        String eventoTipo,
        String eventoOcurridoEl,
        String eventoDatos,
        String parametroDesde,
        TipoPaginacion paginacion,
        String parametroPagina,
        String rutaSiguiente) {

    public enum TipoPaginacion {
        /** Una sola petición. */
        NINGUNA,
        /** Parámetro de número de página (1, 2, 3…) hasta recibir una lista vacía. */
        PAGINA,
        /** La respuesta incluye la URL de la página siguiente (nula al final). */
        SIGUIENTE_URL
    }

    public static final String TODOS = "*";

    /** Contrato mínimo recomendado. */
    public static MapeoApi porDefecto() {
        return new MapeoApi("partidas", "partidaId", "codigoEstudiantil", "nombreEstudiante", "iniciadaEl",
                "finalizadaEl", "duracionSegundos", "estado", List.of("ABANDONADA"), "metricasResumen", "eventos",
                "tipoEvento", "ocurridoEl", "datosEvento", "desde", TipoPaginacion.SIGUIENTE_URL, "pagina",
                "siguiente");
    }

    /** Completa los campos vacíos con el contrato mínimo. */
    public MapeoApi conDefectos() {
        MapeoApi d = porDefecto();
        return new MapeoApi(
                o(rutaLista, d.rutaLista), o(id, d.id), o(codigoEstudiantil, d.codigoEstudiantil),
                o(nombreEstudiante, d.nombreEstudiante), o(iniciadaEl, d.iniciadaEl), o(finalizadaEl, d.finalizadaEl),
                o(duracionSegundos, d.duracionSegundos), o(estado, d.estado),
                valoresAbandonada == null || valoresAbandonada.isEmpty() ? d.valoresAbandonada : valoresAbandonada,
                o(metricas, d.metricas), o(eventos, d.eventos), o(eventoTipo, d.eventoTipo),
                o(eventoOcurridoEl, d.eventoOcurridoEl), o(eventoDatos, d.eventoDatos),
                parametroDesde == null ? d.parametroDesde : parametroDesde.trim(),
                paginacion == null ? d.paginacion : paginacion,
                o(parametroPagina, d.parametroPagina), o(rutaSiguiente, d.rutaSiguiente));
    }

    private static String o(String valor, String defecto) {
        return valor == null || valor.isBlank() ? defecto : valor.trim();
    }
}
