package co.edu.uis.simon.repositorio.administracion;

import co.edu.uis.simon.repositorio.administracion.UsuarioDtos.*;
import co.edu.uis.simon.repositorio.auditoria.AuditoriaService;
import co.edu.uis.simon.repositorio.comun.UsuarioActual;
import co.edu.uis.simon.repositorio.seguridad.DemasiadosIntentosException;
import co.edu.uis.simon.repositorio.seguridad.LimitadorIntentos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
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
    private final LimitadorIntentos limitador;
    private final long duracionMinutos;
    /** Hash de relleno: se compara aunque la cuenta no exista, para que el tiempo de respuesta no la delate. */
    private final String hashDeRelleno;

    public AutenticacionController(UsuarioRepository usuarios, PasswordEncoder codificador, JwtEncoder jwtEncoder,
                                   AuditoriaService auditoria, LimitadorIntentos limitador,
                                   @Value("${app.jwt.duracion-minutos}") long duracionMinutos) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.jwtEncoder = jwtEncoder;
        this.auditoria = auditoria;
        this.limitador = limitador;
        this.duracionMinutos = duracionMinutos;
        this.hashDeRelleno = codificador.encode(java.util.UUID.randomUUID().toString());
    }

    @PostMapping("/login")
    @Transactional
    @Operation(summary = "Iniciar sesión y obtener un token JWT")
    public RespuestaLogin login(@Valid @RequestBody SolicitudLogin solicitud, HttpServletRequest peticion) {
        String correo = solicitud.correo().trim().toLowerCase();
        String ip = peticion.getRemoteAddr();
        long espera = limitador.segundosDeBloqueo(ip, correo);
        if (espera > 0) {
            // Mientras dura el bloqueo no se consulta la cuenta ni se audita: así no se puede seguir probando
            // contraseñas ni llenar la auditoría.
            throw new DemasiadosIntentosException(espera);
        }
        Usuario u = usuarios.findByCorreoElectronicoIgnoreCase(correo).orElse(null);
        boolean cuentaValida = u != null && Boolean.TRUE.equals(u.getActivo());
        boolean coincide = codificador.matches(solicitud.contrasena(), cuentaValida ? u.getContrasenaHash() : hashDeRelleno);
        if (!cuentaValida || !coincide) {
            boolean bloqueado = limitador.registrarFallo(ip, correo);
            auditoria.registrarComo(u == null ? null : u.getId(), "LOGIN_FALLIDO", "Sesion",
                    Map.of("correo", correo, "ip", ip));
            if (bloqueado) {
                auditoria.registrarComo(u == null ? null : u.getId(), "LOGIN_BLOQUEADO", "Sesion",
                        Map.of("correo", correo, "ip", ip, "segundos", limitador.segundosDeBloqueo(ip, correo)));
            }
            throw new BadCredentialsException("Credenciales inválidas");
        }
        limitador.registrarExito(ip, correo);
        Instant ahora = Instant.now();
        Instant expira = ahora.plus(duracionMinutos, ChronoUnit.MINUTES);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(co.edu.uis.simon.repositorio.config.SeguridadConfig.EMISOR_JWT)
                .subject(u.getCorreoElectronico())
                .issuedAt(ahora)
                .expiresAt(expira)
                .claim("uid", u.getId())
                .claim("rol", u.getRol().name())
                .claim("nombre", u.getNombreCompleto())
                .build();
        JwsHeader cabecera = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(cabecera, claims)).getTokenValue();
        auditoria.registrarComo(u.getId(), "LOGIN", "Sesion", Map.of("correo", u.getCorreoElectronico(), "ip", ip));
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
