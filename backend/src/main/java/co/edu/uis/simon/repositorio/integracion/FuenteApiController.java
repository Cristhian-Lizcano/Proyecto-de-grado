package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.comun.RecursoNoEncontradoException;
import co.edu.uis.simon.repositorio.comun.UsuarioActual;
import co.edu.uis.simon.repositorio.integracion.FuenteDtos.*;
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
@RequestMapping("/api/videojuegos/{videojuegoId}/fuente-api")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Lectura de APIs de videojuegos",
        description = "Configurar la API que expone cada videojuego y leer de ella sus partidas")
@SecurityRequirement(name = "jwt")
public class FuenteApiController {

    private final SincronizacionService servicio;

    @GetMapping
    @Operation(summary = "Consultar la API configurada del videojuego")
    public FuenteRespuesta consultar(@PathVariable Integer videojuegoId) {
        return servicio.consultar(videojuegoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("El videojuego no tiene API configurada"));
    }

    @PutMapping
    @Operation(summary = "Crear o actualizar la API del videojuego (URL, autenticación, mapeo e intervalo)")
    public FuenteRespuesta guardar(@PathVariable Integer videojuegoId, @Valid @RequestBody GuardarFuente datos) {
        return servicio.guardar(videojuegoId, datos);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Dejar de leer la API del videojuego (las partidas ya leídas se conservan)")
    public void eliminar(@PathVariable Integer videojuegoId) {
        servicio.eliminar(videojuegoId);
    }

    @PostMapping("/probar")
    @Operation(summary = "Probar la conexión y el mapeo con la primera página, sin guardar nada")
    public PruebaFuente probar(@PathVariable Integer videojuegoId, @Valid @RequestBody GuardarFuente datos) {
        return servicio.probar(videojuegoId, datos);
    }

    @PostMapping("/detectar")
    @Operation(summary = "Detectar el formato de la API: propone el mapeo y lista los campos encontrados, sin guardar nada")
    public DeteccionFuente detectar(@PathVariable Integer videojuegoId, @Valid @RequestBody GuardarFuente datos,
                                    @io.swagger.v3.oas.annotations.Parameter(description = "Solo listar los campos: "
                                            + "una única consulta a la API, sin averiguar el parámetro de fecha")
                                    @RequestParam(defaultValue = "false") boolean soloCampos) {
        return servicio.detectar(videojuegoId, datos, soloCampos);
    }

    @PostMapping("/sincronizar")
    @Operation(summary = "Leer ahora las partidas nuevas de la API del videojuego")
    public SincronizacionRespuesta sincronizar(@PathVariable Integer videojuegoId) {
        return servicio.sincronizar(videojuegoId, UsuarioActual.obtener().id());
    }

    @PostMapping("/reiniciar")
    @Operation(summary = "Reiniciar la lectura incremental: la próxima sincronización pide todas las partidas")
    public FuenteRespuesta reiniciar(@PathVariable Integer videojuegoId) {
        return servicio.reiniciarCursor(videojuegoId);
    }

    @GetMapping("/sincronizaciones")
    @Operation(summary = "Historial de lecturas de la API")
    public List<SincronizacionRespuesta> historial(@PathVariable Integer videojuegoId,
                                                   @RequestParam(defaultValue = "20") int cantidad) {
        return servicio.historial(videojuegoId, cantidad);
    }
}
