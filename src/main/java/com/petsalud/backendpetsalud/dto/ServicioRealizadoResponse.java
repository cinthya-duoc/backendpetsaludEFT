package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.ServicioRealizado;

import io.swagger.v3.oas.annotations.media.Schema;

import org.springframework.hateoas.server.core.Relation;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Expone la atención sin incluir cuentas completas ni datos de contacto. Los importes y fechas
 * proceden del registro histórico.
 */
@Relation(itemRelation = "servicio-realizado", collectionRelation = "servicios-realizados")
@Schema(description = "Servicio realizado con su importe histórico")
public record ServicioRealizadoResponse(
        Long id,
        Long citaId,
        Long servicioId,
        String nombreServicio,
        BigDecimal importeAplicado,
        LocalDateTime fechaAtencion,
        LocalDateTime fechaRegistro) {
    public static ServicioRealizadoResponse desde(ServicioRealizado registro) {
        return new ServicioRealizadoResponse(
                registro.getId(),
                registro.getCita().getId(),
                registro.getServicio().getId(),
                registro.getServicio().getNombre(),
                registro.getImporteAplicado(),
                registro.getFechaAtencion(),
                registro.getFechaRegistro());
    }
}
