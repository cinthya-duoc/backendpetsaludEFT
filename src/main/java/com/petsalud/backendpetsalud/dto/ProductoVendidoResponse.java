package com.petsalud.backendpetsalud.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import org.springframework.hateoas.server.core.Relation;

import java.math.BigDecimal;

/** Respuesta pública del reporte. Separa la proyección del repositorio del contrato HTTP. */
@Relation(itemRelation = "producto-vendido", collectionRelation = "productos-vendidos")
@Schema(description = "Resumen de ventas de un producto en el período")
public record ProductoVendidoResponse(
        @Schema(description = "Identificador del producto", example = "1") Long productoId,
        @Schema(description = "Nombre actual del producto", example = "Alimento") String nombre,
        @Schema(description = "Cantidad total de unidades vendidas", example = "4")
                Long unidadesVendidas,
        @Schema(description = "Número de ventas que incluyen el producto", example = "2")
                Long numeroVentas,
        @Schema(description = "Suma de los subtotales históricos", example = "4000.00")
                BigDecimal importeVendido) {

    public static ProductoVendidoResponse desde(ProductoVendidoResumen resumen) {
        return new ProductoVendidoResponse(
                resumen.getProductoId(),
                resumen.getNombre(),
                resumen.getUnidadesVendidas(),
                resumen.getNumeroVentas(),
                resumen.getImporteVendido());
    }
}
