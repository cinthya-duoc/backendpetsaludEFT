package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.Notificacion;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.*;

/** No admite identificadores, destinatario ni relaciones de avisos automáticos. */
@Schema(description = "Aviso interno manual enviado por ADMIN")
public record NotificacionRequest(
        @NotBlank
                @Size(max = 500)
                @Pattern(regexp = Patrones.TEXTO_SEGURO)
                @Schema(
                        example = "Campana de adopcion este sabado",
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String mensaje,
        @NotBlank
                @Pattern(regexp = "^(Promoción|Adopción|Recordatorio|Evento)$")
                @Schema(
                        example = "Adopción",
                        allowableValues = {"Promoción", "Adopción", "Recordatorio", "Evento"},
                        requiredMode = Schema.RequiredMode.REQUIRED)
                String tipo) {
    public Notificacion toEntity() {
        return Notificacion.builder().mensaje(mensaje).tipo(tipo).build();
    }
}
