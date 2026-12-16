package com.petsalud.backendpetsalud.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.NotificacionService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

/** Avisos internos: envío por ADMIN y acceso limitado al destinatario. */
@WebMvcTest(NotificacionController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class NotificacionControllerTest {
    @Autowired private MockMvc mvc;
    @MockBean private NotificacionService servicio;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private JwtRevocations revocations;
    @MockBean private UsuarioDetailsService usuarioDetailsService;
    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @ParameterizedTest
    @ValueSource(strings = {"Promoción", "Adopción", "Evento", "Recordatorio"})
    @WithMockUser(authorities = "ADMIN")
    void adminEnviaAvisosConLocation(String tipo) throws Exception {
        var aviso = aviso();
        aviso.setTipo(tipo);
        when(servicio.enviarNotificacion(eq(3L), any())).thenReturn(aviso);
        mvc.perform(
                        post("/api/notificaciones/usuario/3")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        "{\"mensaje\":\"Aviso de prueba\",\"tipo\":\""
                                                + tipo
                                                + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/notificaciones/1"))
                .andExpect(jsonPath("$.tipo").value(tipo))
                .andExpect(jsonPath("$.usuario").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/notificaciones/1"));
    }

    @Test
    void sinTokenRecibe401() throws Exception {
        mvc.perform(get("/api/notificaciones/usuario/3")).andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoEnviaAvisos() throws Exception {
        mvc.perform(
                        post("/api/notificaciones/usuario/3")
                                .contentType("application/json")
                                .content("{\"mensaje\":\"Prueba\",\"tipo\":\"Evento\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void consultaSusAvisosConEnlacesSinCuentaCompleta() throws Exception {
        when(propiedad.esUsuario(eq(3L), any())).thenReturn(true);
        when(servicio.listarNotificacionesPorUsuario(3L)).thenReturn(List.of(aviso()));
        mvc.perform(get("/api/notificaciones/usuario/3").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$._embedded.notificaciones[0].mensaje").value("Aviso de prueba"))
                .andExpect(jsonPath("$._embedded.notificaciones[0].usuario").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/notificaciones/usuario/3"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void noConsultaAvisosAjenos() throws Exception {
        when(propiedad.esUsuario(eq(4L), any())).thenReturn(false);
        mvc.perform(get("/api/notificaciones/usuario/4")).andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void destinatarioMarcaComoLeido() throws Exception {
        when(propiedad.esDuenoDeNotificacion(eq(1L), any())).thenReturn(true);
        mvc.perform(put("/api/notificaciones/1/leida")).andExpect(status().isNoContent());
        verify(servicio).marcarComoLeida(1L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void avisoAutomaticoNoPuedeBorrarse() throws Exception {
        doThrow(new IllegalArgumentException("El aviso automático se conserva"))
                .when(servicio)
                .eliminarNotificacion(1L);
        mvc.perform(delete("/api/notificaciones/1")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void tipoInvalidoRecibe400() throws Exception {
        mvc.perform(
                        post("/api/notificaciones/usuario/3")
                                .contentType("application/json")
                                .content("{\"mensaje\":\"Prueba\",\"tipo\":\"Desconocido\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(servicio);
    }

    private Notificacion aviso() {
        return Notificacion.builder()
                .id(1L)
                .tipo("Adopción")
                .mensaje("Aviso de prueba")
                .usuario(Usuario.builder().id(3L).build())
                .leida(false)
                .build();
    }
}
