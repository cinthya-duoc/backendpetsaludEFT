package com.petsalud.backendpetsalud.dto;

import java.math.BigDecimal;

/**
 * Resultado de la consulta agrupada de servicios realizados. Los nombres coinciden con los alias de
 * la consulta.
 */
public interface ServicioDemandadoResumen {

    Long getServicioId();

    String getNombre();

    // Cada registro representa una prestación del servicio.
    Long getCantidadRealizada();

    // Una cita puede incluir servicios distintos.
    Long getNumeroCitas();

    // Suma de importes aplicados, no del precio actual del catálogo.
    BigDecimal getImporteTotal();
}
