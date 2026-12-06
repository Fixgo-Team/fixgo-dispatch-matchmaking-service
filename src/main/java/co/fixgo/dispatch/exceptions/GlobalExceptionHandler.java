package co.fixgo.dispatch.exceptions;

import co.fixgo.dispatch.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Escudo global de errores: convierte cada excepción en un {@link ApiResponse} con success = false
 * y un código HTTP que coincide con el error. Los controladores no usan try-catch.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 400: el cuerpo no cumple las validaciones del DTO (@Valid). Lista cada campo que falló. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidBody(MethodArgumentNotValidException ex) {
        Map<String, String> details = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            details.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "Los datos enviados son inválidos.", details);
    }

    /** 400: un dato es inválido según el contexto (validación hecha en el servicio). */
    @ExceptionHandler(InvalidRequestDataException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidData(InvalidRequestDataException ex) {
        String message = ex.hasCustomMessage() ? ex.getMessage() : "Los datos enviados son inválidos.";
        return build(HttpStatus.BAD_REQUEST, ex.getCode(), message, ex.getDetails());
    }

    /** 400: parámetros de ruta o de consulta que no cumplen sus validaciones. */
    @ExceptionHandler({HandlerMethodValidationException.class, ConstraintViolationException.class})
    public ResponseEntity<ApiResponse<Void>> handleInvalidParameters(Exception ex) {
        return build(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "Los parámetros enviados son inválidos.", null);
    }

    /** 400: JSON mal formado, tipo de dato incorrecto o parámetro obligatorio ausente. */
    @ExceptionHandler({HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public ResponseEntity<ApiResponse<Void>> handleMalformedRequest(Exception ex) {
        return build(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST",
                "La solicitud está mal formada o tiene un tipo de dato incorrecto.", null);
    }

    /** 401: no hay un token válido (también si falla al leer el actor dentro de un servicio). */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthorized(AuthenticationException ex) {
        return build(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Necesitas iniciar sesión para continuar.", null);
    }

    /** 403: la cuenta no tiene permiso sobre el recurso o la operación (rol o propiedad). */
    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<ApiResponse<Void>> handleForbidden(ForbiddenOperationException ex) {
        return build(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.getMessage(), null);
    }

    /** 403: Spring Security negó el acceso (por ejemplo, una regla de método). */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        return build(HttpStatus.FORBIDDEN, "FORBIDDEN", "No tienes permiso para realizar esta acción.", null);
    }

    /** 404: el recurso de negocio no existe. */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(ResourceNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", ex.getMessage(), null);
    }

    /** 404: la ruta no existe. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoRoute(NoResourceFoundException ex) {
        return build(HttpStatus.NOT_FOUND, "ROUTE_NOT_FOUND", "La ruta solicitada no existe.", null);
    }

    /** 405: método HTTP no soportado por la ruta. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
                "El método HTTP no está permitido en esta ruta.", null);
    }

    /** 409: se incumple una regla de negocio o una transición de estado. */
    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessRule(BusinessRuleException ex) {
        return build(HttpStatus.CONFLICT, ex.getCode(), ex.getMessage(), null);
    }

    /** 409: la base de datos rechazó la operación por una restricción (BD-05), por ejemplo una carrera entre dos peticiones. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrity(DataIntegrityViolationException ex,
                                                                 HttpServletRequest request) {
        log.warn("Restricción de base de datos violada en {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.CONFLICT, "DATA_INTEGRITY_VIOLATION",
                "La operación entra en conflicto con los datos existentes.", null);
    }

    /** 503: un servicio del que depende la operación no respondió a tiempo (RNF-12). El nombre del servicio solo va al log. */
    @ExceptionHandler(DependencyUnavailableException.class)
    public ResponseEntity<ApiResponse<Void>> handleDependencyUnavailable(DependencyUnavailableException ex) {
        log.warn("Dependencia no disponible: {} ({})", ex.getDependency(), ex.getMessage());
        return build(HttpStatus.SERVICE_UNAVAILABLE, "DEPENDENCY_UNAVAILABLE", ex.getMessage(), null);
    }

    /** 500: error no previsto. El detalle queda solo en el log; nunca se envía el stack trace al cliente. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Error no controlado en {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "Ocurrió un error inesperado. Intenta de nuevo más tarde.", null);
    }

    private ResponseEntity<ApiResponse<Void>> build(HttpStatus status, String code, String message,
                                                    Map<String, String> details) {
        return ResponseEntity.status(status).body(new ApiResponse<>(code, message, details));
    }
}
