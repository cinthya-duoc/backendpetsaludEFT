package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.hateoas.ExpedienteMedicoModelAssembler;
import com.petsalud.backendpetsalud.security.Propiedad;
import com.petsalud.backendpetsalud.service.ExpedienteMedicoService;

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

/** Verifica seguridad por método y enlaces de la colección con el servicio simulado. */
@SpringJUnitConfig(ExpedienteListadoGeneralTest.Config.class)
class ExpedienteListadoGeneralTest {
    @Configuration
    @EnableMethodSecurity
    @Import({ExpedienteMedicoController.class, ExpedienteMedicoModelAssembler.class, com.petsalud.backendpetsalud.security.IdentidadActual.class})
    static class Config {}

    @Autowired ExpedienteMedicoController controlador;
    @MockBean ExpedienteMedicoService servicio;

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
    void veterinarioObtieneLosRegistrosConSusEnlaces() {
        Mascota mascota = new Mascota();
        mascota.setId(9L);
        ExpedienteMedico registro =
                ExpedienteMedico.builder()
                        .id(2L)
                        .mascota(mascota)
                        .descripcion("Control")
                        .diagnostico("Estable")
                        .tratamiento("Controles")
                        .build();
        when(servicio.listarTodosLosRegistros()).thenReturn(List.of(registro));
        var respuesta = controlador.listarTodosLosRegistros();
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertEquals(
                "http://localhost/api/expedientes",
                respuesta.getBody().getRequiredLink("self").getHref());
        assertEquals(1, respuesta.getBody().getContent().size());
        var modelo = respuesta.getBody().getContent().iterator().next();
        assertSame(registro, modelo.getContent());
        assertEquals(
                "http://localhost/api/expedientes/2", modelo.getRequiredLink("self").getHref());
        assertEquals(
                "http://localhost/api/mascotas/9", modelo.getRequiredLink("mascota").getHref());
        assertTrue(modelo.hasLink("historial-mascota"));
        assertTrue(modelo.hasLink("citas-mascota"));
        verify(servicio).listarTodosLosRegistros();
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRecibeColeccionVaciaConSelf() {
        when(servicio.listarTodosLosRegistros()).thenReturn(List.of());
        var respuesta = controlador.listarTodosLosRegistros();
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertTrue(respuesta.getBody().getContent().isEmpty());
        assertTrue(respuesta.getBody().hasLink("self"));
        verify(servicio).listarTodosLosRegistros();
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarElListadoGeneral() {
        // El rechazo precede a cualquier consulta de registros ajenos.
        assertThrows(AccessDeniedException.class, () -> controlador.listarTodosLosRegistros());
        verifyNoInteractions(servicio);
    }
}
