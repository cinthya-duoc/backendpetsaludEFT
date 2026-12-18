package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Pruebas de las reglas del servicio de pedidos.
 *
 * <p>Los repositorios están simulados. No verifican transacciones, bloqueos ni persistencia real.
 */
@ExtendWith(MockitoExtension.class)
class PedidoReposicionServiceImplTest {

    @Mock private PedidoReposicionRepository pedidoRepository;

    @Mock private InventarioSucursalRepository inventarioRepository;

    @Mock private ConfiguracionReposicionRepository configuracionRepository;

    @Mock private SucursalRepository sucursalRepository;

    private PedidoReposicionServiceImpl servicio;

    @BeforeEach
    void prepararServicio() {
        servicio =
                new PedidoReposicionServiceImpl(
                        pedidoRepository,
                        inventarioRepository,
                        configuracionRepository,
                        sucursalRepository);
    }

    @Test
    void generaPedidoPendienteSinModificarElStock() {
        InventarioSucursal inventario = inventario(4, 5);

        Proveedor proveedor = Proveedor.builder().id(3L).nombre("Distribuidora Central").build();

        ConfiguracionReposicion configuracion =
                ConfiguracionReposicion.builder()
                        .inventario(inventario)
                        .proveedor(proveedor)
                        .cantidadReposicion(20)
                        .build();

        when(inventarioRepository.buscarPorIdParaActualizar(10L))
                .thenReturn(Optional.of(inventario));

        when(configuracionRepository.findByInventario_Id(10L))
                .thenReturn(Optional.of(configuracion));

        when(pedidoRepository.existsByInventario_IdAndEstado(10L, EstadoPedidoReposicion.PENDIENTE))
                .thenReturn(false);

        when(pedidoRepository.save(any(PedidoReposicion.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        Optional<PedidoReposicion> resultado = servicio.generarSiEsNecesario(10L);

        assertTrue(resultado.isPresent());

        ArgumentCaptor<PedidoReposicion> captor = ArgumentCaptor.forClass(PedidoReposicion.class);

        verify(pedidoRepository).save(captor.capture());

        PedidoReposicion enviado = captor.getValue();

        assertSame(enviado, resultado.orElseThrow());
        assertNull(enviado.getId());
        assertSame(inventario, enviado.getInventario());
        assertSame(proveedor, enviado.getProveedor());
        assertEquals(Integer.valueOf(20), enviado.getCantidadSolicitada());
        assertEquals(EstadoPedidoReposicion.PENDIENTE, enviado.getEstado());
        assertNotNull(enviado.getFechaCreacion());
        assertNull(enviado.getFechaRecepcion());

        // Crear el pedido todavía no incorpora unidades.
        assertEquals(Integer.valueOf(4), inventario.getStock());

        verify(inventarioRepository, never()).save(any(InventarioSucursal.class));
    }

    @ParameterizedTest(name = "Stock {0}, umbral {1}: sin pedido")
    @CsvSource({"5, 5", "6, 5", "0, 0"})
    void noGeneraPedidoSiElStockNoEstaBajoUmbral(int stock, int umbral) {
        when(inventarioRepository.buscarPorIdParaActualizar(10L))
                .thenReturn(Optional.of(inventario(stock, umbral)));

        assertTrue(servicio.generarSiEsNecesario(10L).isEmpty());

        verifyNoInteractions(configuracionRepository, pedidoRepository);
    }

    @Test
    void noGeneraPedidoSiNoExisteConfiguracion() {
        when(inventarioRepository.buscarPorIdParaActualizar(10L))
                .thenReturn(Optional.of(inventario(4, 5)));

        when(configuracionRepository.findByInventario_Id(10L)).thenReturn(Optional.empty());

        assertTrue(servicio.generarSiEsNecesario(10L).isEmpty());

        verifyNoInteractions(pedidoRepository);
    }

    @Test
    void noGeneraOtroPedidoSiYaHayUnoPendiente() {
        InventarioSucursal inventario = inventario(4, 5);

        ConfiguracionReposicion configuracion =
                ConfiguracionReposicion.builder()
                        .inventario(inventario)
                        .proveedor(Proveedor.builder().id(3L).build())
                        .cantidadReposicion(20)
                        .build();

        when(inventarioRepository.buscarPorIdParaActualizar(10L))
                .thenReturn(Optional.of(inventario));

        when(configuracionRepository.findByInventario_Id(10L))
                .thenReturn(Optional.of(configuracion));

        when(pedidoRepository.existsByInventario_IdAndEstado(10L, EstadoPedidoReposicion.PENDIENTE))
                .thenReturn(true);

        assertTrue(servicio.generarSiEsNecesario(10L).isEmpty());

        verify(pedidoRepository, never()).save(any(PedidoReposicion.class));
    }

    @Test
    void generarConInventarioInexistenteProduceError() {
        when(inventarioRepository.buscarPorIdParaActualizar(10L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class,
                        () -> servicio.generarSiEsNecesario(10L));

        assertEquals("Inventario no encontrado", error.getMessage());

        verifyNoInteractions(configuracionRepository, pedidoRepository);
    }

    @ParameterizedTest(name = "Recibir {1} unidades: stock {0} pasa a {2}")
    @CsvSource({"4, 20, 24", "99980, 20, 100000"})
    void recibePedidoYActualizaStockYEstado(int stockInicial, int cantidad, int stockEsperado) {
        InventarioSucursal inventario = inventario(stockInicial, 5);

        PedidoReposicion pedido = pedido(inventario, cantidad, EstadoPedidoReposicion.PENDIENTE);

        prepararBloqueos(pedido);

        when(pedidoRepository.save(pedido)).thenReturn(pedido);

        LocalDateTime antes = LocalDateTime.now();

        PedidoReposicion resultado = servicio.recibirPedido(100L);

        LocalDateTime despues = LocalDateTime.now();

        assertSame(pedido, resultado);
        assertEquals(Integer.valueOf(stockEsperado), inventario.getStock());
        assertEquals(EstadoPedidoReposicion.RECIBIDO, resultado.getEstado());

        assertNotNull(resultado.getFechaRecepcion());
        assertFalse(resultado.getFechaRecepcion().isBefore(antes));
        assertFalse(resultado.getFechaRecepcion().isAfter(despues));

        verify(inventarioRepository).save(inventario);
        verify(pedidoRepository).save(pedido);
    }

    @Test
    void rechazaUnaRecepcionQueSuperariaElStockMaximo() {
        InventarioSucursal inventario = inventario(99990, 5);

        PedidoReposicion pedido = pedido(inventario, 20, EstadoPedidoReposicion.PENDIENTE);

        prepararBloqueos(pedido);

        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> servicio.recibirPedido(100L));

        assertEquals("La recepción superaría el stock máximo de 100000", error.getMessage());

        // El rechazo ocurre antes de modificar los objetos.
        assertEquals(Integer.valueOf(99990), inventario.getStock());
        assertEquals(EstadoPedidoReposicion.PENDIENTE, pedido.getEstado());
        assertNull(pedido.getFechaRecepcion());

        comprobarQueNoGuardaCambios();
    }

    @ParameterizedTest(name = "No se recibe un pedido {0}")
    @EnumSource(
            value = EstadoPedidoReposicion.class,
            names = {"RECIBIDO", "CANCELADO"})
    void rechazaRecibirUnPedidoYaProcesado(EstadoPedidoReposicion estado) {
        InventarioSucursal inventario = inventario(24, 5);
        PedidoReposicion pedido = pedido(inventario, 20, estado);

        prepararBloqueos(pedido);

        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> servicio.recibirPedido(100L));

        assertEquals("Solo se pueden procesar pedidos pendientes", error.getMessage());

        // Impide sumar nuevamente las unidades del pedido.
        assertEquals(Integer.valueOf(24), inventario.getStock());
        assertEquals(estado, pedido.getEstado());

        comprobarQueNoGuardaCambios();
    }

    @Test
    void cancelaUnPedidoPendienteSinModificarElStock() {
        InventarioSucursal inventario = inventario(4, 5);

        PedidoReposicion pedido = pedido(inventario, 20, EstadoPedidoReposicion.PENDIENTE);

        prepararBloqueos(pedido);

        when(pedidoRepository.save(pedido)).thenReturn(pedido);

        PedidoReposicion resultado = servicio.cancelarPedido(100L);

        assertSame(pedido, resultado);
        assertEquals(EstadoPedidoReposicion.CANCELADO, resultado.getEstado());
        assertNull(resultado.getFechaRecepcion());
        assertEquals(Integer.valueOf(4), inventario.getStock());

        verify(pedidoRepository).save(pedido);
        verify(inventarioRepository, never()).save(any(InventarioSucursal.class));
    }

    @ParameterizedTest(name = "No se cancela un pedido {0}")
    @EnumSource(
            value = EstadoPedidoReposicion.class,
            names = {"RECIBIDO", "CANCELADO"})
    void rechazaCancelarUnPedidoYaProcesado(EstadoPedidoReposicion estado) {
        PedidoReposicion pedido = pedido(inventario(4, 5), 20, estado);

        prepararBloqueos(pedido);

        assertThrows(IllegalArgumentException.class, () -> servicio.cancelarPedido(100L));

        assertEquals(estado, pedido.getEstado());
        comprobarQueNoGuardaCambios();
    }

    @Test
    void rechazaRecibirUnPedidoInexistente() {
        when(pedidoRepository.buscarInventarioIdPorPedidoId(100L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class, () -> servicio.recibirPedido(100L));

        assertEquals("Pedido de reposición no encontrado", error.getMessage());

        verifyNoInteractions(inventarioRepository);
        verify(pedidoRepository, never()).buscarPorIdParaActualizar(anyLong());
    }

    @Test
    void rechazaProcesarUnPedidoCuyoInventarioNoSeEncuentra() {
        when(pedidoRepository.buscarInventarioIdPorPedidoId(100L)).thenReturn(Optional.of(10L));

        when(inventarioRepository.buscarPorIdParaActualizar(10L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class, () -> servicio.recibirPedido(100L));

        assertEquals("Inventario no encontrado", error.getMessage());

        verify(pedidoRepository, never()).buscarPorIdParaActualizar(anyLong());

        comprobarQueNoGuardaCambios();
    }

    @ParameterizedTest(name = "Generación con ID inválido: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaGenerarConIdentificadorInvalido(Long id) {
        assertThrows(IllegalArgumentException.class, () -> servicio.generarSiEsNecesario(id));

        comprobarQueNoConsultaRepositorios();
    }

    @ParameterizedTest(name = "Recepción con ID inválido: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaRecibirConIdentificadorInvalido(Long id) {
        assertThrows(IllegalArgumentException.class, () -> servicio.recibirPedido(id));

        comprobarQueNoConsultaRepositorios();
    }

    @ParameterizedTest(name = "Cancelación con ID inválido: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaCancelarConIdentificadorInvalido(Long id) {
        assertThrows(IllegalArgumentException.class, () -> servicio.cancelarPedido(id));

        comprobarQueNoConsultaRepositorios();
    }

    @Test
    void consultaUnPedidoExistente() {
        PedidoReposicion pedido = pedido(inventario(4, 5), 20, EstadoPedidoReposicion.PENDIENTE);

        when(pedidoRepository.findById(100L)).thenReturn(Optional.of(pedido));

        assertSame(pedido, servicio.obtenerPedidoPorId(100L));

        verify(pedidoRepository).findById(100L);
    }

    @Test
    void informaCuandoElPedidoConsultadoNoExiste() {
        when(pedidoRepository.findById(100L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.obtenerPedidoPorId(100L));
    }

    @Test
    void listaLosPedidosDeUnaSucursalExistente() {
        PedidoReposicion pedido = pedido(inventario(4, 5), 20, EstadoPedidoReposicion.PENDIENTE);

        when(sucursalRepository.existsById(1L)).thenReturn(true);

        when(pedidoRepository.buscarPorSucursal(1L)).thenReturn(List.of(pedido));

        List<PedidoReposicion> resultado = servicio.listarPorSucursal(1L);

        assertEquals(1, resultado.size());
        assertSame(pedido, resultado.get(0));
    }

    @Test
    void devuelveListaVaciaSiLaSucursalNoTienePedidos() {
        when(sucursalRepository.existsById(1L)).thenReturn(true);

        when(pedidoRepository.buscarPorSucursal(1L)).thenReturn(List.of());

        assertTrue(servicio.listarPorSucursal(1L).isEmpty());
    }

    @Test
    void rechazaElListadoDeUnaSucursalInexistente() {
        when(sucursalRepository.existsById(99L)).thenReturn(false);

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class, () -> servicio.listarPorSucursal(99L));

        assertEquals("Sucursal no encontrada", error.getMessage());
        verifyNoInteractions(pedidoRepository);
    }

    /*
     * Prepara las lecturas utilizadas al recibir o cancelar.
     * No simula guardados: cada prueba configura solo lo necesario.
     */
    private void prepararBloqueos(PedidoReposicion pedido) {
        Long inventarioId = pedido.getInventario().getId();

        when(pedidoRepository.buscarInventarioIdPorPedidoId(100L))
                .thenReturn(Optional.of(inventarioId));

        when(inventarioRepository.buscarPorIdParaActualizar(inventarioId))
                .thenReturn(Optional.of(pedido.getInventario()));

        when(pedidoRepository.buscarPorIdParaActualizar(100L)).thenReturn(Optional.of(pedido));
    }

    private InventarioSucursal inventario(int stock, int umbral) {
        return InventarioSucursal.builder().id(10L).stock(stock).umbralReposicion(umbral).build();
    }

    private PedidoReposicion pedido(
            InventarioSucursal inventario, int cantidad, EstadoPedidoReposicion estado) {
        return PedidoReposicion.builder()
                .id(100L)
                .inventario(inventario)
                .proveedor(Proveedor.builder().id(3L).build())
                .cantidadSolicitada(cantidad)
                .estado(estado)
                .fechaCreacion(LocalDateTime.now().minusDays(1))
                .build();
    }

    private void comprobarQueNoGuardaCambios() {
        verify(pedidoRepository, never()).save(any(PedidoReposicion.class));

        verify(inventarioRepository, never()).save(any(InventarioSucursal.class));
    }

    private void comprobarQueNoConsultaRepositorios() {
        verifyNoInteractions(
                pedidoRepository,
                inventarioRepository,
                configuracionRepository,
                sucursalRepository);
    }
}
