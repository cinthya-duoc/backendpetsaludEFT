package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.ServicioClinica;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.jwt.JwtAuthFilter;
import com.petsalud.backendpetsalud.jwt.JwtRevocations;
import com.petsalud.backendpetsalud.jwt.JwtUtil;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.ServicioClinicaService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

/** Prueba el contrato HTTP con seguridad real y servicio simulado. No utiliza una base de datos. */
@WebMvcTest(ServicioClinicaController.class)
@Import({
    SecurityConfig.class, JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class, JwtAccessDeniedHandler.class
})
class ServicioClinicaControllerTest {

    private static final String RUTA = "/api/servicios-clinica";

    @Autowired private MockMvc mockMvc;
    @MockBean private ServicioClinicaService servicio;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private JwtRevocations revocations;
    @MockBean private UsuarioDetailsService usuarioDetailsService;
    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    void catalogoSinTokenRecibeUnauthorized() throws Exception {
        mockMvc.perform(get(RUTA).accept("application/hal+json"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRegistraServicioYRecibeLocation() throws Exception {
        when(servicio.registrar(any(ServicioClinica.class))).thenReturn(registro(true));

        mockMvc.perform(
                        post(RUTA)
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoValido()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/servicios-clinica/1"))
                .andExpect(jsonPath("$.nombre").value("Consulta general"))
                .andExpect(jsonPath("$.precio").value(15000.00))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/servicios-clinica/1"));

        // Inspecciona la conversión del JSON antes de invocar el servicio.
        var captor = org.mockito.ArgumentCaptor.forClass(ServicioClinica.class);
        verify(servicio).registrar(captor.capture());
        assertAll(
                () -> assertNull(captor.getValue().getId()),
                () -> assertEquals("Consulta general", captor.getValue().getNombre()),
                () -> assertEquals(new BigDecimal("15000.00"), captor.getValue().getPrecio()));
    }

    @ParameterizedTest(name = "{0} no puede crear servicios")
    @ValueSource(strings = {"CLIENTE", "VETERINARIO"})
    void otrosRolesNoPuedenRegistrar(String rol) throws Exception {
        mockMvc.perform(
                        post(RUTA)
                                .with(user("prueba").authorities(new SimpleGrantedAuthority(rol)))
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoValido()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void precioCeroRecibeBadRequest() throws Exception {
        mockMvc.perform(
                        post(RUTA)
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {"nombre": "Consulta general", "precio": 0}
                                        """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteConsultaCatalogoConEnlaces() throws Exception {
        when(servicio.listarActivos()).thenReturn(List.of(registro(true)));
        mockMvc.perform(get(RUTA).accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(jsonPath("$._embedded.servicios[0].nombre").value("Consulta general"))
                .andExpect(
                        jsonPath("$._embedded.servicios[0]._links.self.href")
                                .value("http://localhost/api/servicios-clinica/1"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/servicios-clinica"));
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void catalogoVacioConservaSelf() throws Exception {
        when(servicio.listarActivos()).thenReturn(List.of());
        mockMvc.perform(get(RUTA).accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/servicios-clinica"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void servicioInactivoSigueDisponiblePorIdentificador() throws Exception {
        when(servicio.obtenerPorId(1L)).thenReturn(registro(false));
        mockMvc.perform(get(RUTA + "/1").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(
                        jsonPath("$._links.catalogo.href")
                                .value("http://localhost/api/servicios-clinica"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void servicioInexistenteRecibeNotFound() throws Exception {
        when(servicio.obtenerPorId(99L))
                .thenThrow(new RecursoNoEncontradoException("Servicio de clínica no encontrado"));
        mockMvc.perform(get(RUTA + "/99").accept("application/hal+json"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorDesactivaSinEnviarCuerpo() throws Exception {
        when(servicio.desactivar(1L)).thenReturn(registro(false));
        mockMvc.perform(put(RUTA + "/1/desactivacion").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false));
        verify(servicio).desactivar(1L);
    }

    @ParameterizedTest(name = "{0} no puede desactivar servicios")
    @ValueSource(strings = {"CLIENTE", "VETERINARIO"})
    void otrosRolesNoPuedenDesactivar(String rol) throws Exception {
        mockMvc.perform(
                        put(RUTA + "/1/desactivacion")
                                .with(user("prueba").authorities(new SimpleGrantedAuthority(rol)))
                                .accept("application/hal+json"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    private ServicioClinica registro(boolean activo) {
        return ServicioClinica.builder()
                .id(1L)
                .nombre("Consulta general")
                .descripcion("Atencion veterinaria general")
                .precio(new BigDecimal("15000.00"))
                .activo(activo)
                .build();
    }

    private String cuerpoValido() {
        return """
               {
                 "nombre": "Consulta general",
                 "descripcion": "Atencion veterinaria general",
                 "precio": 15000.00
               }
               """;
    }
}
