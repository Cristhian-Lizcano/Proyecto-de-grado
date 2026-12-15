package co.edu.uis.simon.repositorio.grupos;

import co.edu.uis.simon.repositorio.administracion.RolUsuario;
import co.edu.uis.simon.repositorio.administracion.Usuario;
import co.edu.uis.simon.repositorio.administracion.UsuarioRepository;
import co.edu.uis.simon.repositorio.auditoria.AuditoriaService;
import co.edu.uis.simon.repositorio.comun.RecursoNoEncontradoException;
import co.edu.uis.simon.repositorio.comun.ReglaNegocioException;
import co.edu.uis.simon.repositorio.comun.UsuarioActual;
import co.edu.uis.simon.repositorio.grupos.GrupoDtos.*;
import co.edu.uis.simon.repositorio.telemetria.PartidaRepository;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Objects;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoRepository;
import java.util.ArrayList;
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
public class GrupoService {

    private final GrupoAcademicoRepository grupos;
    private final EstudianteRepository estudiantes;
    private final UsuarioRepository usuarios;
    private final VideojuegoRepository videojuegos;
    private final AuditoriaService auditoria;
    private final PartidaRepository partidas;

    @Transactional(readOnly = true)
    public List<GrupoRespuesta> listar() {
        UsuarioActual actual = UsuarioActual.obtener();
        List<GrupoAcademico> lista = actual.esAdmin()
                ? grupos.findAllByOrderByPeriodoAcademicoDescNombreAsc()
                : grupos.findByTutorIdOrderByPeriodoAcademicoDescNombreAsc(actual.id());
        return lista.stream().map(this::respuesta).toList();
    }

    /** Obtiene un grupo verificando que el usuario actual sea administrador o su tutor. */
    @Transactional(readOnly = true)
    public GrupoAcademico obtenerConAcceso(Integer id) {
        GrupoAcademico g = grupos.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el grupo " + id));
        UsuarioActual actual = UsuarioActual.obtener();
        if (!actual.esAdmin() && !g.getTutor().getId().equals(actual.id())) {
            throw new ReglaNegocioException(HttpStatus.FORBIDDEN, "El grupo no pertenece al tutor");
        }
        return g;
    }

    @Transactional
    public GrupoRespuesta crear(GuardarGrupo datos) {
        GrupoAcademico g = new GrupoAcademico();
        copiar(datos, g);
        grupos.save(g);
        auditoria.registrar("CREAR_GRUPO", "GrupoAcademico", Map.of("grupoId", g.getId(), "nombre", g.getNombre()));
        return respuesta(g);
    }

    @Transactional
    public GrupoRespuesta actualizar(Integer id, GuardarGrupo datos) {
        GrupoAcademico g = grupos.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el grupo " + id));
        copiar(datos, g);
        auditoria.registrar("ACTUALIZAR_GRUPO", "GrupoAcademico", Map.of("grupoId", id, "nombre", g.getNombre()));
        return respuesta(g);
    }

    @Transactional
    public void eliminar(Integer id) {
        GrupoAcademico g = grupos.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el grupo " + id));
        grupos.delete(g);
        grupos.flush();
        auditoria.registrar("ELIMINAR_GRUPO", "GrupoAcademico", Map.of("grupoId", id, "nombre", g.getNombre()));
    }

    @Transactional(readOnly = true)
    public List<EstudianteRespuesta> listarEstudiantes(Integer grupoId) {
        obtenerConAcceso(grupoId);
        return estudiantes.findByGrupoIdOrderByNombreCompletoAsc(grupoId).stream().map(EstudianteRespuesta::de).toList();
    }

    @Transactional
    public EstudianteRespuesta agregarEstudiante(Integer grupoId, GuardarEstudiante datos) {
        GrupoAcademico g = obtenerConAcceso(grupoId);
        String codigo = datos.codigoEstudiantil().trim();
        if (estudiantes.existsByGrupoIdAndCodigoEstudiantil(grupoId, codigo)) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT, "El estudiante " + codigo + " ya está en el grupo");
        }
        long recuperadas = estudiantes.findFirstByCodigoEstudiantilAndGrupoIsNull(codigo)
                .map(p -> partidas.count((r, q, cb) -> cb.equal(r.get("estudiante").get("id"), p.getId()))).orElse(0L);
        Estudiante e = nuevoEstudiante(g, codigo, datos.nombreCompleto());
        auditoria.registrar("AGREGAR_ESTUDIANTE", "Estudiante",
                Map.of("grupoId", grupoId, "codigoEstudiantil", codigo, "partidasRecuperadas", recuperadas));
        return EstudianteRespuesta.de(e);
    }

    @Transactional
    public ResultadoImportacion importarEstudiantes(Integer grupoId, ImportarEstudiantes datos) {
        GrupoAcademico g = obtenerConAcceso(grupoId);
        Set<String> vistos = new HashSet<>();
        List<String> omitidos = new ArrayList<>();
        int creados = 0;
        for (GuardarEstudiante d : datos.estudiantes()) {
            String codigo = d.codigoEstudiantil().trim();
            if (!vistos.add(codigo) || estudiantes.existsByGrupoIdAndCodigoEstudiantil(grupoId, codigo)) {
                omitidos.add(codigo);
                continue;
            }
            nuevoEstudiante(g, codigo, d.nombreCompleto());
            creados++;
        }
        auditoria.registrar("IMPORTAR_ESTUDIANTES", "Estudiante",
                Map.of("grupoId", grupoId, "creados", creados, "omitidos", omitidos.size()));
        return new ResultadoImportacion(creados, omitidos.size(), omitidos);
    }

    @Transactional
    public void eliminarEstudiante(Integer grupoId, Integer estudianteId) {
        obtenerConAcceso(grupoId);
        Estudiante e = estudiantes.findById(estudianteId)
                .filter(x -> x.getGrupo() != null && Objects.equals(x.getGrupo().getId(), grupoId))
                .orElseThrow(() -> new RecursoNoEncontradoException("El estudiante no pertenece al grupo"));
        estudiantes.delete(e);
        estudiantes.flush();
        auditoria.registrar("ELIMINAR_ESTUDIANTE", "Estudiante",
                Map.of("grupoId", grupoId, "codigoEstudiantil", e.getCodigoEstudiantil()));
    }

    /**
     * Inscribe un estudiante. Si ya existía "sin asignar" (sus partidas llegaron antes de inscribirlo), se adopta ese
     * registro para conservar sus partidas, que pasan a aparecer en los informes del grupo.
     */
    private Estudiante nuevoEstudiante(GrupoAcademico g, String codigo, String nombre) {
        var pendiente = estudiantes.findFirstByCodigoEstudiantilAndGrupoIsNull(codigo);
        if (pendiente.isPresent()) {
            Estudiante e = pendiente.get();
            e.setGrupo(g);
            e.setNombreCompleto(nombre.trim());
            return e;
        }
        Estudiante e = new Estudiante();
        e.setGrupo(g);
        e.setCodigoEstudiantil(codigo);
        e.setNombreCompleto(nombre.trim());
        return estudiantes.save(e);
    }

    // ------------------------------------------------------------------ Estudiantes sin asignar

    /**
     * Estudiantes cuyas partidas llegaron sin estar inscritos. El administrador los ve todos; el tutor, los que
     * jugaron videojuegos asignados a alguno de sus grupos.
     */
    @Transactional(readOnly = true)
    public List<EstudianteSinAsignar> listarSinAsignar() {
        UsuarioActual actual = UsuarioActual.obtener();
        Set<Integer> juegosDelTutor = new HashSet<>();
        if (!actual.esAdmin()) {
            grupos.findByTutorIdOrderByPeriodoAcademicoDescNombreAsc(actual.id())
                    .forEach(g -> juegosDelTutor.add(g.getVideojuego().getId()));
        }
        Map<Integer, Object[]> resumen = new java.util.HashMap<>();
        partidas.resumenSinAsignar().forEach(f -> resumen.put(((Number) f[0]).intValue(), f));
        return estudiantes.findByGrupoIsNullOrderByCodigoEstudiantilAsc().stream()
                .map(e -> {
                    Object[] f = resumen.get(e.getId());
                    List<Integer> ids = f == null || f[5] == null ? List.of()
                            : Arrays.stream(((String) f[5]).split(",")).map(Integer::valueOf).toList();
                    return new EstudianteSinAsignar(e.getId(), e.getCodigoEstudiantil(), e.getNombreCompleto(),
                            f == null ? 0 : ((Number) f[1]).longValue(), fecha(f, 2), fecha(f, 3),
                            f == null ? null : (String) f[4], ids);
                })
                .filter(e -> actual.esAdmin() || e.videojuegoIds().stream().anyMatch(juegosDelTutor::contains))
                .sorted(Comparator.comparing(EstudianteSinAsignar::ultimaPartida,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private static OffsetDateTime fecha(Object[] f, int i) {
        if (f == null || f[i] == null) return null;
        if (f[i] instanceof OffsetDateTime o) return o;
        if (f[i] instanceof java.time.Instant ins) return ins.atOffset(java.time.ZoneOffset.UTC);
        if (f[i] instanceof java.sql.Timestamp t) return t.toInstant().atOffset(java.time.ZoneOffset.UTC);
        return null;
    }

    /**
     * Asigna un estudiante "sin asignar" a un grupo. Si el grupo ya tiene un estudiante con ese código, se unen:
     * las partidas pasan al estudiante inscrito y se elimina el registro pendiente.
     */
    @Transactional
    public EstudianteRespuesta asignar(Integer estudianteId, AsignarEstudiante datos) {
        Estudiante e = estudiantes.findById(estudianteId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el estudiante " + estudianteId));
        if (e.getGrupo() != null) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT, "El estudiante ya pertenece a un grupo");
        }
        GrupoAcademico g = obtenerConAcceso(datos.grupoId());
        long cantidad = partidas.count((r, q, cb) -> cb.equal(r.get("estudiante").get("id"), e.getId()));
        var inscrito = estudiantes.findByGrupoIdOrderByNombreCompletoAsc(g.getId()).stream()
                .filter(x -> x.getCodigoEstudiantil().equals(e.getCodigoEstudiantil())).findFirst();
        Estudiante resultado;
        if (inscrito.isPresent()) {
            partidas.trasladar(e.getId(), inscrito.get().getId());
            estudiantes.deleteById(e.getId());
            resultado = inscrito.get();
        } else {
            e.setGrupo(g);
            if (datos.nombreCompleto() != null && !datos.nombreCompleto().isBlank()) {
                e.setNombreCompleto(datos.nombreCompleto().trim());
            }
            resultado = e;
        }
        auditoria.registrar("ASIGNAR_ESTUDIANTE", "Estudiante", Map.of("codigoEstudiantil", e.getCodigoEstudiantil(),
                "grupoId", g.getId(), "partidas", cantidad, "unido", inscrito.isPresent()));
        return EstudianteRespuesta.de(resultado);
    }

    private void copiar(GuardarGrupo datos, GrupoAcademico g) {
        Usuario tutor = usuarios.findById(datos.tutorId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el tutor " + datos.tutorId()));
        if (tutor.getRol() != RolUsuario.TUTOR) {
            throw new ReglaNegocioException("El usuario asignado como tutor debe tener rol TUTOR");
        }
        g.setNombre(datos.nombre().trim());
        g.setPeriodoAcademico(datos.periodoAcademico().trim());
        g.setTutor(tutor);
        g.setVideojuego(videojuegos.findById(datos.videojuegoId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el videojuego " + datos.videojuegoId())));
    }

    private GrupoRespuesta respuesta(GrupoAcademico g) {
        return new GrupoRespuesta(g.getId(), g.getNombre(), g.getPeriodoAcademico(), g.getTutor().getId(),
                g.getTutor().getNombreCompleto(), g.getVideojuego().getId(), g.getVideojuego().getNombre(),
                g.getId() == null ? 0 : estudiantes.countByGrupoId(g.getId()));
    }
}
