package co.edu.uis.simon.repositorio.administracion;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/** Objetos de transferencia del módulo de administración de usuarios. */
public final class UsuarioDtos {

    private UsuarioDtos() {
    }

    public record UsuarioRespuesta(Integer id, String nombreCompleto, String correoElectronico,
                                   RolUsuario rol, Boolean activo, OffsetDateTime creadoEl) {
        public static UsuarioRespuesta de(Usuario u) {
            return new UsuarioRespuesta(u.getId(), u.getNombreCompleto(), u.getCorreoElectronico(),
                    u.getRol(), u.getActivo(), u.getCreadoEl());
        }
    }

    public record CrearUsuario(
            @NotBlank @Size(max = 150) String nombreCompleto,
            @NotBlank @Email @Size(max = 150) String correoElectronico,
            @NotBlank @Size(min = 8, max = 72, message = "debe tener entre 8 y 72 caracteres") String contrasena,
            @NotNull RolUsuario rol) {
    }

    public record ActualizarUsuario(
            @NotBlank @Size(max = 150) String nombreCompleto,
            @NotBlank @Email @Size(max = 150) String correoElectronico) {
    }

    /** Gestión de permisos de acceso: rol y estado de la cuenta. */
    public record ActualizarPermisos(@NotNull RolUsuario rol, @NotNull Boolean activo) {
    }

    public record CambiarContrasena(
            @NotBlank @Size(min = 8, max = 72, message = "debe tener entre 8 y 72 caracteres") String contrasena) {
    }

    public record SolicitudLogin(@NotBlank @Size(max = 150) String correo,
                                 @NotBlank @Size(max = 72) String contrasena) {
    }

    public record RespuestaLogin(String token, long expiraEnSegundos, UsuarioRespuesta usuario) {
    }
}
