package co.edu.uis.simon.repositorio.integracion;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Decide a qué servidores puede conectarse el backend cuando lee la API de un videojuego.
 *
 * <p>La URL la escribe un usuario y la respuesta la controla un tercero, así que sin este filtro el backend
 * podría usarse para alcanzar servicios internos (la base de datos, el propio backend, los metadatos de la
 * nube…): un ataque SSRF. Solo se permiten direcciones públicas; las privadas, de bucle local o reservadas se
 * rechazan salvo que el operador las autorice en {@code INTEGRACION_DESTINOS_PRIVADOS} (nombres de servidor,
 * direcciones IP o rangos CIDR).</p>
 *
 * <p>La comprobación se hace sobre las direcciones ya resueltas y en el momento de conectar
 * ({@link ClienteApiJuegos} usa {@link #resolver} como DNS), de modo que no se puede burlar con un nombre que
 * primero apunte a una dirección pública y luego a una interna.</p>
 */
@Component
public class GuardiaDestinos {

    /** El destino no está permitido. Extiende {@link UnknownHostException} para poder lanzarla desde el DNS. */
    public static class DestinoBloqueado extends UnknownHostException {
        public DestinoBloqueado(String mensaje) {
            super(mensaje);
        }
    }

    private record Rango(byte[] base, int prefijo) {
        boolean contiene(InetAddress dir) {
            byte[] b = dir.getAddress();
            if (b.length != base.length) return false;
            for (int bit = 0; bit < prefijo; bit++) {
                int mascara = 0x80 >> (bit % 8);
                if ((b[bit / 8] & mascara) != (base[bit / 8] & mascara)) return false;
            }
            return true;
        }
    }

    private final Set<String> nombresPermitidos = new HashSet<>();
    private final List<Rango> rangosPermitidos = new ArrayList<>();

    public GuardiaDestinos(@Value("${app.integracion.destinos-privados:}") String permitidos) {
        for (String parte : permitidos.split(",")) {
            String p = parte.trim().toLowerCase(Locale.ROOT);
            if (p.isEmpty()) continue;
            Rango rango = comoRango(p);
            if (rango != null) {
                rangosPermitidos.add(rango);
            } else if (p.matches("[a-z0-9]([a-z0-9.-]*[a-z0-9])?")) {
                nombresPermitidos.add(p);
            } else {
                throw new IllegalStateException("INTEGRACION_DESTINOS_PRIVADOS: '" + parte.trim()
                        + "' no es un nombre de servidor, una dirección IP ni un rango CIDR");
            }
        }
    }

    /**
     * Valida la forma de la URL: http o https, con servidor y sin usuario ni contraseña incrustados.
     *
     * @throws IllegalArgumentException con un mensaje para el usuario si no es válida
     */
    public static URI analizar(String url) {
        URI u;
        try {
            u = URI.create(url == null ? "" : url.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("La URL no es válida");
        }
        String esquema = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        if (!esquema.equals("http") && !esquema.equals("https")) {
            throw new IllegalArgumentException("Solo se admiten URL http o https");
        }
        if (u.getHost() == null || u.getHost().isBlank()) {
            throw new IllegalArgumentException("La URL no indica un servidor válido");
        }
        if (u.getRawUserInfo() != null) {
            throw new IllegalArgumentException("La URL no puede llevar usuario ni contraseña: use el campo de credencial");
        }
        return u;
    }

    /** Esquema, servidor y puerto en forma comparable (el «origen» de la URL). */
    public static String origen(URI u) {
        String esquema = u.getScheme().toLowerCase(Locale.ROOT);
        int puerto = u.getPort() != -1 ? u.getPort() : esquema.equals("https") ? 443 : 80;
        return esquema + "://" + u.getHost().toLowerCase(Locale.ROOT) + ":" + puerto;
    }

    /** Verdadero si las dos URL apuntan al mismo esquema, servidor y puerto. */
    public static boolean mismoOrigen(String a, String b) {
        try {
            return origen(analizar(a)).equals(origen(analizar(b)));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Resuelve el nombre y devuelve sus direcciones solo si todas están permitidas.
     *
     * @throws DestinoBloqueado     si alguna dirección es interna o reservada y no está autorizada
     * @throws UnknownHostException si el nombre no existe
     */
    public InetAddress[] resolver(String servidor) throws UnknownHostException {
        String nombre = sinCorchetes(servidor).toLowerCase(Locale.ROOT);
        InetAddress[] direcciones = InetAddress.getAllByName(nombre);
        if (nombresPermitidos.contains(nombre)) {
            return direcciones;
        }
        for (InetAddress d : direcciones) {
            if (!permitida(d)) {
                throw new DestinoBloqueado("El servidor " + nombre + " apunta a una dirección interna o reservada ("
                        + d.getHostAddress() + "), que no está permitida");
            }
        }
        return direcciones;
    }

    /**
     * Comprueba el destino de una URL antes de guardarla. Si el nombre todavía no resuelve no se rechaza: la
     * comprobación definitiva se hace al conectar.
     *
     * @throws DestinoBloqueado si apunta a una dirección no permitida
     */
    public void comprobar(URI url) throws DestinoBloqueado {
        try {
            resolver(url.getHost());
        } catch (DestinoBloqueado e) {
            throw e;
        } catch (UnknownHostException e) {
            // Sin resolución no hay nada que comprobar todavía.
        }
    }

    boolean permitida(InetAddress d) {
        for (Rango r : rangosPermitidos) {
            if (r.contiene(d)) return true;
        }
        return esPublica(d);
    }

    /** Verdadero si la dirección es enrutable en Internet (ni privada, ni local, ni reservada). */
    static boolean esPublica(InetAddress d) {
        if (d.isAnyLocalAddress() || d.isLoopbackAddress() || d.isLinkLocalAddress() || d.isSiteLocalAddress()
                || d.isMulticastAddress()) {
            return false;
        }
        byte[] b = d.getAddress();
        if (d instanceof Inet4Address) {
            return !enAlgunRango(d, RESERVADAS_V4);
        }
        if (d instanceof Inet6Address) {
            if (enAlgunRango(d, RESERVADAS_V6)) return false;
            // Direcciones IPv6 que llevan dentro una IPv4: se juzga la IPv4 incrustada.
            byte[] v4 = null;
            if (empiezaPor(b, 0x00, 0x64, 0xff, 0x9b)) v4 = Arrays.copyOfRange(b, 12, 16);      // NAT64 64:ff9b::/96
            else if (empiezaPor(b, 0x20, 0x02)) v4 = Arrays.copyOfRange(b, 2, 6);                // 6to4 2002::/16
            else if (ceros(b, 0, 12) || (ceros(b, 0, 10) && b[10] == (byte) 0xff && b[11] == (byte) 0xff)) {
                v4 = Arrays.copyOfRange(b, 12, 16);                                              // compatibles y mapeadas
            }
            if (v4 != null) {
                try {
                    return esPublica(InetAddress.getByAddress(v4));
                } catch (UnknownHostException e) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    private static final List<Rango> RESERVADAS_V4 = rangos(
            "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16", "172.16.0.0/12",
            "192.0.0.0/24", "192.0.2.0/24", "192.88.99.0/24", "192.168.0.0/16", "198.18.0.0/15",
            "198.51.100.0/24", "203.0.113.0/24", "224.0.0.0/4", "240.0.0.0/4");

    private static final List<Rango> RESERVADAS_V6 = rangos(
            "::/128", "::1/128", "fc00::/7", "fe80::/10", "fec0::/10", "ff00::/8", "2001::/32", "2001:db8::/32",
            "100::/64");

    private static List<Rango> rangos(String... cidrs) {
        List<Rango> lista = new ArrayList<>();
        for (String c : cidrs) {
            lista.add(comoRango(c));
        }
        return List.copyOf(lista);
    }

    private static boolean enAlgunRango(InetAddress d, List<Rango> rangos) {
        for (Rango r : rangos) {
            if (r.contiene(d)) return true;
        }
        return false;
    }

    private static boolean empiezaPor(byte[] b, int... prefijo) {
        for (int i = 0; i < prefijo.length; i++) {
            if (b[i] != (byte) prefijo[i]) return false;
        }
        return true;
    }

    private static boolean ceros(byte[] b, int desde, int hasta) {
        for (int i = desde; i < hasta; i++) {
            if (b[i] != 0) return false;
        }
        return true;
    }

    /** Interpreta «10.1.2.0/24», «10.1.2.3» o sus equivalentes IPv6; nulo si es un nombre de servidor. */
    private static Rango comoRango(String texto) {
        String dir = texto;
        Integer prefijo = null;
        int barra = texto.indexOf('/');
        if (barra >= 0) {
            dir = texto.substring(0, barra);
            try {
                prefijo = Integer.valueOf(texto.substring(barra + 1));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        // Solo literales: nunca se consulta el DNS para interpretar la configuración.
        boolean v4 = dir.matches("\\d{1,3}(\\.\\d{1,3}){3}");
        boolean v6 = dir.contains(":") && dir.matches("[0-9a-f:.]+");
        if (!v4 && !v6) return null;
        try {
            byte[] base = InetAddress.getByName(dir).getAddress();
            int maximo = base.length * 8;
            int p = prefijo == null ? maximo : prefijo;
            if (p < 0 || p > maximo) return null;
            return new Rango(base, p);
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private static String sinCorchetes(String servidor) {
        return servidor.startsWith("[") && servidor.endsWith("]") ? servidor.substring(1, servidor.length() - 1) : servidor;
    }
}
