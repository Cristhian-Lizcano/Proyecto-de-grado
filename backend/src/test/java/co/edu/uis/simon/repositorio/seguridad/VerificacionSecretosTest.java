package co.edu.uis.simon.repositorio.seguridad;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** El servidor no arranca con secretos ausentes, cortos o publicados en el repositorio. */
class VerificacionSecretosTest {

    private static final String JWT = "k3Jd8sLq0PzX7vBn2MwR5tYh9GfC1aE4uIoN6bVc";
    private static final String CIFRADO = "Zx9Cv8Bn7Mq6Wl5Ek4Rj3Th2Yg1Uf0IdSaPoLiKu";

    @Test
    void aceptaSecretosLargosYDistintos() {
        assertDoesNotThrow(() -> VerificacionSecretos.verificar(JWT, CIFRADO, false, "", ""));
    }

    @Test
    void rechazaLosValoresQueVeniaPorDefecto() {
        var e = assertThrows(IllegalStateException.class, () -> VerificacionSecretos.verificar(
                "clave-de-desarrollo-cambiar-en-produccion-0123456789", "clave-de-cifrado-de-desarrollo-cambiar", false, "", ""));
        assertTrue(e.getMessage().contains("JWT_SECRETO"), e.getMessage());
        assertTrue(e.getMessage().contains("APP_CLAVE_CIFRADO"), e.getMessage());
    }

    @Test
    void rechazaLosValoresDeEjemploDelEnvExample() {
        assertThrows(IllegalStateException.class, () -> VerificacionSecretos.verificar(
                "cambiar-por-una-clave-larga-y-aleatoria-de-al-menos-32-caracteres", CIFRADO, false, "", ""));
    }

    @Test
    void rechazaSecretosAusentesOCortos() {
        assertThrows(IllegalStateException.class, () -> VerificacionSecretos.verificar("", CIFRADO, false, "", ""));
        assertThrows(IllegalStateException.class, () -> VerificacionSecretos.verificar(JWT, "corta", false, "", ""));
    }

    @Test
    void rechazaUsarLaMismaClaveParaFirmarYCifrar() {
        assertThrows(IllegalStateException.class, () -> VerificacionSecretos.verificar(JWT, JWT, false, "", ""));
    }

    @Test
    void conDemostracionExigeSusCredenciales() {
        assertThrows(IllegalStateException.class, () -> VerificacionSecretos.verificar(JWT, CIFRADO, true, "", ""));
        assertThrows(IllegalStateException.class, () -> VerificacionSecretos.verificar(JWT, CIFRADO, true,
                "demo-api-key-solo-para-desarrollo", "Tutor123*"));
        assertDoesNotThrow(() -> VerificacionSecretos.verificar(JWT, CIFRADO, true,
                "vjs_demo_8f3k2j5h6g7d9s0a1q2w3e4r", "Xk29-fjQ7-pLm3"));
    }
}
