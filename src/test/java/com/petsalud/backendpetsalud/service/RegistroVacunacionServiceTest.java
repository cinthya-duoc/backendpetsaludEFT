package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.RegistroVacunacion;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.ExpedienteMedicoRepository;
import com.petsalud.backendpetsalud.repository.MascotaRepository;
import com.petsalud.backendpetsalud.repository.RegistroVacunacionRepository;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Pruebas de negocio sin iniciar Spring ni consultar una base. Las restricciones Jakarta se
 * ejecutan con un validador real.
 */
@ExtendWith(MockitoExtension.class)
class RegistroVacunacionServiceTest {

    @Mock private RegistroVacunacionRepository vacunaciones;

    @Mock private ExpedienteMedicoRepository expedientes;

    @Mock private MascotaRepository mascotas;

    private static ValidatorFactory validatorFactory;
    private RegistroVacunacionService servicio;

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
                new RegistroVacunacionService(
                        vacunaciones, expedientes, mascotas, validatorFactory.getValidator());
    }

    @Test
    void registraVacunaConElExpedienteIndicado() {
        RegistroVacunacion solicitud = solicitudValida();

        // Una relación enviada en el cuerpo no debe sustituir al ID indicado.
        ExpedienteMedico expedienteDelCuerpo = new ExpedienteMedico();
        expedienteDelCuerpo.setId(99L);
        solicitud.setExpediente(expedienteDelCuerpo);

        ExpedienteMedico expedienteReal = new ExpedienteMedico();
        expedienteReal.setId(2L);

        when(expedientes.findById(2L)).thenReturn(Optional.of(expedienteReal));
        when(vacunaciones.save(any(RegistroVacunacion.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        RegistroVacunacion resultado = servicio.registrar(2L, solicitud);

        assertAll(
                () -> assertNotSame(solicitud, resultado),
                () -> assertSame(expedienteReal, resultado.getExpediente()),
                () -> assertEquals("Antirrabica", resultado.getVacuna()),
                () -> assertEquals(solicitud.getFechaAplicacion(), resultado.getFechaAplicacion()),
                () -> assertEquals(solicitud.getProximaDosis(), resultado.getProximaDosis()),
                // La solicitud original no se modifica.
                () -> assertSame(expedienteDelCuerpo, solicitud.getExpediente()));

        verify(vacunaciones).save(resultado);
    }

    @Test
    void permiteUnaVacunaSinProximaDosis() {
        RegistroVacunacion solicitud = solicitudValida();
        solicitud.setProximaDosis(null);

        when(expedientes.findById(2L)).thenReturn(Optional.of(new ExpedienteMedico()));
        when(vacunaciones.save(any(RegistroVacunacion.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        assertNull(servicio.registrar(2L, solicitud).getProximaDosis());
    }

    @Test
    void admiteUnaProximaDosisHistoricaYaVencida() {
        RegistroVacunacion solicitud = solicitudValida();
        solicitud.setFechaAplicacion(LocalDate.now().minusYears(2));
        solicitud.setProximaDosis(LocalDate.now().minusYears(1));

        when(expedientes.findById(2L)).thenReturn(Optional.of(new ExpedienteMedico()));
        when(vacunaciones.save(any(RegistroVacunacion.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        assertNotNull(servicio.registrar(2L, solicitud));
    }

    @Test
    void rechazaFechaDeAplicacionFutura() {
        RegistroVacunacion solicitud = solicitudValida();
        solicitud.setFechaAplicacion(LocalDate.now().plusDays(1));
        solicitud.setProximaDosis(LocalDate.now().plusYears(1));

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaFechaDeAplicacionAusente() {
        RegistroVacunacion solicitud = solicitudValida();
        solicitud.setFechaAplicacion(null);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaProximaDosisIgualOAnteriorALaAplicacion() {
        LocalDate aplicacion = LocalDate.now().minusDays(10);

        for (LocalDate proxima : List.of(aplicacion, aplicacion.minusDays(1))) {
            RegistroVacunacion solicitud = solicitudValida();
            solicitud.setFechaAplicacion(aplicacion);
            solicitud.setProximaDosis(proxima);

            IllegalArgumentException error =
                    assertThrows(
                            IllegalArgumentException.class,
                            () -> servicio.registrar(2L, solicitud));

            assertEquals("La próxima dosis debe ser posterior a la aplicación", error.getMessage());
        }

        verificarSinConsultas();
    }

    @Test
    void rechazaVacunaSinNombre() {
        RegistroVacunacion solicitud = solicitudValida();
        solicitud.setVacuna(" ");

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaIdentificadorEnUnaNuevaVacunacion() {
        RegistroVacunacion solicitud = solicitudValida();
        solicitud.setId(10L);

        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, solicitud));

        verificarSinConsultas();
    }

    @Test
    void rechazaSolicitudNula() {
        assertThrows(IllegalArgumentException.class, () -> servicio.registrar(2L, null));

        verificarSinConsultas();
    }

    @Test
    void rechazaExpedienteInexistente() {
        when(expedientes.findById(99L)).thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> servicio.registrar(99L, solicitudValida()));

        verifyNoInteractions(vacunaciones, mascotas);
    }

    @Test
    void consultaUnaVacunacionExistente() {
        RegistroVacunacion registro = solicitudValida();
        registro.setId(10L);

        when(vacunaciones.findById(10L)).thenReturn(Optional.of(registro));

        assertSame(registro, servicio.obtenerPorId(10L));
    }

    @Test
    void rechazaVacunacionInexistente() {
        when(vacunaciones.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.obtenerPorId(99L));
    }

    @Test
    void mascotaExistenteSinVacunasDevuelveListaVacia() {
        when(mascotas.existsById(9L)).thenReturn(true);
        when(vacunaciones.findByExpediente_Mascota_IdOrderByFechaAplicacionDescIdDesc(9L))
                .thenReturn(List.of());

        assertTrue(servicio.listarPorMascota(9L).isEmpty());

        verify(vacunaciones).findByExpediente_Mascota_IdOrderByFechaAplicacionDescIdDesc(9L);
    }

    @Test
    void rechazaMascotaInexistenteAntesDeConsultarVacunas() {
        when(mascotas.existsById(99L)).thenReturn(false);

        assertThrows(RecursoNoEncontradoException.class, () -> servicio.listarPorMascota(99L));

        verifyNoInteractions(vacunaciones);
    }

    @Test
    void rechazaIdentificadoresInvalidosSinConsultarRepositorios() {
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

    // Datos comunes válidos para registrar una vacuna aplicada.
    private RegistroVacunacion solicitudValida() {
        return RegistroVacunacion.builder()
                .vacuna("Antirrabica")
                .lote("LOTE123")
                .fechaAplicacion(LocalDate.now().minusDays(10))
                .proximaDosis(LocalDate.now().plusMonths(11))
                .observaciones("Aplicacion sin incidentes")
                .build();
    }

    private void verificarSinConsultas() {
        verifyNoInteractions(vacunaciones, expedientes, mascotas);
    }
}
