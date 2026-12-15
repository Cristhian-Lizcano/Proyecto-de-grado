package co.edu.uis.simon.repositorio.telemetria;

import co.edu.uis.simon.repositorio.comun.RecursoNoEncontradoException;
import co.edu.uis.simon.repositorio.comun.ReglaNegocioException;
import co.edu.uis.simon.repositorio.comun.UsuarioActual;
import co.edu.uis.simon.repositorio.grupos.GrupoAcademicoRepository;
import co.edu.uis.simon.repositorio.telemetria.TelemetriaDtos.*;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta de resultados (partidas y eventos) desde la aplicación web. */
@Service
@RequiredArgsConstructor
public class PartidaConsultaService {

    private final PartidaRepository partidas;
    private final GrupoAcademicoRepository grupos;

    /** Videojuegos asignados a los grupos del tutor: delimitan qué partidas «sin asignar» puede ver. */
    private Set<Integer> videojuegosDelTutor(Integer tutorId) {
        return grupos.findByTutorIdOrderByPeriodoAcademicoDescNombreAsc(tutorId).stream()
                .map(g -> g.getVideojuego().getId()).collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public Page<PartidaResumen> buscar(Integer videojuegoId, Integer grupoId, String codigo, EstadoPartida estado,
                                       Boolean sinAsignar, OffsetDateTime desde, OffsetDateTime hasta,
                                       int pagina, int tamano) {
        UsuarioActual actual = UsuarioActual.obtener();
        Set<Integer> juegosDelTutor = actual.esAdmin() ? Set.of() : videojuegosDelTutor(actual.id());
        Specification<Partida> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            var estudiante = root.join("estudiante");
            var grupo = estudiante.join("grupo", JoinType.LEFT);
            if (!actual.esAdmin()) {
                // El tutor ve las partidas de sus grupos y las de estudiantes «sin asignar» de sus videojuegos,
                // que son las mismas que puede asignar desde «Grupos y estudiantes».
                // De sus grupos solo cuentan las partidas del videojuego del grupo: un estudiante inscrito pudo
                // jugar también videojuegos de otros tutores.
                Predicate deSusGrupos = cb.and(cb.equal(grupo.get("tutor").get("id"), actual.id()),
                        cb.equal(grupo.get("videojuego").get("id"), root.get("videojuego").get("id")));
                Predicate pendientes = juegosDelTutor.isEmpty() ? cb.disjunction()
                        : cb.and(cb.isNull(estudiante.get("grupo")), root.get("videojuego").get("id").in(juegosDelTutor));
                p.add(cb.or(deSusGrupos, pendientes));
            }
            if (videojuegoId != null) p.add(cb.equal(root.get("videojuego").get("id"), videojuegoId));
            if (grupoId != null) p.add(cb.equal(grupo.get("id"), grupoId));
            if (codigo != null && !codigo.isBlank()) p.add(cb.equal(estudiante.get("codigoEstudiantil"), codigo.trim()));
            if (estado != null) p.add(cb.equal(root.get("estado"), estado));
            if (Boolean.TRUE.equals(sinAsignar)) p.add(cb.isNull(estudiante.get("grupo")));
            if (desde != null) p.add(cb.greaterThanOrEqualTo(root.get("iniciadaEl"), desde));
            if (hasta != null) p.add(cb.lessThanOrEqualTo(root.get("iniciadaEl"), hasta));
            return cb.and(p.toArray(Predicate[]::new));
        };
        PageRequest pr = PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 200),
                Sort.by(Sort.Direction.DESC, "iniciadaEl"));
        return partidas.findAll(spec, pr).map(this::resumen);
    }

    @Transactional(readOnly = true)
    public PartidaDetalle detalle(UUID id) {
        Partida p = partidas.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe la partida " + id));
        UsuarioActual actual = UsuarioActual.obtener();
        var grupoPartida = p.getEstudiante().getGrupo();
        boolean permitida = actual.esAdmin()
                || (grupoPartida != null && grupoPartida.getTutor().getId().equals(actual.id())
                        && grupoPartida.getVideojuego().getId().equals(p.getVideojuego().getId()))
                || (grupoPartida == null && videojuegosDelTutor(actual.id()).contains(p.getVideojuego().getId()));
        if (!permitida) {
            throw new ReglaNegocioException(HttpStatus.FORBIDDEN, "La partida no pertenece a sus grupos");
        }
        List<EventoRespuesta> eventos = p.getEventos().stream()
                .map(e -> new EventoRespuesta(e.getId(), e.getTipoEvento(), e.getOcurridoEl(), e.getDatosEvento()))
                .toList();
        return new PartidaDetalle(resumen(p), eventos);
    }

    private PartidaResumen resumen(Partida p) {
        var e = p.getEstudiante();
        var g = e.getGrupo();
        return new PartidaResumen(p.getId(), e.getId(), e.getCodigoEstudiantil(), e.getNombreCompleto(),
                g == null ? null : g.getId(), g == null ? null : g.getNombre(),
                p.getVideojuego().getId(), p.getVideojuego().getNombre(),
                p.getIniciadaEl(), p.getFinalizadaEl(), p.getDuracionSegundos(), p.getEstado(),
                p.getMetricasResumen(), partidas.contarEventos(p.getId()), p.getOrigen(), p.getIdOrigen());
    }
}
