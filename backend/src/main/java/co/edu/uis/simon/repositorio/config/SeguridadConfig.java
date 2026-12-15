package co.edu.uis.simon.repositorio.config;

import co.edu.uis.simon.repositorio.administracion.Usuario;
import co.edu.uis.simon.repositorio.administracion.UsuarioRepository;
import co.edu.uis.simon.repositorio.videojuegos.VideojuegoRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Seguridad en dos cadenas:
 * <ol>
 *   <li>API de telemetría ({@code /api/v1/telemetria/**}): autenticación por API key del videojuego.</li>
 *   <li>API web ({@code /api/**}): autenticación con JWT (HS256) para administradores y tutores.</li>
 * </ol>
 */
@Configuration
@EnableMethodSecurity
public class SeguridadConfig {

    /** Emisor ({@code iss}) de los tokens de sesión. */
    public static final String EMISOR_JWT = "repositorio-videojuegos-serios";

    @Bean
    @Order(1)
    SecurityFilterChain cadenaTelemetria(HttpSecurity http, VideojuegoRepository videojuegos) throws Exception {
        http.securityMatcher("/api/v1/telemetria/**")
                .csrf(c -> c.disable())
                .cors(c -> {})
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new ApiKeyFilter(videojuegos), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .anyRequest().hasRole("VIDEOJUEGO"))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(noAutorizado("API key ausente o inválida (cabecera X-API-Key)"))
                        .accessDeniedHandler((req, res, ex) ->
                                noAutorizado("API key ausente o inválida (cabecera X-API-Key)").commence(req, res, null)));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain cadenaWeb(HttpSecurity http, UsuarioRepository usuarios) throws Exception {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("rol");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter desdeToken = new JwtAuthenticationConverter();
        desdeToken.setJwtGrantedAuthoritiesConverter(roles);
        // El token dura horas: en cada petición se comprueba que la cuenta siga activa y con el mismo rol,
        // para que desactivar a un usuario o cambiarle el rol tenga efecto de inmediato.
        Converter<Jwt, AbstractAuthenticationToken> convertidor = jwt -> {
            Number uid = jwt.getClaim("uid");
            Usuario u = uid == null ? null : usuarios.findById(uid.intValue()).orElse(null);
            if (u == null || !Boolean.TRUE.equals(u.getActivo()) || !u.getRol().name().equals(jwt.getClaimAsString("rol"))) {
                throw new InvalidBearerTokenException("La cuenta fue desactivada o sus permisos cambiaron");
            }
            return desdeToken.convert(jwt);
        };

        http.csrf(c -> c.disable())
                .cors(c -> {})
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/auth/login", "/actuator/health/**", "/error").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(convertidor))
                        .authenticationEntryPoint(noAutorizado("Sesión ausente, inválida o expirada")));
        return http.build();
    }

    private static AuthenticationEntryPoint noAutorizado(String detalle) {
        return (request, response, ex) -> {
            response.setStatus(401);
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"No autenticado\",\"status\":401,\"detail\":\""
                    + detalle + "\"}");
        };
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecretKey claveJwt(@Value("${app.jwt.secreto}") String secreto) {
        byte[] bytes = secreto.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("app.jwt.secreto (JWT_SECRETO) debe tener al menos 32 caracteres");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey clave) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(clave));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey clave) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
        // Además de la firma y la vigencia se exige el emisor: un token firmado para otro sistema no sirve aquí.
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(EMISOR_JWT));
        return decoder;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.origenes}") String origenes) {
        CorsConfiguration web = new CorsConfiguration();
        web.setAllowedOrigins(Arrays.stream(origenes.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
        web.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        web.setAllowedHeaders(List.of("Authorization", "Content-Type"));

        // Los videojuegos web (p. ej. WebGL) pueden enviar telemetría desde cualquier origen: se autentican por API key.
        CorsConfiguration telemetria = new CorsConfiguration();
        telemetria.setAllowedOriginPatterns(List.of("*"));
        telemetria.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        telemetria.setAllowedHeaders(List.of("X-API-Key", "Content-Type"));

        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/api/v1/telemetria/**", telemetria);
        fuente.registerCorsConfiguration("/**", web);
        return fuente;
    }
}
