package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.NotificacionRepository;
import com.petsalud.backendpetsalud.repository.SeguimientoSaludRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

/** Pruebas unitarias con fecha fija. No inicia Spring ni utiliza una base de datos. */
@ExtendWith(MockitoExtension.class)
class RecordatorioSeguimientoServiceTest {

    private static final LocalDate REVISION = LocalDate.of(2026, 12, 14);

    @Mock private SeguimientoSaludRepository seguimientos;

    @Mock private NotificacionRepository notificaciones;

    private RecordatorioSeguimientoService servicio;

    @BeforeEach
    void prepararServicio() {
        servicio = new RecordatorioSeguimientoService(seguimientos, notificaciones);
    }

    @ParameterizedTest(name = "Genera recordatorio de {0}")
    @EnumSource(TipoSeguimientoSalud.class)
    void generaAvisoParaElPropietarioConElTipoCorrecto(TipoSeguimientoSalud tipo) {
        SeguimientoSalud seguimiento = seguimiento(tipo, REVISION.plusDays(3));

        prepararSeguimiento(seguimiento);

        when(notificaciones.saveAndFlush(any(Notificacion.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        Notificacion resultado = servicio.generarSiCorresponde(1L, REVISION, 7).orElseThrow();

        ArgumentCaptor<Notificacion> captor = ArgumentCaptor.forClass(Notificacion.class);

        verify(notificaciones).saveAndFlush(captor.capture());

        Notificacion enviada = captor.getValue();

        String atencion =
                tipo == TipoSeguimientoSalud.CONTROL_MEDICO ? "control medico" : "desparasitacion";

        assertAll(
                () -> assertSame(enviada, resultado),
                () -> assertSame(seguimiento, enviada.getSeguimiento()),
                () ->
                        assertSame(
                                seguimiento.getExpediente().getMascota().getPropietario(),
                                enviada.getUsuario()),
                () -> assertEquals("Recordatorio", enviada.getTipo()),
                () -> assertEquals(Boolean.FALSE, enviada.getLeida()),
                () -> assertNull(enviada.getVacunacion()),
                () -> assertNotNull(enviada.getFecha()),
                () -> assertTrue(enviada.getMensaje().contains(atencion)),
                () -> assertTrue(enviada.getMensaje().contains("Luna")),
                () -> assertTrue(enviada.getMensaje().contains("2026-12-17")),
                () -> assertFalse(enviada.getMensaje().contains(seguimiento.getMotivo())),
                () -> assertTrue(enviada.getMensaje().length() <= 500));

        // El bloqueo precede a la comprobación de duplicados.
        var orden = inOrder(seguimientos, notificaciones);
        orden.verify(seguimientos).buscarParaRecordatorio(1L);
        orden.verify(notificaciones).existsBySeguimiento_Id(1L);
        orden.verify(notificaciones).saveAndFlush(enviada);
    }

    @ParameterizedTest(name = "Fecha a {0} días: genera aviso = {1}")
    @CsvSource({"-1, false", "0, true", "7, true", "8, false"})
    void respetaAmbosLimitesDeLaVentana(int dias, boolean debeGenerar) {
        when(seguimientos.buscarParaRecordatorio(1L))
                .thenReturn(
                        Optional.of(
                                seguimiento(
                                        TipoSeguimientoSalud.CONTROL_MEDICO,
                                        REVISION.plusDays(dias))));

        if (debeGenerar) {
            when(notificaciones.existsBySeguimiento_Id(1L)).thenReturn(false);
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
    void noGeneraUnSegundoAvisoParaElMismoSeguimiento() {
        when(seguimientos.buscarParaRecordatorio(1L))
                .thenReturn(
                        Optional.of(seguimiento(TipoSeguimientoSalud.CONTROL_MEDICO, REVISION)));

        when(notificaciones.existsBySeguimiento_Id(1L)).thenReturn(true);

        assertTrue(servicio.generarSiCorresponde(1L, REVISION, 7).isEmpty());

        verify(notificaciones, never()).saveAndFlush(any());
    }

    @Test
    void rechazaSeguimientoInexistente() {
        when(seguimientos.buscarParaRecordatorio(99L)).thenReturn(Optional.empty());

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

        verifyNoInteractions(seguimientos, notificaciones);
    }

    @Test
    void rechazaSeguimientoSinFechaProgramada() {
        when(seguimientos.buscarParaRecordatorio(1L))
                .thenReturn(Optional.of(seguimiento(TipoSeguimientoSalud.CONTROL_MEDICO, null)));

        assertThrows(
                IllegalStateException.class, () -> servicio.generarSiCorresponde(1L, REVISION, 7));

        verifyNoInteractions(notificaciones);
    }

    @Test
    void rechazaSeguimientoSinExpediente() {
        SeguimientoSalud registro = seguimiento(TipoSeguimientoSalud.CONTROL_MEDICO, REVISION);
        registro.setExpediente(null);

        prepararSeguimiento(registro);

        assertThrows(
                IllegalStateException.class, () -> servicio.generarSiCorresponde(1L, REVISION, 7));

        verify(notificaciones, never()).saveAndFlush(any());
    }

    @Test
    void rechazaMascotaSinPropietario() {
        SeguimientoSalud registro = seguimiento(TipoSeguimientoSalud.CONTROL_MEDICO, REVISION);
        registro.getExpediente().getMascota().setPropietario(null);

        prepararSeguimiento(registro);

        assertThrows(
                IllegalStateException.class, () -> servicio.generarSiCorresponde(1L, REVISION, 7));

        verify(notificaciones, never()).saveAndFlush(any());
    }

    @Test
    void rechazaSeguimientoSinTipo() {
        prepararSeguimiento(seguimiento(null, REVISION));

        assertThrows(
                IllegalStateException.class, () -> servicio.generarSiCorresponde(1L, REVISION, 7));

        verify(notificaciones, never()).saveAndFlush(any());
    }

    @Test
    void propagaElFalloAlGuardarElAviso() {
        prepararSeguimiento(seguimiento(TipoSeguimientoSalud.CONTROL_MEDICO, REVISION));

        RuntimeException fallo = new RuntimeException("Fallo de persistencia simulado");

        when(notificaciones.saveAndFlush(any(Notificacion.class))).thenThrow(fallo);

        RuntimeException resultado =
                assertThrows(
                        RuntimeException.class,
                        () -> servicio.generarSiCorresponde(1L, REVISION, 7));

        assertSame(fallo, resultado);
    }

    private void prepararSeguimiento(SeguimientoSalud registro) {
        when(seguimientos.buscarParaRecordatorio(1L)).thenReturn(Optional.of(registro));
        when(notificaciones.existsBySeguimiento_Id(1L)).thenReturn(false);
    }

    // Relaciones necesarias para identificar al destinatario.
    private SeguimientoSalud seguimiento(TipoSeguimientoSalud tipo, LocalDate fecha) {
        Usuario propietario = Usuario.builder().id(3L).build();

        Mascota mascota = Mascota.builder().id(9L).nombre("Luna").propietario(propietario).build();

        ExpedienteMedico expediente = ExpedienteMedico.builder().id(2L).mascota(mascota).build();

        return SeguimientoSalud.builder()
                .id(1L)
                .expediente(expediente)
                .tipo(tipo)
                .fechaProgramada(fecha)
                .motivo("Motivo clinico reservado")
                .build();
    }
}
