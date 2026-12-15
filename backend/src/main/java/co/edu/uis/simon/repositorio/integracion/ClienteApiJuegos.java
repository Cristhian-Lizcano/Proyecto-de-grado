package co.edu.uis.simon.repositorio.integracion;

import co.edu.uis.simon.repositorio.integracion.FuenteApi.TipoAutenticacion;
import co.edu.uis.simon.repositorio.integracion.GuardiaDestinos.DestinoBloqueado;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLException;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Cliente HTTP que consulta las APIs de los videojuegos y devuelve el JSON como Map/List.
 *
 * <p>Como la URL la configura un usuario y el servidor remoto no es de confianza, el cliente:</p>
 * <ul>
 *   <li>resuelve los nombres con {@link GuardiaDestinos}, que rechaza las direcciones internas justo al
 *       conectar;</li>
 *   <li>no sigue redirecciones (podrían llevar la credencial a otro servidor);</li>
 *   <li>corta la lectura al superar el tamaño o el tiempo máximos, sin cargar antes la respuesta completa.</li>
 * </ul>
 */
@Component
public class ClienteApiJuegos {

    static final int MAX_BYTES = 20 * 1024 * 1024;
    /** Tiempo total para recibir una respuesta: frena a un servidor que la entrega con cuentagotas. */
    static final long MAX_MILISEGUNDOS = 60_000;

    /** Cabeceras que el usuario no puede elegir para enviar la credencial: alterarían la petición. */
    private static final Set<String> CABECERAS_RESERVADAS = Set.of("host", "content-length", "transfer-encoding",
            "connection", "upgrade", "te", "trailer", "expect", "accept", "accept-encoding", "user-agent", "cookie",
            "proxy-authorization", "proxy-connection", "keep-alive");

    private final CloseableHttpClient http;
    private final ObjectMapper json;
    private final int maxBytes;
    private final long maxMilisegundos;

    @Autowired
    public ClienteApiJuegos(ObjectMapper json, GuardiaDestinos guardia) {
        this(json, guardia, MAX_BYTES, MAX_MILISEGUNDOS);
    }

    ClienteApiJuegos(ObjectMapper json, GuardiaDestinos guardia, int maxBytes, long maxMilisegundos) {
        this.json = json;
        this.maxBytes = maxBytes;
        this.maxMilisegundos = maxMilisegundos;
        DnsResolver dns = new DnsResolver() {
            @Override
            public InetAddress[] resolve(String host) throws UnknownHostException {
                return guardia.resolver(host);
            }

            @Override
            public String resolveCanonicalHostname(String host) {
                return host;
            }
        };
        this.http = HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDnsResolver(dns)
                        .setDefaultConnectionConfig(ConnectionConfig.custom()
                                .setConnectTimeout(Timeout.ofSeconds(10))
                                .setSocketTimeout(Timeout.ofSeconds(30))
                                .build())
                        .build())
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectionRequestTimeout(Timeout.ofSeconds(10))
                        .setResponseTimeout(Timeout.ofSeconds(30))
                        .setRedirectsEnabled(false)
                        .build())
                // Una conexión nueva por petición: cada una vuelve a pasar por el filtro de direcciones y no se
                // reutiliza una que el servidor remoto ya haya cerrado.
                .setConnectionReuseStrategy((peticion, respuesta, contexto) -> false)
                .disableRedirectHandling()
                .disableAutomaticRetries()
                .disableCookieManagement()
                .disableAuthCaching()
                .setUserAgent("repositorio-videojuegos-serios")
                .build();
    }

    @PreDestroy
    void cerrar() throws IOException {
        http.close();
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

    /**
     * Motivo por el que el nombre de cabecera o la credencial no se pueden usar, o nulo si son válidos.
     * Impide inyectar saltos de línea (otras cabeceras) o reemplazar cabeceras propias de la petición.
     */
    public static String problemaDeCredencial(TipoAutenticacion tipo, String nombreCabecera, String valor) {
        if (tipo == TipoAutenticacion.CABECERA && nombreCabecera != null && !nombreCabecera.isBlank()) {
            String n = nombreCabecera.trim();
            if (!n.matches("[A-Za-z0-9!#$%&'*+.^_`|~-]+")) {
                return "El nombre de la cabecera solo admite letras, números y guiones (p. ej. X-API-Key)";
            }
            if (CABECERAS_RESERVADAS.contains(n.toLowerCase(Locale.ROOT))) {
                return "La cabecera " + n + " está reservada: elija otra para la credencial";
            }
        }
        if (valor != null && valor.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            return "La credencial no puede contener saltos de línea ni caracteres de control";
        }
        return null;
    }

    public Respuesta obtener(String url, Credenciales cred) {
        URI uri;
        try {
            uri = GuardiaDestinos.analizar(url);
        } catch (IllegalArgumentException e) {
            throw new ErrorApi(e.getMessage());
        }
        HttpGet peticion = new HttpGet(uri);
        peticion.setHeader("Accept", "application/json");
        if (cred != null && cred.valor() != null && !cred.valor().isBlank()) {
            String problema = problemaDeCredencial(cred.tipo(), cred.nombreCabecera(), cred.valor());
            if (problema != null) {
                throw new ErrorApi(problema);
            }
            if (cred.tipo() == TipoAutenticacion.BEARER) {
                peticion.setHeader("Authorization", "Bearer " + cred.valor());
            } else if (cred.tipo() == TipoAutenticacion.CABECERA) {
                peticion.setHeader(cred.nombreCabecera() == null || cred.nombreCabecera().isBlank()
                        ? "X-API-Key" : cred.nombreCabecera().trim(), cred.valor());
            }
        }
        long limite = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(maxMilisegundos);
        byte[] cuerpo;
        int estado;
        try {
            Object[] resultado = http.execute(peticion, respuesta -> {
                int codigo = respuesta.getCode();
                if (codigo >= 300 && codigo < 400) {
                    throw new ErrorApi("La API respondió con una redirección (HTTP " + codigo
                            + "), que no se sigue por seguridad: configure la URL definitiva");
                }
                if (codigo == 401 || codigo == 403) {
                    throw new ErrorApi("La API respondió " + codigo + ": credencial inválida o sin permisos");
                }
                if (codigo >= 400) {
                    throw new ErrorApi("La API respondió con error HTTP " + codigo);
                }
                return new Object[]{codigo, leerLimitado(respuesta.getEntity(), limite)};
            });
            estado = (Integer) resultado[0];
            cuerpo = (byte[]) resultado[1];
        } catch (DestinoBloqueado e) {
            throw new ErrorApi(e.getMessage() + ". Si es un servidor de la institución, el operador puede "
                    + "autorizarlo en INTEGRACION_DESTINOS_PRIVADOS");
        } catch (UnknownHostException e) {
            throw new ErrorApi("No se encontró el servidor " + uri.getHost());
        } catch (SocketTimeoutException e) {
            throw new ErrorApi("No se pudo conectar con " + uri.getHost() + ": tiempo de espera agotado");
        } catch (SSLException e) {
            throw new ErrorApi("No se pudo establecer una conexión segura (TLS) con " + uri.getHost());
        } catch (java.net.ConnectException e) {
            throw new ErrorApi("No se pudo conectar con " + uri.getHost() + ": conexión rechazada");
        } catch (IOException e) {
            // El detalle técnico no se devuelve al usuario: podría describir la red interna.
            throw new ErrorApi("No se pudo conectar con " + uri.getHost() + ": error de comunicación");
        }
        try {
            return new Respuesta(estado, json.readValue(cuerpo, Object.class));
        } catch (JacksonException e) {
            throw new ErrorApi("La respuesta no es JSON válido");
        }
    }

    /** Lee el cuerpo sin pasar del tamaño ni del tiempo máximos. */
    private byte[] leerLimitado(HttpEntity entidad, long limiteNanos) throws IOException {
        if (entidad == null) return new byte[0];
        if (entidad.getContentLength() > maxBytes) {
            throw new ErrorApi(mensajeTamano());
        }
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        byte[] bloque = new byte[16 * 1024];
        try (InputStream entrada = entidad.getContent()) {
            int n;
            while ((n = entrada.read(bloque)) != -1) {
                if (salida.size() + n > maxBytes) {
                    throw new ErrorApi(mensajeTamano());
                }
                if (System.nanoTime() > limiteNanos) {
                    throw new ErrorApi("La API tardó demasiado en responder (más de "
                            + (maxMilisegundos / 1000) + " s)");
                }
                salida.write(bloque, 0, n);
            }
        }
        return salida.toByteArray();
    }

    private String mensajeTamano() {
        return "La respuesta supera " + Math.max(1, maxBytes / 1024 / 1024) + " MB; use paginación";
    }

    /** Agrega parámetros de consulta a una URL que puede tener ya otros. */
    public static String conParametro(String url, String nombre, String valor) {
        if (nombre == null || nombre.isBlank() || valor == null) return url;
        String sep = url.contains("?") ? "&" : "?";
        return url + sep + URLEncoder.encode(nombre, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }
}
