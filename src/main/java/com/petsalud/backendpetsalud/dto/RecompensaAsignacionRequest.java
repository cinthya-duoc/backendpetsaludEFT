package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.Recompensa;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.*;

/** La asignación requiere puntos positivos; una recompensa ya canjeada puede quedar en cero. */
public record RecompensaAsignacionRequest(
        @NotNull @Min(1) @Max(10000) @Schema(example = "100") Integer puntos,
        @Size(max = 200) @Pattern(regexp = Patrones.TEXTO_SEGURO) String descripcion) {
    public Recompensa toEntity() {
        return Recompensa.builder().puntos(puntos).descripcion(descripcion).build();
    }
}
