package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.integracion.FuenteDtos.ResumenFuente;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Lectura de APIs de videojuegos")
@SecurityRequirement(name = "jwt")
public class ResumenFuentesController {

    private final SincronizacionService servicio;

    @GetMapping("/api/fuentes-api")
    @Operation(summary = "Estado de la lectura de API de todos los videojuegos que la tienen configurada")
    public List<ResumenFuente> resumen() {
        return servicio.resumen();
    }
}
