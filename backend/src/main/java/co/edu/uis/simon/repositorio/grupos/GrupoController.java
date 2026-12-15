package co.edu.uis.simon.repositorio.grupos;

import co.edu.uis.simon.repositorio.grupos.GrupoDtos.*;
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
@RequestMapping("/api/grupos")
@RequiredArgsConstructor
@Tag(name = "Grupos académicos", description = "Grupos, tutores asignados y estudiantes inscritos")
@SecurityRequirement(name = "jwt")
public class GrupoController {

    private final GrupoService servicio;

    @GetMapping
    @Operation(summary = "Listar grupos (el tutor solo ve los suyos)")
    public List<GrupoRespuesta> listar() {
        return servicio.listar();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crear grupo y asignarle tutor y videojuego")
    public GrupoRespuesta crear(@Valid @RequestBody GuardarGrupo datos) {
        return servicio.crear(datos);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Actualizar grupo")
    public GrupoRespuesta actualizar(@PathVariable Integer id, @Valid @RequestBody GuardarGrupo datos) {
        return servicio.actualizar(id, datos);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Eliminar grupo sin partidas registradas")
    public void eliminar(@PathVariable Integer id) {
        servicio.eliminar(id);
    }

    @GetMapping("/{id}/estudiantes")
    @Operation(summary = "Listar estudiantes del grupo")
    public List<EstudianteDelGrupo> estudiantes(@PathVariable Integer id) {
        return servicio.listarEstudiantes(id);
    }

    @PostMapping("/{id}/estudiantes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Inscribir un estudiante en el grupo")
    public EstudianteRespuesta agregar(@PathVariable Integer id, @Valid @RequestBody GuardarEstudiante datos) {
        return servicio.agregarEstudiante(id, datos);
    }

    @PutMapping("/{id}/estudiantes/{estudianteId}")
    @Operation(summary = "Corregir el nombre o el código de un estudiante inscrito (sus partidas se conservan)")
    public EstudianteRespuesta actualizarEstudiante(@PathVariable Integer id, @PathVariable Integer estudianteId,
                                                    @Valid @RequestBody GuardarEstudiante datos) {
        return servicio.actualizarEstudiante(id, estudianteId, datos);
    }

    @PostMapping("/{id}/estudiantes/importar")
    @Operation(summary = "Inscribir estudiantes en lote (p. ej. desde un CSV)")
    public ResultadoImportacion importar(@PathVariable Integer id, @Valid @RequestBody ImportarEstudiantes datos) {
        return servicio.importarEstudiantes(id, datos);
    }

    @GetMapping("/estudiantes-sin-asignar")
    @Operation(summary = "Estudiantes con partidas registradas que aún no están inscritos en un grupo")
    public List<EstudianteSinAsignar> sinAsignar() {
        return servicio.listarSinAsignar();
    }

    @PutMapping("/estudiantes-sin-asignar/{estudianteId}")
    @Operation(summary = "Asignar un estudiante pendiente a un grupo; sus partidas pasan a los informes del grupo")
    public EstudianteRespuesta asignar(@PathVariable Integer estudianteId, @Valid @RequestBody AsignarEstudiante datos) {
        return servicio.asignar(estudianteId, datos);
    }

    @DeleteMapping("/{id}/estudiantes/{estudianteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Retirar un estudiante del grupo (solo si no tiene partidas)")
    public void eliminarEstudiante(@PathVariable Integer id, @PathVariable Integer estudianteId) {
        servicio.eliminarEstudiante(id, estudianteId);
    }
}
