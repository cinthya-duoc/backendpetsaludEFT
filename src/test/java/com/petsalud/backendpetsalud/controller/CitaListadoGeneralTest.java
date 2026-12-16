package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.hateoas.CitaModelAssembler;
import com.petsalud.backendpetsalud.security.Propiedad;
import com.petsalud.backendpetsalud.service.CitaService;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.context.request.*;

import java.util.List;

/** Comprueba la autorización real por método y los modelos HAL con servicio simulado. */
@SpringJUnitConfig(CitaListadoGeneralTest.Config.class)
class CitaListadoGeneralTest {
    @Configuration
    @EnableMethodSecurity
    @Import({CitaController.class, CitaModelAssembler.class})
    static class Config {}

    @Autowired CitaController controlador;
    @MockBean CitaService servicio;

    @MockBean(name = "propiedad")
    Propiedad propiedad;

    @BeforeEach
    void prepararPeticion() {
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void limpiarPeticion() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void veterinarioRecibeLaColeccionYEnlacesDeCadaCita() {
        Mascota mascota = new Mascota();
        mascota.setId(9L);
        Cita cita = Cita.builder().id(6L).mascota(mascota).estado("Completada").build();
        when(servicio.listarTodasLasCitas()).thenReturn(List.of(cita));
        var respuesta = controlador.listarTodasLasCitas();
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertEquals(
                "http://localhost/api/citas",
                respuesta.getBody().getRequiredLink("self").getHref());
        var modelos = respuesta.getBody().getContent();
        assertEquals(1, modelos.size());
        var modelo = modelos.iterator().next();
        assertSame(cita, modelo.getContent());
        assertEquals("http://localhost/api/citas/6", modelo.getRequiredLink("self").getHref());
        assertEquals(
                "http://localhost/api/mascotas/9", modelo.getRequiredLink("mascota").getHref());
        assertTrue(modelo.hasLink("citas-mascota"));
        assertTrue(modelo.hasLink("expedientes-mascota"));
        verify(servicio).listarTodasLasCitas();
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRecibeUnaColeccionVaciaConSelf() {
        when(servicio.listarTodasLasCitas()).thenReturn(List.of());
        var respuesta = controlador.listarTodasLasCitas();
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertTrue(respuesta.getBody().getContent().isEmpty());
        assertTrue(respuesta.getBody().hasLink("self"));
        verify(servicio).listarTodasLasCitas();
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarElListadoGeneral() {
        // El rechazo debe producirse antes de consultar las citas del sistema.
        assertThrows(AccessDeniedException.class, () -> controlador.listarTodasLasCitas());
        verifyNoInteractions(servicio);
    }
}
