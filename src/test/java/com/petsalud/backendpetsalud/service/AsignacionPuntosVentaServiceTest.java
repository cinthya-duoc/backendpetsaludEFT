package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Recompensa;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.entity.Venta;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.RecompensaRepository;
import com.petsalud.backendpetsalud.repository.VentaRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Pruebas unitarias de asignación de puntos.
 *
 * <p>Los repositorios se simulan y la calculadora es real. La transacción y el bloqueo de MySQL se
 * verifican por separado.
 */
@ExtendWith(MockitoExtension.class)
class AsignacionPuntosVentaServiceTest {

    @Mock private VentaRepository ventaRepository;

    @Mock private RecompensaRepository recompensaRepository;

    private AsignacionPuntosVentaService servicio;

    @BeforeEach
    void prepararServicio() {
        servicio =
                new AsignacionPuntosVentaService(
                        ventaRepository, recompensaRepository, new CalculadoraPuntos());
    }

    @Test
    void asignaPuntosAlTitularYRelacionaLaVenta() {
        Venta venta = ventaValida("2500.00");

        when(ventaRepository.buscarParaAsignarPuntos(10L)).thenReturn(Optional.of(venta));
        when(recompensaRepository.findByVenta_Id(10L)).thenReturn(Optional.empty());

        when(recompensaRepository.saveAndFlush(any(Recompensa.class)))
                .thenAnswer(
                        invocacion -> {
                            Recompensa recompensa = invocacion.getArgument(0);
                            recompensa.setId(20L);
                            return recompensa;
                        });

        Recompensa resultado = servicio.asignarPorVenta(10L).orElseThrow();

        // Inspecciona los datos enviados realmente al repositorio.
        ArgumentCaptor<Recompensa> captor = ArgumentCaptor.forClass(Recompensa.class);

        verify(recompensaRepository).saveAndFlush(captor.capture());

        Recompensa enviada = captor.getValue();

        assertAll(
                () -> assertSame(enviada, resultado),
                () -> assertEquals(20L, resultado.getId()),
                () -> assertSame(venta, enviada.getVenta()),
                () -> assertSame(venta.getUsuario(), enviada.getUsuario()),
                () -> assertEquals(2, enviada.getPuntos()),
                () -> assertEquals("Puntos por compra de productos", enviada.getDescripcion()),
                () -> assertNotNull(enviada.getFecha()));

        // La comprobación de duplicados sucede después de bloquear la venta.
        var orden = inOrder(ventaRepository, recompensaRepository);
        orden.verify(ventaRepository).buscarParaAsignarPuntos(10L);
        orden.verify(recompensaRepository).findByVenta_Id(10L);
        orden.verify(recompensaRepository).saveAndFlush(enviada);
    }

    @Test
    void devuelveRecompensaExistenteSinVolverAGuardarla() {
        Venta venta = ventaValida("2500.00");

        /*
         * El saldo pudo cambiar mediante un canje.
         * Repetir la asignación no debe restaurarlo ni aumentarlo.
         */
        Recompensa existente =
                Recompensa.builder()
                        .id(20L)
                        .venta(venta)
                        .usuario(venta.getUsuario())
                        .puntos(1)
                        .build();

        when(ventaRepository.buscarParaAsignarPuntos(10L)).thenReturn(Optional.of(venta));
        when(recompensaRepository.findByVenta_Id(10L)).thenReturn(Optional.of(existente));

        Recompensa resultado = servicio.asignarPorVenta(10L).orElseThrow();

        assertSame(existente, resultado);
        assertEquals(1, resultado.getPuntos());

        verify(recompensaRepository, never()).saveAndFlush(any());
    }

    @Test
    void compraInferiorAlMinimoNoGeneraRecompensa() {
        when(ventaRepository.buscarParaAsignarPuntos(10L))
                .thenReturn(Optional.of(ventaValida("999.99")));
        when(recompensaRepository.findByVenta_Id(10L)).thenReturn(Optional.empty());

        assertTrue(servicio.asignarPorVenta(10L).isEmpty());

        verify(recompensaRepository, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "Rechaza identificador de venta: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaIdentificadoresInvalidos(Long ventaId) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class, () -> servicio.asignarPorVenta(ventaId));

        assertEquals("El identificador de la venta debe ser positivo", error.getMessage());

        verifyNoInteractions(ventaRepository, recompensaRepository);
    }

    @Test
    void rechazaVentaInexistente() {
        when(ventaRepository.buscarParaAsignarPuntos(10L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.asignarPorVenta(10L));

        verifyNoInteractions(recompensaRepository);
    }

    @Test
    void rechazaVentaSinTitular() {
        Venta venta = ventaValida("2000.00");
        venta.setUsuario(null);

        prepararVentaSinRecompensa(venta);

        IllegalStateException error =
                assertThrows(IllegalStateException.class, () -> servicio.asignarPorVenta(10L));

        assertEquals("La venta no tiene un titular identificado", error.getMessage());

        verify(recompensaRepository, never()).saveAndFlush(any());
    }

    @Test
    void rechazaTitularSinIdentificador() {
        Venta venta = ventaValida("2000.00");
        venta.setUsuario(new Usuario());

        prepararVentaSinRecompensa(venta);

        assertThrows(IllegalStateException.class, () -> servicio.asignarPorVenta(10L));

        verify(recompensaRepository, never()).saveAndFlush(any());
    }

    @Test
    void rechazaVentaConTotalNulo() {
        Venta venta = ventaValida("2000.00");
        venta.setTotal(null);

        prepararVentaSinRecompensa(venta);

        assertThrows(IllegalArgumentException.class, () -> servicio.asignarPorVenta(10L));

        verify(recompensaRepository, never()).saveAndFlush(any());
    }

    @Test
    void propagaElFalloCuandoNoPuedeGuardarLaRecompensa() {
        prepararVentaSinRecompensa(ventaValida("2000.00"));

        RuntimeException fallo = new RuntimeException("Fallo de persistencia simulado");

        when(recompensaRepository.saveAndFlush(any(Recompensa.class))).thenThrow(fallo);

        RuntimeException resultado =
                assertThrows(RuntimeException.class, () -> servicio.asignarPorVenta(10L));

        /*
         * El servicio no oculta el fallo.
         * La reversión de la transacción se comprobará con MySQL.
         */
        assertSame(fallo, resultado);
    }

    // Preparación común para escenarios sin una asignación previa.
    private void prepararVentaSinRecompensa(Venta venta) {
        when(ventaRepository.buscarParaAsignarPuntos(10L)).thenReturn(Optional.of(venta));
        when(recompensaRepository.findByVenta_Id(10L)).thenReturn(Optional.empty());
    }

    private Venta ventaValida(String total) {
        Usuario usuario = Usuario.builder().id(3L).build();

        return Venta.builder().id(10L).usuario(usuario).total(new BigDecimal(total)).build();
    }
}
