package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.hateoas.CitaModelAssembler;
import com.petsalud.backendpetsalud.service.CitaService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Comprueba las respuestas y los datos delegados al servicio. El servicio se simula para aislar la
 * lógica del controlador.
 */
@ExtendWith(MockitoExtension.class)
class CitaControllerTest {

    @Mock private CitaService citaService;

    @InjectMocks private CitaController controlador;

    @BeforeEach
    void prepararPeticionParaEnlaces() {
        // Proporciona el servidor y la ruta base usados al construir los enlaces.
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
        // El ensamblador real comprueba la representación; el servicio sigue simulado.
        org.springframework.test.util.ReflectionTestUtils.setField(
                controlador, "citaModelAssembler", new CitaModelAssembler());
    }

    @AfterEach
    void limpiarPeticionParaEnlaces() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void devuelveLaCitaCreadaConRespuestaOk() {
        // Preparar la respuesta que entregaría el servicio.
        LocalDateTime fecha = LocalDateTime.of(2027, 1, 20, 10, 0);
        Cita cita =
                Cita.builder()
                        .id(1L)
                        .fechaHora(fecha)
                        .estado("Agendada")
                        .motivo("Control general")
                        .build();

        when(citaService.agendarCita(2L, 4L, fecha, "Control general")).thenReturn(cita);

        // Ejecutar el controlador y comprobar su respuesta.
        var respuesta = controlador.agendarCita(2L, 4L, fecha, "Control general");

        assertEquals(HttpStatus.CREATED, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertEquals(cita, respuesta.getBody().getContent());
        org.junit.jupiter.api.Assertions.assertTrue(respuesta.getBody().hasLink("self"));
        verify(citaService).agendarCita(2L, 4L, fecha, "Control general");
    }

    @Test
    void devuelveOkCuandoLaCitaExiste() {
        // Simular una consulta que encuentra el registro.
        Cita cita = Cita.builder().id(1L).estado("Agendada").build();
        when(citaService.obtenerCitaPorId(1L)).thenReturn(Optional.of(cita));

        var respuesta = controlador.obtenerCitaPorId(1L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertEquals(cita, respuesta.getBody().getContent());
        org.junit.jupiter.api.Assertions.assertTrue(respuesta.getBody().hasLink("self"));
    }

    @Test
    void devuelveNotFoundCuandoLaCitaNoExiste() {
        // Simular una consulta sin coincidencias.
        when(citaService.obtenerCitaPorId(99L)).thenReturn(Optional.empty());

        var error = org.junit.jupiter.api.Assertions.assertThrows(
                com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException.class,
                () -> controlador.obtenerCitaPorId(99L));
        assertEquals("Cita no encontrada", error.getMessage());
    }

    @Test
    void devuelveLaCitaConElEstadoActualizado() {
        // Simular la cita que devuelve el servicio después del cambio.
        Cita actualizada = Cita.builder().id(1L).estado("Completada").build();

        when(citaService.actualizarEstadoCita(1L, "Completada")).thenReturn(actualizada);

        var respuesta = controlador.actualizarEstadoCita(1L, "Completada");

        // Comprobar la respuesta y el estado recibido del servicio.
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertEquals(actualizada, respuesta.getBody().getContent());
        assertEquals("Completada", respuesta.getBody().getContent().getEstado());
        verify(citaService).actualizarEstadoCita(1L, "Completada");
    }

    @Test
    void devuelveNoContentAlCancelarUnaCita() {
        // Ejecutar la operación sobre el servicio simulado.
        var respuesta = controlador.eliminarCita(1L);

        // Comprobar la respuesta sin contenido y el ID delegado.
        assertEquals(HttpStatus.NO_CONTENT, respuesta.getStatusCode());
        assertNull(respuesta.getBody());
        verify(citaService).eliminarCita(1L);
    }

    @Test
    void devuelveLasCitasDeLaMascotaConRespuestaOk() {
        List<Cita> citas = List.of(Cita.builder().id(10L).estado("Agendada").build());

        when(citaService.listarCitasPorMascota(2L)).thenReturn(citas);

        var respuesta = controlador.listarCitasPorMascota(2L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertEquals(
                citas,
                respuesta.getBody().getContent().stream()
                        .map(modelo -> modelo.getContent())
                        .toList());
        org.junit.jupiter.api.Assertions.assertTrue(respuesta.getBody().hasLink("self"));
        verify(citaService).listarCitasPorMascota(2L);
    }

    @Test
    void devuelveLasCitasDelEmpleadoConRespuestaOk() {
        List<Cita> citas = List.of(Cita.builder().id(10L).estado("Agendada").build());

        when(citaService.listarCitasPorVeterinario(4L)).thenReturn(citas);

        var respuesta = controlador.listarCitasPorVeterinario(4L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertEquals(
                citas,
                respuesta.getBody().getContent().stream()
                        .map(modelo -> modelo.getContent())
                        .toList());
        org.junit.jupiter.api.Assertions.assertTrue(respuesta.getBody().hasLink("self"));
        verify(citaService).listarCitasPorVeterinario(4L);
    }

    @Test
    void devuelveListaVaciaParaUnIntervaloSinCitas() {
        LocalDateTime inicio = LocalDateTime.of(2026, 12, 1, 8, 0);
        LocalDateTime fin = LocalDateTime.of(2026, 12, 1, 18, 0);

        when(citaService.listarCitasEntreFechas(inicio, fin)).thenReturn(List.of());

        var respuesta = controlador.listarCitasEntreFechas(inicio, fin);

        // Una colección HAL vacía mantiene su enlace de consulta.
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        org.junit.jupiter.api.Assertions.assertTrue(respuesta.getBody().getContent().isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(respuesta.getBody().hasLink("self"));
        verify(citaService).listarCitasEntreFechas(inicio, fin);
    }
}
