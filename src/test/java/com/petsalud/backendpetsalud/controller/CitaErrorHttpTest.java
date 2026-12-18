package com.petsalud.backendpetsalud.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.hateoas.CitaModelAssembler;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.CitaService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/** Comprueba el contrato HTTP real, incluidos permisos y negociación del tipo de respuesta. */
@WebMvcTest(CitaController.class)
@Import({CitaModelAssembler.class, SecurityConfig.class, JwtAuthFilter.class,
        JwtAuthenticationEntryPoint.class, JwtAccessDeniedHandler.class})
class CitaErrorHttpTest {
    @Autowired MockMvc mvc;
    @MockBean CitaService servicio;
    @MockBean JwtUtil jwt;
    @MockBean JwtRevocations revocaciones;
    @MockBean UsuarioDetailsService cuentas;
    @MockBean ActividadSospechosaService actividad;
    @MockBean(name="propiedad") Propiedad propiedad;

    @Test
    @WithMockUser(authorities="VETERINARIO")
    void citaAusenteDevuelve404JsonConAcceptHal() throws Exception {
        when(servicio.obtenerCitaPorId(99L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/citas/99").accept("application/hal+json"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith("application/json"))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.message").value("Cita no encontrada"));
    }

    @Test
    @WithMockUser(authorities="CLIENTE")
    void clienteSinPropiedadRecibe403SinConsultarLaCita() throws Exception {
        mvc.perform(get("/api/citas/99").accept("application/hal+json"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }
}
