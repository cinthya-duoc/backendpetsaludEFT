package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.jwt.JwtAuthFilter;
import com.petsalud.backendpetsalud.jwt.JwtRevocations;
import com.petsalud.backendpetsalud.jwt.JwtUtil;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.SeguimientoSaludService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Pruebas HTTP con configuración real de seguridad. El servicio se simula; no utiliza una base de
 * datos.
 */
@WebMvcTest(SeguimientoSaludController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class SeguimientoSaludControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private SeguimientoSaludService servicio;

    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    void consultaSinTokenRecibeUnauthorized() throws Exception {
        mockMvc.perform(get("/api/seguimientos-salud/1").accept("application/hal+json"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeRegistrarSeguimientos() throws Exception {
        mockMvc.perform(
                        post("/api/seguimientos-salud/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        cuerpo(
                                                TipoSeguimientoSalud.CONTROL_MEDICO,
                                                LocalDate.now().plusDays(7))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @ParameterizedTest(name = "Veterinario registra {0}")
    @EnumSource(TipoSeguimientoSalud.class)
    @WithMockUser(authorities = "VETERINARIO")
    void veterinarioPuedeRegistrarAmbosTipos(TipoSeguimientoSalud tipo) throws Exception {
        LocalDate fecha = LocalDate.now().plusDays(7);

        when(servicio.registrar(eq(2L), any(SeguimientoSalud.class)))
                .thenReturn(registro(tipo, fecha));

        mockMvc.perform(
                        post("/api/seguimientos-salud/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpo(tipo, fecha)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/seguimientos-salud/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.tipo").value(tipo.name()))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/seguimientos-salud/1"));

        // Comprueba la conversión del JSON y los campos no controlados por él.
        var captor = org.mockito.ArgumentCaptor.forClass(SeguimientoSalud.class);

        verify(servicio).registrar(eq(2L), captor.capture());

        SeguimientoSalud enviado = captor.getValue();

        assertAll(
                () -> assertEquals(tipo, enviado.getTipo()),
                () -> assertEquals(fecha, enviado.getFechaProgramada()),
                () -> assertEquals("Seguimiento preventivo", enviado.getMotivo()),
                () -> assertNull(enviado.getExpediente()),
                () -> assertNull(enviado.getFechaCreacion()));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorConsultaUnSeguimientoIndividual() throws Exception {
        when(servicio.obtenerPorId(1L))
                .thenReturn(
                        registro(TipoSeguimientoSalud.CONTROL_MEDICO, LocalDate.now().plusDays(7)));

        mockMvc.perform(get("/api/seguimientos-salud/1").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(
                        jsonPath("$._links.mascota.href").value("http://localhost/api/mascotas/9"));

        verify(servicio).obtenerPorId(1L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarLaRutaIndividual() throws Exception {
        mockMvc.perform(get("/api/seguimientos-salud/1").accept("application/hal+json"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteConsultaSeguimientosDeSuMascota() throws Exception {
        when(propiedad.esDuenoDeMascota(eq(9L), any())).thenReturn(true);
        when(servicio.listarPorMascota(9L))
                .thenReturn(
                        List.of(
                                registro(
                                        TipoSeguimientoSalud.CONTROL_MEDICO,
                                        LocalDate.now().plusDays(7))));

        mockMvc.perform(get("/api/seguimientos-salud/mascota/9").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.seguimientos[0].tipo").value("CONTROL_MEDICO"))
                .andExpect(jsonPath("$._embedded.seguimientos[0]._links.self").doesNotExist())
                .andExpect(
                        jsonPath("$._embedded.seguimientos[0]._links.mascota.href")
                                .value("http://localhost/api/mascotas/9"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/seguimientos-salud/mascota/9"));

        verify(servicio).listarPorMascota(9L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarSeguimientosDeMascotaAjena() throws Exception {

        when(propiedad.esDuenoDeMascota(eq(9L), any())).thenReturn(false);

        mockMvc.perform(get("/api/seguimientos-salud/mascota/9").accept("application/hal+json"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void historialVacioConservaSelf() throws Exception {
        when(servicio.listarPorMascota(9L)).thenReturn(List.of());

        mockMvc.perform(get("/api/seguimientos-salud/mascota/9").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/seguimientos-salud/mascota/9"));
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void seguimientoInexistenteRecibeNotFound() throws Exception {
        when(servicio.obtenerPorId(99L))
                .thenThrow(new RecursoNoEncontradoException("Seguimiento no encontrado"));

        mockMvc.perform(get("/api/seguimientos-salud/99").accept("application/hal+json"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void fechaPasadaRecibeBadRequest() throws Exception {
        mockMvc.perform(
                        post("/api/seguimientos-salud/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        cuerpo(
                                                TipoSeguimientoSalud.CONTROL_MEDICO,
                                                LocalDate.now().minusDays(1))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void tipoAusenteRecibeBadRequest() throws Exception {
        String contenido =
                """
                {
                  "fechaProgramada": "%s",
                  "motivo": "Seguimiento preventivo"
                }
                """
                        .formatted(LocalDate.now().plusDays(7));

        mockMvc.perform(
                        post("/api/seguimientos-salud/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(contenido))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void motivoVacioRecibeBadRequest() throws Exception {
        String contenido =
                """
                {
                  "tipo": "CONTROL_MEDICO",
                  "fechaProgramada": "%s",
                  "motivo": " "
                }
                """
                        .formatted(LocalDate.now().plusDays(7));

        mockMvc.perform(
                        post("/api/seguimientos-salud/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(contenido))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    private SeguimientoSalud registro(TipoSeguimientoSalud tipo, LocalDate fecha) {
        Mascota mascota = Mascota.builder().id(9L).nombre("Luna").build();

        ExpedienteMedico expediente = ExpedienteMedico.builder().id(2L).mascota(mascota).build();

        return SeguimientoSalud.builder()
                .id(1L)
                .expediente(expediente)
                .tipo(tipo)
                .fechaProgramada(fecha)
                .motivo("Seguimiento preventivo")
                .fechaCreacion(LocalDateTime.now())
                .build();
    }

    private String cuerpo(TipoSeguimientoSalud tipo, LocalDate fecha) {
        return """
               {
                 "tipo": "%s",
                 "fechaProgramada": "%s",
                 "motivo": "Seguimiento preventivo"
               }
               """
                .formatted(tipo.name(), fecha);
    }
}
