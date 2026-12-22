package co.edu.uis.simon.repositorio.comun;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import co.edu.uis.simon.repositorio.seguridad.DemasiadosIntentosException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduce las excepciones a respuestas RFC 7807 (application/problem+json). */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ProblemDetail noEncontrado(RecursoNoEncontradoException ex) {
        return problema(HttpStatus.NOT_FOUND, "Recurso no encontrado", ex.getMessage());
    }

    @ExceptionHandler(ReglaNegocioException.class)
    public ProblemDetail reglaNegocio(ReglaNegocioException ex) {
        return problema(ex.getEstado(), "Solicitud no válida", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail validacion(MethodArgumentNotValidException ex) {
        Map<String, String> errores = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> errores.putIfAbsent(e.getField(), e.getDefaultMessage()));
        ProblemDetail p = problema(HttpStatus.BAD_REQUEST, "Datos inválidos", "Revise los campos indicados");
        p.setProperty("errores", errores);
        return p;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail jsonInvalido(HttpMessageNotReadableException ex) {
        return problema(HttpStatus.BAD_REQUEST, "JSON inválido", "El cuerpo de la petición no es un JSON válido o tiene tipos incorrectos");
    }

    @ExceptionHandler({BadCredentialsException.class, DisabledException.class})
    public ProblemDetail credenciales(RuntimeException ex) {
        return problema(HttpStatus.UNAUTHORIZED, "Autenticación fallida", "Correo o contraseña incorrectos, o usuario inactivo");
    }

    @ExceptionHandler(DemasiadosIntentosException.class)
    public ResponseEntity<ProblemDetail> demasiadosIntentos(DemasiadosIntentosException ex) {
        long minutos = Math.max(1, (ex.getSegundos() + 59) / 60);
        ProblemDetail p = problema(HttpStatus.TOO_MANY_REQUESTS, "Demasiados intentos",
                "Demasiados intentos fallidos. Intente de nuevo en " + minutos + (minutos == 1 ? " minuto" : " minutos"));
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getSegundos())).body(p);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail accesoDenegado(AccessDeniedException ex) {
        return problema(HttpStatus.FORBIDDEN, "Acceso denegado", "No tiene permisos para realizar esta acción");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail integridad(DataIntegrityViolationException ex) {
        return problema(HttpStatus.CONFLICT, "Conflicto de datos",
                "La operación viola una restricción de la base de datos (registro duplicado o en uso)");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail modificadoALaVez(OptimisticLockingFailureException ex) {
        return problema(HttpStatus.CONFLICT, "Conflicto de datos",
                "Otra operación modificó el mismo registro al mismo tiempo. Vuelva a intentarlo");
    }

    /** Un valor de la URL que no tiene el formato esperado (p. ej. un identificador que no es un UUID). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail parametroInvalido(MethodArgumentTypeMismatchException ex) {
        return problema(HttpStatus.BAD_REQUEST, "Parámetro inválido",
                "El valor de '" + ex.getName() + "' no tiene el formato esperado");
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail restriccion(ConstraintViolationException ex) {
        return problema(HttpStatus.BAD_REQUEST, "Datos inválidos", "Alguno de los parámetros no es válido");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail general(Exception ex) {
        // Errores propios del protocolo (parámetro ausente, método no permitido, ruta inexistente, tipo de
        // contenido no admitido…): son fallos de la petición, no del servidor, y traen su propio código.
        if (ex instanceof ErrorResponse respuesta && respuesta.getStatusCode().is4xxClientError()) {
            HttpStatus estado = HttpStatus.valueOf(respuesta.getStatusCode().value());
            return problema(estado, TITULOS.getOrDefault(estado, "Solicitud no válida"),
                    DETALLES.getOrDefault(estado, "La petición no es válida"));
        }
        log.error("Error no controlado", ex);
        return problema(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", "Ocurrió un error inesperado");
    }

    private static final Map<HttpStatus, String> TITULOS = Map.of(
            HttpStatus.NOT_FOUND, "Recurso no encontrado",
            HttpStatus.METHOD_NOT_ALLOWED, "Método no permitido",
            HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Tipo de contenido no admitido",
            HttpStatus.NOT_ACCEPTABLE, "Formato de respuesta no disponible");

    private static final Map<HttpStatus, String> DETALLES = Map.of(
            HttpStatus.BAD_REQUEST, "Falta un parámetro obligatorio o alguno no tiene el formato esperado",
            HttpStatus.NOT_FOUND, "La dirección solicitada no existe",
            HttpStatus.METHOD_NOT_ALLOWED, "La dirección no admite ese método HTTP",
            HttpStatus.UNSUPPORTED_MEDIA_TYPE, "El cuerpo debe enviarse como application/json",
            HttpStatus.NOT_ACCEPTABLE, "La respuesta solo está disponible en JSON");

    private ProblemDetail problema(HttpStatus estado, String titulo, String detalle) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(estado, detalle);
        p.setTitle(titulo);
        p.setType(URI.create("about:blank"));
        return p;
    }
}
