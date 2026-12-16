package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Una línea de la compra: producto y unidades solicitadas.
 *
 * <p>No recibe precio ni subtotal. El servidor consultará el precio del producto.
 */
@Schema(description = "Producto y cantidad solicitada en una venta")
public record DetalleVentaRequest(
        @NotNull(message = "El producto es obligatorio")
                @Positive(message = "El identificador de producto debe ser positivo")
                @Schema(example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
                Long productoId,
        @NotNull(message = "La cantidad es obligatoria")
                @Min(value = 1, message = "La cantidad debe ser al menos 1")
                @Max(value = 100000, message = "La cantidad no puede superar 100000")
                @Schema(example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
                Integer cantidad) {}
