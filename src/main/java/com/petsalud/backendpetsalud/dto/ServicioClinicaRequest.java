package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.ServicioClinica;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/**
 * Datos admitidos para crear un servicio. El servidor asigna el identificador y el estado activo.
 */
@Schema(description = "Nuevo servicio del catálogo de la clínica")
public record ServicioClinicaRequest(
        @NotBlank
                @Size(max = 100)
                @Pattern(regexp = Patrones.TEXTO_SEGURO)
                @Schema(example = "Consulta general", requiredMode = Schema.RequiredMode.REQUIRED)
                String nombre,
        @Size(max = 500)
                @Pattern(regexp = Patrones.TEXTO_SEGURO)
                @Schema(example = "Atencion veterinaria general")
                String descripcion,
        @NotNull
                @DecimalMin(value = "0.0", inclusive = false)
                @Digits(integer = 7, fraction = 2)
                @Schema(
                        description = "Precio positivo con máximo dos decimales",
                        example = "15000.00",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                BigDecimal precio) {
    // Copia únicamente los campos admitidos; el servicio asigna el estado.
    public ServicioClinica toEntity() {
        return ServicioClinica.builder()
                .nombre(nombre)
                .descripcion(descripcion)
                .precio(precio)
                .build();
    }
}
