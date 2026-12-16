package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.RegistroVacunacion;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.*;

import java.time.LocalDate;

/**
 * Datos permitidos para registrar una vacunación.
 *
 * <p>No recibe ID ni relaciones completas. El expediente se identifica mediante la ruta del
 * controlador.
 */
@Schema(description = "Datos de una vacuna aplicada")
public record RegistroVacunacionRequest(
        @NotBlank(message = "El nombre de la vacuna es obligatorio")
                @Size(max = 100)
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "La vacuna contiene caracteres no permitidos")
                @Schema(
                        description = "Nombre de la vacuna aplicada",
                        example = "Antirrabica",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String vacuna,
        @Size(max = 100)
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "El lote contiene caracteres no permitidos")
                @Schema(description = "Lote opcional de la vacuna", example = "LOTE123")
                String lote,
        @NotNull(message = "La fecha de aplicación es obligatoria")
                @PastOrPresent(message = "La fecha de aplicación no puede ser futura")
                @Schema(
                        description = "Día de aplicación, igual o anterior a hoy",
                        example = "2026-12-01",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                LocalDate fechaAplicacion,
        @Schema(
                        description =
                                """
                                Fecha opcional de la próxima dosis.
                                Debe ser posterior a la aplicación.
                                Puede estar vencida en un registro histórico.
                                """,
                        example = "2027-12-01")
                LocalDate proximaDosis,
        @Size(max = 500)
                @Pattern(
                        regexp = Patrones.TEXTO_SEGURO,
                        message = "Las observaciones contienen caracteres no permitidos")
                @Schema(
                        description = "Observaciones opcionales",
                        example = "Aplicacion sin incidentes")
                String observaciones) {

    /** Copia solo los campos del formulario. El servicio asignará el expediente existente. */
    public RegistroVacunacion toEntity() {
        return RegistroVacunacion.builder()
                .vacuna(vacuna)
                .lote(lote)
                .fechaAplicacion(fechaAplicacion)
                .proximaDosis(proximaDosis)
                .observaciones(observaciones)
                .build();
    }
}
