package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.dto.ProductoVendidoResumen;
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

/** Comprueba las reglas del servicio de reportes. No inicia Spring ni utiliza una base de datos. */
@ExtendWith(MockitoExtension.class)
class ReporteProductosServiceTest {

    @Mock private DetalleVentaRepository detalleVentaRepository;

    @Mock private SucursalRepository sucursalRepository;

    private ReporteProductosService servicio;

    @BeforeEach
    void prepararServicio() {
        servicio = new ReporteProductosService(detalleVentaRepository, sucursalRepository);
    }

    @Test
    void consultaTodasLasSucursalesIncluyendoElUltimoDia() {
        LocalDate desde = LocalDate.of(2026, 12, 1);
        LocalDate hasta = LocalDate.of(2026, 12, 31);

        ProductoVendidoResumen resumen = mock(ProductoVendidoResumen.class);

        List<ProductoVendidoResumen> esperado = List.of(resumen);

        when(detalleVentaRepository.resumirProductosVendidos(
                        desde.atStartOfDay(), LocalDate.of(2027, 1, 1).atStartOfDay(), null))
                .thenReturn(esperado);

        var resultado = servicio.consultar(desde, hasta, null);

        assertSame(esperado, resultado);

        // El fin exclusivo debe ser el inicio del día siguiente.
        verify(detalleVentaRepository)
                .resumirProductosVendidos(
                        desde.atStartOfDay(), LocalDate.of(2027, 1, 1).atStartOfDay(), null);

        // Sin filtro no es necesario consultar una sucursal.
        verifyNoInteractions(sucursalRepository);
    }

    @Test
    void consultaUnaSucursalExistente() {
        LocalDate desde = LocalDate.of(2026, 12, 1);
        LocalDate hasta = LocalDate.of(2026, 12, 15);

        when(sucursalRepository.existsById(2L)).thenReturn(true);
        when(detalleVentaRepository.resumirProductosVendidos(
                        desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(), 2L))
                .thenReturn(List.of());

        assertTrue(servicio.consultar(desde, hasta, 2L).isEmpty());

        // Primero verifica la existencia y después consulta el reporte.
        var orden = inOrder(sucursalRepository, detalleVentaRepository);

        orden.verify(sucursalRepository).existsById(2L);
        orden.verify(detalleVentaRepository)
                .resumirProductosVendidos(
                        desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(), 2L);
    }

    @Test
    void permiteConsultarUnSoloDia() {
        LocalDate dia = LocalDate.of(2026, 12, 13);

        when(detalleVentaRepository.resumirProductosVendidos(
                        dia.atStartOfDay(), dia.plusDays(1).atStartOfDay(), null))
                .thenReturn(List.of());

        assertTrue(servicio.consultar(dia, dia, null).isEmpty());

        verify(detalleVentaRepository)
                .resumirProductosVendidos(dia.atStartOfDay(), dia.plusDays(1).atStartOfDay(), null);
    }

    @Test
    void convierteCorrectamenteElFinDeFebreroEnAnioBisiesto() {
        LocalDate desde = LocalDate.of(2028, 2, 29);
        LocalDate hasta = LocalDate.of(2028, 2, 29);

        when(detalleVentaRepository.resumirProductosVendidos(
                        desde.atStartOfDay(), LocalDate.of(2028, 3, 1).atStartOfDay(), null))
                .thenReturn(List.of());

        servicio.consultar(desde, hasta, null);

        verify(detalleVentaRepository)
                .resumirProductosVendidos(
                        desde.atStartOfDay(), LocalDate.of(2028, 3, 1).atStartOfDay(), null);
    }

    @Test
    void rechazaFechasAusentesSinConsultarRepositorios() {
        LocalDate dia = LocalDate.of(2026, 12, 13);

        assertAll(
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.consultar(null, dia, null)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.consultar(dia, null, null)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.consultar(null, null, null)));

        verificarSinConsultas();
    }

    @Test
    void rechazaUnPeriodoInvertido() {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                servicio.consultar(
                                        LocalDate.of(2026, 12, 31),
                                        LocalDate.of(2026, 12, 1),
                                        null));

        assertEquals("La fecha desde no puede ser posterior a hasta", error.getMessage());

        verificarSinConsultas();
    }

    @ParameterizedTest(name = "Rechaza sucursal con ID {0}")
    @ValueSource(longs = {0L, -1L})
    void rechazaIdentificadoresDeSucursalInvalidos(Long sucursalId) {
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        servicio.consultar(
                                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), sucursalId));

        verificarSinConsultas();
    }

    @Test
    void rechazaSucursalInexistente() {
        when(sucursalRepository.existsById(99L)).thenReturn(false);

        assertThrows(
                RecursoNoEncontradoException.class,
                () ->
                        servicio.consultar(
                                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 99L));

        verify(sucursalRepository).existsById(99L);
        verifyNoInteractions(detalleVentaRepository);
    }

    @ParameterizedTest(name = "Rechaza período fuera de rango: {0} a {1}")
    @CsvSource({"0999-12-31, 1000-01-01", "9999-12-30, 9999-12-31"})
    void rechazaFechasFueraDelRangoAdmitido(String desde, String hasta) {
        assertThrows(
                IllegalArgumentException.class,
                () -> servicio.consultar(LocalDate.parse(desde), LocalDate.parse(hasta), null));

        verificarSinConsultas();
    }

    @Test
    void admiteElUltimoDiaPermitidoSinDesbordamiento() {
        LocalDate dia = LocalDate.of(9999, 12, 30);

        when(detalleVentaRepository.resumirProductosVendidos(
                        dia.atStartOfDay(), LocalDate.of(9999, 12, 31).atStartOfDay(), null))
                .thenReturn(List.of());

        servicio.consultar(dia, dia, null);

        verify(detalleVentaRepository)
                .resumirProductosVendidos(
                        dia.atStartOfDay(), LocalDate.of(9999, 12, 31).atStartOfDay(), null);
    }

    // Los datos inválidos deben rechazarse antes de acceder a la base.
    private void verificarSinConsultas() {
        verifyNoInteractions(detalleVentaRepository, sucursalRepository);
    }
}
