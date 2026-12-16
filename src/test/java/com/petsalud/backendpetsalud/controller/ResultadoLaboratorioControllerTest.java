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
import com.petsalud.backendpetsalud.service.ResultadoLaboratorioService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

/**
 * Comprueba el contrato HTTP con la configuración real de seguridad. El servicio y las dependencias
 * externas se simulan.
 */
@WebMvcTest(ResultadoLaboratorioController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class ResultadoLaboratorioControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private ResultadoLaboratorioService servicio;

    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    void consultaSinTokenRecibeUnauthorized() throws Exception {
        mockMvc.perform(get("/api/resultados-laboratorio/1").accept("application/hal+json"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeRegistrarResultados() throws Exception {
        mockMvc.perform(
                        post("/api/resultados-laboratorio/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoValido()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void veterinarioRegistraResultadoYRecibeLocation() throws Exception {
        when(servicio.registrar(eq(2L), any(ResultadoLaboratorio.class))).thenReturn(registro());

        mockMvc.perform(
                        post("/api/resultados-laboratorio/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoValido()))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(
                        header().string(
                                        "Location",
                                        "http://localhost/api/resultados-laboratorio/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.examen").value("Hemograma"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/resultados-laboratorio/1"));

        // Inspecciona los datos que el controlador envió al servicio.
        var captor = org.mockito.ArgumentCaptor.forClass(ResultadoLaboratorio.class);

        verify(servicio).registrar(eq(2L), captor.capture());

        ResultadoLaboratorio enviado = captor.getValue();

        assertAll(
                () -> assertEquals("Hemograma", enviado.getExamen()),
                () -> assertEquals("Laboratorio Central", enviado.getLaboratorio()),
                () -> assertEquals(LocalDate.of(2020, 1, 1), enviado.getFechaMuestra()),
                () -> assertEquals(LocalDate.of(2020, 1, 2), enviado.getFechaResultado()),
                // La asociación con el expediente corresponde al servicio.
                () -> assertNull(enviado.getExpediente()));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorConsultaResultadoIndividual() throws Exception {
        when(servicio.obtenerPorId(1L)).thenReturn(registro());

        mockMvc.perform(get("/api/resultados-laboratorio/1").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(
                        jsonPath("$._links.mascota.href").value("http://localhost/api/mascotas/9"));

        verify(servicio).obtenerPorId(1L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarLaRutaIndividual() throws Exception {
        mockMvc.perform(get("/api/resultados-laboratorio/1").accept("application/hal+json"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteConsultaResultadosDeSuMascota() throws Exception {
        when(propiedad.esDuenoDeMascota(eq(9L), any())).thenReturn(true);
        when(servicio.listarPorMascota(9L)).thenReturn(List.of(registro()));

        mockMvc.perform(get("/api/resultados-laboratorio/mascota/9").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$._embedded['resultados-laboratorio'][0].examen")
                                .value("Hemograma"))
                .andExpect(
                        jsonPath("$._embedded['resultados-laboratorio'][0]._links.self")
                                .doesNotExist())
                .andExpect(
                        jsonPath(
                                        "$._embedded['resultados-laboratorio'][0]"
                                                + "._links.mascota.href")
                                .value("http://localhost/api/mascotas/9"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/resultados-laboratorio/mascota/9"));

        verify(servicio).listarPorMascota(9L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarResultadosDeMascotaAjena() throws Exception {

        when(propiedad.esDuenoDeMascota(eq(9L), any())).thenReturn(false);

        mockMvc.perform(get("/api/resultados-laboratorio/mascota/9").accept("application/hal+json"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void historialVacioConservaSelf() throws Exception {
        when(servicio.listarPorMascota(9L)).thenReturn(List.of());

        mockMvc.perform(get("/api/resultados-laboratorio/mascota/9").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/resultados-laboratorio/mascota/9"));
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void resultadoInexistenteRecibeNotFound() throws Exception {
        when(servicio.obtenerPorId(99L))
                .thenThrow(
                        new RecursoNoEncontradoException("Resultado de laboratorio no encontrado"));

        mockMvc.perform(get("/api/resultados-laboratorio/99").accept("application/hal+json"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void examenAusenteRecibeBadRequest() throws Exception {
        mockMvc.perform(
                        post("/api/resultados-laboratorio/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {
                                          "laboratorio": "Laboratorio Central",
                                          "fechaMuestra": "2020-01-01",
                                          "fechaResultado": "2020-01-02",
                                          "resultado": "Paciente estable"
                                        }
                                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @ParameterizedTest(name = "Rechaza fecha futura en {0}")
    @ValueSource(strings = {"fechaMuestra", "fechaResultado"})
    @WithMockUser(authorities = "VETERINARIO")
    void fechaFuturaRecibeBadRequest(String campo) throws Exception {
        LocalDate muestra = LocalDate.of(2020, 1, 1);
        LocalDate resultado = LocalDate.of(2020, 1, 2);

        if (campo.equals("fechaMuestra")) {
            muestra = LocalDate.now().plusDays(1);
        } else {
            resultado = LocalDate.now().plusDays(1);
        }

        String cuerpo =
                """
                {
                  "examen": "Hemograma",
                  "laboratorio": "Laboratorio Central",
                  "fechaMuestra": "%s",
                  "fechaResultado": "%s",
                  "resultado": "Paciente estable"
                }
                """
                        .formatted(muestra, resultado);

        mockMvc.perform(
                        post("/api/resultados-laboratorio/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpo))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void ordenDeFechasRechazadoPorServicioRecibeBadRequest() throws Exception {

        when(servicio.registrar(eq(2L), any(ResultadoLaboratorio.class)))
                .thenThrow(
                        new IllegalArgumentException(
                                "La fecha del resultado no puede ser anterior "
                                        + "a la toma de muestra"));

        mockMvc.perform(
                        post("/api/resultados-laboratorio/expediente/2")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoValido()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    // Respuesta simulada con las relaciones necesarias para los enlaces.
    private ResultadoLaboratorio registro() {
        Mascota mascota = Mascota.builder().id(9L).nombre("Luna").build();

        ExpedienteMedico expediente = ExpedienteMedico.builder().id(2L).mascota(mascota).build();

        return ResultadoLaboratorio.builder()
                .id(1L)
                .expediente(expediente)
                .examen("Hemograma")
                .laboratorio("Laboratorio Central")
                .fechaMuestra(LocalDate.of(2020, 1, 1))
                .fechaResultado(LocalDate.of(2020, 1, 2))
                .resultado("Valores dentro de los rangos informados")
                .build();
    }

    private String cuerpoValido() {
        return """
               {
                 "examen": "Hemograma",
                 "laboratorio": "Laboratorio Central",
                 "fechaMuestra": "2020-01-01",
                 "fechaResultado": "2020-01-02",
                 "resultado": "Valores dentro de los rangos informados",
                 "observaciones": "Revisado por el veterinario"
               }
               """;
    }
}
