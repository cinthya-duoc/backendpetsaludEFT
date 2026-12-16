package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.hateoas.CitaModelAssembler;
import com.petsalud.backendpetsalud.security.Propiedad;
import com.petsalud.backendpetsalud.service.CitaService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Activa la seguridad por método del controlador con usuarios simulados. El servicio y la consulta
 * de propiedad se reemplazan por mocks.
 */
@SpringJUnitConfig(CitaPermisosTest.Config.class)
class CitaPermisosTest {

    @Configuration
    @EnableMethodSecurity
    @Import({CitaController.class, CitaModelAssembler.class})
    static class Config {}

    @Autowired private CitaController controlador;

    @MockBean private CitaService citaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @BeforeEach
    void prepararPeticionParaEnlaces() {
        // Proporciona el servidor y la ruta base usados al construir los enlaces.
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void limpiarPeticionParaEnlaces() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeCambiarElEstadoDeUnaCita() {
        // El cliente debe ser rechazado antes de ejecutar el servicio.
        assertThrows(
                AccessDeniedException.class,
                () -> controlador.actualizarEstadoCita(1L, "Completada"));

        verifyNoInteractions(citaService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoPuedeCambiarElEstadoDeUnaCita() {
        // Preparar la cita que devuelve el servicio simulado.
        Cita cita = Cita.builder().id(1L).estado("Completada").build();

        when(citaService.actualizarEstadoCita(1L, "Completada")).thenReturn(cita);

        var respuesta = controlador.actualizarEstadoCita(1L, "Completada");

        // La autorización permite delegar el cambio al servicio.
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        org.junit.jupiter.api.Assertions.assertNotNull(respuesta.getBody());
        assertEquals(cita, respuesta.getBody().getContent());
        verify(citaService).actualizarEstadoCita(1L, "Completada");
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void gerentePuedeCambiarElEstadoDeUnaCita() {
        Cita cita = Cita.builder().id(1L).estado("Cancelada").build();

        when(citaService.actualizarEstadoCita(1L, "Cancelada")).thenReturn(cita);

        var respuesta = controlador.actualizarEstadoCita(1L, "Cancelada");

        // El rol administrativo también puede gestionar el estado.
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        org.junit.jupiter.api.Assertions.assertNotNull(respuesta.getBody());
        assertEquals(cita, respuesta.getBody().getContent());
        verify(citaService).actualizarEstadoCita(1L, "Cancelada");
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarElListadoPorVeterinario() {
        assertThrows(AccessDeniedException.class, () -> controlador.listarCitasPorVeterinario(4L));
        verifyNoInteractions(citaService);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarElListadoEntreFechas() {
        var inicio = java.time.LocalDateTime.of(2027, 2, 11, 0, 0);
        assertThrows(
                AccessDeniedException.class,
                () -> controlador.listarCitasEntreFechas(inicio, inicio.plusDays(1)));
        verifyNoInteractions(citaService);
    }
}
