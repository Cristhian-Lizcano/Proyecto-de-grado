package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.integracion.FuenteApi.TipoAutenticacion;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Cliente HTTP que consulta las APIs de los videojuegos y devuelve el JSON como Map/List. */
@Component
public class ClienteApiJuegos {

    static final int MAX_BYTES = 20 * 1024 * 1024;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ObjectMapper json;

    public ClienteApiJuegos(ObjectMapper json) {
        this.json = json;
    }

    public record Credenciales(TipoAutenticacion tipo, String nombreCabecera, String valor) {
    }

    public record Respuesta(int estadoHttp, Object cuerpo) {
    }

    public static class ErrorApi extends RuntimeException {
        public ErrorApi(String mensaje) {
            super(mensaje);
        }
    }

    public Respuesta obtener(String url, Credenciales cred) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new ErrorApi("URL inválida: " + url);
        }
        if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new ErrorApi("Solo se admiten URL http o https");
        }
        HttpRequest.Builder req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json").GET();
        if (cred != null && cred.valor() != null && !cred.valor().isBlank()) {
            if (cred.tipo() == TipoAutenticacion.BEARER) {
                req.header("Authorization", "Bearer " + cred.valor());
            } else if (cred.tipo() == TipoAutenticacion.CABECERA) {
                req.header(cred.nombreCabecera() == null || cred.nombreCabecera().isBlank()
                        ? "X-API-Key" : cred.nombreCabecera().trim(), cred.valor());
            }
        }
        HttpResponse<byte[]> res;
        try {
            res = http.send(req.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            String causa = e.getMessage() != null ? e.getMessage()
                    : e instanceof java.net.http.HttpTimeoutException ? "tiempo de espera agotado"
                    : e instanceof java.net.ConnectException ? "conexión rechazada o servidor no encontrado"
                    : e.getClass().getSimpleName();
            throw new ErrorApi("No se pudo conectar con " + uri.getHost() + ": " + causa);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ErrorApi("Consulta interrumpida");
        }
        if (res.statusCode() == 401 || res.statusCode() == 403) {
            throw new ErrorApi("La API respondió " + res.statusCode() + ": credencial inválida o sin permisos");
        }
        if (res.statusCode() >= 400) {
            throw new ErrorApi("La API respondió con error HTTP " + res.statusCode());
        }
        if (res.body().length > MAX_BYTES) {
            throw new ErrorApi("La respuesta supera " + (MAX_BYTES / 1024 / 1024) + " MB; use paginación");
        }
        try {
            return new Respuesta(res.statusCode(), json.readValue(res.body(), Object.class));
        } catch (JacksonException e) {
            throw new ErrorApi("La respuesta no es JSON válido");
        }
    }

    /** Agrega parámetros de consulta a una URL que puede tener ya otros. */
    public static String conParametro(String url, String nombre, String valor) {
        if (nombre == null || nombre.isBlank() || valor == null) return url;
        String sep = url.contains("?") ? "&" : "?";
        return url + sep + URLEncoder.encode(nombre, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }
}
