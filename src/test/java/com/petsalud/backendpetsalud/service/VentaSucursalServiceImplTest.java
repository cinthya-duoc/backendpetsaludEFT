package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.dto.DetalleVentaRequest;
import com.petsalud.backendpetsalud.dto.VentaRequest;
import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.*;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Pruebas unitarias del servicio. Los repositorios se simulan y las validaciones Jakarta son
 * reales.
 */
@ExtendWith(MockitoExtension.class)
class VentaSucursalServiceImplTest {

    @Mock private VentaRepository ventaRepository;

    @Mock private UsuarioRepository usuarioRepository;

    @Mock private SucursalRepository sucursalRepository;

    @Mock private InventarioSucursalRepository inventarioRepository;

    private static ValidatorFactory validatorFactory;
    private VentaSucursalServiceImpl servicio;

    @Mock private AsignacionPuntosVentaService asignacionPuntosVentaService;

    @BeforeAll
    static void prepararValidador() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void cerrarValidador() {
        validatorFactory.close();
    }

    @BeforeEach
    void prepararServicio() {
        servicio =
                new VentaSucursalServiceImpl(
                        ventaRepository,
                        usuarioRepository,
                        sucursalRepository,
                        inventarioRepository,
                        validatorFactory.getValidator(),
                        asignacionPuntosVentaService);
    }

    @Test
    void registraCantidadesTotalYAsociaciones() {
        Usuario usuario = usuarioValido();
        Sucursal sucursal = sucursal(1L);
        InventarioSucursal inventario = inventario(sucursal, 1L, "1200.50", 10);

        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(usuario));
        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursal));
        when(inventarioRepository.buscarParaVenta(1L, 1L)).thenReturn(Optional.of(inventario));

        // El repositorio devuelve la venta recibida.
        when(ventaRepository.save(any(Venta.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        Venta resultado = servicio.realizarVenta(solicitud(1L, new DetalleVentaRequest(1L, 3)));

        assertAll(
                () -> assertSame(usuario, resultado.getUsuario()),
                () -> assertSame(sucursal, resultado.getSucursal()),
                () -> assertNotNull(resultado.getFecha()),
                () -> assertEquals(new BigDecimal("3601.50"), resultado.getTotal()),
                () -> assertEquals(7, inventario.getStock()),
                () -> assertEquals(1, resultado.getDetalles().size()));

        DetalleVenta detalle = resultado.getDetalles().get(0);

        assertAll(
                () -> assertSame(resultado, detalle.getVenta()),
                () -> assertSame(inventario.getProducto(), detalle.getProducto()),
                () -> assertEquals(3, detalle.getCantidad()),
                () -> assertEquals(new BigDecimal("1200.50"), detalle.getPrecioUnitario()),
                () -> assertEquals(new BigDecimal("3601.50"), detalle.getSubtotal()),
                // El stock antiguo del producto no participa en la venta.
                () -> assertEquals(50, inventario.getProducto().getStock()));

        verify(inventarioRepository).save(inventario);
        verify(ventaRepository).save(resultado);
    }

    @Test
    void calculaPreciosConDistintasEscalasYBloqueaEnOrden() {
        prepararUsuarioYSucursal();

        Sucursal sucursal = sucursal(1L);
        InventarioSucursal primero = inventario(sucursal, 1L, "10", 10);
        InventarioSucursal segundo = inventario(sucursal, 2L, "2.5", 10);

        when(inventarioRepository.buscarParaVenta(1L, 1L)).thenReturn(Optional.of(primero));
        when(inventarioRepository.buscarParaVenta(1L, 2L)).thenReturn(Optional.of(segundo));
        when(ventaRepository.save(any(Venta.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        // Enviamos los productos desordenados para comprobar los bloqueos.
        Venta resultado =
                servicio.realizarVenta(
                        solicitud(
                                1L,
                                new DetalleVentaRequest(2L, 3),
                                new DetalleVentaRequest(1L, 2)));

        assertEquals(new BigDecimal("27.50"), resultado.getTotal());
        assertEquals(8, primero.getStock());
        assertEquals(7, segundo.getStock());

        var orden = inOrder(inventarioRepository);
        orden.verify(inventarioRepository).buscarParaVenta(1L, 1L);
        orden.verify(inventarioRepository).buscarParaVenta(1L, 2L);
        orden.verify(inventarioRepository).save(primero);
        orden.verify(inventarioRepository).save(segundo);
    }

    @Test
    void noDescuentaNingunProductoSiOtroNoTieneStock() {
        prepararUsuarioYSucursal();

        Sucursal sucursal = sucursal(1L);
        InventarioSucursal disponible = inventario(sucursal, 1L, "1000.00", 10);
        InventarioSucursal agotado = inventario(sucursal, 2L, "500.00", 0);

        when(inventarioRepository.buscarParaVenta(1L, 1L)).thenReturn(Optional.of(disponible));
        when(inventarioRepository.buscarParaVenta(1L, 2L)).thenReturn(Optional.of(agotado));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                servicio.realizarVenta(
                                        solicitud(
                                                1L,
                                                new DetalleVentaRequest(1L, 2),
                                                new DetalleVentaRequest(2L, 1))));

        assertTrue(error.getMessage().contains("Stock insuficiente"));
        assertEquals(10, disponible.getStock());
        assertEquals(0, agotado.getStock());

        verify(inventarioRepository, never()).save(any());
        verifyNoInteractions(ventaRepository);
    }

    @Test
    void descuentaSoloEnLaSucursalElegida() {
        Usuario usuario = usuarioValido();
        Sucursal elegida = sucursal(2L);

        InventarioSucursal inventarioElegido = inventario(elegida, 1L, "1000.00", 8);

        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(usuario));
        when(sucursalRepository.findById(2L)).thenReturn(Optional.of(elegida));
        when(inventarioRepository.buscarParaVenta(2L, 1L))
                .thenReturn(Optional.of(inventarioElegido));
        when(ventaRepository.save(any(Venta.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        servicio.realizarVenta(solicitud(2L, new DetalleVentaRequest(1L, 2)));

        assertEquals(6, inventarioElegido.getStock());
        verify(inventarioRepository).buscarParaVenta(2L, 1L);
        verify(inventarioRepository, never()).buscarParaVenta(1L, 1L);
        verify(inventarioRepository).save(inventarioElegido);
    }

    @Test
    void rechazaProductosRepetidosAntesDeConsultarRepositorios() {
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        servicio.realizarVenta(
                                solicitud(
                                        1L,
                                        new DetalleVentaRequest(1L, 1),
                                        new DetalleVentaRequest(1L, 2))));

        verificarSinConsultas();
    }

    @Test
    void rechazaListaVaciaYCantidadCeroEnLaCapaDeServicio() {
        // Estas llamadas no pasan por un controlador HTTP.
        assertAll(
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.realizarVenta(new VentaRequest(3L, 1L, List.of()))),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () ->
                                        servicio.realizarVenta(
                                                solicitud(1L, new DetalleVentaRequest(1L, 0)))));

        verificarSinConsultas();
    }

    @Test
    void rechazaUsuarioInexistente() {
        when(usuarioRepository.findById(3L)).thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> servicio.realizarVenta(solicitud(1L, new DetalleVentaRequest(1L, 1))));

        verifyNoInteractions(sucursalRepository, inventarioRepository, ventaRepository);
    }

    @Test
    void rechazaProductoSinInventarioEnLaSucursal() {
        prepararUsuarioYSucursal();

        when(inventarioRepository.buscarParaVenta(1L, 1L)).thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> servicio.realizarVenta(solicitud(1L, new DetalleVentaRequest(1L, 1))));

        verify(inventarioRepository, never()).save(any());
        verifyNoInteractions(ventaRepository);
    }

    // Métodos auxiliares: construyen los datos comunes de cada prueba.

    private void prepararUsuarioYSucursal() {
        when(usuarioRepository.findById(3L)).thenReturn(Optional.of(usuarioValido()));
        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursal(1L)));
    }

    private Usuario usuarioValido() {
        Usuario usuario = new Usuario();
        usuario.setId(3L);
        usuario.setNombre("Cliente");
        usuario.setApellido("Prueba");
        usuario.setEmail("cliente@ejemplo.cl");
        usuario.setDireccion("Avenida Central 123");
        return usuario;
    }

    private Sucursal sucursal(Long id) {
        Sucursal sucursal = new Sucursal();
        sucursal.setId(id);
        sucursal.setNombre("Sucursal de prueba");
        return sucursal;
    }

    private InventarioSucursal inventario(
            Sucursal sucursal, Long productoId, String precio, int stock) {
        Producto producto = new Producto();
        producto.setId(productoId);
        producto.setNombre("Producto " + productoId);
        producto.setPrecio(new BigDecimal(precio));
        producto.setStock(50);

        InventarioSucursal inventario = new InventarioSucursal();
        inventario.setSucursal(sucursal);
        inventario.setProducto(producto);
        inventario.setStock(stock);
        inventario.setUmbralReposicion(5);

        return inventario;
    }

    private VentaRequest solicitud(Long sucursalId, DetalleVentaRequest... detalles) {
        return new VentaRequest(3L, sucursalId, List.of(detalles));
    }

    private void verificarSinConsultas() {
        verifyNoInteractions(
                usuarioRepository, sucursalRepository, inventarioRepository, ventaRepository);
    }
}
