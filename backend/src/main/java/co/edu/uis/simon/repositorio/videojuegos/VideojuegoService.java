package co.edu.uis.simon.repositorio.videojuegos;

import co.edu.uis.simon.repositorio.administracion.UsuarioRepository;
import co.edu.uis.simon.repositorio.auditoria.AuditoriaService;
import co.edu.uis.simon.repositorio.comun.RecursoNoEncontradoException;
import co.edu.uis.simon.repositorio.comun.ReglaNegocioException;
import co.edu.uis.simon.repositorio.comun.UsuarioActual;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoDtos.*;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VideojuegoService {

    private final VideojuegoRepository repositorio;
    private final UsuarioRepository usuarios;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public List<VideojuegoRespuesta> listar() {
        UsuarioActual actual = UsuarioActual.obtener();
        List<Videojuego> lista = actual.esAdmin()
                ? repositorio.findAllByOrderByNombreAsc()
                : repositorio.findAsignadosATutor(actual.id());
        return lista.stream().map(VideojuegoRespuesta::de).toList();
    }

    @Transactional(readOnly = true)
    public VideojuegoRespuesta consultar(Integer id) {
        return VideojuegoRespuesta.de(obtenerConAcceso(id));
    }

    /** Obtiene el videojuego verificando que el usuario actual tenga acceso a él. */
    @Transactional(readOnly = true)
    public Videojuego obtenerConAcceso(Integer id) {
        Videojuego v = repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el videojuego " + id));
        UsuarioActual actual = UsuarioActual.obtener();
        if (!actual.esAdmin() && !repositorio.tutorTieneAcceso(actual.id(), id)) {
            throw new ReglaNegocioException(HttpStatus.FORBIDDEN, "El videojuego no está asignado a sus grupos");
        }
        return v;
    }

    @Transactional
    public VideojuegoConApiKey crear(GuardarVideojuego datos) {
        validarEsquema(datos.esquemaVariables());
        Videojuego v = new Videojuego();
        copiar(datos, v);
        v.setCreador(usuarios.getReferenceById(UsuarioActual.obtener().id()));
        String apiKey = ApiKeys.generar();
        v.setApiKeyHash(ApiKeys.hash(apiKey));
        repositorio.save(v);
        auditoria.registrar("CREAR_VIDEOJUEGO", "Videojuego", Map.of("videojuegoId", v.getId(), "nombre", v.getNombre()));
        return new VideojuegoConApiKey(VideojuegoRespuesta.de(v), apiKey);
    }

    @Transactional
    public VideojuegoRespuesta actualizar(Integer id, GuardarVideojuego datos) {
        validarEsquema(datos.esquemaVariables());
        Videojuego v = repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el videojuego " + id));
        if (datos.version() != null && datos.version() != v.getVersion()) {
            // Lo habitual: mientras se editaba, llegaron partidas que agregaron variables al esquema.
            throw new ReglaNegocioException(HttpStatus.CONFLICT, "El videojuego cambió mientras lo editaba (por "
                    + "ejemplo, llegaron partidas con variables nuevas). Vuelva a abrirlo y repita los cambios");
        }
        copiar(datos, v);
        repositorio.flush(); // la respuesta lleva la versión ya incrementada
        auditoria.registrar("ACTUALIZAR_VIDEOJUEGO", "Videojuego", Map.of("videojuegoId", id, "nombre", v.getNombre()));
        return VideojuegoRespuesta.de(v);
    }

    @Transactional
    public VideojuegoConApiKey regenerarApiKey(Integer id) {
        Videojuego v = repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el videojuego " + id));
        String apiKey = ApiKeys.generar();
        v.setApiKeyHash(ApiKeys.hash(apiKey));
        repositorio.flush();
        auditoria.registrar("REGENERAR_API_KEY", "Videojuego", Map.of("videojuegoId", id));
        return new VideojuegoConApiKey(VideojuegoRespuesta.de(v), apiKey);
    }

    @Transactional
    public void eliminar(Integer id) {
        Videojuego v = repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el videojuego " + id));
        repositorio.delete(v);
        repositorio.flush();
        auditoria.registrar("ELIMINAR_VIDEOJUEGO", "Videojuego", Map.of("videojuegoId", id, "nombre", v.getNombre()));
    }

    private void copiar(GuardarVideojuego datos, Videojuego v) {
        v.setNombre(datos.nombre().trim());
        v.setDescripcion(datos.descripcion());
        v.setAreaConocimiento(datos.areaConocimiento());
        v.setEsquemaVariables(datos.esquemaVariables() == null ? EsquemaVariables.vacio() : datos.esquemaVariables());
    }

    private void validarEsquema(EsquemaVariables esquema) {
        if (esquema == null) {
            return;
        }
        Set<String> claves = new HashSet<>();
        esquema.metricas().forEach(m -> {
            if (!claves.add(m.clave())) {
                throw new ReglaNegocioException("Métrica duplicada en el esquema: " + m.clave());
            }
        });
        Set<String> tipos = new HashSet<>();
        esquema.eventos().forEach(e -> {
            if (!tipos.add(e.tipo())) {
                throw new ReglaNegocioException("Tipo de evento duplicado en el esquema: " + e.tipo());
            }
            Set<String> campos = new HashSet<>();
            e.campos().forEach(c -> {
                if (!campos.add(c.clave())) {
                    throw new ReglaNegocioException("Campo duplicado en el evento " + e.tipo() + ": " + c.clave());
                }
            });
        });
    }
}
