package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Datos del canje: solo la cantidad, el saldo siempre se consulta en el servidor. */
public class CanjeRecompensaRequest {
    @NotNull @Min(1) @Max(10000)
    @Schema(description = "Puntos que se descontarán del saldo de esta recompensa", example = "40",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer puntos;

    public CanjeRecompensaRequest() {}
    public CanjeRecompensaRequest(Integer puntos) { this.puntos = puntos; }
    public Integer getPuntos() { return puntos; }
    public void setPuntos(Integer puntos) { this.puntos = puntos; }
    // Conserva el acceso usado por los servicios y controladores existentes.
    public Integer puntos() { return puntos; }
}
