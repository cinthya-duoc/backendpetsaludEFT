package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.ConfiguracionReposicion;
import com.petsalud.backendpetsalud.entity.InventarioSucursal;
import com.petsalud.backendpetsalud.entity.Proveedor;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ConfiguracionReposicionRepository;
import com.petsalud.backendpetsalud.repository.InventarioSucursalRepository;
import com.petsalud.backendpetsalud.repository.ProveedorRepository;
import com.petsalud.backendpetsalud.repository.SucursalRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

/**
 * Pruebas de las reglas de configuración de reposición.
 *
 * <p>Se simulan los repositorios para aislar el servicio. No se comprueba aquí la persistencia ni
 * la restricción única real.
 */
@ExtendWith(MockitoExtension.class)
class ConfiguracionReposicionServiceImplTest {

    @Mock private ConfiguracionReposicionRepository configuracionRepository;

    @Mock private InventarioSucursalRepository inventarioRepository;

    @Mock private ProveedorRepository proveedorRepository;

    @Mock private SucursalRepository sucursalRepository;

    private ConfiguracionReposicionServiceImpl servicio;

    @BeforeEach
    void prepararServicio() {
        servicio =
                new ConfiguracionReposicionServiceImpl(
                        configuracionRepository,
                        inventarioRepository,
                        proveedorRepository,
                        sucursalRepository);
    }

    @Test
    void registraLaConfiguracionConLasAsociacionesCorrectas() {
        InventarioSucursal inventario = inventarioDePrueba();
        Proveedor proveedor = proveedorDePrueba();

        when(inventarioRepository.findById(10L)).thenReturn(Optional.of(inventario));

        when(proveedorRepository.findById(3L)).thenReturn(Optional.of(proveedor));

        when(configuracionRepository.existsByInventario_Id(10L)).thenReturn(false);

        ConfiguracionReposicion guardada = configuracionDePrueba(inventario, proveedor, 20);

        guardada.setId(1L);

        when(configuracionRepository.save(any(ConfiguracionReposicion.class))).thenReturn(guardada);

        ConfiguracionReposicion resultado = servicio.registrarConfiguracion(10L, 3L, 20);

        assertSame(guardada, resultado);

        // Inspeccionamos el registro enviado al repositorio.
        ArgumentCaptor<ConfiguracionReposicion> captor =
                ArgumentCaptor.forClass(ConfiguracionReposicion.class);

        verify(configuracionRepository).save(captor.capture());

        ConfiguracionReposicion enviada = captor.getValue();

        assertNull(enviada.getId());
        assertSame(inventario, enviada.getInventario());
        assertSame(proveedor, enviada.getProveedor());
        assertEquals(Integer.valueOf(20), enviada.getCantidadReposicion());

        /*
         * Definir la regla no modifica el stock
         * ni guarda cambios en el inventario o el proveedor.
         */
        assertEquals(Integer.valueOf(4), inventario.getStock());

        verify(inventarioRepository, never()).save(any(InventarioSucursal.class));

        verify(proveedorRepository, never()).save(any(Proveedor.class));
    }

    @ParameterizedTest(name = "Cantidad válida: {0}")
    @ValueSource(ints = {1, 100000})
    void aceptaLosLimitesDeCantidadPermitidos(int cantidad) {
        InventarioSucursal inventario = inventarioDePrueba();
        Proveedor proveedor = proveedorDePrueba();

        when(inventarioRepository.findById(10L)).thenReturn(Optional.of(inventario));

        when(proveedorRepository.findById(3L)).thenReturn(Optional.of(proveedor));

        when(configuracionRepository.existsByInventario_Id(10L)).thenReturn(false);

        when(configuracionRepository.save(any(ConfiguracionReposicion.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        ConfiguracionReposicion resultado = servicio.registrarConfiguracion(10L, 3L, cantidad);

        assertEquals(Integer.valueOf(cantidad), resultado.getCantidadReposicion());
    }

    @ParameterizedTest(name = "Inventario inválido: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaUnIdentificadorDeInventarioInvalido(Long id) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarConfiguracion(id, 3L, 20));

        assertEquals("inventarioId debe ser un identificador positivo", error.getMessage());

        comprobarQueNoConsultaRepositorios();
    }

    @ParameterizedTest(name = "Proveedor inválido: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaUnIdentificadorDeProveedorInvalido(Long id) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarConfiguracion(10L, id, 20));

        assertEquals("proveedorId debe ser un identificador positivo", error.getMessage());

        comprobarQueNoConsultaRepositorios();
    }

    @ParameterizedTest(name = "Cantidad inválida: {0}")
    @NullSource
    @ValueSource(ints = {-1, 0, 100001})
    void rechazaUnaCantidadInvalida(Integer cantidad) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarConfiguracion(10L, 3L, cantidad));

        assertEquals("La cantidad de reposición debe estar entre 1 y 100000", error.getMessage());

        comprobarQueNoConsultaRepositorios();
    }

    @Test
    void rechazaElRegistroCuandoElInventarioNoExiste() {
        when(inventarioRepository.findById(10L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class,
                        () -> servicio.registrarConfiguracion(10L, 3L, 20));

        assertEquals("Inventario no encontrado", error.getMessage());

        verifyNoInteractions(proveedorRepository, configuracionRepository, sucursalRepository);
    }

    @Test
    void rechazaElRegistroCuandoElProveedorNoExiste() {
        when(inventarioRepository.findById(10L)).thenReturn(Optional.of(inventarioDePrueba()));

        when(proveedorRepository.findById(3L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class,
                        () -> servicio.registrarConfiguracion(10L, 3L, 20));

        assertEquals("Proveedor no encontrado", error.getMessage());

        verifyNoInteractions(configuracionRepository, sucursalRepository);
    }

    @Test
    void rechazaUnaConfiguracionDuplicada() {
        when(inventarioRepository.findById(10L)).thenReturn(Optional.of(inventarioDePrueba()));

        when(proveedorRepository.findById(3L)).thenReturn(Optional.of(proveedorDePrueba()));

        when(configuracionRepository.existsByInventario_Id(10L)).thenReturn(true);

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarConfiguracion(10L, 3L, 20));

        assertEquals("El inventario ya tiene una configuración de reposición", error.getMessage());

        verify(configuracionRepository, never()).save(any(ConfiguracionReposicion.class));
    }

    @Test
    void obtieneLaConfiguracionDelInventarioIndicado() {
        ConfiguracionReposicion configuracion =
                configuracionDePrueba(inventarioDePrueba(), proveedorDePrueba(), 20);

        when(configuracionRepository.findByInventario_Id(10L))
                .thenReturn(Optional.of(configuracion));

        ConfiguracionReposicion resultado = servicio.obtenerPorInventario(10L);

        assertSame(configuracion, resultado);

        verify(configuracionRepository).findByInventario_Id(10L);
    }

    @Test
    void informaCuandoLaConfiguracionNoExiste() {
        when(configuracionRepository.findByInventario_Id(10L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class,
                        () -> servicio.obtenerPorInventario(10L));

        assertEquals("Configuración de reposición no encontrada", error.getMessage());
    }

    @ParameterizedTest(name = "Consulta con inventario inválido: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaLaConsultaConInventarioInvalido(Long id) {
        assertThrows(IllegalArgumentException.class, () -> servicio.obtenerPorInventario(id));

        comprobarQueNoConsultaRepositorios();
    }

    @Test
    void listaConfiguracionesDeUnaSucursalExistente() {
        ConfiguracionReposicion configuracion =
                configuracionDePrueba(inventarioDePrueba(), proveedorDePrueba(), 20);

        when(sucursalRepository.existsById(1L)).thenReturn(true);

        when(configuracionRepository.findByInventario_Sucursal_Id(1L))
                .thenReturn(List.of(configuracion));

        List<ConfiguracionReposicion> resultado = servicio.listarPorSucursal(1L);

        assertEquals(1, resultado.size());
        assertSame(configuracion, resultado.get(0));

        verify(configuracionRepository).findByInventario_Sucursal_Id(1L);
    }

    @Test
    void devuelveListaVaciaSiLaSucursalNoTieneConfiguraciones() {
        when(sucursalRepository.existsById(1L)).thenReturn(true);

        when(configuracionRepository.findByInventario_Sucursal_Id(1L)).thenReturn(List.of());

        assertTrue(servicio.listarPorSucursal(1L).isEmpty());
    }

    @Test
    void rechazaElListadoDeUnaSucursalInexistente() {
        when(sucursalRepository.existsById(99L)).thenReturn(false);

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class, () -> servicio.listarPorSucursal(99L));

        assertEquals("Sucursal no encontrada", error.getMessage());

        verifyNoInteractions(configuracionRepository);
    }

    @ParameterizedTest(name = "Sucursal inválida: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaElListadoConSucursalInvalida(Long id) {
        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> servicio.listarPorSucursal(id));

        assertEquals("sucursalId debe ser un identificador positivo", error.getMessage());

        comprobarQueNoConsultaRepositorios();
    }

    // Métodos auxiliares para preparar únicamente los datos necesarios.

    private InventarioSucursal inventarioDePrueba() {
        return InventarioSucursal.builder().id(10L).stock(4).umbralReposicion(5).build();
    }

    private Proveedor proveedorDePrueba() {
        return Proveedor.builder().id(3L).nombre("Distribuidora Central").build();
    }

    private ConfiguracionReposicion configuracionDePrueba(
            InventarioSucursal inventario, Proveedor proveedor, int cantidad) {
        return ConfiguracionReposicion.builder()
                .inventario(inventario)
                .proveedor(proveedor)
                .cantidadReposicion(cantidad)
                .build();
    }

    private void comprobarQueNoConsultaRepositorios() {
        verifyNoInteractions(
                configuracionRepository,
                inventarioRepository,
                proveedorRepository,
                sucursalRepository);
    }
}
