package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.SeguimientoSalud;
import com.petsalud.backendpetsalud.entity.TipoSeguimientoSalud;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.*;

import java.time.LocalDate;

/**
 * Datos permitidos para programar una atención. El expediente se indica en la ruta y la fecha de
 * creación la asigna el servidor.
 */
@Schema(description = "Programación de un control o desparasitación")
public record SeguimientoSaludRequest(
        @NotNull(message = "El tipo de seguimiento es obligatorio")
                @Schema(
                        description = "Atención que se desea recordar",
                        example = "CONTROL_MEDICO",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                TipoSeguimientoSalud tipo,
        @NotNull(message = "La fecha programada es obligatoria")
                @FutureOrPresent(message = "La fecha programada no puede ser pasada")
                @Schema(
                        description = "Día de la atención pendiente, desde hoy",
                        example = "2026-12-20",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                LocalDate fechaProgramada,
        @NotBlank(message = "El motivo es obligatorio")
                @Size(max = 500)
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "El motivo contiene caracteres no permitidos")
                @Schema(example = "Control preventivo", requiredMode = Schema.RequiredMode.REQUIRED)
                String motivo) {

    // Copia solo los campos que puede proporcionar el cliente.
    public SeguimientoSalud toEntity() {
        return SeguimientoSalud.builder()
                .tipo(tipo)
                .fechaProgramada(fechaProgramada)
                .motivo(motivo)
                .build();
    }
}
