package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.ResultadoLaboratorio;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.*;

import java.time.LocalDate;

/**
 * Datos permitidos para registrar un resultado. El expediente se indica en la ruta, no dentro del
 * cuerpo.
 */
@Schema(description = "Datos de un resultado de laboratorio")
public record ResultadoLaboratorioRequest(
        @NotBlank(message = "El nombre del examen es obligatorio")
                @Size(max = 150)
                @Pattern(regexp = Patrones.TEXTO_SEGURO)
                @Schema(example = "Hemograma", requiredMode = Schema.RequiredMode.REQUIRED)
                String examen,
        @NotBlank(message = "El laboratorio es obligatorio")
                @Size(max = 150)
                @Pattern(regexp = Patrones.TEXTO_SEGURO)
                @Schema(
                        example = "Laboratorio Central",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String laboratorio,
        @NotNull(message = "La fecha de toma de muestra es obligatoria")
                @PastOrPresent(message = "La fecha de toma de muestra no puede ser futura")
                @Schema(example = "2026-12-12", requiredMode = Schema.RequiredMode.REQUIRED)
                LocalDate fechaMuestra,
        @NotNull(message = "La fecha del resultado es obligatoria")
                @PastOrPresent(message = "La fecha del resultado no puede ser futura")
                @Schema(
                        description = "Debe ser igual o posterior a la muestra",
                        example = "2026-12-13",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                LocalDate fechaResultado,
        @NotBlank(message = "El resultado es obligatorio")
                @Size(max = 2000)
                @Pattern(regexp = Patrones.TEXTO_SEGURO)
                @Schema(
                        example = "Valores dentro de los rangos informados",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String resultado,
        @Size(max = 1000)
                @Pattern(regexp = Patrones.TEXTO_SEGURO)
                @Schema(example = "Revisado por el veterinario")
                String observaciones) {

    // Copia solo los campos admitidos; el servicio asigna el expediente.
    public ResultadoLaboratorio toEntity() {
        return ResultadoLaboratorio.builder()
                .examen(examen)
                .laboratorio(laboratorio)
                .fechaMuestra(fechaMuestra)
                .fechaResultado(fechaResultado)
                .resultado(resultado)
                .observaciones(observaciones)
                .build();
    }
}
