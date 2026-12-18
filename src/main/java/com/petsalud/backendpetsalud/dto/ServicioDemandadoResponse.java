package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import org.springframework.hateoas.server.core.Relation;

import java.math.BigDecimal;

/** Contrato público del reporte, separado de la proyección JPA. */
@Relation(itemRelation = "servicio-demandado", collectionRelation = "servicios-demandados")
@Schema(description = "Demanda de un servicio durante el período")
public record ServicioDemandadoResponse(
        @Schema(example = "1") Long servicioId,
        @Schema(example = "Consulta general EFT") String nombre,
        @Schema(description = "Prestaciones registradas", example = "1") Long cantidadRealizada,
        @Schema(description = "Citas distintas con el servicio", example = "1") Long numeroCitas,
        @Schema(description = "Suma de importes históricos", example = "15000.00")
                BigDecimal importeTotal) {
    public static ServicioDemandadoResponse desde(ServicioDemandadoResumen resumen) {
        return new ServicioDemandadoResponse(
                resumen.getServicioId(),
                resumen.getNombre(),
                resumen.getCantidadRealizada(),
                resumen.getNumeroCitas(),
                resumen.getImporteTotal());
    }
}
