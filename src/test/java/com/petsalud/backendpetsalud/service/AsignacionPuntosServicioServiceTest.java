package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.RecompensaRepository;
import com.petsalud.backendpetsalud.repository.ServicioRealizadoRepository;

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
 * Pruebas unitarias con repositorios simulados y calculadora real. La transacción se comprobará por
 * separado mediante integración.
 */
@ExtendWith(MockitoExtension.class)
class AsignacionPuntosServicioServiceTest {

    @Mock private ServicioRealizadoRepository realizados;

    @Mock private RecompensaRepository recompensas;

    private AsignacionPuntosServicioService servicio;

    @BeforeEach
    void prepararServicio() {
        servicio =
                new AsignacionPuntosServicioService(
                        realizados, recompensas, new CalculadoraPuntos());
    }

    @Test
    void asignaPuntosConElImporteHistoricoYElTitularDeLaAtencion() {
        ServicioRealizado atencion = atencionValida("15000.00");

        /*
         * El catálogo tiene otro precio.
         * Los puntos deben calcularse con el importe aplicado de 15000.
         */
        atencion.setServicio(
                ServicioClinica.builder().id(1L).precio(new BigDecimal("20000.00")).build());

        prepararSinRecompensa(atencion);

        when(recompensas.saveAndFlush(any(Recompensa.class)))
                .thenAnswer(
                        invocacion -> {
                            Recompensa recompensa = invocacion.getArgument(0);
                            recompensa.setId(20L);
                            return recompensa;
                        });

        Recompensa resultado = servicio.asignarPorServicio(10L).orElseThrow();

        ArgumentCaptor<Recompensa> captor = ArgumentCaptor.forClass(Recompensa.class);

        verify(recompensas).saveAndFlush(captor.capture());

        Recompensa enviada = captor.getValue();

        assertAll(
                () -> assertSame(enviada, resultado),
                () -> assertEquals(20L, resultado.getId()),
                () -> assertSame(atencion, enviada.getServicioRealizado()),
                () -> assertSame(atencion.getUsuario(), enviada.getUsuario()),
                () -> assertEquals(15, enviada.getPuntos()),
                () -> assertNull(enviada.getVenta()),
                () -> assertEquals("Puntos por servicio realizado", enviada.getDescripcion()),
                () -> assertNotNull(enviada.getFecha()));

        // Bloquea antes de consultar y guardar la recompensa.
        var orden = inOrder(realizados, recompensas);
        orden.verify(realizados).buscarParaAsignarPuntos(10L);
        orden.verify(recompensas).findByServicioRealizado_Id(10L);
        orden.verify(recompensas).saveAndFlush(enviada);
    }

    @Test
    void devuelveLaRecompensaExistenteSinRestaurarPuntosCanjeados() {
        ServicioRealizado atencion = atencionValida("15000.00");

        Recompensa existente =
                Recompensa.builder()
                        .id(20L)
                        .servicioRealizado(atencion)
                        .usuario(atencion.getUsuario())
                        .puntos(5)
                        .build();

        when(realizados.buscarParaAsignarPuntos(10L)).thenReturn(Optional.of(atencion));
        when(recompensas.findByServicioRealizado_Id(10L)).thenReturn(Optional.of(existente));

        Recompensa resultado = servicio.asignarPorServicio(10L).orElseThrow();

        assertSame(existente, resultado);
        assertEquals(5, resultado.getPuntos());

        verify(recompensas, never()).saveAndFlush(any());
    }

    @Test
    void importeInferiorAlMinimoNoGeneraRecompensa() {
        prepararSinRecompensa(atencionValida("999.99"));

        assertTrue(servicio.asignarPorServicio(10L).isEmpty());

        verify(recompensas, never()).saveAndFlush(any());
    }

    @ParameterizedTest(name = "Rechaza identificador {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaIdentificadoresInvalidos(Long id) {
        assertThrows(IllegalArgumentException.class, () -> servicio.asignarPorServicio(id));

        verifyNoInteractions(realizados, recompensas);
    }

    @Test
    void rechazaAtencionInexistente() {
        when(realizados.buscarParaAsignarPuntos(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.asignarPorServicio(99L));

        verifyNoInteractions(recompensas);
    }

    @Test
    void rechazaAtencionSinTitular() {
        ServicioRealizado atencion = atencionValida("15000.00");
        atencion.setUsuario(null);

        prepararSinRecompensa(atencion);

        assertThrows(IllegalStateException.class, () -> servicio.asignarPorServicio(10L));

        verify(recompensas, never()).saveAndFlush(any());
    }

    @Test
    void rechazaTitularSinIdentificador() {
        ServicioRealizado atencion = atencionValida("15000.00");
        atencion.setUsuario(new Usuario());

        prepararSinRecompensa(atencion);

        assertThrows(IllegalStateException.class, () -> servicio.asignarPorServicio(10L));

        verify(recompensas, never()).saveAndFlush(any());
    }

    @Test
    void rechazaImporteHistoricoAusente() {
        ServicioRealizado atencion = atencionValida("15000.00");
        atencion.setImporteAplicado(null);

        prepararSinRecompensa(atencion);

        assertThrows(IllegalArgumentException.class, () -> servicio.asignarPorServicio(10L));

        verify(recompensas, never()).saveAndFlush(any());
    }

    @Test
    void propagaElFalloAlGuardarLaRecompensa() {
        prepararSinRecompensa(atencionValida("15000.00"));

        RuntimeException fallo = new RuntimeException("Fallo de persistencia simulado");

        when(recompensas.saveAndFlush(any(Recompensa.class))).thenThrow(fallo);

        RuntimeException resultado =
                assertThrows(RuntimeException.class, () -> servicio.asignarPorServicio(10L));

        // No oculta el error: la transacción deberá revertirse.
        assertSame(fallo, resultado);
    }

    private void prepararSinRecompensa(ServicioRealizado atencion) {
        when(realizados.buscarParaAsignarPuntos(10L)).thenReturn(Optional.of(atencion));
        when(recompensas.findByServicioRealizado_Id(10L)).thenReturn(Optional.empty());
    }

    private ServicioRealizado atencionValida(String importe) {
        return ServicioRealizado.builder()
                .id(10L)
                .usuario(Usuario.builder().id(3L).build())
                .importeAplicado(new BigDecimal(importe))
                .build();
    }
}
