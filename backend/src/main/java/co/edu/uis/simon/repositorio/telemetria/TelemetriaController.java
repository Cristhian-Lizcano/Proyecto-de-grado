package co.edu.uis.simon.repositorio.telemetria;

import co.edu.uis.simon.repositorio.telemetria.TelemetriaDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** API pública de recepción de telemetría para videojuegos serios (o adaptadores autorizados). */
@RestController
@RequestMapping("/api/v1/telemetria")
@RequiredArgsConstructor
@Tag(name = "API de telemetría", description = "Recepción de partidas y eventos. Requiere cabecera X-API-Key del videojuego")
@SecurityRequirement(name = "apiKey")
public class TelemetriaController {

    private final TelemetriaService servicio;

    @GetMapping("/ping")
    @Operation(summary = "Verificar la API key y obtener el esquema de variables del videojuego")
    public InfoVideojuego ping(@AuthenticationPrincipal VideojuegoAutenticado videojuego) {
        return servicio.info(videojuego);
    }

    @PostMapping("/partidas")
    @Operation(summary = "Registrar una partida con sus métricas y eventos")
    @ApiResponse(responseCode = "201", description = "Partida registrada")
    @ApiResponse(responseCode = "200", description = "La partida ya existía (reintento idempotente)")
    @ApiResponse(responseCode = "400", description = "JSON inválido o campos obligatorios ausentes")
    @ApiResponse(responseCode = "401", description = "API key ausente o inválida")
    @ApiResponse(responseCode = "422", description = "Datos cuyo tipo no coincide con el esquema declarado")
    public ResponseEntity<PartidaRegistrada> registrar(@AuthenticationPrincipal VideojuegoAutenticado videojuego,
                                                       @Valid @RequestBody RegistrarPartida datos) {
        PartidaRegistrada r = servicio.registrar(videojuego, datos);
        return ResponseEntity.status(r.yaRegistrada() ? HttpStatus.OK : HttpStatus.CREATED).body(r);
    }
}
