package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.PedidoReposicion;
import com.petsalud.backendpetsalud.repository.ConfiguracionReposicionRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

/**
 * Pruebas de la coordinación de reposición automática.
 *
 * <p>No utilizan base de datos ni esperan al temporizador. Las reglas para generar pedidos
 * pertenecen a PedidoReposicionService y se probaron por separado.
 */
@ExtendWith(MockitoExtension.class)
class ReposicionAutomaticaServiceTest {

    @Mock private ConfiguracionReposicionRepository configuracionRepository;

    @Mock private PedidoReposicionService pedidoService;

    private ReposicionAutomaticaService servicio;

    @BeforeEach
    void prepararServicio() {
        servicio = new ReposicionAutomaticaService(configuracionRepository, pedidoService);
    }

    @Test
    void noEvaluaPedidosCuandoNoHayInventariosCandidatos() {
        when(configuracionRepository.buscarInventariosQueRequierenReposicion())
                .thenReturn(List.of());

        servicio.revisarInventarios();

        verify(configuracionRepository).buscarInventariosQueRequierenReposicion();

        // Sin candidatos no corresponde llamar al servicio de pedidos.
        verifyNoInteractions(pedidoService);
    }

    @Test
    void evaluaCadaInventarioAunqueAlgunoNoGenerePedido() {
        when(configuracionRepository.buscarInventariosQueRequierenReposicion())
                .thenReturn(List.of(10L, 20L, 30L));

        PedidoReposicion primero = PedidoReposicion.builder().id(100L).build();

        PedidoReposicion tercero = PedidoReposicion.builder().id(300L).build();

        when(pedidoService.generarSiEsNecesario(10L)).thenReturn(Optional.of(primero));

        /*
         * Un resultado vacío es válido.
         * Por ejemplo, el servicio pudo encontrar un pedido pendiente.
         */
        when(pedidoService.generarSiEsNecesario(20L)).thenReturn(Optional.empty());

        when(pedidoService.generarSiEsNecesario(30L)).thenReturn(Optional.of(tercero));

        servicio.revisarInventarios();

        verify(pedidoService).generarSiEsNecesario(10L);
        verify(pedidoService).generarSiEsNecesario(20L);
        verify(pedidoService).generarSiEsNecesario(30L);
    }

    @Test
    void aceptaQueNingunCandidatoNecesiteFinalmenteUnPedido() {
        when(configuracionRepository.buscarInventariosQueRequierenReposicion())
                .thenReturn(List.of(10L));

        /*
         * El stock o las condiciones pueden haber cambiado
         * después de la consulta inicial.
         */
        when(pedidoService.generarSiEsNecesario(10L)).thenReturn(Optional.empty());

        assertDoesNotThrow(servicio::revisarInventarios);

        verify(pedidoService).generarSiEsNecesario(10L);
    }

    @Test
    void unFalloNoImpideProcesarLosDemasInventarios() {
        when(configuracionRepository.buscarInventariosQueRequierenReposicion())
                .thenReturn(List.of(10L, 20L));

        /*
         * Simulamos un fallo en la evaluación del primer inventario.
         * La tarea debe registrarlo y continuar con el segundo.
         */
        when(pedidoService.generarSiEsNecesario(10L))
                .thenThrow(new IllegalStateException("Fallo simulado al evaluar el inventario"));

        PedidoReposicion segundo = PedidoReposicion.builder().id(200L).build();

        when(pedidoService.generarSiEsNecesario(20L)).thenReturn(Optional.of(segundo));

        assertDoesNotThrow(servicio::revisarInventarios);

        verify(pedidoService).generarSiEsNecesario(10L);
        verify(pedidoService).generarSiEsNecesario(20L);
    }
}
