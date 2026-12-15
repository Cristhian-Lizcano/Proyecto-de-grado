package co.edu.uis.simon.repositorio.integracion;

import static org.junit.jupiter.api.Assertions.*;

import co.edu.uis.simon.repositorio.integracion.GuardiaDestinos.DestinoBloqueado;
import java.net.InetAddress;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** La lectura de APIs de videojuegos no puede alcanzar servicios internos (SSRF). */
class GuardiaDestinosTest {

    private final GuardiaDestinos guardia = new GuardiaDestinos("");

    @ParameterizedTest
    @ValueSource(strings = {
            "127.0.0.1", "127.8.8.8", "0.0.0.0", "10.0.0.5", "172.16.0.1", "172.31.255.255", "192.168.1.10",
            "169.254.169.254", "100.64.0.1", "198.18.0.1", "224.0.0.1", "255.255.255.255",
            "::1", "::", "fe80::1", "fc00::1", "fd12:3456::1", "ff02::1",
            "::ffff:127.0.0.1", "::ffff:10.0.0.1", "64:ff9b::7f00:1", "64:ff9b::a00:1", "2002:7f00:1::1",
            "2002:c0a8:101::1", "::127.0.0.1"})
    void rechazaDireccionesInternasOReservadas(String ip) throws Exception {
        assertFalse(GuardiaDestinos.esPublica(InetAddress.getByName(ip)), ip);
        assertThrows(DestinoBloqueado.class, () -> guardia.resolver(ip), ip);
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "1.1.1.1", "172.15.255.255", "172.32.0.1", "200.21.0.1",
            "2606:4700:4700::1111", "64:ff9b::808:808", "2002:808:808::1"})
    void aceptaDireccionesPublicas(String ip) throws Exception {
        assertTrue(GuardiaDestinos.esPublica(InetAddress.getByName(ip)), ip);
        assertEquals(1, guardia.resolver(ip).length);
    }

    @Test
    void rechazaLocalhostPorNombre() {
        assertThrows(DestinoBloqueado.class, () -> guardia.resolver("localhost"));
        assertThrows(DestinoBloqueado.class, () -> guardia.resolver("LOCALHOST"));
        assertThrows(DestinoBloqueado.class, () -> guardia.resolver("[::1]"));
    }

    @Test
    void elOperadorPuedeAutorizarNombresDireccionesYRangos() throws Exception {
        GuardiaDestinos conPermisos = new GuardiaDestinos(" localhost , 10.20.0.0/24, 192.168.5.7 ,fd00:1::/64");

        assertEquals(true, conPermisos.resolver("localhost").length > 0);
        assertTrue(conPermisos.permitida(InetAddress.getByName("10.20.0.200")));
        assertFalse(conPermisos.permitida(InetAddress.getByName("10.20.1.1")), "fuera del rango");
        assertTrue(conPermisos.permitida(InetAddress.getByName("192.168.5.7")));
        assertFalse(conPermisos.permitida(InetAddress.getByName("192.168.5.8")));
        assertTrue(conPermisos.permitida(InetAddress.getByName("fd00:1::9")));
        assertFalse(conPermisos.permitida(InetAddress.getByName("127.0.0.1")),
                "autorizar el nombre localhost no autoriza la dirección para otros nombres");
    }

    @Test
    void rechazaUnaListaDePermitidosMalEscrita() {
        assertThrows(IllegalStateException.class, () -> new GuardiaDestinos("http://juego"));
        assertThrows(IllegalStateException.class, () -> new GuardiaDestinos("10.0.0.0/99x"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://juego.uis.edu.co/x", "file:///etc/passwd", "juego.uis.edu.co/api", "http:///api",
            "https://usuario:clave@juego.uis.edu.co/api", "http://a b/", ""})
    void rechazaUrlMalFormadas(String url) {
        assertThrows(IllegalArgumentException.class, () -> GuardiaDestinos.analizar(url), url);
    }

    @Test
    void comparaElOrigenDeDosUrl() {
        assertTrue(GuardiaDestinos.mismoOrigen("https://juego.uis.edu.co/api?x=1", "https://JUEGO.uis.edu.co:443/otra"));
        assertTrue(GuardiaDestinos.mismoOrigen("http://juego:4000/a", "http://juego:4000/b?pagina=2"));
        assertFalse(GuardiaDestinos.mismoOrigen("https://juego.uis.edu.co/api", "http://juego.uis.edu.co/api"), "otro esquema");
        assertFalse(GuardiaDestinos.mismoOrigen("http://juego:4000/a", "http://juego:5000/a"), "otro puerto");
        assertFalse(GuardiaDestinos.mismoOrigen("https://juego.uis.edu.co/api", "https://juego.uis.edu.co.atacante.com/api"));
        assertFalse(GuardiaDestinos.mismoOrigen("https://juego.uis.edu.co/api", "no es una url"));
    }

    @Test
    void comprobarNoRechazaUnNombreQueAunNoResuelve() {
        assertDoesNotThrow(() -> guardia.comprobar(URI.create("https://servidor-que-no-existe.invalid/api")));
        assertThrows(DestinoBloqueado.class, () -> guardia.comprobar(URI.create("http://169.254.169.254/latest/meta-data")));
    }
}
