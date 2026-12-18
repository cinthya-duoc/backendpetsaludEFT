package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Datos para registrar un producto en el inventario de una sede.
 *
 * <p>La sucursal se recibe en la ruta. El servicio buscará las entidades correspondientes a los
 * IDs.
 */
@Schema(description = "Existencias iniciales de un producto en una sucursal")
public record InventarioSucursalRequest(
        @NotNull(message = "El identificador del producto es obligatorio")
                @Positive(message = "El identificador del producto debe ser positivo")
                @Schema(
                        description = "Identificador de un producto existente",
                        example = "1",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                Long productoId,
        @NotNull(message = "El stock es obligatorio")
                @Min(value = 0, message = "El stock no puede ser negativo")
                @Max(value = 100000, message = "El stock no puede superar 100000")
                @Schema(
                        description = "Cantidad disponible inicialmente en esta sede",
                        example = "20",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                Integer stock,
        @NotNull(message = "El umbral de reposición es obligatorio")
                @Min(value = 0, message = "El umbral no puede ser negativo")
                @Max(value = 100000, message = "El umbral no puede superar 100000")
                @Schema(
                        description =
                                "Se requiere reposición cuando el stock "
                                        + "queda por debajo de este valor",
                        example = "5",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                Integer umbralReposicion) {}
