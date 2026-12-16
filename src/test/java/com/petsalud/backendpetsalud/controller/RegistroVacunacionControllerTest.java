package com.petsalud.backendpetsalud.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.jwt.JwtAuthFilter;
import com.petsalud.backendpetsalud.jwt.JwtRevocations;
import com.petsalud.backendpetsalud.jwt.JwtUtil;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.RegistroVacunacionService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

/** Pruebas HTTP con seguridad real y servicio simulado. No utiliza una base de datos. */
@WebMvcTest(RegistroVacunacionController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class RegistroVacunacionControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private RegistroVacunacionService servicio;

    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    void consultaSinTokenRecibeUnauthorized() throws Exception {
        mockMvc.perform(get("/api/vacunaciones/1").accept("application/hal+json"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeRegistrarVacunas() throws Exception {
        mockMvc.perform(
                        post("/api/vacunaciones/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoValido()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void veterinarioRegistraVacunaYRecibeLocation() throws Exception {
        when(servicio.registrar(eq(2L), any(RegistroVacunacion.class))).thenReturn(registro());

        mockMvc.perform(
                        post("/api/vacunaciones/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoValido()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/vacunaciones/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.vacuna").value("Antirrabica"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/vacunaciones/1"));

        // Comprueba que el JSON se convierte correctamente a la entidad.
        var captor = org.mockito.ArgumentCaptor.forClass(RegistroVacunacion.class);

        verify(servicio).registrar(eq(2L), captor.capture());

        org.junit.jupiter.api.Assertions.assertAll(
                () ->
                        org.junit.jupiter.api.Assertions.assertEquals(
                                "Antirrabica", captor.getValue().getVacuna()),
                () ->
                        org.junit.jupiter.api.Assertions.assertEquals(
                                LocalDate.of(2020, 1, 1), captor.getValue().getFechaAplicacion()),
                () ->
                        org.junit.jupiter.api.Assertions.assertNull(
                                captor.getValue().getExpediente()));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorPuedeConsultarUnaVacunacion() throws Exception {
        when(servicio.obtenerPorId(1L)).thenReturn(registro());

        mockMvc.perform(get("/api/vacunaciones/1").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(
                        jsonPath("$._links.mascota.href").value("http://localhost/api/mascotas/9"));

        verify(servicio).obtenerPorId(1L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarLaRutaIndividual() throws Exception {
        mockMvc.perform(get("/api/vacunaciones/1").accept("application/hal+json"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteConsultaVacunasDeSuMascotaSinEnlaceIndividual() throws Exception {

        when(propiedad.esDuenoDeMascota(eq(9L), any())).thenReturn(true);
        when(servicio.listarPorMascota(9L)).thenReturn(List.of(registro()));

        mockMvc.perform(get("/api/vacunaciones/mascota/9").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.vacunaciones[0].vacuna").value("Antirrabica"))
                .andExpect(jsonPath("$._embedded.vacunaciones[0]._links.self").doesNotExist())
                .andExpect(
                        jsonPath("$._embedded.vacunaciones[0]._links.mascota.href")
                                .value("http://localhost/api/mascotas/9"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/vacunaciones/mascota/9"));

        verify(servicio).listarPorMascota(9L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarVacunasDeUnaMascotaAjena() throws Exception {

        when(propiedad.esDuenoDeMascota(eq(9L), any())).thenReturn(false);

        mockMvc.perform(get("/api/vacunaciones/mascota/9").accept("application/hal+json"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void historialVacioConservaSelf() throws Exception {
        when(servicio.listarPorMascota(9L)).thenReturn(List.of());

        mockMvc.perform(get("/api/vacunaciones/mascota/9").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/vacunaciones/mascota/9"));
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void nombreDeVacunaAusenteRecibeBadRequest() throws Exception {
        mockMvc.perform(
                        post("/api/vacunaciones/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {
                                          "fechaAplicacion": "2020-01-01"
                                        }
                                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void fechaDeAplicacionFuturaRecibeBadRequest() throws Exception {
        String cuerpo =
                """
                {
                  "vacuna": "Antirrabica",
                  "fechaAplicacion": "%s"
                }
                """
                        .formatted(LocalDate.now().plusDays(1));

        mockMvc.perform(
                        post("/api/vacunaciones/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpo))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void proximaDosisInvalidaRechazadaPorServicioRecibeBadRequest() throws Exception {

        when(servicio.registrar(eq(2L), any(RegistroVacunacion.class)))
                .thenThrow(
                        new IllegalArgumentException(
                                "La próxima dosis debe ser posterior a la aplicación"));

        mockMvc.perform(
                        post("/api/vacunaciones/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoValido()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    // Datos de respuesta con relaciones suficientes para generar los enlaces.
    private RegistroVacunacion registro() {
        Mascota mascota = Mascota.builder().id(9L).nombre("Luna").build();

        ExpedienteMedico expediente = ExpedienteMedico.builder().id(2L).mascota(mascota).build();

        return RegistroVacunacion.builder()
                .id(1L)
                .expediente(expediente)
                .vacuna("Antirrabica")
                .fechaAplicacion(LocalDate.of(2020, 1, 1))
                .proximaDosis(LocalDate.of(2021, 1, 1))
                .build();
    }

    private String cuerpoValido() {
        return """
               {
                 "vacuna": "Antirrabica",
                 "lote": "LOTE123",
                 "fechaAplicacion": "2020-01-01",
                 "proximaDosis": "2021-01-01",
                 "observaciones": "Aplicacion sin incidentes"
               }
               """;
    }
}
