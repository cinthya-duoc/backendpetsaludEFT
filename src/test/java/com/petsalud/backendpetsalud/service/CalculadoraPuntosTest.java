package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

/**
 * Comprueba la regla de puntos sin iniciar la aplicación. Cada caso parametrizado identifica el
 * importe y su resultado.
 */
class CalculadoraPuntosTest {

    private final CalculadoraPuntos calculadora = new CalculadoraPuntos();

    @ParameterizedTest(name = "Compra de {0}: obtiene {1} puntos")
    @CsvSource({
        "0.00, 0",
        "999.99, 0",
        "1000.00, 1",
        "1999.99, 1",
        "2000.00, 2",
        "2500.00, 2",
        "9999999.99, 9999",
        "10000000.00, 10000",
        "10001000.00, 10000",
        "999999999999999999999999.00, 10000"
    })
    void calculaPuntosRespetandoUmbralesYLimite(String importe, int puntosEsperados) {
        int resultado = calculadora.calcular(new BigDecimal(importe));

        assertEquals(puntosEsperados, resultado);
    }

    @ParameterizedTest(name = "Importe equivalente {0}: obtiene 1 punto")
    @ValueSource(strings = {"1000", "1000.0", "1000.00", "1000.000"})
    void admiteDistintasEscalasSinCambiarElValor(String importe) {
        /*
         * Los ceros decimales adicionales no requieren redondear
         * el valor monetario y deben aceptarse.
         */
        assertEquals(1, calculadora.calcular(new BigDecimal(importe)));
    }

    @Test
    void rechazaUnTotalNulo() {
        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> calculadora.calcular(null));

        assertEquals("El total es obligatorio para calcular puntos", error.getMessage());
    }

    @ParameterizedTest(name = "Rechaza el importe negativo {0}")
    @ValueSource(strings = {"-0.01", "-1000.00"})
    void rechazaImportesNegativos(String importe) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> calculadora.calcular(new BigDecimal(importe)));

        assertEquals("El total no puede ser negativo", error.getMessage());
    }

    @ParameterizedTest(name = "Rechaza fracciones de centavo: {0}")
    @ValueSource(strings = {"0.001", "999.999", "1000.001"})
    void rechazaImportesQueRequeririanRedondeo(String importe) {
        /*
         * El cálculo no debe redondear 999.999 a 1000.00
         * y conceder un punto que no corresponde.
         */
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> calculadora.calcular(new BigDecimal(importe)));

        assertEquals("El total no puede contener fracciones de centavo", error.getMessage());
    }
}
