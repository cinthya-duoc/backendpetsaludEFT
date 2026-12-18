package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.hateoas.ExpedienteMedicoModelAssembler;
import com.petsalud.backendpetsalud.security.Propiedad;
import com.petsalud.backendpetsalud.service.ExpedienteMedicoService;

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
import org.springframework.web.context.request.*;

import java.util.List;
import java.util.Optional;

@SpringJUnitConfig(ExpedienteMedicoPermisosTest.Config.class)
class ExpedienteMedicoPermisosTest {

    @Configuration
    @EnableMethodSecurity
    @Import({ExpedienteMedicoController.class, ExpedienteMedicoModelAssembler.class, com.petsalud.backendpetsalud.security.IdentidadActual.class})
    static class Config {}

    // Spring entrega el controlador con seguridad por método activada.
    @Autowired private ExpedienteMedicoController controlador;

    @MockBean private ExpedienteMedicoService expedienteMedicoService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @BeforeEach
    void prepararPeticion() {
        // Los enlaces usan el servidor de esta petición simulada.
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void limpiarPeticion() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeCrearUnExpediente() {
        ExpedienteMedico registro = registroValido();

        assertThrows(
                AccessDeniedException.class, () -> controlador.agregarRegistro(2L, 4L, registro));

        // El rechazo debe ocurrir antes de ejecutar la lógica de negocio.
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoPuedeCrearUnExpediente() {
        comprobarCreacionPermitida();
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void gerentePuedeCrearUnExpediente() {
        comprobarCreacionPermitida();
    }

    // Preparación común de los dos escenarios autorizados.
    private void comprobarCreacionPermitida() {
        ExpedienteMedico registro = registroValido();

        when(expedienteMedicoService.agregarRegistro(2L, 4L, registro)).thenReturn(registro);

        var respuesta = controlador.agregarRegistro(2L, 4L, registro);

        assertEquals(HttpStatus.CREATED, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertSame(registro, respuesta.getBody().getContent());
        assertTrue(respuesta.getBody().hasLink("self"));
        verify(expedienteMedicoService).agregarRegistro(2L, 4L, registro);
    }

    private ExpedienteMedico registroValido() {
        ExpedienteMedico registro = new ExpedienteMedico();
        registro.setId(10L);
        Mascota mascota = new Mascota();
        mascota.setId(2L);
        registro.setMascota(mascota);
        registro.setDescripcion("Control general");
        registro.setDiagnostico("Paciente saludable");
        registro.setTratamiento("Mantener controles preventivos");
        return registro;
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeEliminarUnExpediente() {
        assertThrows(AccessDeniedException.class, () -> controlador.eliminarRegistro(10L));

        // La autorización debe impedir que se invoque el servicio.
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoNoPuedeEliminarUnExpediente() {
        assertThrows(AccessDeniedException.class, () -> controlador.eliminarRegistro(10L));

        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void gerentePuedeEliminarUnExpediente() {
        var respuesta = controlador.eliminarRegistro(10L);

        // El controlador confirma la operación sin devolver contenido.
        assertEquals(HttpStatus.NO_CONTENT, respuesta.getStatusCode());
        assertNull(respuesta.getBody());

        verify(expedienteMedicoService).eliminarRegistro(10L);
    }

    @Test
    @WithMockUser(username = "cliente1", authorities = "CLIENTE")
    void clientePuedeConsultarHistorialCuandoEsPropietario() {
        // Simulamos una respuesta positiva de la comprobación de propiedad.
        when(propiedad.esDuenoDeMascota(eq(2L), any())).thenReturn(true);

        ExpedienteMedico registro = registroValido();
        List<ExpedienteMedico> historial = List.of(registro);

        when(expedienteMedicoService.listarRegistrosPorMascota(2L)).thenReturn(historial);

        var respuesta = controlador.listarRegistrosPorMascota(2L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertEquals(
                historial,
                respuesta.getBody().getContent().stream()
                        .map(modelo -> modelo.getContent())
                        .toList());
        assertTrue(respuesta.getBody().hasLink("self"));
        // CLIENTE no recibe el enlace a la consulta individual reservada al personal.
        assertFalse(respuesta.getBody().getContent().iterator().next().hasLink("self"));

        verify(propiedad).esDuenoDeMascota(eq(2L), any());
        verify(expedienteMedicoService).listarRegistrosPorMascota(2L);
    }

    @Test
    @WithMockUser(username = "cliente2", authorities = "CLIENTE")
    void clienteNoPuedeConsultarHistorialCuandoNoEsPropietario() {
        // El recurso no pertenece al cliente que realiza la consulta.
        when(propiedad.esDuenoDeMascota(eq(2L), any())).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> controlador.listarRegistrosPorMascota(2L));

        verify(propiedad).esDuenoDeMascota(eq(2L), any());

        // Los datos clínicos no deben consultarse después del rechazo.
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarUnExpedienteDirectamentePorId() {
        assertThrows(AccessDeniedException.class, () -> controlador.obtenerRegistroPorId(10L));

        // El cliente accede a su historial mediante la ruta de su mascota.
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoPuedeConsultarUnExpedientePorId() {
        comprobarConsultaPermitida();
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void gerentePuedeConsultarUnExpedientePorId() {
        comprobarConsultaPermitida();
    }

    private void comprobarConsultaPermitida() {
        ExpedienteMedico registro = registroValido();
        registro.setId(10L);

        when(expedienteMedicoService.obtenerRegistroPorId(10L)).thenReturn(Optional.of(registro));

        var respuesta = controlador.obtenerRegistroPorId(10L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertSame(registro, respuesta.getBody().getContent());
        assertTrue(respuesta.getBody().hasLink("self"));

        verify(expedienteMedicoService).obtenerRegistroPorId(10L);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoRecibeNotFoundCuandoElExpedienteNoExiste() {
        when(expedienteMedicoService.obtenerRegistroPorId(99L)).thenReturn(Optional.empty());

        var respuesta = controlador.obtenerRegistroPorId(99L);

        assertEquals(HttpStatus.NOT_FOUND, respuesta.getStatusCode());
        assertNull(respuesta.getBody());

        verify(expedienteMedicoService).obtenerRegistroPorId(99L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void gerenteRecibeNotFoundCuandoElExpedienteNoExiste() {
        when(expedienteMedicoService.obtenerRegistroPorId(99L)).thenReturn(Optional.empty());

        var respuesta = controlador.obtenerRegistroPorId(99L);

        assertEquals(HttpStatus.NOT_FOUND, respuesta.getStatusCode());
        assertNull(respuesta.getBody());

        verify(expedienteMedicoService).obtenerRegistroPorId(99L);
    }
}
