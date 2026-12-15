package co.edu.uis.simon.repositorio.seguridad;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.core.env.Environment;

/**
 * Impide arrancar con secretos ausentes, cortos o publicados en el repositorio (los valores de ejemplo y los
 * que venían por defecto en versiones anteriores). Con la clave JWT por defecto cualquiera podía firmar un token
 * de administrador, así que no hay valores de respaldo: se definen en el archivo {@code .env}.
 *
 * <p>Se ejecuta antes de crear ningún componente (ver {@code BackendApplication}): con una configuración
 * insegura el servidor ni siquiera se conecta a la base de datos.</p>
 */
public final class VerificacionSecretos {

    private VerificacionSecretos() {
    }

    /** Valores que estuvieron en el repositorio o en {@code .env.example}: nunca son válidos. */
    private static final Set<String> PUBLICADOS = Set.of(
            "clave-de-desarrollo-cambiar-en-produccion-0123456789",
            "clave-de-cifrado-de-desarrollo-cambiar",
            "cambiar-por-una-clave-larga-y-aleatoria-de-al-menos-32-caracteres",
            "cambiar-por-otra-clave-larga-y-aleatoria",
            "cambiar-esta-contrasena",
            "demo-api-key-solo-para-desarrollo",
            "Admin123*",
            "Tutor123*",
            "repositorio");

    /** Lee los secretos de la configuración ya resuelta (variables de entorno, .env, application.yml). */
    public static void verificar(Environment entorno) {
        verificar(entorno.getProperty("app.jwt.secreto", ""), entorno.getProperty("app.cifrado.clave", ""),
                entorno.getProperty("app.demo.habilitado", Boolean.class, false),
                entorno.getProperty("app.demo.api-key", ""), entorno.getProperty("app.demo.tutor-contrasena", ""));
    }

    /**
     * @throws IllegalStateException con la lista de problemas si algún secreto no es seguro
     */
    public static void verificar(String jwt, String cifrado, boolean demo, String demoApiKey, String demoTutor) {
        List<String> errores = new ArrayList<>();
        revisar(errores, "JWT_SECRETO", jwt, 32);
        revisar(errores, "APP_CLAVE_CIFRADO", cifrado, 32);
        if (jwt != null && !jwt.isBlank() && jwt.equals(cifrado)) {
            errores.add("JWT_SECRETO y APP_CLAVE_CIFRADO deben ser distintos");
        }
        if (demo) {
            revisar(errores, "DEMO_API_KEY", demoApiKey, 24);
            revisar(errores, "DEMO_TUTOR_CONTRASENA", demoTutor, 8);
        }
        if (!errores.isEmpty()) {
            throw new IllegalStateException("Configuración insegura, el servidor no arranca:\n  - "
                    + String.join("\n  - ", errores)
                    + "\nGenere un archivo .env con valores aleatorios: node preparar-entorno.mjs");
        }
    }

    /** Verdadero si el valor es uno de los publicados en el repositorio. */
    public static boolean esPublicado(String valor) {
        return valor != null && PUBLICADOS.contains(valor.trim());
    }

    /** Agrega a {@code errores} el motivo por el que el secreto no sirve, si lo hay. */
    public static void revisar(List<String> errores, String variable, String valor, int minimo) {
        if (valor == null || valor.isBlank()) {
            errores.add(variable + " no está definido");
        } else if (esPublicado(valor)) {
            errores.add(variable + " usa un valor de ejemplo publicado en el repositorio");
        } else if (valor.trim().length() < minimo) {
            errores.add(variable + " debe tener al menos " + minimo + " caracteres");
        }
    }
}
