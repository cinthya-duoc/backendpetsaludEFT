package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.repository.ServicioRealizadoRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

/** Valida el período antes de acceder al repositorio. */
@ExtendWith(MockitoExtension.class)
class ReporteServiciosServiceTest {
    @Mock private ServicioRealizadoRepository repositorio;

    @ParameterizedTest
    @CsvSource({
        "2026-11-01,2026-11-30,2026-12-01",
        "2028-02-29,2028-02-29,2028-03-01",
        "9999-12-30,9999-12-30,9999-12-31"
    })
    void incluyeElUltimoDiaSinDesbordamiento(String inicio, String fin, String exclusivo) {
        var desde = LocalDate.parse(inicio);
        var hasta = LocalDate.parse(fin);
        var limite = LocalDate.parse(exclusivo);
        when(repositorio.resumirServiciosDemandados(desde.atStartOfDay(), limite.atStartOfDay()))
                .thenReturn(List.of());
        assertTrue(new ReporteServiciosService(repositorio).consultar(desde, hasta).isEmpty());
        verify(repositorio).resumirServiciosDemandados(desde.atStartOfDay(), limite.atStartOfDay());
    }

    @Test
    void rechazaFechasAusentes() {
        var servicio = new ReporteServiciosService(repositorio);
        var fecha = LocalDate.of(2026, 11, 1);
        assertAll(
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.consultar(null, fecha)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.consultar(fecha, null)));
        verifyNoInteractions(repositorio);
    }

    @ParameterizedTest
    @CsvSource({"2026-12-01,2026-11-01", "0999-12-31,1000-01-01", "9999-12-30,9999-12-31"})
    void rechazaPeriodosInvalidos(String desde, String hasta) {
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        new ReporteServiciosService(repositorio)
                                .consultar(LocalDate.parse(desde), LocalDate.parse(hasta)));
        verifyNoInteractions(repositorio);
    }
}
