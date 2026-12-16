package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.NotificacionRepository;
import com.petsalud.backendpetsalud.repository.RegistroVacunacionRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Pruebas de las reglas de recordatorios. Utiliza una fecha fija para que los resultados no
 * dependan de hoy.
 */
@ExtendWith(MockitoExtension.class)
class RecordatorioVacunacionServiceTest {

    private static final LocalDate REVISION = LocalDate.of(2026, 12, 14);

    @Mock private RegistroVacunacionRepository vacunaciones;

    @Mock private NotificacionRepository notificaciones;

    private RecordatorioVacunacionService servicio;

    @BeforeEach
    void prepararServicio() {
        servicio = new RecordatorioVacunacionService(vacunaciones, notificaciones);
    }

    @Test
    void generaAvisoParaElPropietarioDeLaMascota() {
        RegistroVacunacion vacunacion = vacunacion(REVISION.plusDays(3));

        when(vacunaciones.buscarParaRecordatorio(1L)).thenReturn(Optional.of(vacunacion));
        when(notificaciones.existsByVacunacion_Id(1L)).thenReturn(false);
        when(notificaciones.saveAndFlush(any(Notificacion.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        Notificacion resultado = servicio.generarSiCorresponde(1L, REVISION, 7).orElseThrow();

        ArgumentCaptor<Notificacion> captor = ArgumentCaptor.forClass(Notificacion.class);

        verify(notificaciones).saveAndFlush(captor.capture());
        Notificacion enviada = captor.getValue();

        assertAll(
                () -> assertSame(enviada, resultado),
                () -> assertSame(vacunacion, enviada.getVacunacion()),
                () ->
                        assertSame(
                                vacunacion.getExpediente().getMascota().getPropietario(),
                                enviada.getUsuario()),
                () -> assertEquals("Recordatorio", enviada.getTipo()),
                () -> assertEquals(Boolean.FALSE, enviada.getLeida()),
                () -> assertNotNull(enviada.getFecha()),
                () -> assertTrue(enviada.getMensaje().contains("Antirrabica")),
                () -> assertTrue(enviada.getMensaje().contains("Luna")),
                () -> assertTrue(enviada.getMensaje().contains("2026-12-17")),
                () -> assertTrue(enviada.getMensaje().length() <= 500));

        // El bloqueo debe preceder a la comprobación de duplicados.
        var orden = inOrder(vacunaciones, notificaciones);
        orden.verify(vacunaciones).buscarParaRecordatorio(1L);
        orden.verify(notificaciones).existsByVacunacion_Id(1L);
        orden.verify(notificaciones).saveAndFlush(enviada);
    }

    @ParameterizedTest(name = "Dosis a {0} días: genera aviso = {1}")
    @CsvSource({"-1, false", "0, true", "7, true", "8, false"})
    void respetaAmbosLimitesDeLaVentana(int diasHastaDosis, boolean debeGenerar) {
        when(vacunaciones.buscarParaRecordatorio(1L))
                .thenReturn(Optional.of(vacunacion(REVISION.plusDays(diasHastaDosis))));

        if (debeGenerar) {
            when(notificaciones.existsByVacunacion_Id(1L)).thenReturn(false);
            when(notificaciones.saveAndFlush(any(Notificacion.class)))
                    .thenAnswer(invocacion -> invocacion.getArgument(0));
        }

        var resultado = servicio.generarSiCorresponde(1L, REVISION, 7);

        assertEquals(debeGenerar, resultado.isPresent());

        if (!debeGenerar) {
            verifyNoInteractions(notificaciones);
        }
    }

    @Test
    void noGeneraUnSegundoAvisoParaLaMismaVacunacion() {
        when(vacunaciones.buscarParaRecordatorio(1L))
                .thenReturn(Optional.of(vacunacion(REVISION.plusDays(2))));
        when(notificaciones.existsByVacunacion_Id(1L)).thenReturn(true);

        assertTrue(servicio.generarSiCorresponde(1L, REVISION, 7).isEmpty());

        verify(notificaciones, never()).saveAndFlush(any());
    }

    @Test
    void vacunacionSinProximaDosisNoGeneraAviso() {
        when(vacunaciones.buscarParaRecordatorio(1L)).thenReturn(Optional.of(vacunacion(null)));

        assertTrue(servicio.generarSiCorresponde(1L, REVISION, 7).isEmpty());

        verifyNoInteractions(notificaciones);
    }

    @Test
    void rechazaVacunacionInexistente() {
        when(vacunaciones.buscarParaRecordatorio(99L)).thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> servicio.generarSiCorresponde(99L, REVISION, 7));

        verifyNoInteractions(notificaciones);
    }

    @Test
    void rechazaDatosDeEntradaInvalidosAntesDeConsultar() {
        assertAll(
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.generarSiCorresponde(null, REVISION, 7)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.generarSiCorresponde(0L, REVISION, 7)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.generarSiCorresponde(1L, null, 7)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.generarSiCorresponde(1L, REVISION, -1)),
                () ->
                        assertThrows(
                                IllegalArgumentException.class,
                                () -> servicio.generarSiCorresponde(1L, REVISION, 366)));

        verifyNoInteractions(vacunaciones, notificaciones);
    }

    @Test
    void rechazaMascotaSinPropietarioIdentificado() {
        RegistroVacunacion vacunacion = vacunacion(REVISION);
        vacunacion.getExpediente().getMascota().setPropietario(null);

        when(vacunaciones.buscarParaRecordatorio(1L)).thenReturn(Optional.of(vacunacion));
        when(notificaciones.existsByVacunacion_Id(1L)).thenReturn(false);

        assertThrows(
                IllegalStateException.class, () -> servicio.generarSiCorresponde(1L, REVISION, 7));

        verify(notificaciones, never()).saveAndFlush(any());
    }

    @Test
    void rechazaVacunacionSinExpediente() {
        RegistroVacunacion vacunacion = vacunacion(REVISION);
        vacunacion.setExpediente(null);

        when(vacunaciones.buscarParaRecordatorio(1L)).thenReturn(Optional.of(vacunacion));
        when(notificaciones.existsByVacunacion_Id(1L)).thenReturn(false);

        assertThrows(
                IllegalStateException.class, () -> servicio.generarSiCorresponde(1L, REVISION, 7));

        verify(notificaciones, never()).saveAndFlush(any());
    }

    @Test
    void propagaElFalloAlGuardarLaNotificacion() {
        when(vacunaciones.buscarParaRecordatorio(1L)).thenReturn(Optional.of(vacunacion(REVISION)));
        when(notificaciones.existsByVacunacion_Id(1L)).thenReturn(false);

        RuntimeException fallo = new RuntimeException("Fallo de persistencia simulado");

        when(notificaciones.saveAndFlush(any(Notificacion.class))).thenThrow(fallo);

        RuntimeException resultado =
                assertThrows(
                        RuntimeException.class,
                        () -> servicio.generarSiCorresponde(1L, REVISION, 7));

        assertSame(fallo, resultado);
    }

    // Construye las relaciones necesarias para identificar al destinatario.
    private RegistroVacunacion vacunacion(LocalDate proximaDosis) {
        Usuario propietario = Usuario.builder().id(3L).build();

        Mascota mascota = Mascota.builder().id(9L).nombre("Luna").propietario(propietario).build();

        ExpedienteMedico expediente = ExpedienteMedico.builder().id(2L).mascota(mascota).build();

        return RegistroVacunacion.builder()
                .id(1L)
                .expediente(expediente)
                .vacuna("Antirrabica")
                .fechaAplicacion(LocalDate.of(2026, 12, 1))
                .proximaDosis(proximaDosis)
                .build();
    }
}
