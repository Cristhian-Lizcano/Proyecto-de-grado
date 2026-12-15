package co.edu.uis.simon.repositorio.informes;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.edu.uis.simon.repositorio.comun.ReglaNegocioException;
import co.edu.uis.simon.repositorio.informes.ConfiguracionInforme.*;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Pruebas unitarias de validación del modelo configurable de informes (no requieren base de datos). */
class GeneradorInformeTest {

    private final GeneradorInforme generador = new GeneradorInforme(null);

    private ConfiguracionInforme config(Fuente fuente, String tipoEvento, Indicador indicador, Agrupacion agrupacion,
                                        Filtros filtros) {
        return new ConfiguracionInforme(fuente, tipoEvento, List.of(indicador), agrupacion, filtros, Visualizacion.TABLA);
    }

    @Test
    void aceptaUnModeloValidoSobrePartidas() {
        var c = config(Fuente.PARTIDAS, null, new Indicador("metricas.puntaje", Agregacion.PROMEDIO, null),
                new Agrupacion(TipoAgrupacion.ESTUDIANTE, null), null);
        assertThatCode(() -> generador.validar(c)).doesNotThrowAnyException();
    }

    @Test
    void aceptaUnModeloValidoSobreEventosConCondiciones() {
        var filtros = new Filtros(null, null, null, null, 30,
                List.of(new Condicion("datos.nivel", Operador.MAYOR_IGUAL, "2")));
        var c = config(Fuente.EVENTOS, "respuesta", new Indicador("datos.correcta", Agregacion.PORCENTAJE_VERDADERO, "% aciertos"),
                new Agrupacion(TipoAgrupacion.CAMPO, "datos.tema"), filtros);
        assertThatCode(() -> generador.validar(c)).doesNotThrowAnyException();
    }

    @Test
    void rechazaClavesQuePodrianInyectarSql() {
        var c = config(Fuente.PARTIDAS, null, new Indicador("metricas.x'); DROP TABLE usuario; --", Agregacion.SUMA, null),
                new Agrupacion(TipoAgrupacion.NINGUNA, null), null);
        assertThatThrownBy(() -> generador.validar(c)).isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("Clave de campo inválida");
    }

    @Test
    void exigeTipoDeEventoConFuenteEventos() {
        var c = config(Fuente.EVENTOS, null, new Indicador(null, Agregacion.CONTEO, null),
                new Agrupacion(TipoAgrupacion.NINGUNA, null), null);
        assertThatThrownBy(() -> generador.validar(c)).isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("tipo de evento");
    }

    @Test
    void noPermiteCamposDeEventoConFuentePartidas() {
        var c = config(Fuente.PARTIDAS, null, new Indicador("datos.nivel", Agregacion.PROMEDIO, null),
                new Agrupacion(TipoAgrupacion.NINGUNA, null), null);
        assertThatThrownBy(() -> generador.validar(c)).isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("solo están disponibles con fuente EVENTOS");
    }

    @Test
    void exigeCampoParaAgregacionesNumericas() {
        var c = config(Fuente.PARTIDAS, null, new Indicador(null, Agregacion.PROMEDIO, null),
                new Agrupacion(TipoAgrupacion.NINGUNA, null), null);
        assertThatThrownBy(() -> generador.validar(c)).isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("requiere indicar un campo");
    }

    @Test
    void exigeValorNumericoEnComparaciones() {
        var filtros = new Filtros(null, null, null, null, null,
                List.of(new Condicion("metricas.puntaje", Operador.MAYOR, "alto")));
        var c = config(Fuente.PARTIDAS, null, new Indicador(null, Agregacion.CONTEO, null),
                new Agrupacion(TipoAgrupacion.NINGUNA, null), filtros);
        assertThatThrownBy(() -> generador.validar(c)).isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("valor numérico");
    }
}
