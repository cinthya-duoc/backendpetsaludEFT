package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Sucursal;
import com.petsalud.backendpetsalud.repository.SucursalRepository;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

/**
 * Pruebas del servicio de sucursales.
 *
 * <p>El repositorio es simulado: no se necesita MySQL. El Validator es real: se ejecutan las
 * restricciones de la entidad.
 */
@ExtendWith(MockitoExtension.class)
class SucursalServiceImplTest {

    @Mock private SucursalRepository sucursalRepository;

    private SucursalServiceImpl sucursalService;

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void prepararValidador() {
        // Construimos una sola vez el validador real.
        validatorFactory = Validation.buildDefaultValidatorFactory();

        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void cerrarValidador() {
        // Liberamos los recursos utilizados por el validador.
        validatorFactory.close();
    }

    @BeforeEach
    void prepararServicio() {
        // Cada prueba comienza con una instancia nueva del servicio.
        sucursalService = new SucursalServiceImpl(sucursalRepository, validator);
    }

    @Test
    void creaUnaSucursalConDatosValidos() {
        Sucursal solicitud = sucursalValida();

        /*
         * Simulamos el identificador generado al guardar.
         * Esto no comprueba la generación real de IDs en MySQL.
         */
        Sucursal guardada = sucursalValida();
        guardada.setId(1L);

        when(sucursalRepository.save(any(Sucursal.class))).thenReturn(guardada);

        Sucursal resultado = sucursalService.crearSucursal(solicitud);

        assertSame(guardada, resultado);
        assertEquals(1L, resultado.getId());

        // Inspeccionamos los datos enviados al repositorio.
        ArgumentCaptor<Sucursal> captor = ArgumentCaptor.forClass(Sucursal.class);

        verify(sucursalRepository).save(captor.capture());

        Sucursal enviada = captor.getValue();

        assertNull(enviada.getId());
        assertEquals("PetSalud Santiago", enviada.getNombre());
        assertEquals("Avenida Central 123", enviada.getDireccion());
        assertEquals("Santiago", enviada.getCiudad());
    }

    @Test
    void rechazaLaCreacionSinSucursal() {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class, () -> sucursalService.crearSucursal(null));

        assertEquals("Los datos de la sucursal son obligatorios", error.getMessage());

        // Una entrada inválida no debe llegar al repositorio.
        verifyNoInteractions(sucursalRepository);
    }

    @Test
    void rechazaLaCreacionConIdentificadorInformado() {
        Sucursal sucursal = sucursalValida();
        sucursal.setId(10L);

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> sucursalService.crearSucursal(sucursal));

        assertEquals("No se debe indicar un ID al crear una sucursal", error.getMessage());

        verifyNoInteractions(sucursalRepository);
    }

    /*
     * Cada campo obligatorio se prueba por separado.
     * Se ejecutan casos con null, texto vacío y espacios.
     */
    @ParameterizedTest(name = "Nombre obligatorio: [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rechazaUnNombreSinContenido(String nombre) {
        Sucursal sucursal = sucursalValida();
        sucursal.setNombre(nombre);

        comprobarRechazoDeCampo(sucursal, "nombre");
    }

    @ParameterizedTest(name = "Dirección obligatoria: [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rechazaUnaDireccionSinContenido(String direccion) {
        Sucursal sucursal = sucursalValida();
        sucursal.setDireccion(direccion);

        comprobarRechazoDeCampo(sucursal, "direccion");
    }

    @ParameterizedTest(name = "Ciudad obligatoria: [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rechazaUnaCiudadSinContenido(String ciudad) {
        Sucursal sucursal = sucursalValida();
        sucursal.setCiudad(ciudad);

        comprobarRechazoDeCampo(sucursal, "ciudad");
    }

    @Test
    void rechazaUnNombreQueSuperaElMaximoPermitido() {
        Sucursal sucursal = sucursalValida();
        sucursal.setNombre("A".repeat(101));

        comprobarRechazoDeCampo(sucursal, "nombre");
    }

    @Test
    void rechazaUnaDireccionQueSuperaElMaximoPermitido() {
        Sucursal sucursal = sucursalValida();
        sucursal.setDireccion("A".repeat(201));

        comprobarRechazoDeCampo(sucursal, "direccion");
    }

    @Test
    void rechazaUnaCiudadQueSuperaElMaximoPermitido() {
        Sucursal sucursal = sucursalValida();
        sucursal.setCiudad("A".repeat(101));

        comprobarRechazoDeCampo(sucursal, "ciudad");
    }

    @Test
    void obtieneUnaSucursalExistente() {
        Sucursal sucursal = sucursalValida();
        sucursal.setId(1L);

        when(sucursalRepository.findById(1L)).thenReturn(Optional.of(sucursal));

        Optional<Sucursal> resultado = sucursalService.obtenerSucursalPorId(1L);

        assertTrue(resultado.isPresent());
        assertSame(sucursal, resultado.orElseThrow());

        verify(sucursalRepository).findById(1L);
    }

    @Test
    void devuelveOptionalVacioCuandoLaSucursalNoExiste() {
        when(sucursalRepository.findById(99L)).thenReturn(Optional.empty());

        Optional<Sucursal> resultado = sucursalService.obtenerSucursalPorId(99L);

        assertTrue(resultado.isEmpty());

        verify(sucursalRepository).findById(99L);
    }

    @ParameterizedTest(name = "Identificador inválido: {0}")
    @ValueSource(longs = {0L, -1L})
    void rechazaIdentificadoresNoPositivos(Long id) {
        comprobarRechazoDeIdentificador(id);
    }

    @Test
    void rechazaUnIdentificadorNulo() {
        comprobarRechazoDeIdentificador(null);
    }

    @Test
    void listaLasSucursalesRegistradas() {
        Sucursal primera = sucursalValida();
        primera.setId(1L);

        Sucursal segunda =
                Sucursal.builder()
                        .id(2L)
                        .nombre("PetSalud Valparaiso")
                        .direccion("Avenida del Mar 456")
                        .ciudad("Valparaiso")
                        .build();

        when(sucursalRepository.findAll()).thenReturn(List.of(primera, segunda));

        List<Sucursal> resultado = sucursalService.listarSucursales();

        assertEquals(2, resultado.size());
        assertSame(primera, resultado.get(0));
        assertSame(segunda, resultado.get(1));

        verify(sucursalRepository).findAll();
    }

    @Test
    void devuelveUnaListaVaciaCuandoNoHaySucursales() {
        when(sucursalRepository.findAll()).thenReturn(List.of());

        List<Sucursal> resultado = sucursalService.listarSucursales();

        assertTrue(resultado.isEmpty());

        verify(sucursalRepository).findAll();
    }

    // Métodos auxiliares: preparan datos y evitan repetir aserciones.

    private Sucursal sucursalValida() {
        return Sucursal.builder()
                .nombre("PetSalud Santiago")
                .direccion("Avenida Central 123")
                .ciudad("Santiago")
                .build();
    }

    private void comprobarRechazoDeCampo(Sucursal sucursal, String campo) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> sucursalService.crearSucursal(sucursal));

        assertTrue(
                error.getMessage().contains(campo + ":"),
                "El mensaje debe identificar el campo inválido");

        verifyNoInteractions(sucursalRepository);
    }

    private void comprobarRechazoDeIdentificador(Long id) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> sucursalService.obtenerSucursalPorId(id));

        assertEquals("El identificador de sucursal debe ser positivo", error.getMessage());

        verifyNoInteractions(sucursalRepository);
    }
}
