package co.edu.uis.simon.repositorio.telemetria;

import co.edu.uis.simon.repositorio.telemetria.TelemetriaDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/partidas")
@RequiredArgsConstructor
@Tag(name = "Consulta de resultados", description = "Partidas y eventos registrados")
@SecurityRequirement(name = "jwt")
public class PartidaConsultaController {

    private final PartidaConsultaService servicio;

    @GetMapping
    @Operation(summary = "Buscar partidas con filtros (el tutor solo ve las de sus grupos)")
    public PagedModel<PartidaResumen> buscar(
            @RequestParam(required = false) Integer videojuegoId,
            @RequestParam(required = false) Integer grupoId,
            @RequestParam(required = false) String codigoEstudiantil,
            @RequestParam(required = false) EstadoPartida estado,
            @RequestParam(required = false) Boolean sinAsignar,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime hasta,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "25") int tamano) {
        return new PagedModel<>(servicio.buscar(videojuegoId, grupoId, codigoEstudiantil, estado, sinAsignar, desde, hasta, pagina, tamano));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalle de una partida con todos sus eventos")
    public PartidaDetalle detalle(@PathVariable UUID id) {
        return servicio.detalle(id);
    }
}
