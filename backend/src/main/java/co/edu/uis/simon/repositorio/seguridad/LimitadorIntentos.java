package co.edu.uis.simon.repositorio.seguridad;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Frena la adivinación de contraseñas contando los inicios de sesión fallidos en una ventana de tiempo.
 * Lleva tres contadores para que un atacante no pueda ni probar sin límite ni dejar a otro sin acceso:
 * <ul>
 *   <li>por cuenta y dirección IP (el más estricto): quien falla varias veces seguidas espera;</li>
 *   <li>por dirección IP: limita a quien prueba muchas cuentas desde el mismo origen;</li>
 *   <li>por cuenta: limita a quien prueba una cuenta desde muchos orígenes.</li>
 * </ul>
 * Los contadores viven en memoria (una sola instancia del backend) y se reinician al reiniciar el servicio.
 */
@Component
public class LimitadorIntentos {

    /** Tope de entradas en memoria: evita que un atacante la agote inventando correos. */
    static final int MAX_ENTRADAS = 100_000;

    private record Contador(long inicio, int fallos) {
    }

    private final ConcurrentHashMap<String, Contador> contadores = new ConcurrentHashMap<>();
    private final long ventanaMs;
    private final int maxCuentaIp;
    private final int maxIp;
    private final int maxCuenta;
    private final LongSupplier reloj;

    @Autowired
    public LimitadorIntentos(@Value("${app.login.ventana:PT15M}") Duration ventana,
                             @Value("${app.login.max-fallos-cuenta-ip:5}") int maxCuentaIp,
                             @Value("${app.login.max-fallos-ip:30}") int maxIp,
                             @Value("${app.login.max-fallos-cuenta:20}") int maxCuenta) {
        this(ventana, maxCuentaIp, maxIp, maxCuenta, System::currentTimeMillis);
    }

    LimitadorIntentos(Duration ventana, int maxCuentaIp, int maxIp, int maxCuenta, LongSupplier reloj) {
        if (ventana.isZero() || ventana.isNegative() || maxCuentaIp < 1 || maxIp < 1 || maxCuenta < 1) {
            throw new IllegalArgumentException("Los límites de inicio de sesión (app.login.*) deben ser positivos");
        }
        this.ventanaMs = ventana.toMillis();
        this.maxCuentaIp = maxCuentaIp;
        this.maxIp = maxIp;
        this.maxCuenta = maxCuenta;
        this.reloj = reloj;
    }

    /** Segundos que faltan para poder intentar de nuevo; 0 si no hay bloqueo. */
    public long segundosDeBloqueo(String ip, String correo) {
        long ahora = reloj.getAsLong();
        long espera = Math.max(espera(claveCuentaIp(ip, correo), maxCuentaIp, ahora),
                Math.max(espera(claveIp(ip), maxIp, ahora), espera(claveCuenta(correo), maxCuenta, ahora)));
        return espera <= 0 ? 0 : (espera + 999) / 1000;
    }

    /**
     * Cuenta un intento fallido.
     *
     * @return verdadero si con este fallo comienza un bloqueo (sirve para auditarlo una sola vez)
     */
    public boolean registrarFallo(String ip, String correo) {
        long ahora = reloj.getAsLong();
        if (contadores.size() >= MAX_ENTRADAS) {
            contadores.values().removeIf(c -> ahora - c.inicio() >= ventanaMs);
        }
        boolean a = sumar(claveCuentaIp(ip, correo), maxCuentaIp, ahora);
        boolean b = sumar(claveIp(ip), maxIp, ahora);
        boolean c = sumar(claveCuenta(correo), maxCuenta, ahora);
        return a || b || c;
    }

    /** Tras un inicio de sesión correcto se olvida el contador de esa cuenta desde esa dirección. */
    public void registrarExito(String ip, String correo) {
        contadores.remove(claveCuentaIp(ip, correo));
    }

    /** Elimina los contadores vencidos. */
    @Scheduled(fixedDelayString = "PT5M")
    public void limpiar() {
        long ahora = reloj.getAsLong();
        contadores.values().removeIf(c -> ahora - c.inicio() >= ventanaMs);
    }

    int entradas() {
        return contadores.size();
    }

    private long espera(String clave, int maximo, long ahora) {
        Contador c = contadores.get(clave);
        if (c == null || c.fallos() < maximo) return 0;
        return c.inicio() + ventanaMs - ahora;
    }

    /** Suma un fallo y devuelve verdadero si justo con él se alcanza el máximo. */
    private boolean sumar(String clave, int maximo, long ahora) {
        // Con la memoria llena no se crean contadores por correo, pero los de IP siguen contando: son los que
        // frenan a quien inventa correos para llenarla.
        if (contadores.size() >= MAX_ENTRADAS && !clave.startsWith("ip|") && !contadores.containsKey(clave)) {
            return false;
        }
        Contador nuevo = contadores.compute(clave, (k, c) ->
                c == null || ahora - c.inicio() >= ventanaMs ? new Contador(ahora, 1) : new Contador(c.inicio(), c.fallos() + 1));
        return nuevo.fallos() == maximo;
    }

    private static String claveCuentaIp(String ip, String correo) {
        return "ci|" + normalizar(correo) + "|" + ip;
    }

    private static String claveIp(String ip) {
        return "ip|" + ip;
    }

    private static String claveCuenta(String correo) {
        return "cu|" + normalizar(correo);
    }

    private static String normalizar(String correo) {
        String c = correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
        return c.length() > 150 ? c.substring(0, 150) : c;
    }
}
