package co.edu.uis.simon.repositorio.administracion;

import co.edu.uis.simon.repositorio.administracion.UsuarioDtos.*;
import co.edu.uis.simon.repositorio.auditoria.AuditoriaService;
import co.edu.uis.simon.repositorio.comun.UsuarioActual;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticación", description = "Inicio de sesión de administradores y tutores")
public class AutenticacionController {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder codificador;
    private final JwtEncoder jwtEncoder;
    private final AuditoriaService auditoria;
    private final long duracionMinutos;

    public AutenticacionController(UsuarioRepository usuarios, PasswordEncoder codificador, JwtEncoder jwtEncoder,
                                   AuditoriaService auditoria,
                                   @Value("${app.jwt.duracion-minutos}") long duracionMinutos) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.jwtEncoder = jwtEncoder;
        this.auditoria = auditoria;
        this.duracionMinutos = duracionMinutos;
    }

    @PostMapping("/login")
    @Transactional
    @Operation(summary = "Iniciar sesión y obtener un token JWT")
    public RespuestaLogin login(@Valid @RequestBody SolicitudLogin solicitud) {
        Usuario u = usuarios.findByCorreoElectronicoIgnoreCase(solicitud.correo().trim()).orElse(null);
        if (u == null || !u.getActivo() || !codificador.matches(solicitud.contrasena(), u.getContrasenaHash())) {
            auditoria.registrarComo(u == null ? null : u.getId(), "LOGIN_FALLIDO", "Sesion",
                    Map.of("correo", solicitud.correo().trim().toLowerCase()));
            throw new BadCredentialsException("Credenciales inválidas");
        }
        Instant ahora = Instant.now();
        Instant expira = ahora.plus(duracionMinutos, ChronoUnit.MINUTES);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("repositorio-videojuegos-serios")
                .subject(u.getCorreoElectronico())
                .issuedAt(ahora)
                .expiresAt(expira)
                .claim("uid", u.getId())
                .claim("rol", u.getRol().name())
                .claim("nombre", u.getNombreCompleto())
                .build();
        JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
        auditoria.registrarComo(u.getId(), "LOGIN", "Sesion", Map.of("correo", u.getCorreoElectronico()));
        return new RespuestaLogin(token, duracionMinutos * 60, UsuarioRespuesta.de(u));
    }

    @GetMapping("/yo")
    @SecurityRequirement(name = "jwt")
    @Operation(summary = "Datos del usuario autenticado")
    public UsuarioRespuesta yo() {
        UsuarioActual actual = UsuarioActual.obtener();
        return usuarios.findById(actual.id()).map(UsuarioRespuesta::de)
                .orElseThrow(() -> new BadCredentialsException("Usuario no encontrado"));
    }
}
