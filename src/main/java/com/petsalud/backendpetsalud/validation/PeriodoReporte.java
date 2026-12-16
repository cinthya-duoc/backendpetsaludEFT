package com.petsalud.backendpetsalud.validation;

import java.time.LocalDate;

/** Rango inclusivo común a reportes; reserva el día siguiente como límite exclusivo de consulta. */
public final class PeriodoReporte {
    private static final LocalDate FECHA_MINIMA = LocalDate.of(1000, 1, 1);
    private static final LocalDate FECHA_MAXIMA = LocalDate.of(9999, 12, 30);

    private PeriodoReporte() {}

    public static void validar(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) {
            throw new IllegalArgumentException("Las fechas desde y hasta son obligatorias");
        }

        if (desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha desde no puede ser posterior a hasta");
        }

        if (desde.isBefore(FECHA_MINIMA) || hasta.isAfter(FECHA_MAXIMA)) {
            throw new IllegalArgumentException(
                    "El período debe estar entre 1000-01-01 y 9999-12-30");
        }
    }
}
