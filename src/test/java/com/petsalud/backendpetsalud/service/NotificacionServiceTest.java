package com.petsalud.backendpetsalud.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.repository.*;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

/** Avisos manuales y conservación de los recordatorios automáticos. */
@ExtendWith(MockitoExtension.class)
class NotificacionServiceTest {
    @Mock private NotificacionRepository notificaciones;
    @Mock private UsuarioRepository usuarios;
    private static ValidatorFactory factory;
    private NotificacionServiceImpl servicio;

    @BeforeAll
    static void abrir() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void cerrar() {
        factory.close();
    }

    @BeforeEach
    void preparar() {
        servicio = new NotificacionServiceImpl(notificaciones, usuarios, factory.getValidator());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Promoción", "Adopción", "Evento", "Recordatorio"})
    void enviaTiposPermitidosSinAceptarDestinatarioDelCuerpo(String tipo) {
        var titular = Usuario.builder().id(3L).build();
        var solicitud =
                Notificacion.builder()
                        .tipo(tipo)
                        .mensaje("Aviso de prueba")
                        .usuario(Usuario.builder().id(99L).build())
                        .leida(true)
                        .build();
        when(usuarios.findById(3L)).thenReturn(Optional.of(titular));
        when(notificaciones.save(any())).thenAnswer(i -> i.getArgument(0));
        var resultado = servicio.enviarNotificacion(3L, solicitud);
        assertAll(
                () -> assertNotSame(solicitud, resultado),
                () -> assertSame(titular, resultado.getUsuario()),
                () -> assertEquals(false, resultado.getLeida()),
                () -> assertNotNull(resultado.getFecha()),
                () -> assertNull(resultado.getVacunacion()),
                () -> assertNull(resultado.getSeguimiento()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"vacuna", "seguimiento"})
    void noPermiteFalsificarLaFuenteAutomatica(String origen) {
        var aviso = Notificacion.builder().tipo("Recordatorio").mensaje("Prueba").build();
        if (origen.equals("vacuna")) aviso.setVacunacion(new RegistroVacunacion());
        else aviso.setSeguimiento(new SeguimientoSalud());
        assertThrows(IllegalArgumentException.class, () -> servicio.enviarNotificacion(3L, aviso));
        verifyNoInteractions(notificaciones, usuarios);
    }

    @Test
    void rechazaTipoDesconocido() {
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        servicio.enviarNotificacion(
                                3L,
                                Notificacion.builder()
                                        .tipo("Desconocido")
                                        .mensaje("Prueba")
                                        .build()));
        verifyNoInteractions(notificaciones, usuarios);
    }

    @ParameterizedTest
    @ValueSource(strings = {"vacuna", "seguimiento"})
    void noBorraAvisosAutomaticos(String origen) {
        var aviso = Notificacion.builder().id(1L).build();
        if (origen.equals("vacuna")) aviso.setVacunacion(new RegistroVacunacion());
        else aviso.setSeguimiento(new SeguimientoSalud());
        when(notificaciones.buscarParaActualizar(1L)).thenReturn(Optional.of(aviso));
        assertThrows(IllegalArgumentException.class, () -> servicio.eliminarNotificacion(1L));
        verify(notificaciones, never()).delete(any(Notificacion.class));
    }

    @Test
    void puedeMarcarUnAvisoAutomaticoComoLeido() {
        var aviso =
                Notificacion.builder()
                        .id(1L)
                        .leida(false)
                        .seguimiento(new SeguimientoSalud())
                        .build();
        when(notificaciones.buscarParaActualizar(1L)).thenReturn(Optional.of(aviso));
        servicio.marcarComoLeida(1L);
        assertTrue(aviso.getLeida());
        verify(notificaciones).save(aviso);
    }

    @Test
    void permiteBorrarUnAvisoManual() {
        var aviso = Notificacion.builder().id(1L).build();
        when(notificaciones.buscarParaActualizar(1L)).thenReturn(Optional.of(aviso));
        servicio.eliminarNotificacion(1L);
        verify(notificaciones).delete(aviso);
    }

    @Test
    void marcarUnAvisoInexistenteRespondeConRecursoNoEncontrado() {
        when(notificaciones.buscarParaActualizar(99L)).thenReturn(Optional.empty());
        assertThrows(RecursoNoEncontradoException.class, () -> servicio.marcarComoLeida(99L));
        verify(notificaciones, never()).save(any());
    }
}
