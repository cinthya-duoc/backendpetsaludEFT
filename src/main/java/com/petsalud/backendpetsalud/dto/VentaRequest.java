package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Datos para registrar una venta en una sucursal.
 *
 * <p>El controlador comprobará quién puede comprar para el usuario. El servicio validará
 * existencias y calculará los importes.
 */
@Schema(description = "Solicitud de venta de productos por sucursal")
public record VentaRequest(
        @NotNull(message = "El usuario es obligatorio")
                @Positive(message = "El identificador de usuario debe ser positivo")
                @Schema(example = "3", requiredMode = Schema.RequiredMode.REQUIRED)
                Long usuarioId,
        @NotNull(message = "La sucursal es obligatoria")
                @Positive(message = "El identificador de sucursal debe ser positivo")
                @Schema(example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
                Long sucursalId,

        /*
         * La compra debe tener entre 1 y 100 líneas.
         * @NotNull impide elementos nulos dentro de la lista.
         * @Valid ejecuta las restricciones de cada detalle.
         */
        @NotEmpty(message = "La venta requiere al menos un detalle")
                @Size(max = 100, message = "La venta admite hasta 100 detalles")
                @Schema(
                        description = "Productos y cantidades solicitadas",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                List<@NotNull @Valid DetalleVentaRequest> detalles) {}
