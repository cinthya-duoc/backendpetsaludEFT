package com.petsalud.backendpetsalud.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Centraliza la regla de puntos por compras.
 *
 * <p>Regla del proyecto: - Un punto por cada 1000 unidades monetarias completas. - Máximo 10000
 * puntos por compra. - No redondea hacia arriba los importes incompletos.
 *
 * <p>Esta clase solo calcula: no guarda recompensas ni modifica ventas.
 */
@Component
public class CalculadoraPuntos {

    private static final BigDecimal IMPORTE_POR_PUNTO = new BigDecimal("1000.00");

    private static final BigDecimal MAXIMO_PUNTOS = new BigDecimal("10000");

    /**
     * Calcula los puntos correspondientes al total de una compra.
     *
     * <p>Un importe cero devuelve cero puntos. Los importes nulos, negativos o con fracciones
     * inferiores a un centavo se rechazan.
     */
    public int calcular(BigDecimal total) {
        if (total == null) {
            throw new IllegalArgumentException("El total es obligatorio para calcular puntos");
        }

        if (total.signum() < 0) {
            throw new IllegalArgumentException("El total no puede ser negativo");
        }

        BigDecimal importe;

        try {
            /*
             * Admite distintas escalas, como 1000 o 1000.000,
             * siempre que no requieran redondear el valor.
             */
            importe = total.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException error) {
            throw new IllegalArgumentException(
                    "El total no puede contener fracciones de centavo", error);
        }

        // DOWN descarta la parte incompleta: 2500 produce 2 puntos.
        BigDecimal puntos = importe.divide(IMPORTE_POR_PUNTO, 0, RoundingMode.DOWN);

        // Aplica el límite antes de convertir a Integer.
        return puntos.min(MAXIMO_PUNTOS).intValueExact();
    }
}
