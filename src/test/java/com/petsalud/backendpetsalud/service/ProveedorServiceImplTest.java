package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Proveedor;
import com.petsalud.backendpetsalud.repository.ProveedorRepository;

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
 * Comprueba las reglas del servicio de proveedores.
 *
 * <p>El Validator es real: ejecuta las restricciones de la entidad. El repositorio es simulado: no
 * se consulta ninguna base de datos.
 */
@ExtendWith(MockitoExtension.class)
class ProveedorServiceImplTest {

    @Mock private ProveedorRepository proveedorRepository;

    private ProveedorServiceImpl servicio;

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void prepararValidador() {
        validatorFactory = Validation.buildDefaultValidatorFactory();

        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void cerrarValidador() {
        validatorFactory.close();
    }

    @BeforeEach
    void prepararServicio() {
        servicio = new ProveedorServiceImpl(proveedorRepository, validator);
    }

    @Test
    void registraProveedorNormalizandoElEmailSinModificarLaEntrada() {
        Proveedor entrada = proveedorValido();
        entrada.setEmail("  Ventas@Ejemplo.cl  ");

        Proveedor guardado = proveedorValido();
        guardado.setId(1L);

        when(proveedorRepository.existsByEmailIgnoreCase("ventas@ejemplo.cl")).thenReturn(false);

        when(proveedorRepository.save(any(Proveedor.class))).thenReturn(guardado);

        Proveedor resultado = servicio.registrarProveedor(entrada);

        assertSame(guardado, resultado);
        assertEquals(1L, resultado.getId());

        /*
         * Capturamos el objeto enviado al repositorio para comprobar
         * que el servicio guarda los datos normalizados.
         */
        ArgumentCaptor<Proveedor> captor = ArgumentCaptor.forClass(Proveedor.class);

        verify(proveedorRepository).save(captor.capture());

        Proveedor enviado = captor.getValue();

        assertNull(enviado.getId());
        assertEquals("Distribuidora Central", enviado.getNombre());
        assertEquals("ventas@ejemplo.cl", enviado.getEmail());
        assertEquals("+56912345678", enviado.getTelefono());

        // El servicio construye una entidad nueva.
        assertNotSame(entrada, enviado);
        assertEquals("  Ventas@Ejemplo.cl  ", entrada.getEmail());

        // La búsqueda de duplicados también usa el email normalizado.
        verify(proveedorRepository).existsByEmailIgnoreCase("ventas@ejemplo.cl");
    }

    @Test
    void rechazaUnProveedorNulo() {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class, () -> servicio.registrarProveedor(null));

        assertEquals("Los datos del proveedor son obligatorios", error.getMessage());

        verifyNoInteractions(proveedorRepository);
    }

    @Test
    void rechazaLaCreacionConIdentificadorInformado() {
        Proveedor proveedor = proveedorValido();
        proveedor.setId(10L);

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarProveedor(proveedor));

        assertEquals("No se debe indicar un ID al registrar un proveedor", error.getMessage());

        verifyNoInteractions(proveedorRepository);
    }

    /*
     * Los campos obligatorios se comprueban por separado.
     * Cada método ejecuta casos con null, vacío y espacios.
     */
    @ParameterizedTest(name = "Nombre obligatorio: [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rechazaUnNombreSinContenido(String nombre) {
        Proveedor proveedor = proveedorValido();
        proveedor.setNombre(nombre);

        comprobarRechazoDeCampo(proveedor, "nombre");
    }

    @ParameterizedTest(name = "Email obligatorio: [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rechazaUnEmailSinContenido(String email) {
        Proveedor proveedor = proveedorValido();
        proveedor.setEmail(email);

        comprobarRechazoDeCampo(proveedor, "email");
    }

    @ParameterizedTest(name = "Teléfono obligatorio: [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rechazaUnTelefonoSinContenido(String telefono) {
        Proveedor proveedor = proveedorValido();
        proveedor.setTelefono(telefono);

        comprobarRechazoDeCampo(proveedor, "telefono");
    }

    @ParameterizedTest(name = "Email inválido: {0}")
    @ValueSource(strings = {"correo", "@ejemplo.cl", "ventas@", "ventas ejemplo@ejemplo.cl"})
    void rechazaUnEmailConFormatoInvalido(String email) {
        Proveedor proveedor = proveedorValido();
        proveedor.setEmail(email);

        comprobarRechazoDeCampo(proveedor, "email");
    }

    @ParameterizedTest(name = "Teléfono inválido: {0}")
    @ValueSource(
            strings = {
                "12345678",
                "1234567890123456",
                "+56ABC123456",
                "++56912345678",
                "912 345 678"
            })
    void rechazaUnTelefonoConFormatoInvalido(String telefono) {
        Proveedor proveedor = proveedorValido();
        proveedor.setTelefono(telefono);

        comprobarRechazoDeCampo(proveedor, "telefono");
    }

    @ParameterizedTest(name = "Teléfono válido: {0}")
    @ValueSource(strings = {"912345678", "+56912345678", "123456789012345"})
    void aceptaLosFormatosTelefonicosPermitidos(String telefono) {
        Proveedor entrada = proveedorValido();
        entrada.setTelefono(telefono);

        when(proveedorRepository.existsByEmailIgnoreCase("ventas@ejemplo.cl")).thenReturn(false);

        // Devuelve el objeto recibido para inspeccionar su contenido.
        when(proveedorRepository.save(any(Proveedor.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        Proveedor resultado = servicio.registrarProveedor(entrada);

        assertEquals(telefono, resultado.getTelefono());

        verify(proveedorRepository).save(any(Proveedor.class));
    }

    @Test
    void rechazaUnNombreQueSuperaElMaximoPermitido() {
        Proveedor proveedor = proveedorValido();
        proveedor.setNombre("A".repeat(151));

        comprobarRechazoDeCampo(proveedor, "nombre");
    }

    @Test
    void rechazaUnEmailQueSuperaElMaximoPermitido() {
        Proveedor proveedor = proveedorValido();

        /*
         * Cada parte del email tiene un tamaño razonable,
         * pero el conjunto supera los 150 caracteres permitidos.
         */
        proveedor.setEmail("a".repeat(60) + "@" + "b".repeat(50) + "." + "c".repeat(40) + ".cl");

        comprobarRechazoDeCampo(proveedor, "email");
    }

    @Test
    void rechazaUnEmailDuplicadoDespuesDeNormalizarlo() {
        Proveedor proveedor = proveedorValido();
        proveedor.setEmail("  VENTAS@EJEMPLO.CL  ");

        when(proveedorRepository.existsByEmailIgnoreCase("ventas@ejemplo.cl")).thenReturn(true);

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarProveedor(proveedor));

        assertEquals("Ya existe un proveedor con ese email", error.getMessage());

        verify(proveedorRepository).existsByEmailIgnoreCase("ventas@ejemplo.cl");

        verify(proveedorRepository, never()).save(any(Proveedor.class));
    }

    @Test
    void obtieneUnProveedorExistente() {
        Proveedor proveedor = proveedorValido();
        proveedor.setId(1L);

        when(proveedorRepository.findById(1L)).thenReturn(Optional.of(proveedor));

        Optional<Proveedor> resultado = servicio.obtenerProveedorPorId(1L);

        assertTrue(resultado.isPresent());
        assertSame(proveedor, resultado.orElseThrow());

        verify(proveedorRepository).findById(1L);
    }

    @Test
    void devuelveOptionalVacioCuandoElProveedorNoExiste() {
        when(proveedorRepository.findById(99L)).thenReturn(Optional.empty());

        Optional<Proveedor> resultado = servicio.obtenerProveedorPorId(99L);

        assertTrue(resultado.isEmpty());

        verify(proveedorRepository).findById(99L);
    }

    @ParameterizedTest(name = "Identificador inválido: {0}")
    @ValueSource(longs = {0L, -1L})
    void rechazaIdentificadoresNoPositivos(Long id) {
        comprobarIdentificadorInvalido(id);
    }

    @Test
    void rechazaUnIdentificadorNulo() {
        comprobarIdentificadorInvalido(null);
    }

    @Test
    void listaLosProveedoresRegistrados() {
        Proveedor primero = proveedorValido();
        primero.setId(1L);

        Proveedor segundo =
                Proveedor.builder()
                        .id(2L)
                        .nombre("Distribuidora Costa")
                        .email("contacto@costa.cl")
                        .telefono("912345679")
                        .build();

        when(proveedorRepository.findAll()).thenReturn(List.of(primero, segundo));

        List<Proveedor> resultado = servicio.listarProveedores();

        assertEquals(2, resultado.size());
        assertSame(primero, resultado.get(0));
        assertSame(segundo, resultado.get(1));

        verify(proveedorRepository).findAll();
    }

    @Test
    void devuelveListaVaciaCuandoNoHayProveedores() {
        when(proveedorRepository.findAll()).thenReturn(List.of());

        assertTrue(servicio.listarProveedores().isEmpty());

        verify(proveedorRepository).findAll();
    }

    // Métodos auxiliares para preparar datos y compartir aserciones.

    private Proveedor proveedorValido() {
        return Proveedor.builder()
                .nombre("Distribuidora Central")
                .email("ventas@ejemplo.cl")
                .telefono("+56912345678")
                .build();
    }

    private void comprobarRechazoDeCampo(Proveedor proveedor, String campo) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.registrarProveedor(proveedor));

        assertTrue(
                error.getMessage().contains(campo + ":"),
                "El mensaje debe identificar el campo inválido");

        // Los datos inválidos se rechazan antes de consultar o guardar.
        verifyNoInteractions(proveedorRepository);
    }

    private void comprobarIdentificadorInvalido(Long id) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class, () -> servicio.obtenerProveedorPorId(id));

        assertEquals("El identificador de proveedor debe ser positivo", error.getMessage());

        verifyNoInteractions(proveedorRepository);
    }
}
