package com.petsalud.backendpetsalud.exception;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

/**
 * Traductor central de errores: convierte las excepciones de controllers y services en respuestas
 * JSON con el código HTTP correcto (400, 401, 403, 409, 429, 500). Spring elige el método cuyo tipo
 * de excepción sea el MÁS específico, sin importar el orden.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @Autowired private ActividadSospechosaService actividadSospechosa;

    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<ErrorResponse> recursoNoEncontrado(
            RecursoNoEncontradoException ex, HttpServletRequest req) {
        return respuesta(HttpStatus.NOT_FOUND, ex.getMessage(), req);
    }

    // 409: email duplicado en el registro
    @ExceptionHandler(EmailDuplicadoException.class)
    public ResponseEntity<ErrorResponse> emailDuplicado(
            EmailDuplicadoException ex, HttpServletRequest req) {
        return respuesta(HttpStatus.CONFLICT, ex.getMessage(), req);
    }

    // 429: demasiados intentos fallidos de login (cuenta bloqueada 15 minutos)
    @ExceptionHandler(CuentaBloqueadaException.class)
    public ResponseEntity<ErrorResponse> cuentaBloqueada(
            CuentaBloqueadaException ex, HttpServletRequest req) {
        return respuesta(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage(), req);
    }

    // 401: login con email o clave incorrectos (mensaje genérico a propósito)
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> credenciales(
            BadCredentialsException ex, HttpServletRequest req) {
        return respuesta(HttpStatus.UNAUTHORIZED, "Email o contraseña incorrectos", req);
    }

    // 403: @PreAuthorize rechazó el acceso (por rol o porque el recurso es de otra persona)
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> sinPermiso(
            AccessDeniedException ex, HttpServletRequest req) {
        actividadSospechosa.registrarAccesoDenegado(req);
        return respuesta(HttpStatus.FORBIDDEN, "No tiene permisos para este recurso", req);
    }

    // 400: un @RequestBody con @Valid no cumplió las reglas
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> validacionBody(
            MethodArgumentNotValidException ex, HttpServletRequest req) {
        String detalle =
                ex.getBindingResult().getFieldErrors().stream()
                        .map(e -> e.getField() + ": " + e.getDefaultMessage())
                        .collect(Collectors.joining("; "));
        return respuesta(HttpStatus.BAD_REQUEST, detalle, req);
    }

    // 400: un @RequestParam con anotaciones (@Pattern, @Min...) no cumplió las reglas
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> validacionParametros(
            HandlerMethodValidationException ex, HttpServletRequest req) {
        String detalle =
                ex.getAllValidationResults().stream()
                        .flatMap(
                                r ->
                                        r.getResolvableErrors().stream()
                                                .map(
                                                        e ->
                                                                r.getMethodParameter()
                                                                                .getParameterName()
                                                                        + ": "
                                                                        + e.getDefaultMessage()))
                        .collect(Collectors.joining("; "));
        return respuesta(HttpStatus.BAD_REQUEST, detalle, req);
    }

    // 400: JSON mal escrito, parámetro faltante o de tipo incorrecto
    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MissingServletRequestParameterException.class,
        MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ErrorResponse> solicitudMalFormada(Exception ex, HttpServletRequest req) {
        return respuesta(HttpStatus.BAD_REQUEST, "Solicitud mal formada", req);
    }

    // 400: datos inválidos (por ejemplo, "Usuario no encontrado")
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> datosInvalidos(
            IllegalArgumentException ex, HttpServletRequest req) {
        return respuesta(HttpStatus.BAD_REQUEST, ex.getMessage(), req);
    }

    // 406: Accept solicita un formato que el endpoint no puede producir.
    // La petición se rechaza antes de ejecutar el controlador o modificar datos.
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ErrorResponse> formatoNoAceptable(
            org.springframework.web.HttpMediaTypeNotAcceptableException ex,
            HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(
                        ErrorResponse.of(
                                HttpStatus.NOT_ACCEPTABLE,
                                "Formato de respuesta no admitido. Revisa el encabezado Accept",
                                req.getRequestURI()));
    }

    // 405: la ruta existe, pero no permite el método HTTP enviado.
    // El encabezado Allow informa los métodos admitidos sin ejecutar la operación.
    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> metodoNoPermitido(
            org.springframework.web.HttpRequestMethodNotSupportedException ex,
            HttpServletRequest req) {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        if (ex.getSupportedHttpMethods() != null) {
            headers.setAllow(ex.getSupportedHttpMethods());
        }
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .headers(headers)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(
                        ErrorResponse.of(
                                HttpStatus.METHOD_NOT_ALLOWED,
                                "Método HTTP no permitido para esta ruta. Revisa el encabezado"
                                        + " Allow",
                                req.getRequestURI()));
    }

    // 415: el cliente envía un Content-Type que el endpoint no admite.
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> contenidoNoAdmitido(
            org.springframework.web.HttpMediaTypeNotSupportedException ex, HttpServletRequest req) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(
                        ErrorResponse.of(
                                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                                "Tipo de contenido no admitido. Utiliza application/json",
                                req.getRequestURI()));
    }

    // 500: cualquier otro error. Se usa solo si ningún otro calza. Registra el detalle en el log,
    // pero no lo muestra al cliente
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> errorInterno(Exception ex, HttpServletRequest req) {
        log.error("Error no controlado en {}", req.getRequestURI(), ex);
        return respuesta(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servidor", req);
    }

    /** Arma la respuesta con el formato común ErrorResponse. */
    private ResponseEntity<ErrorResponse> respuesta(
            HttpStatus status, String mensaje, HttpServletRequest req) {
        // Los errores usan JSON convencional incluso cuando el recurso solicitado usa HAL.
        return ResponseEntity.status(status)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(ErrorResponse.of(status, mensaje, req.getRequestURI()));
    }
}
