package co.edu.uis.simon.repositorio.integracion;

import static org.junit.jupiter.api.Assertions.*;

import co.edu.uis.simon.repositorio.integracion.ClienteApiJuegos.Credenciales;
import co.edu.uis.simon.repositorio.integracion.ClienteApiJuegos.ErrorApi;
import co.edu.uis.simon.repositorio.integracion.FuenteApi.TipoAutenticacion;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/** El cliente que lee las APIs de los videojuegos frente a un servidor local de prueba. */
class ClienteApiJuegosTest {

    private HttpServer servidor;
    private String base;
    private final AtomicInteger visitasInternas = new AtomicInteger();
    private final AtomicReference<String> cabeceraRecibida = new AtomicReference<>();
    /** Autoriza el bucle local, donde escucha el servidor de prueba. */
    private final GuardiaDestinos conLocal = new GuardiaDestinos("127.0.0.1");

    @BeforeEach
    void iniciar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        servidor.createContext("/partidas", x -> {
            cabeceraRecibida.set(x.getRequestHeaders().getFirst("X-Game-Token"));
            responder(x, 200, "{\"partidas\":[{\"id\":1}],\"siguiente\":null}");
        });
        servidor.createContext("/redirige", x -> {
            x.getResponseHeaders().add("Location", base + "/interno");
            responder(x, 302, "");
        });
        servidor.createContext("/interno", x -> {
            visitasInternas.incrementAndGet();
            responder(x, 200, "{\"secreto\":true}");
        });
        servidor.createContext("/grande", x -> responder(x, 200, "{\"relleno\":\"" + "x".repeat(5000) + "\"}"));
        servidor.createContext("/sin-longitud", x -> {
            // Respuesta por trozos (sin Content-Length): el límite debe cortarla mientras se lee.
            x.sendResponseHeaders(200, 0);
            try (var salida = x.getResponseBody()) {
                byte[] trozo = "x".repeat(1024).getBytes(StandardCharsets.UTF_8);
                for (int i = 0; i < 64; i++) salida.write(trozo);
            } catch (java.io.IOException cerradoPorElCliente) {
                // esperado: el cliente corta la conexión al superar el límite
            }
        });
        servidor.createContext("/no-json", x -> responder(x, 200, "<html>hola</html>"));
        servidor.createContext("/prohibido", x -> responder(x, 403, "{}"));
        servidor.start();
        base = "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    @AfterEach
    void detener() {
        servidor.stop(0);
    }

    private static void responder(com.sun.net.httpserver.HttpExchange x, int estado, String cuerpo) throws java.io.IOException {
        byte[] datos = cuerpo.getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(estado, datos.length == 0 ? -1 : datos.length);
        if (datos.length > 0) {
            try (var salida = x.getResponseBody()) {
                salida.write(datos);
            }
        }
        x.close();
    }

    private ClienteApiJuegos cliente(GuardiaDestinos guardia, int maxBytes) {
        return new ClienteApiJuegos(new ObjectMapper(), guardia, maxBytes, 10_000);
    }

    @Test
    void leeElJsonYEnviaLaCredencialEnLaCabeceraConfigurada() {
        var r = cliente(conLocal, 1024 * 1024).obtener(base + "/partidas",
                new Credenciales(TipoAutenticacion.CABECERA, "X-Game-Token", "secreto-123"));

        assertEquals(200, r.estadoHttp());
        assertTrue(((Map<?, ?>) r.cuerpo()).containsKey("partidas"));
        assertEquals("secreto-123", cabeceraRecibida.get());
    }

    @Test
    void sinAutorizacionNoSeConectaAUnaDireccionInterna() {
        var e = assertThrows(ErrorApi.class,
                () -> cliente(new GuardiaDestinos(""), 1024 * 1024).obtener(base + "/interno", null));

        assertTrue(e.getMessage().contains("interna o reservada"), e.getMessage());
        assertEquals(0, visitasInternas.get(), "no debe llegar ninguna petición al servidor");
    }

    @Test
    void tampocoPorNombreNiPorIpv6() {
        var sinPermisos = cliente(new GuardiaDestinos(""), 1024 * 1024);
        int puerto = servidor.getAddress().getPort();

        assertThrows(ErrorApi.class, () -> sinPermisos.obtener("http://localhost:" + puerto + "/interno", null));
        assertThrows(ErrorApi.class, () -> sinPermisos.obtener("http://[::1]:" + puerto + "/interno", null));
        assertThrows(ErrorApi.class, () -> sinPermisos.obtener("http://[::ffff:127.0.0.1]:" + puerto + "/interno", null));
        assertEquals(0, visitasInternas.get());
    }

    @Test
    void noSigueRedirecciones() {
        var e = assertThrows(ErrorApi.class, () -> cliente(conLocal, 1024 * 1024).obtener(base + "/redirige", null));

        assertTrue(e.getMessage().contains("redirección"), e.getMessage());
        assertEquals(0, visitasInternas.get(), "la redirección no debe seguirse");
    }

    @Test
    void cortaLasRespuestasQueSuperanElTamanoMaximo() {
        var pequeno = cliente(conLocal, 2048);

        assertTrue(assertThrows(ErrorApi.class, () -> pequeno.obtener(base + "/grande", null))
                .getMessage().contains("supera"));
        assertTrue(assertThrows(ErrorApi.class, () -> pequeno.obtener(base + "/sin-longitud", null))
                .getMessage().contains("supera"));
    }

    @Test
    void informaLosErroresSinDetallesInternos() {
        var c = cliente(conLocal, 1024 * 1024);

        assertTrue(assertThrows(ErrorApi.class, () -> c.obtener(base + "/no-json", null)).getMessage().contains("JSON"));
        assertTrue(assertThrows(ErrorApi.class, () -> c.obtener(base + "/prohibido", null)).getMessage().contains("403"));
        assertTrue(assertThrows(ErrorApi.class, () -> c.obtener("https://usuario:clave@127.0.0.1/x", null))
                .getMessage().contains("usuario ni contraseña"));
        servidor.stop(0);
        var caido = assertThrows(ErrorApi.class, () -> c.obtener(base + "/partidas", null));
        assertTrue(caido.getMessage().contains("conexión rechazada"), caido.getMessage());
    }

    @Test
    void rechazaCabecerasYCredencialesQueAlterarianLaPeticion() {
        assertNull(ClienteApiJuegos.problemaDeCredencial(TipoAutenticacion.CABECERA, "X-Game-Token", "abc"));
        assertNull(ClienteApiJuegos.problemaDeCredencial(TipoAutenticacion.BEARER, null, "abc.def-ghi"));
        assertNotNull(ClienteApiJuegos.problemaDeCredencial(TipoAutenticacion.CABECERA, "Host", "abc"));
        assertNotNull(ClienteApiJuegos.problemaDeCredencial(TipoAutenticacion.CABECERA, "X-A: b\r\nX-C", "abc"));
        assertNotNull(ClienteApiJuegos.problemaDeCredencial(TipoAutenticacion.BEARER, null, "abc\r\nHost: interno"));
    }
}
