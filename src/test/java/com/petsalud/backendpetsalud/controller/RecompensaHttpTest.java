package com.petsalud.backendpetsalud.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.hateoas.RecompensaModelAssembler;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.RecompensaService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;

/** Ejercita HAL y seguridad reales de la capa web; el servicio está aislado. */
@WebMvcTest(RecompensaController.class)
@Import({
    RecompensaModelAssembler.class,
    com.petsalud.backendpetsalud.config.HalFormsConfig.class,
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class RecompensaHttpTest {
    @Autowired private MockMvc mvc;
    @MockBean private RecompensaService servicio;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private JwtRevocations revocations;
    @MockBean private UsuarioDetailsService usuarioDetailsService;
    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    private Recompensa recompensa() {
        return Recompensa.builder()
                .id(18L)
                .puntos(100)
                .usuario(Usuario.builder().id(3L).build())
                .build();
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void recompensaConSaldoExponeFormularioDeCanje() throws Exception {
        when(servicio.obtenerRecompensaPorId(18L)).thenReturn(Optional.of(recompensa()));
        mvc.perform(get("/api/recompensas/18").accept("application/prs.hal-forms+json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/prs.hal-forms+json"))
                .andExpect(jsonPath("$._templates.canjearPuntos.method").value("POST"))
                .andExpect(jsonPath("$._templates.canjearPuntos.properties[?(@.name == 'puntos')]").isNotEmpty())
                .andExpect(jsonPath("$._templates.canjearPuntos.properties[0].readOnly").doesNotExist())
                .andExpect(jsonPath("$._templates.canjearPuntos.target").value("http://localhost/api/recompensas/18/canjes"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRegistraConEnlaces() throws Exception {
        when(servicio.agregarRecompensa(eq(3L), any())).thenReturn(recompensa());
        mvc.perform(
                        post("/api/recompensas/usuario/3")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content("{\"puntos\":100}"))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/recompensas/18"))
                .andExpect(
                        jsonPath("$._links.usuario.href").value("http://localhost/api/usuarios/3"));
        verify(servicio).agregarRecompensa(eq(3L), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"puntos\":0}", "{\"puntos\":10001}"})
    @WithMockUser(authorities = "ADMIN")
    void puntosInvalidosNoLleganAlServicio(String cuerpo) throws Exception {
        mvc.perform(
                        post("/api/recompensas/usuario/3")
                                .contentType("application/json")
                                .content(cuerpo))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeAsignarsePuntos() throws Exception {
        mvc.perform(
                        post("/api/recompensas/usuario/3")
                                .contentType("application/json")
                                .content("{\"puntos\":100}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void veterinarioNoPuedeAsignarPuntos() throws Exception {
        mvc.perform(
                        post("/api/recompensas/usuario/3")
                                .contentType("application/json")
                                .content("{\"puntos\":100}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void titularConsultaSuRecompensa() throws Exception {
        when(propiedad.esDuenoDeRecompensa(eq(18L), any())).thenReturn(true);
        when(servicio.obtenerRecompensaPorId(18L)).thenReturn(Optional.of(recompensa()));
        mvc.perform(get("/api/recompensas/18").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puntos").value(100))
                .andExpect(
                        jsonPath("$._links.recompensas-usuario.href")
                                .value("http://localhost/api/recompensas/usuario/3"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void recompensaAjenaNoConsultaServicio() throws Exception {
        mvc.perform(get("/api/recompensas/18")).andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void listadoPropioIncluyeRecursosYEnlace() throws Exception {
        when(propiedad.esUsuario(eq(3L), any())).thenReturn(true);
        when(servicio.listarRecompensasPorUsuario(3L)).thenReturn(List.of(recompensa()));
        mvc.perform(get("/api/recompensas/usuario/3").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.recompensas[0].id").value(18))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/recompensas/usuario/3"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void listadoVacioConservaNavegacion() throws Exception {
        when(servicio.listarRecompensasPorUsuario(3L)).thenReturn(List.of());
        mvc.perform(get("/api/recompensas/usuario/3").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(jsonPath("$._links.self").exists());
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void inexistenteDevuelve404SinCuerpo() throws Exception {
        when(servicio.obtenerRecompensaPorId(18L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/recompensas/18"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void eliminarNoDevuelveRepresentacion() throws Exception {
        mvc.perform(delete("/api/recompensas/18"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(servicio).eliminarRecompensa(18L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoElimina() throws Exception {
        mvc.perform(delete("/api/recompensas/18")).andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    void consultaSinTokenEs401() throws Exception {
        mvc.perform(get("/api/recompensas/18")).andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void titularCanjeaConSaldoYEnlace() throws Exception {
        when(propiedad.esDuenoDeRecompensa(eq(18L), any())).thenReturn(true);
        var saldo = recompensa();
        saldo.setPuntos(60);
        when(servicio.canjearPuntos(18L, 40)).thenReturn(saldo);
        mvc.perform(
                        post("/api/recompensas/18/canjes")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content("{\"puntos\":40}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puntos").value(60))
                .andExpect(
                        jsonPath("$._links.canjear.href")
                                .value("http://localhost/api/recompensas/18/canjes"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void noCanjeaRecompensaAjena() throws Exception {
        mvc.perform(
                        post("/api/recompensas/18/canjes")
                                .contentType("application/json")
                                .content("{\"puntos\":40}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorPuedeGestionarCanje() throws Exception {
        var saldo = recompensa();
        saldo.setPuntos(0);
        when(servicio.canjearPuntos(18L, 100)).thenReturn(saldo);
        mvc.perform(
                        post("/api/recompensas/18/canjes")
                                .contentType("application/json")
                                .content("{\"puntos\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puntos").value(0))
                .andExpect(jsonPath("$._links.canjear").doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"puntos\":0}", "{\"puntos\":-1}"})
    @WithMockUser(authorities = "ADMIN")
    void cantidadInvalidaRechazadaPorWeb(String body) throws Exception {
        mvc.perform(
                        post("/api/recompensas/18/canjes")
                                .contentType("application/json")
                                .content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(servicio);
    }
}
