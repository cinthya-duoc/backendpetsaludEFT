package com.petsalud.backendpetsalud.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.ServicioRealizadoService;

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
import java.time.LocalDateTime;
import java.util.List;

/**
 * Contrato HTTP de atenciones con seguridad real y servicio simulado. No utiliza una base de datos
 * ni comprueba aquí la transacción.
 */
@WebMvcTest(ServicioRealizadoController.class)
@Import({
    SecurityConfig.class, JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class, JwtAccessDeniedHandler.class
})
class ServicioRealizadoControllerTest {

    private static final String RUTA = "/api/servicios-realizados";

    @Autowired private MockMvc mockMvc;
    @MockBean private ServicioRealizadoService servicio;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private JwtRevocations revocations;
    @MockBean private UsuarioDetailsService usuarioDetailsService;
    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    void solicitudSinTokenRecibeUnauthorized() throws Exception {
        mockMvc.perform(get(RUTA + "/1").accept("application/hal+json"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio);
    }

    @ParameterizedTest(name = "{0} registra una atención")
    @ValueSource(strings = {"VETERINARIO", "ADMIN"})
    void personalRegistraAtencionConLocationYEnlaces(String rol) throws Exception {
        when(servicio.registrar(5L, 1L)).thenReturn(registro());
        mockMvc.perform(
                        post(RUTA)
                                .with(user("personal").authorities(new SimpleGrantedAuthority(rol)))
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {"citaId": 5, "servicioId": 1}
                                        """))
                .andExpect(status().isCreated())
                .andExpect(
                        header().string("Location", "http://localhost/api/servicios-realizados/1"))
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(jsonPath("$.citaId").value(5))
                .andExpect(jsonPath("$.servicioId").value(1))
                .andExpect(jsonPath("$.importeAplicado").value(15000.00))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/servicios-realizados/1"))
                .andExpect(
                        jsonPath("$._links.servicio.href")
                                .value("http://localhost/api/servicios-clinica/1"))
                .andExpect(jsonPath("$._links.cita.href").value("http://localhost/api/citas/5"))
                // El contrato no expone cuentas ni relaciones completas.
                .andExpect(jsonPath("$.usuario").doesNotExist())
                .andExpect(jsonPath("$.cita").doesNotExist());
        verify(servicio).registrar(5L, 1L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeRegistrarAtenciones() throws Exception {
        mockMvc.perform(
                        post(RUTA)
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {"citaId": 5, "servicioId": 1}
                                        """))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @ParameterizedTest(name = "Rechaza cuerpo inválido: {0}")
    @ValueSource(
            strings = {
                "{}",
                "{\"citaId\": 0, \"servicioId\": 1}",
                "{\"citaId\": 5, \"servicioId\": -1}"
            })
    @WithMockUser(authorities = "ADMIN")
    void datosInvalidosNoLleganAlServicio(String cuerpo) throws Exception {
        mockMvc.perform(
                        post(RUTA)
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpo))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void servicioRechazadoPorNegocioRecibeBadRequest() throws Exception {
        when(servicio.registrar(5L, 1L))
                .thenThrow(
                        new IllegalArgumentException(
                                "El servicio ya fue registrado para esta cita"));
        mockMvc.perform(
                        post(RUTA)
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {"citaId": 5, "servicioId": 1}
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void personalConsultaAtencionIndividual() throws Exception {
        when(servicio.obtenerPorId(1L)).thenReturn(registro());
        mockMvc.perform(get(RUTA + "/1").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreServicio").value("Consulta general"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/servicios-realizados/1"));
        verify(servicio).obtenerPorId(1L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarRutaIndividual() throws Exception {
        mockMvc.perform(get(RUTA + "/1").accept("application/hal+json"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteConsultaSuCitaSinEnlaceIndividualDelPersonal() throws Exception {
        when(propiedad.esDuenoDeCita(eq(5L), any())).thenReturn(true);
        when(servicio.listarPorCita(5L)).thenReturn(List.of(registro()));
        mockMvc.perform(get(RUTA + "/cita/5").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$._embedded['servicios-realizados'][0].importeAplicado")
                                .value(15000.00))
                .andExpect(
                        jsonPath("$._embedded['servicios-realizados'][0]._links.self")
                                .doesNotExist())
                .andExpect(
                        jsonPath(
                                        "$._embedded['servicios-realizados'][0]._links['servicios-cita'].href")
                                .value("http://localhost/api/servicios-realizados/cita/5"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/servicios-realizados/cita/5"));
        verify(servicio).listarPorCita(5L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void citaAjenaNoConsultaElServicio() throws Exception {
        when(propiedad.esDuenoDeCita(eq(5L), any())).thenReturn(false);
        mockMvc.perform(get(RUTA + "/cita/5").accept("application/hal+json"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void listaVaciaConservaSelf() throws Exception {
        when(servicio.listarPorCita(5L)).thenReturn(List.of());
        mockMvc.perform(get(RUTA + "/cita/5").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/servicios-realizados/cita/5"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void atencionInexistenteRecibeNotFound() throws Exception {
        when(servicio.obtenerPorId(99L))
                .thenThrow(new RecursoNoEncontradoException("Servicio realizado no encontrado"));
        mockMvc.perform(get(RUTA + "/99").accept("application/hal+json"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    // Entidades suficientes para transformar la respuesta sin datos personales.
    private ServicioRealizado registro() {
        return ServicioRealizado.builder()
                .id(1L)
                .cita(Cita.builder().id(5L).build())
                .servicio(ServicioClinica.builder().id(1L).nombre("Consulta general").build())
                .importeAplicado(new BigDecimal("15000.00"))
                .fechaAtencion(LocalDateTime.of(2020, 1, 1, 10, 0))
                .fechaRegistro(LocalDateTime.of(2020, 1, 1, 11, 0))
                .build();
    }
}
