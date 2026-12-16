package com.petsalud.backendpetsalud.dto;

import java.math.BigDecimal;

/**
 * Resultado de la consulta agrupada de productos vendidos.
 *
 * <p>Spring Data implementa esta interfaz utilizando los alias definidos en la consulta del
 * repositorio.
 */
public interface ProductoVendidoResumen {

    Long getProductoId();

    String getNombre();

    // Suma de cantidades, no número de líneas de detalle.
    Long getUnidadesVendidas();

    // Número de ventas distintas que contienen el producto.
    Long getNumeroVentas();

    // Suma de subtotales históricos, sin usar el precio actual.
    BigDecimal getImporteVendido();
}
