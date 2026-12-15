package co.edu.uis.simon.repositorio.seguridad;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** El límite de inicios de sesión fallidos frena la adivinación de contraseñas sin bloquear a los demás. */
class LimitadorIntentosTest {

    private final AtomicLong reloj = new AtomicLong(1_000_000);
    private final LimitadorIntentos limitador =
            new LimitadorIntentos(Duration.ofMinutes(15), 5, 30, 20, reloj::get);

    @Test
    void bloqueaTrasElMaximoDeFallosDeUnaCuentaDesdeUnaDireccion() {
        for (int i = 0; i < 4; i++) {
            assertFalse(limitador.registrarFallo("1.1.1.1", "ana@uis.edu.co"));
            assertEquals(0, limitador.segundosDeBloqueo("1.1.1.1", "ana@uis.edu.co"));
        }
        assertTrue(limitador.registrarFallo("1.1.1.1", "ana@uis.edu.co"), "el quinto fallo inicia el bloqueo");
        assertEquals(900, limitador.segundosDeBloqueo("1.1.1.1", "ana@uis.edu.co"));
    }

    @Test
    void elBloqueoNoAfectaAOtraDireccionNiAOtraCuenta() {
        for (int i = 0; i < 5; i++) limitador.registrarFallo("1.1.1.1", "ana@uis.edu.co");

        assertEquals(0, limitador.segundosDeBloqueo("2.2.2.2", "ana@uis.edu.co"), "la dueña entra desde su equipo");
        assertEquals(0, limitador.segundosDeBloqueo("1.1.1.1", "luis@uis.edu.co"));
    }

    @Test
    void elBloqueoTerminaAlPasarLaVentana() {
        for (int i = 0; i < 5; i++) limitador.registrarFallo("1.1.1.1", "ana@uis.edu.co");
        reloj.addAndGet(Duration.ofMinutes(14).toMillis());
        assertEquals(60, limitador.segundosDeBloqueo("1.1.1.1", "ana@uis.edu.co"));

        reloj.addAndGet(Duration.ofMinutes(1).toMillis());
        assertEquals(0, limitador.segundosDeBloqueo("1.1.1.1", "ana@uis.edu.co"));
        assertFalse(limitador.registrarFallo("1.1.1.1", "ana@uis.edu.co"), "la cuenta empieza de cero");
    }

    @Test
    void elCorreoNoDistingueMayusculasNiEspacios() {
        for (int i = 0; i < 5; i++) limitador.registrarFallo("1.1.1.1", "Ana@UIS.edu.co ");
        assertTrue(limitador.segundosDeBloqueo("1.1.1.1", "ana@uis.edu.co") > 0);
    }

    @Test
    void unInicioCorrectoReiniciaElContadorDeEsaCuenta() {
        for (int i = 0; i < 4; i++) limitador.registrarFallo("1.1.1.1", "ana@uis.edu.co");
        limitador.registrarExito("1.1.1.1", "ana@uis.edu.co");
        for (int i = 0; i < 4; i++) limitador.registrarFallo("1.1.1.1", "ana@uis.edu.co");
        assertEquals(0, limitador.segundosDeBloqueo("1.1.1.1", "ana@uis.edu.co"));
    }

    @Test
    void limitaAQuienPruebaMuchasCuentasDesdeUnaDireccion() {
        for (int i = 0; i < 30; i++) limitador.registrarFallo("1.1.1.1", "cuenta" + i + "@uis.edu.co");

        assertTrue(limitador.segundosDeBloqueo("1.1.1.1", "otra@uis.edu.co") > 0);
        assertEquals(0, limitador.segundosDeBloqueo("2.2.2.2", "otra@uis.edu.co"));
    }

    @Test
    void limitaAQuienPruebaUnaCuentaDesdeMuchasDirecciones() {
        for (int i = 0; i < 20; i++) limitador.registrarFallo("10.0.0." + i, "ana@uis.edu.co");

        assertTrue(limitador.segundosDeBloqueo("9.9.9.9", "ana@uis.edu.co") > 0);
        assertEquals(0, limitador.segundosDeBloqueo("9.9.9.9", "luis@uis.edu.co"));
    }

    @Test
    void laLimpiezaEliminaLosContadoresVencidos() {
        limitador.registrarFallo("1.1.1.1", "ana@uis.edu.co");
        assertEquals(3, limitador.entradas());
        reloj.addAndGet(Duration.ofMinutes(16).toMillis());
        limitador.limpiar();
        assertEquals(0, limitador.entradas());
    }

    @Test
    void rechazaLimitesNoPositivos() {
        assertThrows(IllegalArgumentException.class,
                () -> new LimitadorIntentos(Duration.ZERO, 5, 30, 20, reloj::get));
        assertThrows(IllegalArgumentException.class,
                () -> new LimitadorIntentos(Duration.ofMinutes(1), 0, 30, 20, reloj::get));
    }
}
