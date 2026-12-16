package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import org.springframework.http.HttpStatus;

import java.time.Instant;

/**
 * Mantiene el formato común de errores y documenta sus campos en OpenAPI. Las anotaciones no
 * cambian cómo se construye la respuesta.
 */
@Schema(description = "Respuesta de error con fecha, código HTTP, mensaje y ruta")
public record ErrorResponse(
        @Schema(
                        description = "Instante del error en UTC, con formato ISO 8601",
                        type = "string",
                        format = "date-time",
                        example = "2027-01-20T13:00:00Z")
                String timestamp,
        @Schema(description = "Código de estado HTTP de la respuesta", example = "400") int status,
        @Schema(description = "Nombre del estado HTTP", example = "Bad Request") String error,
        @Schema(
                        description =
                                "Explicación del error. El contenido depende "
                                        + "de la validación o del control de seguridad aplicado",
                        example = "Solicitud mal formada")
                String message,
        @Schema(description = "Ruta solicitada que produjo el error", example = "/api/citas")
                String path) {

    // Conservamos la creación del error con el instante y estado reales.
    public static ErrorResponse of(HttpStatus status, String message, String path) {

        return new ErrorResponse(
                Instant.now().toString(), status.value(), status.getReasonPhrase(), message, path);
    }
}
