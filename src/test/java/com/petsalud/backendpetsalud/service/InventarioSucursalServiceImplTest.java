package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.InventarioSucursal;
import com.petsalud.backendpetsalud.entity.Producto;
import com.petsalud.backendpetsalud.entity.Sucursal;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.InventarioSucursalRepository;
import com.petsalud.backendpetsalud.repository.ProductoRepository;
import com.petsalud.backendpetsalud.repository.SucursalRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

/**
 * Comprueba las reglas del servicio de inventario por sucursal.
 *
 * <p>Los repositorios son simulados: estas pruebas no ejecutan SQL, no comprueban el bloqueo
 * optimista ni la restricción única real.
 */
@ExtendWith(MockitoExtension.class)
class InventarioSucursalServiceImplTest {

    @Mock private InventarioSucursalRepository inventarioRepository;

    @Mock private SucursalRepository sucursalRepository;

    @Mock private ProductoRepository productoRepository;

    private InventarioSucursalServiceImpl servicio;

    @BeforeEach
    void prepararServicio() {
        /*
         * Solo compartimos la construcción del servicio.
         * Cada prueba configura las respuestas que necesita,
         * evitando simulaciones innecesarias.
         */
        servicio =
                new InventarioSucursalServiceImpl(
                        inventarioRepository, sucursalRepository, productoRepository);
    }

    @Test
    void registraInventarioConLasAsociacionesCorrectas() {
        Sucursal sucursal = sucursalDePrueba();
        Producto producto = productoDePrueba();

        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursal));

        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto));

        when(inventarioRepository.existsBySucursal_IdAndProducto_Id(1L, 2L)).thenReturn(false);

        InventarioSucursal guardado = inventarioDePrueba(sucursal, producto, 20, 5);

        guardado.setId(10L);

        when(inventarioRepository.save(any(InventarioSucursal.class))).thenReturn(guardado);

        InventarioSucursal resultado = servicio.registrarInventario(1L, 2L, 20, 5);

        assertSame(guardado, resultado);

        // Inspeccionamos el objeto enviado al repositorio.
        ArgumentCaptor<InventarioSucursal> captor =
                ArgumentCaptor.forClass(InventarioSucursal.class);

        verify(inventarioRepository).save(captor.capture());

        InventarioSucursal enviado = captor.getValue();

        assertNull(enviado.getId());
        assertNull(enviado.getVersion());
        assertSame(sucursal, enviado.getSucursal());
        assertSame(producto, enviado.getProducto());
        assertEquals(Integer.valueOf(20), enviado.getStock());
        assertEquals(Integer.valueOf(5), enviado.getUmbralReposicion());

        // Registrar existencias por sede no modifica Producto.stock.
        assertEquals(Integer.valueOf(50), producto.getStock());
        verify(productoRepository, never()).save(any(Producto.class));
    }

    @ParameterizedTest(name = "Stock {0}, umbral {1}")
    @CsvSource({"0, 0", "0, 5", "5, 5", "100000, 100000"})
    void aceptaCantidadesEnLosLimitesPermitidos(int stock, int umbral) {
        Sucursal sucursal = sucursalDePrueba();
        Producto producto = productoDePrueba();

        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursal));

        when(productoRepository.findById(2L)).thenReturn(Optional.of(producto));

        when(inventarioRepository.existsBySucursal_IdAndProducto_Id(1L, 2L)).thenReturn(false);

        // Devuelve el mismo registro recibido para inspeccionar sus datos.
        when(inventarioRepository.save(any(InventarioSucursal.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        InventarioSucursal resultado = servicio.registrarInventario(1L, 2L, stock, umbral);

        assertEquals(Integer.valueOf(stock), resultado.getStock());
        assertEquals(Integer.valueOf(umbral), resultado.getUmbralReposicion());
    }

    @ParameterizedTest(name = "Sucursal inválida: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaUnIdentificadorDeSucursalInvalido(Long id) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarInventario(id, 2L, 20, 5));

        assertEquals("sucursalId debe ser un identificador positivo", error.getMessage());

        comprobarQueNoConsultaRepositorios();
    }

    @ParameterizedTest(name = "Producto inválido: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaUnIdentificadorDeProductoInvalido(Long id) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarInventario(1L, id, 20, 5));

        assertEquals("productoId debe ser un identificador positivo", error.getMessage());

        comprobarQueNoConsultaRepositorios();
    }

    @ParameterizedTest(name = "Stock inválido: {0}")
    @NullSource
    @ValueSource(ints = {-1, 100001})
    void rechazaUnStockInvalido(Integer stock) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarInventario(1L, 2L, stock, 5));

        assertEquals("stock debe estar entre 0 y 100000", error.getMessage());

        comprobarQueNoConsultaRepositorios();
    }

    @ParameterizedTest(name = "Umbral inválido: {0}")
    @NullSource
    @ValueSource(ints = {-1, 100001})
    void rechazaUnUmbralInvalido(Integer umbral) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarInventario(1L, 2L, 20, umbral));

        assertEquals("umbralReposicion debe estar entre 0 y 100000", error.getMessage());

        comprobarQueNoConsultaRepositorios();
    }

    @Test
    void rechazaElRegistroCuandoLaSucursalNoExiste() {
        when(sucursalRepository.findById(1L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class,
                        () -> servicio.registrarInventario(1L, 2L, 20, 5));

        assertEquals("Sucursal no encontrada", error.getMessage());

        verifyNoInteractions(productoRepository, inventarioRepository);
    }

    @Test
    void rechazaElRegistroCuandoElProductoNoExiste() {
        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursalDePrueba()));

        when(productoRepository.findById(2L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class,
                        () -> servicio.registrarInventario(1L, 2L, 20, 5));

        assertEquals("Producto no encontrado", error.getMessage());
        verifyNoInteractions(inventarioRepository);
    }

    @Test
    void rechazaUnInventarioDuplicado() {
        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursalDePrueba()));

        when(productoRepository.findById(2L)).thenReturn(Optional.of(productoDePrueba()));

        when(inventarioRepository.existsBySucursal_IdAndProducto_Id(1L, 2L)).thenReturn(true);

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarInventario(1L, 2L, 20, 5));

        assertEquals("El producto ya tiene inventario en esta sucursal", error.getMessage());

        verify(inventarioRepository, never()).save(any(InventarioSucursal.class));
    }

    @Test
    void obtieneElInventarioDeLaSucursalYProductoIndicados() {
        InventarioSucursal inventario =
                inventarioDePrueba(sucursalDePrueba(), productoDePrueba(), 20, 5);

        when(inventarioRepository.findBySucursal_IdAndProducto_Id(1L, 2L))
                .thenReturn(Optional.of(inventario));

        InventarioSucursal resultado = servicio.obtenerInventario(1L, 2L);

        assertSame(inventario, resultado);

        verify(inventarioRepository).findBySucursal_IdAndProducto_Id(1L, 2L);
    }

    @Test
    void informaCuandoElInventarioNoExiste() {
        when(inventarioRepository.findBySucursal_IdAndProducto_Id(1L, 2L))
                .thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class,
                        () -> servicio.obtenerInventario(1L, 2L));

        assertEquals(
                "Inventario no encontrado para la sucursal " + "y el producto indicados",
                error.getMessage());
    }

    @Test
    void listaElInventarioDeUnaSucursalExistente() {
        Sucursal sucursal = sucursalDePrueba();

        InventarioSucursal inventario = inventarioDePrueba(sucursal, productoDePrueba(), 20, 5);

        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursal));

        when(inventarioRepository.findBySucursal_Id(1L)).thenReturn(List.of(inventario));

        List<InventarioSucursal> resultado = servicio.listarPorSucursal(1L);

        assertEquals(1, resultado.size());
        assertSame(inventario, resultado.get(0));

        verify(inventarioRepository).findBySucursal_Id(1L);
    }

    @Test
    void devuelveListaVaciaSiLaSucursalNoTieneInventario() {
        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursalDePrueba()));

        when(inventarioRepository.findBySucursal_Id(1L)).thenReturn(List.of());

        assertTrue(servicio.listarPorSucursal(1L).isEmpty());
    }

    @Test
    void noListaInventarioDeUnaSucursalInexistente() {
        when(sucursalRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.listarPorSucursal(99L));

        verifyNoInteractions(inventarioRepository);
    }

    @Test
    void consultaLosProductosBajoUmbralDeLaSucursal() {
        Sucursal sucursal = sucursalDePrueba();

        InventarioSucursal inventario = inventarioDePrueba(sucursal, productoDePrueba(), 2, 5);

        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursal));

        when(inventarioRepository.buscarBajoUmbralPorSucursal(1L)).thenReturn(List.of(inventario));

        List<InventarioSucursal> resultado = servicio.listarBajoUmbral(1L);

        assertEquals(1, resultado.size());
        assertSame(inventario, resultado.get(0));

        /*
         * Comprobamos que el servicio utiliza la consulta adecuada.
         * El filtrado SQL real se probará con una prueba de repositorio.
         */
        verify(inventarioRepository).buscarBajoUmbralPorSucursal(1L);
    }

    @Test
    void devuelveListaVaciaCuandoNoHayProductosBajoUmbral() {
        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursalDePrueba()));

        when(inventarioRepository.buscarBajoUmbralPorSucursal(1L)).thenReturn(List.of());

        assertTrue(servicio.listarBajoUmbral(1L).isEmpty());
    }

    @Test
    void noConsultaStockBajoDeUnaSucursalInexistente() {
        when(sucursalRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.listarBajoUmbral(99L));

        verifyNoInteractions(inventarioRepository);
    }

    // Métodos auxiliares para preparar datos sin repetirlos.

    private Sucursal sucursalDePrueba() {
        return Sucursal.builder()
                .id(1L)
                .nombre("PetSalud Santiago")
                .direccion("Avenida Central 123")
                .ciudad("Santiago")
                .build();
    }

    private Producto productoDePrueba() {
        return Producto.builder().id(2L).stock(50).build();
    }

    private InventarioSucursal inventarioDePrueba(
            Sucursal sucursal, Producto producto, int stock, int umbral) {
        return InventarioSucursal.builder()
                .sucursal(sucursal)
                .producto(producto)
                .stock(stock)
                .umbralReposicion(umbral)
                .build();
    }

    private void comprobarQueNoConsultaRepositorios() {
        verifyNoInteractions(sucursalRepository, productoRepository, inventarioRepository);
    }
}
