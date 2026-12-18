package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ExpedienteMedicoRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.SeguimientoSaludRepository;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Pruebas de negocio sin iniciar Spring ni utilizar una base. Las restricciones Jakarta se ejecutan
 * con un validador real.
 */
@ExtendWith(MockitoExtension.class)
class SeguimientoSaludServiceTest {

    @Mock private SeguimientoSaludRepository seguimientos;

    @Mock private ExpedienteMedicoRepository expedientes;

    @Mock private MascotaRepository mascotas;

    private static ValidatorFactory validatorFactory;
    private SeguimientoSaludService servicio;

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
                new SeguimientoSaludService(
                        seguimientos, expedientes, mascotas, validatorFactory.getValidator());
    }

    @ParameterizedTest(name = "Registra seguimiento de tipo {0}")
    @EnumSource(TipoSeguimientoSalud.class)
    void registraAmbosTiposConElExpedienteIndicado(TipoSeguimientoSalud tipo) {
        SeguimientoSalud solicitud = solicitudValida();
        solicitud.setTipo(tipo);

        // El cuerpo no debe decidir el expediente ni la fecha de creación.
        ExpedienteMedico expedienteDelCuerpo = new ExpedienteMedico();
        expedienteDelCuerpo.setId(99L);
        solicitud.setExpediente(expedienteDelCuerpo);
        solicitud.setFechaCreacion(LocalDateTime.of(2000, 1, 1, 0, 0));

        ExpedienteMedico expedienteReal = new ExpedienteMedico();
        expedienteReal.setId(2L);

        when(expedientes.findById(2L)).thenReturn(Optional.of(expedienteReal));
        when(seguimientos.save(any(SeguimientoSalud.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        LocalDateTime antes = LocalDateTime.now();
        SeguimientoSalud guardado = servicio.registrar(2L, solicitud);
        LocalDateTime despues = LocalDateTime.now();

        assertAll(
                () -> assertNotSame(solicitud, guardado),
                () -> assertSame(expedienteReal, guardado.getExpediente()),
                () -> assertEquals(tipo, guardado.getTipo()),
                () -> assertEquals(solicitud.getFechaProgramada(), guardado.getFechaProgramada()),
                () -> assertEquals(solicitud.getMotivo(), guardado.getMotivo()),
                () -> assertFalse(guardado.getFechaCreacion().isBefore(antes)),
                () -> assertFalse(guardado.getFechaCreacion().isAfter(despues)),
                // El servicio no modifica la solicitud original.
                () -> assertSame(expedienteDelCuerpo, solicitud.getExpediente()),
                () ->
                        assertEquals(
                                LocalDateTime.of(2000, 1, 1, 0, 0), solicitud.getFechaCreacion()));

        verify(seguimientos).save(guardado);
    }

    @Test
    void permiteProgramarParaHoy() {
        SeguimientoSalud solicitud = solicitudValida();
        solicitud.setFechaProgramada(LocalDate.now());

        when(expedientes.findById(2L)).thenReturn(Optional.of(new ExpedienteMedico()));
        when(seguimientos.save(any(SeguimientoSalud.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        SeguimientoSalud guardado = servicio.registrar(2L, solicitud);

        assertEquals(solicitud.getFechaProgramada(), guardado.getFechaProgramada());
    }

    @Test
    void rechazaFechaProgramadaPasada() {
        SeguimientoSalud solicitud = solicitudValida();
        solicitud.setFechaProgramada(LocalDate.now().minusDays(1));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        assertEquals("La fecha programada no puede ser pasada", error.getMessage());

        verificarSinConsultas();
    }

    @Test
    void rechazaFechaProgramadaAusente() {
        SeguimientoSalud solicitud = solicitudValida();
        solicitud.setFechaProgramada(null);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaTipoAusente() {
        SeguimientoSalud solicitud = solicitudValida();
        solicitud.setTipo(null);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaMotivoVacio() {
        SeguimientoSalud solicitud = solicitudValida();
        solicitud.setMotivo(" ");

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaSolicitudNula() {
        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, null));

        verificarSinConsultas();
    }

    @Test
    void rechazaIdentificadorEnUnNuevoSeguimiento() {
        SeguimientoSalud solicitud = solicitudValida();
        solicitud.setId(10L);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaExpedienteInexistente() {
        when(expedientes.findById(99L)).thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> servicio.registrar(99L, solicitudValida()));

        verifyNoInteractions(seguimientos, mascotas);
    }

    @Test
    void permiteConsultarUnSeguimientoQueYaVencio() {
        SeguimientoSalud registro = solicitudValida();
        registro.setId(10L);
        registro.setFechaProgramada(LocalDate.now().minusDays(10));

        when(seguimientos.findById(10L)).thenReturn(Optional.of(registro));

        /*
         * Una fecha pasada impide crear una programación nueva,
         * pero no debe impedir consultar el historial existente.
         */
        assertSame(registro, servicio.obtenerPorId(10L));
    }

    @Test
    void rechazaSeguimientoInexistente() {
        when(seguimientos.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.obtenerPorId(99L));
    }

    @Test
    void mascotaExistenteSinSeguimientosDevuelveListaVacia() {
        when(mascotas.existsById(9L)).thenReturn(true);
        when(seguimientos.findByExpediente_Mascota_IdOrderByFechaProgramadaAscIdAsc(9L))
                .thenReturn(List.of());

        assertTrue(servicio.listarPorMascota(9L).isEmpty());

        verify(seguimientos).findByExpediente_Mascota_IdOrderByFechaProgramadaAscIdAsc(9L);
    }

    @Test
    void rechazaMascotaInexistenteAntesDeConsultarSeguimientos() {
        when(mascotas.existsById(99L)).thenReturn(false);

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.listarPorMascota(99L));

        verifyNoInteractions(seguimientos);
    }

    @Test
    void rechazaIdentificadoresInvalidosAntesDeConsultar() {
        assertAll(
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.registrar(null, solicitudValida())),
                () -> assertThrows(IllegalArgumentException.class, () -> servicio.obtenerPorId(0L)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.listarPorMascota(-1L)));

        verificarSinConsultas();
    }

    // Solicitud válida común, con una fecha futura.
    private SeguimientoSalud solicitudValida() {
        return SeguimientoSalud.builder()
                .tipo(TipoSeguimientoSalud.CONTROL_MEDICO)
                .fechaProgramada(LocalDate.now().plusDays(7))
                .motivo("Control preventivo")
                .build();
    }

    private void verificarSinConsultas() {
        verifyNoInteractions(seguimientos, expedientes, mascotas);
    }
}
