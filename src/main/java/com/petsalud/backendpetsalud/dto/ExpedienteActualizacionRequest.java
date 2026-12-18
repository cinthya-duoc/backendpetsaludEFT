package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Define los únicos campos modificables del registro clínico. Los tres son obligatorios porque PUT
 * reemplaza este contenido completo.
 */
@Schema(description = "Contenido clínico que se permite actualizar")
public record ExpedienteActualizacionRequest(
        @NotBlank(message = "La descripción es obligatoria")
                @Size(max = 1000)
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "La descripción contiene caracteres no permitidos")
                @Schema(
                        example = "Control de seguimiento",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String descripcion,
        @NotBlank(message = "El diagnóstico es obligatorio")
                @Size(max = 1000)
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "El diagnóstico contiene caracteres no permitidos")
                @Schema(example = "Paciente estable", requiredMode = Schema.RequiredMode.REQUIRED)
                String diagnostico,
        @NotBlank(message = "El tratamiento es obligatorio")
                @Size(max = 1000)
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "El tratamiento contiene caracteres no permitidos")
                @Schema(
                        example = "Mantener controles preventivos",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String tratamiento) {}
