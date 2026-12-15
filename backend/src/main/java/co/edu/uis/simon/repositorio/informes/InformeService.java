package co.edu.uis.simon.repositorio.informes;

import co.edu.uis.simon.repositorio.administracion.UsuarioRepository;
import co.edu.uis.simon.repositorio.auditoria.AuditoriaService;
import co.edu.uis.simon.repositorio.comun.RecursoNoEncontradoException;
import co.edu.uis.simon.repositorio.comun.ReglaNegocioException;
import co.edu.uis.simon.repositorio.comun.UsuarioActual;
import co.edu.uis.simon.repositorio.informes.ConfiguracionInforme.Filtros;
import co.edu.uis.simon.repositorio.informes.InformeDtos.*;
import co.edu.uis.simon.repositorio.videojuegos.Videojuego;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Configuración de modelos (plantillas) de informe y generación de informes a partir de ellos. */
@Service
@RequiredArgsConstructor
public class InformeService {

    private final PlantillaInformeRepository plantillas;
    private final UsuarioRepository usuarios;
    private final VideojuegoService videojuegos;
    private final GeneradorInforme generador;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public List<PlantillaRespuesta> listar() {
        UsuarioActual actual = UsuarioActual.obtener();
        List<PlantillaInforme> lista = actual.esAdmin()
                ? plantillas.findAllByOrderByActualizadoElDesc()
                : plantillas.findByTutorIdOrderByActualizadoElDesc(actual.id());
        return lista.stream().map(PlantillaRespuesta::de).toList();
    }

    @Transactional(readOnly = true)
    public PlantillaRespuesta consultar(Integer id) {
        return PlantillaRespuesta.de(obtenerConAcceso(id));
    }

    @Transactional
    public PlantillaRespuesta crear(GuardarPlantilla datos) {
        Videojuego v = videojuegos.obtenerConAcceso(datos.videojuegoId());
        generador.validar(datos.configuracion());
        PlantillaInforme p = new PlantillaInforme();
        p.setTitulo(datos.titulo().trim());
        p.setVideojuego(v);
        p.setConfiguracion(datos.configuracion());
        p.setTutor(usuarios.getReferenceById(UsuarioActual.obtener().id()));
        plantillas.save(p);
        auditoria.registrar("CREAR_PLANTILLA", "PlantillaInforme", Map.of("plantillaId", p.getId(), "titulo", p.getTitulo()));
        return PlantillaRespuesta.de(p);
    }

    @Transactional
    public PlantillaRespuesta actualizar(Integer id, GuardarPlantilla datos) {
        PlantillaInforme p = obtenerConAcceso(id);
        Videojuego v = videojuegos.obtenerConAcceso(datos.videojuegoId());
        generador.validar(datos.configuracion());
        p.setTitulo(datos.titulo().trim());
        p.setVideojuego(v);
        p.setConfiguracion(datos.configuracion());
        plantillas.flush();
        auditoria.registrar("ACTUALIZAR_PLANTILLA", "PlantillaInforme", Map.of("plantillaId", id, "titulo", p.getTitulo()));
        return PlantillaRespuesta.de(p);
    }

    @Transactional
    public void eliminar(Integer id) {
        PlantillaInforme p = obtenerConAcceso(id);
        plantillas.delete(p);
        auditoria.registrar("ELIMINAR_PLANTILLA", "PlantillaInforme", Map.of("plantillaId", id, "titulo", p.getTitulo()));
    }

    /** Genera el informe de una plantilla guardada, aplicando opcionalmente filtros elegidos al ejecutarlo. */
    @Transactional
    public ResultadoInforme generar(Integer id, FiltrosEjecucion ejecucion) {
        PlantillaInforme p = obtenerConAcceso(id);
        ConfiguracionInforme config = conFiltros(p.getConfiguracion(), ejecucion);
        ResultadoInforme r = ejecutar(p.getTitulo(), p.getVideojuego(), config);
        auditoria.registrar("GENERAR_INFORME", "PlantillaInforme",
                Map.of("plantillaId", id, "titulo", p.getTitulo(), "filas", r.filas().size()));
        return r;
    }

    @Transactional(readOnly = true)
    public ResultadoInforme vistaPrevia(VistaPrevia datos) {
        Videojuego v = videojuegos.obtenerConAcceso(datos.videojuegoId());
        return ejecutar("Vista previa", v, datos.configuracion());
    }

    private ResultadoInforme ejecutar(String titulo, Videojuego v, ConfiguracionInforme config) {
        UsuarioActual actual = UsuarioActual.obtener();
        GeneradorInforme.Resultado r = generador.ejecutar(config, v.getId(), actual.esAdmin() ? null : actual.id());
        return new ResultadoInforme(titulo, v.getNombre(), config.visualizacion(), r.columnas(), r.filas(),
                GeneradorInforme.ahora(), r.filtrosAplicados());
    }

    private ConfiguracionInforme conFiltros(ConfiguracionInforme c, FiltrosEjecucion e) {
        if (e == null) {
            return c;
        }
        Filtros f = c.filtrosOVacios();
        boolean cambiaFechas = e.desde() != null || e.hasta() != null || e.ultimosDias() != null;
        Filtros nuevos = new Filtros(
                e.grupoIds() != null && !e.grupoIds().isEmpty() ? e.grupoIds() : f.grupoIds(),
                f.estados(),
                cambiaFechas ? e.desde() : f.desde(),
                cambiaFechas ? e.hasta() : f.hasta(),
                cambiaFechas ? e.ultimosDias() : f.ultimosDias(),
                f.condiciones());
        return new ConfiguracionInforme(c.fuente(), c.tipoEvento(), c.indicadores(), c.agrupacion(), nuevos,
                c.visualizacion());
    }

    private PlantillaInforme obtenerConAcceso(Integer id) {
        PlantillaInforme p = plantillas.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la plantilla " + id));
        UsuarioActual actual = UsuarioActual.obtener();
        if (!actual.esAdmin() && !p.getTutor().getId().equals(actual.id())) {
            throw new ReglaNegocioException(HttpStatus.FORBIDDEN, "La plantilla pertenece a otro tutor");
        }
        return p;
    }
}
