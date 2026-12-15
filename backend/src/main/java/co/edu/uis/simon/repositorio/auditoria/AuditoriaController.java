package co.edu.uis.simon.repositorio.auditoria;

import co.edu.uis.simon.repositorio.auditoria.AuditoriaService.RegistroAuditoriaRespuesta;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auditoria")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administración - Auditoría", description = "Consulta de la auditoría de uso")
@SecurityRequirement(name = "jwt")
public class AuditoriaController {

    private final AuditoriaService servicio;

    @GetMapping
    @Operation(summary = "Consultar registros de auditoría con filtros y paginación")
    public PagedModel<RegistroAuditoriaRespuesta> consultar(
            @RequestParam(required = false) Integer usuarioId,
            @RequestParam(required = false) String accion,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime hasta,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "25") int tamano) {
        Page<RegistroAuditoriaRespuesta> page = servicio.consultar(usuarioId, accion, desde, hasta, pagina, tamano);
        return new PagedModel<>(page);
    }
}
