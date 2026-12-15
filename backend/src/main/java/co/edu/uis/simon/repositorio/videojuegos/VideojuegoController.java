package co.edu.uis.simon.repositorio.videojuegos;

import co.edu.uis.simon.repositorio.videojuegos.VideojuegoDtos.*;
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
@RequestMapping("/api/videojuegos")
@RequiredArgsConstructor
@Tag(name = "Administración - Videojuegos", description = "Registro de videojuegos serios, API keys y esquema de variables")
@SecurityRequirement(name = "jwt")
public class VideojuegoController {

    private final VideojuegoService servicio;

    @GetMapping
    @Operation(summary = "Listar videojuegos (el tutor solo ve los asignados a sus grupos)")
    public List<VideojuegoRespuesta> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar un videojuego y su esquema de variables")
    public VideojuegoRespuesta consultar(@PathVariable Integer id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar un videojuego. Devuelve la API key una única vez")
    public VideojuegoConApiKey crear(@Valid @RequestBody GuardarVideojuego datos) {
        return servicio.crear(datos);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Actualizar datos y esquema de variables de un videojuego")
    public VideojuegoRespuesta actualizar(@PathVariable Integer id, @Valid @RequestBody GuardarVideojuego datos) {
        return servicio.actualizar(id, datos);
    }

    @PostMapping("/{id}/api-key")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Regenerar la API key (la anterior deja de funcionar)")
    public VideojuegoConApiKey regenerarApiKey(@PathVariable Integer id) {
        return servicio.regenerarApiKey(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Eliminar un videojuego sin grupos ni partidas asociadas")
    public void eliminar(@PathVariable Integer id) {
        servicio.eliminar(id);
    }
}
