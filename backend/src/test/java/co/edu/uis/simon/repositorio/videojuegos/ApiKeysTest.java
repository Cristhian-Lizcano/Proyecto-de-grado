package co.edu.uis.simon.repositorio.videojuegos;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** API keys con las que los videojuegos envían telemetría: solo se guarda su hash. */
class ApiKeysTest {

    @Test
    void lasClavesGeneradasSonUnicasYTienenElPrefijo() {
        Set<String> claves = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String clave = ApiKeys.generar();
            assertTrue(clave.startsWith("vjs_"), clave);
            assertTrue(clave.matches("^vjs_[A-Za-z0-9_-]{43}$"), clave);
            claves.add(clave);
        }
        assertEquals(200, claves.size());
    }

    @Test
    void elHashEsDeterministaYNoRevelaLaClave() {
        String clave = ApiKeys.generar();
        String hash = ApiKeys.hash(clave);

        assertEquals(hash, ApiKeys.hash(clave));
        assertTrue(hash.matches("^[0-9a-f]{64}$"), hash);
        assertFalse(hash.contains(clave));
        assertNotEquals(hash, ApiKeys.hash(clave + "x"));
    }

    @Test
    void elHashEsSha256() {
        // Vector de prueba conocido de SHA-256 para el texto «abc».
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", ApiKeys.hash("abc"));
    }
}
