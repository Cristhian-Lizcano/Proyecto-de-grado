package co.edu.uis.simon.repositorio.auditoria;

import co.edu.uis.simon.repositorio.administracion.UsuarioRepository;
import co.edu.uis.simon.repositorio.comun.UsuarioActual;
import jakarta.persistence.criteria.Predicate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Registro y consulta de la auditoría de uso del sistema. */
@Service
@RequiredArgsConstructor
public class AuditoriaService {

    private final RegistroAuditoriaRepository repositorio;
    private final UsuarioRepository usuarios;

    /**
     * Registra una acción realizada por el usuario autenticado, dentro de la transacción de la operación: el
     * registro existe si y solo si la operación se confirma (no quedan acciones auditadas que en realidad se
     * revirtieron).
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public void registrar(String accion, String entidad, Map<String, ?> detalles) {
        UsuarioActual actual = UsuarioActual.obtener();
        guardar(actual == null ? null : actual.id(), accion, entidad, detalles);
    }

    /**
     * Registra un hecho en una transacción independiente: se conserva aunque la operación que lo rodea falle.
     * Es lo que se usa para los intentos de inicio de sesión y las lecturas de APIs.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarComo(Integer usuarioId, String accion, String entidad, Map<String, ?> detalles) {
        guardar(usuarioId, accion, entidad, detalles);
    }

    private void guardar(Integer usuarioId, String accion, String entidad, Map<String, ?> detalles) {
        RegistroAuditoria r = new RegistroAuditoria();
        if (usuarioId != null) {
            r.setUsuario(usuarios.getReferenceById(usuarioId));
        }
        r.setAccion(accion);
        r.setEntidadAfectada(entidad);
        r.setDetalles(detalles == null ? new HashMap<>() : new HashMap<>(detalles));
        r.setRegistradoEl(OffsetDateTime.now());
        repositorio.save(r);
    }

    @Transactional(readOnly = true)
    public Page<RegistroAuditoriaRespuesta> consultar(Integer usuarioId, String accion, OffsetDateTime desde,
                                                       OffsetDateTime hasta, int pagina, int tamano) {
        Specification<RegistroAuditoria> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (usuarioId != null) p.add(cb.equal(root.get("usuario").get("id"), usuarioId));
            if (accion != null && !accion.isBlank()) p.add(cb.equal(root.get("accion"), accion));
            if (desde != null) p.add(cb.greaterThanOrEqualTo(root.get("registradoEl"), desde));
            if (hasta != null) p.add(cb.lessThanOrEqualTo(root.get("registradoEl"), hasta));
            return cb.and(p.toArray(Predicate[]::new));
        };
        PageRequest pr = PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 200),
                Sort.by(Sort.Direction.DESC, "registradoEl"));
        return repositorio.findAll(spec, pr).map(RegistroAuditoriaRespuesta::de);
    }

    public record RegistroAuditoriaRespuesta(Long id, Integer usuarioId, String usuarioNombre, String usuarioCorreo,
                                             String accion, String entidadAfectada, Map<String, Object> detalles,
                                             OffsetDateTime registradoEl) {
        static RegistroAuditoriaRespuesta de(RegistroAuditoria r) {
            var u = r.getUsuario();
            return new RegistroAuditoriaRespuesta(r.getId(), u == null ? null : u.getId(),
                    u == null ? null : u.getNombreCompleto(), u == null ? null : u.getCorreoElectronico(),
                    r.getAccion(), r.getEntidadAfectada(), r.getDetalles(), r.getRegistradoEl());
        }
    }
}
