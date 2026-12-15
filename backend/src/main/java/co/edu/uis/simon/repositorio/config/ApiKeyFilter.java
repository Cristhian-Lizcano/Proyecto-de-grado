package co.edu.uis.simon.repositorio.config;

import co.edu.uis.simon.repositorio.telemetria.VideojuegoAutenticado;
import co.edu.uis.simon.repositorio.videojuegos.ApiKeys;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Autentica a los videojuegos (o adaptadores autorizados) mediante la cabecera {@code X-API-Key}.
 * La clave se compara por su hash SHA-256; en la base de datos nunca se guarda en claro.
 */
public class ApiKeyFilter extends OncePerRequestFilter {

    public static final String CABECERA = "X-API-Key";

    private final VideojuegoRepository videojuegos;

    public ApiKeyFilter(VideojuegoRepository videojuegos) {
        this.videojuegos = videojuegos;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String apiKey = request.getHeader(CABECERA);
        if (apiKey != null && !apiKey.isBlank()) {
            videojuegos.findByApiKeyHash(ApiKeys.hash(apiKey.trim())).ifPresent(v -> {
                var principal = new VideojuegoAutenticado(v.getId(), v.getNombre());
                var auth = new UsernamePasswordAuthenticationToken(principal, null,
                        List.of(new SimpleGrantedAuthority("ROLE_VIDEOJUEGO")));
                SecurityContextHolder.getContext().setAuthentication(auth);
            });
        }
        chain.doFilter(request, response);
    }
}
