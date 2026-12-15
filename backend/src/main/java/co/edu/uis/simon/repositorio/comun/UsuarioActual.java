package co.edu.uis.simon.repositorio.comun;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/** Datos del usuario autenticado extraídos del token JWT. */
public record UsuarioActual(Integer id, String correo, String rol) {

    public boolean esAdmin() {
        return "ADMIN".equals(rol);
    }

    public static UsuarioActual obtener() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            Number id = jwt.getClaim("uid");
            return new UsuarioActual(id == null ? null : id.intValue(), jwt.getSubject(), jwt.getClaimAsString("rol"));
        }
        return null;
    }
}
