package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import org.springframework.hateoas.server.core.Relation;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Presenta la fecha completa y los resultados de cada día con compras. */
@Relation(itemRelation = "tendencia", collectionRelation = "tendencias")
@Schema(description = "Resumen diario de compras de productos")
public record TendenciaCompraResponse(
        @Schema(example = "2026-12-13") LocalDate fecha,
        @Schema(description = "Ventas distintas del día", example = "2") Long numeroVentas,
        @Schema(description = "Unidades vendidas en el día", example = "4") Long unidadesVendidas,
        @Schema(description = "Suma de subtotales históricos del día", example = "4000.00")
                BigDecimal importeVendido) {

    public static TendenciaCompraResponse desde(TendenciaCompraResumen resumen) {
        return new TendenciaCompraResponse(
                LocalDate.of(resumen.getAnio(), resumen.getMes(), resumen.getDia()),
                resumen.getNumeroVentas(),
                resumen.getUnidadesVendidas(),
                resumen.getImporteVendido());
    }
}
