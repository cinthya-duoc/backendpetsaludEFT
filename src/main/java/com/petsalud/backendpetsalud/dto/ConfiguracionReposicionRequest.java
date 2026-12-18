package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Datos para definir el abastecimiento de un inventario.
 *
 * <p>Recibe identificadores, no entidades completas. El servicio comprobará que los recursos
 * existan.
 */
@Schema(description = "Regla de abastecimiento de un inventario")
public record ConfiguracionReposicionRequest(
        @NotNull(message = "El inventario es obligatorio")
                @Positive(message = "El identificador de inventario debe ser positivo")
                @Schema(
                        description = "ID interno del inventario por sucursal",
                        example = "10",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                Long inventarioId,
        @NotNull(message = "El proveedor es obligatorio")
                @Positive(message = "El identificador de proveedor debe ser positivo")
                @Schema(
                        description = "ID de un proveedor registrado",
                        example = "3",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                Long proveedorId,
        @NotNull(message = "La cantidad de reposición es obligatoria")
                @Min(value = 1, message = "La cantidad de reposición debe ser al menos 1")
                @Max(value = 100000, message = "La cantidad de reposición no puede superar 100000")
                @Schema(
                        description = "Unidades que tendrá cada pedido generado",
                        example = "20",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                Integer cantidadReposicion) {}
