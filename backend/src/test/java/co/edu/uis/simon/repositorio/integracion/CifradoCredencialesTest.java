package co.edu.uis.simon.repositorio.integracion;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Base64;
import org.junit.jupiter.api.Test;

/** Las credenciales de las APIs de los videojuegos se guardan cifradas (AES-256-GCM). */
class CifradoCredencialesTest {

    private final CifradoCredenciales cifrado = new CifradoCredenciales("clave-de-prueba-unitaria");

    @Test
    void cifrarYDescifrarDevuelveElTextoOriginal() {
        String original = "token-secreto-del-juego-áéí-ñ-123";
        String guardado = cifrado.cifrar(original);

        assertNotEquals(original, guardado);
        assertFalse(guardado.contains("token-secreto"));
        assertEquals(original, cifrado.descifrar(guardado));
    }

    @Test
    void cadaCifradoEsDistintoAunqueElTextoSeaIgual() {
        String a = cifrado.cifrar("misma-credencial");
        String b = cifrado.cifrar("misma-credencial");

        assertNotEquals(a, b, "el vector de inicialización debe ser aleatorio");
        assertEquals(cifrado.descifrar(a), cifrado.descifrar(b));
    }

    @Test
    void losNulosSeConservan() {
        assertNull(cifrado.cifrar(null));
        assertNull(cifrado.descifrar(null));
    }

    @Test
    void conOtraClaveNoSePuedeDescifrar() {
        String guardado = cifrado.cifrar("credencial");
        var otra = new CifradoCredenciales("otra-clave-distinta");

        assertThrows(IllegalStateException.class, () -> otra.descifrar(guardado));
    }

    @Test
    void unDatoAlteradoSeRechaza() {
        byte[] datos = Base64.getDecoder().decode(cifrado.cifrar("credencial"));
        datos[datos.length - 1] ^= 0x01;
        String alterado = Base64.getEncoder().encodeToString(datos);

        assertThrows(IllegalStateException.class, () -> cifrado.descifrar(alterado));
        assertThrows(IllegalStateException.class, () -> cifrado.descifrar("esto no es base64 %%%"));
    }
}
