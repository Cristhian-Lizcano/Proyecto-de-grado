package co.edu.uis.simon.repositorio.administracion;

import co.edu.uis.simon.repositorio.administracion.UsuarioDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/usuarios")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administración - Usuarios", description = "Gestión de usuarios y permisos de acceso")
@SecurityRequirement(name = "jwt")
public class UsuarioController {

    private final UsuarioService servicio;

    @GetMapping
    @Operation(summary = "Listar todos los usuarios")
    public List<UsuarioRespuesta> listar() {
        return servicio.listar();
    }

    @GetMapping("/tutores")
    @Operation(summary = "Listar tutores activos (para asignar grupos)")
    public List<UsuarioRespuesta> tutores() {
        return servicio.listarTutores();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crear usuario (administrador o tutor)")
    public UsuarioRespuesta crear(@Valid @RequestBody CrearUsuario datos) {
        return servicio.crear(datos);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Actualizar datos básicos de un usuario")
    public UsuarioRespuesta actualizar(@PathVariable Integer id, @Valid @RequestBody ActualizarUsuario datos) {
        return servicio.actualizar(id, datos);
    }

    @PutMapping("/{id}/permisos")
    @Operation(summary = "Gestionar permisos de acceso (rol y estado activo)")
    public UsuarioRespuesta permisos(@PathVariable Integer id, @Valid @RequestBody ActualizarPermisos datos) {
        return servicio.actualizarPermisos(id, datos);
    }

    @PutMapping("/{id}/contrasena")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Restablecer la contraseña de un usuario")
    public void contrasena(@PathVariable Integer id, @Valid @RequestBody CambiarContrasena datos) {
        servicio.cambiarContrasena(id, datos);
    }
}
