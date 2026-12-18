package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.dto.ExpedienteActualizacionRequest;
import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ExpedienteMedicoRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.UsuarioRepository;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Pruebas del servicio de actualización de expedientes.
 *
 * <p>Utilizamos un validador real para comprobar las anotaciones del DTO. Los repositorios están
 * simulados y no requieren conexión a MySQL.
 *
 * <p>Los permisos por rol se comprobarán en las pruebas del controlador.
 */
@ExtendWith(MockitoExtension.class)
class ExpedienteActualizacionServiceTest {

    @Mock private ExpedienteMedicoRepository expedienteMedicoRepository;

    @Mock private MascotaRepository mascotaRepository;

    @Mock private UsuarioRepository usuarioRepository;

    @InjectMocks private ExpedienteMedicoServiceImpl servicio;

    private static ValidatorFactory validatorFactory;

    @BeforeAll
    static void crearValidador() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void cerrarValidador() {
        // Liberamos los recursos del proveedor de validación.
        validatorFactory.close();
    }

    @BeforeEach
    void prepararServicio() {
        /*
         * Mockito inyecta los repositorios simulados.
         * Inyectamos además el validador real, sin cargar Spring.
         */
        ReflectionTestUtils.setField(servicio, "validator", validatorFactory.getValidator());
    }

    @Test
    void actualizaElContenidoYConservaIdentidadFechaYRelaciones() {
        ExpedienteMedico existente = expedienteExistente();

        Long idOriginal = existente.getId();
        LocalDateTime fechaOriginal = existente.getFecha();
        Mascota mascotaOriginal = existente.getMascota();
        Usuario veterinarioOriginal = existente.getVeterinario();

        prepararExpedienteYGuardado(existente);

        ExpedienteActualizacionRequest solicitud = solicitudValida();

        ExpedienteMedico resultado = servicio.actualizarRegistro(2L, solicitud);

        // Revisamos exactamente qué entidad recibe el repositorio.
        ArgumentCaptor<ExpedienteMedico> captor = ArgumentCaptor.forClass(ExpedienteMedico.class);

        verify(expedienteMedicoRepository).save(captor.capture());

        ExpedienteMedico guardado = captor.getValue();

        assertAll(
                () -> assertSame(existente, guardado),
                () -> assertSame(guardado, resultado),
                () -> assertEquals(solicitud.descripcion(), guardado.getDescripcion()),
                () -> assertEquals(solicitud.diagnostico(), guardado.getDiagnostico()),
                () -> assertEquals(solicitud.tratamiento(), guardado.getTratamiento()),
                () -> assertEquals(idOriginal, guardado.getId()),
                () -> assertEquals(fechaOriginal, guardado.getFecha()),
                () -> assertSame(mascotaOriginal, guardado.getMascota()),
                () -> assertSame(veterinarioOriginal, guardado.getVeterinario()));

        // Actualizar el contenido no debe buscar ni reasignar relaciones.
        verifyNoInteractions(mascotaRepository, usuarioRepository);
    }

    @ParameterizedTest(name = "Rechaza identificador inválido: {0}")
    @NullSource
    @ValueSource(longs = {0L, -1L})
    void rechazaIdentificadoresInvalidos(Long id) {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.actualizarRegistro(id, solicitudValida()));

        assertEquals("El identificador del expediente debe ser positivo", error.getMessage());

        verificarQueNoSeConsultaronRepositorios();
    }

    @Test
    void rechazaUnaSolicitudNula() {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.actualizarRegistro(2L, null));

        assertEquals("Los datos de actualización son obligatorios", error.getMessage());

        verificarQueNoSeConsultaronRepositorios();
    }

    @ParameterizedTest(name = "{0}: rechaza {1}")
    @MethodSource("camposInvalidos")
    void rechazaCadaCampoInvalidoAntesDeConsultarLaBase(
            String campo, String escenario, String valor) {
        ExpedienteActualizacionRequest solicitud = solicitudConCampo(campo, valor);

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.actualizarRegistro(2L, solicitud));

        // El mensaje debe identificar el campo que provocó el rechazo.
        assertTrue(error.getMessage().contains(campo + ":"), error.getMessage());

        verificarQueNoSeConsultaronRepositorios();
    }

    @Test
    void informaLosTresCamposInvalidosEnOrdenEstable() {
        ExpedienteActualizacionRequest solicitud = new ExpedienteActualizacionRequest("", "", "");

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> servicio.actualizarRegistro(2L, solicitud));

        String mensaje = error.getMessage();

        assertAll(
                () -> assertTrue(mensaje.contains("descripcion:")),
                () -> assertTrue(mensaje.contains("diagnostico:")),
                () -> assertTrue(mensaje.contains("tratamiento:")),
                () -> assertTrue(mensaje.indexOf("descripcion:") < mensaje.indexOf("diagnostico:")),
                () ->
                        assertTrue(
                                mensaje.indexOf("diagnostico:") < mensaje.indexOf("tratamiento:")));

        verificarQueNoSeConsultaronRepositorios();
    }

    @ParameterizedTest(name = "{0}: permite exactamente 1000 caracteres")
    @ValueSource(strings = {"descripcion", "diagnostico", "tratamiento"})
    void aceptaLaLongitudMaximaPermitida(String campo) {
        ExpedienteMedico existente = expedienteExistente();
        prepararExpedienteYGuardado(existente);

        String texto = "a".repeat(1000);

        ExpedienteActualizacionRequest solicitud = solicitudConCampo(campo, texto);

        ExpedienteMedico resultado = servicio.actualizarRegistro(2L, solicitud);

        assertAll(
                () -> assertEquals(solicitud.descripcion(), resultado.getDescripcion()),
                () -> assertEquals(solicitud.diagnostico(), resultado.getDiagnostico()),
                () -> assertEquals(solicitud.tratamiento(), resultado.getTratamiento()));

        verify(expedienteMedicoRepository).save(existente);
    }

    @Test
    void rechazaLaActualizacionCuandoElExpedienteNoExiste() {
        when(expedienteMedicoRepository.findById(99L)).thenReturn(Optional.empty());

        RecursoNoEncontradoException error =
                assertThrows(
                        RecursoNoEncontradoException.class,
                        () -> servicio.actualizarRegistro(99L, solicitudValida()));

        assertEquals("Expediente no encontrado", error.getMessage());

        verify(expedienteMedicoRepository, never()).save(any(ExpedienteMedico.class));

        verifyNoInteractions(mascotaRepository, usuarioRepository);
    }

    // Genera escenarios identificables para cada campo obligatorio.
    static Stream<Arguments> camposInvalidos() {
        return Stream.of("descripcion", "diagnostico", "tratamiento")
                .flatMap(
                        campo ->
                                Stream.of(
                                        Arguments.of(campo, "valor nulo", (String) null),
                                        Arguments.of(campo, "texto vacío", ""),
                                        Arguments.of(campo, "solo espacios", "   "),
                                        Arguments.of(
                                                campo, "más de 1000 caracteres", "a".repeat(1001)),
                                        Arguments.of(campo, "caracteres no permitidos", "<script>"),
                                        Arguments.of(
                                                campo, "secuencia no permitida", "texto--texto")));
    }

    private void prepararExpedienteYGuardado(ExpedienteMedico existente) {
        when(expedienteMedicoRepository.findById(2L)).thenReturn(Optional.of(existente));

        when(expedienteMedicoRepository.save(any(ExpedienteMedico.class)))
                .thenAnswer(llamada -> llamada.getArgument(0));
    }

    private void verificarQueNoSeConsultaronRepositorios() {
        verifyNoInteractions(expedienteMedicoRepository, mascotaRepository, usuarioRepository);
    }

    private ExpedienteActualizacionRequest solicitudValida() {
        return new ExpedienteActualizacionRequest(
                "Control de seguimiento", "Paciente estable", "Mantener controles preventivos");
    }

    private ExpedienteActualizacionRequest solicitudConCampo(String campo, String valor) {
        ExpedienteActualizacionRequest base = solicitudValida();

        return switch (campo) {
            case "descripcion" ->
                    new ExpedienteActualizacionRequest(
                            valor, base.diagnostico(), base.tratamiento());
            case "diagnostico" ->
                    new ExpedienteActualizacionRequest(
                            base.descripcion(), valor, base.tratamiento());
            case "tratamiento" ->
                    new ExpedienteActualizacionRequest(
                            base.descripcion(), base.diagnostico(), valor);
            default -> throw new IllegalArgumentException("Campo de prueba desconocido: " + campo);
        };
    }

    private ExpedienteMedico expedienteExistente() {
        Usuario veterinario = Usuario.builder().id(4L).rol(Rol.VETERINARIO).build();

        Mascota mascota = Mascota.builder().id(9L).nombre("Luna").build();

        return ExpedienteMedico.builder()
                .id(2L)
                .fecha(LocalDateTime.of(2026, 12, 10, 10, 0))
                .descripcion("Descripcion anterior")
                .diagnostico("Diagnostico anterior")
                .tratamiento("Tratamiento anterior")
                .mascota(mascota)
                .veterinario(veterinario)
                .build();
    }
}
