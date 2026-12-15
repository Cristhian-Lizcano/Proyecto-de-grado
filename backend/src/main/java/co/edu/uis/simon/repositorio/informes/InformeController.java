package co.edu.uis.simon.repositorio.informes;

import co.edu.uis.simon.repositorio.informes.InformeDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/informes")
@RequiredArgsConstructor
@Tag(name = "Informes configurables", description = "Modelos (plantillas) de informe y su generación")
@SecurityRequirement(name = "jwt")
public class InformeController {

    private final InformeService servicio;

    @GetMapping("/plantillas")
    @Operation(summary = "Listar modelos de informe (el tutor solo ve los suyos)")
    public List<PlantillaRespuesta> listar() {
        return servicio.listar();
    }

    @GetMapping("/plantillas/{id}")
    @Operation(summary = "Consultar un modelo de informe")
    public PlantillaRespuesta consultar(@PathVariable Integer id) {
        return servicio.consultar(id);
    }

    @PostMapping("/plantillas")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Configurar y guardar un modelo de informe")
    public PlantillaRespuesta crear(@Valid @RequestBody GuardarPlantilla datos) {
        return servicio.crear(datos);
    }

    @PutMapping("/plantillas/{id}")
    @Operation(summary = "Modificar un modelo de informe")
    public PlantillaRespuesta actualizar(@PathVariable Integer id, @Valid @RequestBody GuardarPlantilla datos) {
        return servicio.actualizar(id, datos);
    }

    @DeleteMapping("/plantillas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Eliminar un modelo de informe")
    public void eliminar(@PathVariable Integer id) {
        servicio.eliminar(id);
    }

    @PostMapping("/plantillas/{id}/generar")
    @Operation(summary = "Generar un informe a partir de un modelo (filtros opcionales en el cuerpo)")
    public ResultadoInforme generar(@PathVariable Integer id, @Valid @RequestBody(required = false) FiltrosEjecucion filtros) {
        return servicio.generar(id, filtros);
    }

    @PostMapping("/vista-previa")
    @Operation(summary = "Vista previa de un modelo de informe sin guardarlo")
    public ResultadoInforme vistaPrevia(@Valid @RequestBody VistaPrevia datos) {
        return servicio.vistaPrevia(datos);
    }
}
