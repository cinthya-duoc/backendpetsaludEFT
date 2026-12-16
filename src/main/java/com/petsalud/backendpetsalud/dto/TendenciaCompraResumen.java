package com.petsalud.backendpetsalud.dto;

import java.math.BigDecimal;

/**
 * Resultado de las compras agrupadas por día. Los nombres coinciden con los alias de la consulta.
 */
public interface TendenciaCompraResumen {

    Integer getAnio();

    Integer getMes();

    Integer getDia();

    // Cuenta cada venta una sola vez, aunque tenga varios productos.
    Long getNumeroVentas();

    // Suma las cantidades de todos los detalles del día.
    Long getUnidadesVendidas();

    // Suma los subtotales históricos, no los precios actuales.
    BigDecimal getImporteVendido();
}
