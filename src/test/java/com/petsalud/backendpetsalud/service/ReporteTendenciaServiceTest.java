package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.dto.TendenciaCompraResumen;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.DetalleVentaRepository;
import com.petsalud.backendpetsalud.repository.SucursalRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

/**
 * Prueba las reglas del servicio de tendencias. La agrupación SQL se comprueba en las pruebas del
 * repositorio.
 */
@ExtendWith(MockitoExtension.class)
class ReporteTendenciaServiceTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 12, 1);

    private static final LocalDate HASTA = LocalDate.of(2026, 12, 31);

    @Mock private DetalleVentaRepository detalleVentaRepository;

    @Mock private SucursalRepository sucursalRepository;

    private ReporteProductosService servicio;

    @BeforeEach
    void prepararServicio() {
        servicio = new ReporteProductosService(detalleVentaRepository, sucursalRepository);
    }

    @Test
    void consultaTodasLasSucursalesIncluyendoElUltimoDia() {
        TendenciaCompraResumen resumen = mock(TendenciaCompraResumen.class);

        List<TendenciaCompraResumen> esperado = List.of(resumen);

        when(detalleVentaRepository.resumirTendenciaDiaria(
                        DESDE.atStartOfDay(), HASTA.plusDays(1).atStartOfDay(), null))
                .thenReturn(esperado);

        var resultado = servicio.consultarTendencia(DESDE, HASTA, null);

        assertSame(esperado, resultado);

        verify(detalleVentaRepository)
                .resumirTendenciaDiaria(
                        DESDE.atStartOfDay(), HASTA.plusDays(1).atStartOfDay(), null);

        verifyNoInteractions(sucursalRepository);
    }

    @Test
    void filtraPorSucursalDespuesDeComprobarSuExistencia() {
        when(sucursalRepository.existsById(2L)).thenReturn(true);

        when(detalleVentaRepository.resumirTendenciaDiaria(
                        DESDE.atStartOfDay(), HASTA.plusDays(1).atStartOfDay(), 2L))
                .thenReturn(List.of());

        var resultado = servicio.consultarTendencia(DESDE, HASTA, 2L);

        assertTrue(resultado.isEmpty());

        // La sucursal debe validarse antes de consultar sus ventas.
        var orden = inOrder(sucursalRepository, detalleVentaRepository);

        orden.verify(sucursalRepository).existsById(2L);
        orden.verify(detalleVentaRepository)
                .resumirTendenciaDiaria(DESDE.atStartOfDay(), HASTA.plusDays(1).atStartOfDay(), 2L);
    }

    @Test
    void permiteConsultarUnSoloDia() {
        LocalDate dia = LocalDate.of(2026, 12, 13);

        when(detalleVentaRepository.resumirTendenciaDiaria(
                        dia.atStartOfDay(), dia.plusDays(1).atStartOfDay(), null))
                .thenReturn(List.of());

        assertTrue(servicio.consultarTendencia(dia, dia, null).isEmpty());

        verify(detalleVentaRepository)
                .resumirTendenciaDiaria(dia.atStartOfDay(), dia.plusDays(1).atStartOfDay(), null);
    }

    @ParameterizedTest(name = "Desde={0}, hasta={1}: fin exclusivo={2}")
    @CsvSource({"2028-02-29, 2028-02-29, 2028-03-01", "9999-12-30, 9999-12-30, 9999-12-31"})
    void convierteCorrectamenteLosLimitesDelCalendario(
            String inicio, String fin, String finExclusivo) {
        LocalDate desde = LocalDate.parse(inicio);
        LocalDate hasta = LocalDate.parse(fin);
        LocalDate limite = LocalDate.parse(finExclusivo);

        when(detalleVentaRepository.resumirTendenciaDiaria(
                        desde.atStartOfDay(), limite.atStartOfDay(), null))
                .thenReturn(List.of());

        servicio.consultarTendencia(desde, hasta, null);

        verify(detalleVentaRepository)
                .resumirTendenciaDiaria(desde.atStartOfDay(), limite.atStartOfDay(), null);
    }

    @Test
    void rechazaFechasAusentesAntesDeConsultarLaBase() {
        assertAll(
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.consultarTendencia(null, HASTA, null)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.consultarTendencia(DESDE, null, null)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.consultarTendencia(null, null, null)));

        verificarSinConsultas();
    }

    @Test
    void rechazaUnPeriodoInvertido() {
        assertThrows(
                IllegalArgumentException.class,
                () -> servicio.consultarTendencia(HASTA, DESDE, null));

        verificarSinConsultas();
    }

    @ParameterizedTest(name = "Rechaza sucursal con ID {0}")
    @ValueSource(longs = {0L, -1L})
    void rechazaIdentificadoresDeSucursalInvalidos(Long sucursalId) {
        assertThrows(
                IllegalArgumentException.class,
                () -> servicio.consultarTendencia(DESDE, HASTA, sucursalId));

        verificarSinConsultas();
    }

    @Test
    void rechazaSucursalInexistente() {
        when(sucursalRepository.existsById(99L)).thenReturn(false);

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> servicio.consultarTendencia(DESDE, HASTA, 99L));

        verifyNoInteractions(detalleVentaRepository);
    }

    @ParameterizedTest(name = "Rechaza período fuera de rango: {0} a {1}")
    @CsvSource({"0999-12-31, 1000-01-01", "9999-12-30, 9999-12-31"})
    void rechazaFechasFueraDelRangoPermitido(String inicio, String fin) {
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        servicio.consultarTendencia(
                                LocalDate.parse(inicio), LocalDate.parse(fin), null));

        verificarSinConsultas();
    }

    // Ningún dato inválido debe llegar a los repositorios.
    private void verificarSinConsultas() {
        verifyNoInteractions(detalleVentaRepository, sucursalRepository);
    }
}
