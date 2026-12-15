package co.edu.uis.simon.repositorio.administracion;

import co.edu.uis.simon.repositorio.administracion.UsuarioDtos.*;
import co.edu.uis.simon.repositorio.auditoria.AuditoriaService;
import co.edu.uis.simon.repositorio.comun.RecursoNoEncontradoException;
import co.edu.uis.simon.repositorio.comun.ReglaNegocioException;
import co.edu.uis.simon.repositorio.comun.UsuarioActual;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UsuarioService {

    private final UsuarioRepository repositorio;
    private final PasswordEncoder codificador;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public List<UsuarioRespuesta> listar() {
        return repositorio.findAllByOrderByNombreCompletoAsc().stream().map(UsuarioRespuesta::de).toList();
    }

    @Transactional(readOnly = true)
    public List<UsuarioRespuesta> listarTutores() {
        return repositorio.findByRolAndActivoTrueOrderByNombreCompletoAsc(RolUsuario.TUTOR).stream()
                .map(UsuarioRespuesta::de).toList();
    }

    @Transactional(readOnly = true)
    public Usuario obtener(Integer id) {
        return repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el usuario " + id));
    }

    @Transactional
    public UsuarioRespuesta crear(CrearUsuario datos) {
        if (repositorio.existsByCorreoElectronicoIgnoreCase(datos.correoElectronico())) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT, "Ya existe un usuario con ese correo");
        }
        Usuario u = new Usuario();
        u.setNombreCompleto(datos.nombreCompleto().trim());
        u.setCorreoElectronico(datos.correoElectronico().trim().toLowerCase());
        u.setContrasenaHash(codificador.encode(datos.contrasena()));
        u.setRol(datos.rol());
        u.setActivo(true);
        repositorio.save(u);
        auditoria.registrar("CREAR_USUARIO", "Usuario",
                Map.of("usuarioId", u.getId(), "correo", u.getCorreoElectronico(), "rol", u.getRol().name()));
        return UsuarioRespuesta.de(u);
    }

    @Transactional
    public UsuarioRespuesta actualizar(Integer id, ActualizarUsuario datos) {
        Usuario u = obtener(id);
        String correo = datos.correoElectronico().trim().toLowerCase();
        if (!correo.equalsIgnoreCase(u.getCorreoElectronico()) && repositorio.existsByCorreoElectronicoIgnoreCase(correo)) {
            throw new ReglaNegocioException(HttpStatus.CONFLICT, "Ya existe un usuario con ese correo");
        }
        u.setNombreCompleto(datos.nombreCompleto().trim());
        u.setCorreoElectronico(correo);
        auditoria.registrar("ACTUALIZAR_USUARIO", "Usuario", Map.of("usuarioId", id, "correo", correo));
        return UsuarioRespuesta.de(u);
    }

    @Transactional
    public UsuarioRespuesta actualizarPermisos(Integer id, ActualizarPermisos datos) {
        Usuario u = obtener(id);
        UsuarioActual actual = UsuarioActual.obtener();
        boolean pierdeAdmin = u.getRol() == RolUsuario.ADMIN && u.getActivo()
                && (datos.rol() != RolUsuario.ADMIN || !datos.activo());
        if (pierdeAdmin && actual != null && id.equals(actual.id())) {
            throw new ReglaNegocioException("No puede quitarse a sí mismo el rol de administrador ni desactivar su cuenta");
        }
        if (pierdeAdmin && repositorio.countByRolAndActivoTrue(RolUsuario.ADMIN) <= 1) {
            throw new ReglaNegocioException("Debe existir al menos un administrador activo");
        }
        String rolAnterior = u.getRol().name();
        boolean activoAnterior = u.getActivo();
        u.setRol(datos.rol());
        u.setActivo(datos.activo());
        auditoria.registrar("ACTUALIZAR_PERMISOS", "Usuario", Map.of(
                "usuarioId", id,
                "rolAnterior", rolAnterior, "rolNuevo", datos.rol().name(),
                "activoAnterior", activoAnterior, "activoNuevo", datos.activo()));
        return UsuarioRespuesta.de(u);
    }

    @Transactional
    public void cambiarContrasena(Integer id, CambiarContrasena datos) {
        Usuario u = obtener(id);
        u.setContrasenaHash(codificador.encode(datos.contrasena()));
        auditoria.registrar("CAMBIAR_CONTRASENA", "Usuario", Map.of("usuarioId", id));
    }
}
