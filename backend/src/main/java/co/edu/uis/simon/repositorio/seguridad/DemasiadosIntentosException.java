package co.edu.uis.simon.repositorio.seguridad;

/** Demasiados inicios de sesión fallidos: hay que esperar antes de volver a intentar. */
public class DemasiadosIntentosException extends RuntimeException {

    private final long segundos;

    public DemasiadosIntentosException(long segundos) {
        super("Demasiados intentos fallidos");
        this.segundos = segundos;
    }

    public long getSegundos() {
        return segundos;
    }
}
