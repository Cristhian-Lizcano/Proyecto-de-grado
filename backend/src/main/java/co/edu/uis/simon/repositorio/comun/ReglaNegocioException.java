package co.edu.uis.simon.repositorio.comun;

import org.springframework.http.HttpStatus;

/** Error de validación de negocio que se traduce a un código HTTP concreto. */
public class ReglaNegocioException extends RuntimeException {
    private final HttpStatus estado;

    public ReglaNegocioException(HttpStatus estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }

    public ReglaNegocioException(String mensaje) {
        this(HttpStatus.BAD_REQUEST, mensaje);
    }

    public HttpStatus getEstado() {
        return estado;
    }
}
