package com.petsalud.backendpetsalud.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.dto.ServicioDemandadoResumen;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.ReporteServiciosService;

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
import java.time.LocalDate;
import java.util.List;

/** Comprueba autorización, contrato HAL y errores de fechas. */
@WebMvcTest(ReporteServiciosController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class ReporteServiciosControllerTest {
    private static final String RUTA = "/api/reportes/servicios-mas-demandados";
    private static final LocalDate DESDE = LocalDate.of(2026, 11, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 11, 30);
    @Autowired private MockMvc mvc;
    @MockBean private ReporteServiciosService servicio;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private JwtRevocations revocations;
    @MockBean private UsuarioDetailsService usuarioDetailsService;
    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    void sinTokenResponde401() throws Exception {
        mvc.perform(get(RUTA).param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLIENTE", "VETERINARIO"})
    void otrosRolesReciben403(String rol) throws Exception {
        mvc.perform(
                        get(RUTA)
                                .with(user("prueba").authorities(new SimpleGrantedAuthority(rol)))
                                .param("desde", "2026-11-01")
                                .param("hasta", "2026-11-30"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void devuelveResumenYEnlaceAlCatalogo() throws Exception {
        var resumen = mock(ServicioDemandadoResumen.class);
        when(resumen.getServicioId()).thenReturn(1L);
        when(resumen.getNombre()).thenReturn("Consulta general EFT");
        when(resumen.getCantidadRealizada()).thenReturn(2L);
        when(resumen.getNumeroCitas()).thenReturn(2L);
        when(resumen.getImporteTotal()).thenReturn(new BigDecimal("30000.00"));
        when(servicio.consultar(DESDE, HASTA)).thenReturn(List.of(resumen));
        mvc.perform(
                        get(RUTA)
                                .param("desde", "2026-11-01")
                                .param("hasta", "2026-11-30")
                                .accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(
                        jsonPath("$._embedded['servicios-demandados'][0].cantidadRealizada")
                                .value(2))
                .andExpect(jsonPath("$._embedded['servicios-demandados'][0].numeroCitas").value(2))
                .andExpect(
                        jsonPath("$._embedded['servicios-demandados'][0].importeTotal")
                                .value(30000.00))
                .andExpect(
                        jsonPath("$._embedded['servicios-demandados'][0]._links.servicio.href")
                                .value("http://localhost/api/servicios-clinica/1"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value(
                                        "http://localhost/api/reportes/servicios-mas-demandados?desde=2026-11-01&hasta=2026-11-30"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void vacioConservaSelf() throws Exception {
        when(servicio.consultar(DESDE, HASTA)).thenReturn(List.of());
        mvc.perform(get(RUTA).param("desde", "2026-11-01").param("hasta", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(jsonPath("$._links.self.href").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "fecha-invalida"})
    @WithMockUser(authorities = "ADMIN")
    void fechaInvalidaRecibe400(String fecha) throws Exception {
        mvc.perform(get(RUTA).param("desde", fecha).param("hasta", "2026-11-30"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void faltaFechaRecibe400() throws Exception {
        mvc.perform(get(RUTA).param("desde", "2026-11-01")).andExpect(status().isBadRequest());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void periodoRechazadoPorServicioRecibe400() throws Exception {
        when(servicio.consultar(HASTA, DESDE))
                .thenThrow(new IllegalArgumentException("Período inválido"));
        mvc.perform(get(RUTA).param("desde", "2026-11-30").param("hasta", "2026-11-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
