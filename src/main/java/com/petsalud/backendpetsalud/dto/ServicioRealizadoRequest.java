package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Identifica la cita y el servicio realizado. El servidor obtiene el precio, el titular y las
 * fechas.
 */
@Schema(description = "Registro de un servicio en una cita completada")
public record ServicioRealizadoRequest(
        @NotNull @Positive @Schema(example = "5", requiredMode = Schema.RequiredMode.REQUIRED)
                Long citaId,
        @NotNull @Positive @Schema(example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
                Long servicioId) {}
