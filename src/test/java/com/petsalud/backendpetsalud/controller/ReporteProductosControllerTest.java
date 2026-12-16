package com.petsalud.backendpetsalud.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.dto.ProductoVendidoResumen;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.jwt.JwtAuthFilter;
import com.petsalud.backendpetsalud.jwt.JwtRevocations;
import com.petsalud.backendpetsalud.jwt.JwtUtil;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.ReporteProductosService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Pruebas de la capa web con la configuración real de seguridad. No ejecuta consultas a la base de
 * datos.
 */
@WebMvcTest(ReporteProductosController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class ReporteProductosControllerTest {

    private static final String RUTA = "/api/reportes/productos-mas-vendidos";

    private static final LocalDate DESDE = LocalDate.of(2026, 12, 1);

    private static final LocalDate HASTA = LocalDate.of(2026, 12, 31);

    @Autowired private MockMvc mockMvc;

    @MockBean private ReporteProductosService servicio;

    // Dependencias externas del filtro y de la configuración de seguridad.
    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    void solicitudSinTokenRecibeUnauthorized() throws Exception {
        mockMvc.perform(
                        get(RUTA)
                                .param("desde", "2026-12-01")
                                .param("hasta", "2026-12-31")
                                .accept("application/hal+json"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarElReporte() throws Exception {
        mockMvc.perform(
                        get(RUTA)
                                .param("desde", "2026-12-01")
                                .param("hasta", "2026-12-31")
                                .accept("application/hal+json"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void veterinarioNoPuedeConsultarElReporte() throws Exception {
        mockMvc.perform(
                        get(RUTA)
                                .param("desde", "2026-12-01")
                                .param("hasta", "2026-12-31")
                                .accept("application/hal+json"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRecibeResumenYEnlaceAlProducto() throws Exception {
        // Prepara el resumen antes de iniciar otro stubbing de Mockito.
        ProductoVendidoResumen datos = resumen();

        when(servicio.consultar(DESDE, HASTA, 1L)).thenReturn(List.of(datos));

        mockMvc.perform(
                        get(RUTA)
                                .param("desde", "2026-12-01")
                                .param("hasta", "2026-12-31")
                                .param("sucursalId", "1")
                                .accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(jsonPath("$._embedded['productos-vendidos'][0].productoId").value(1))
                .andExpect(
                        jsonPath("$._embedded['productos-vendidos'][0].unidadesVendidas").value(4))
                .andExpect(jsonPath("$._embedded['productos-vendidos'][0].numeroVentas").value(2))
                .andExpect(
                        jsonPath("$._embedded['productos-vendidos'][0].importeVendido")
                                .value(4000.00))
                .andExpect(
                        jsonPath("$._embedded['productos-vendidos'][0]._links.producto.href")
                                .value("http://localhost/api/productos/1"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value(
                                        "http://localhost/api/reportes/productos-mas-vendidos"
                                                + "?desde=2026-12-01"
                                                + "&hasta=2026-12-31"
                                                + "&sucursalId=1"));

        verify(servicio).consultar(DESDE, HASTA, 1L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void permiteOmitirLaSucursalYConservaSelfSinResultados() throws Exception {

        when(servicio.consultar(DESDE, HASTA, null)).thenReturn(List.of());

        mockMvc.perform(
                        get(RUTA)
                                .param("desde", "2026-12-01")
                                .param("hasta", "2026-12-31")
                                .accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value(
                                        "http://localhost/api/reportes/productos-mas-vendidos"
                                                + "?desde=2026-12-01"
                                                + "&hasta=2026-12-31"))
                .andExpect(jsonPath("$._embedded").doesNotExist());

        verify(servicio).consultar(DESDE, HASTA, null);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void fechaObligatoriaAusenteRecibeBadRequest() throws Exception {
        mockMvc.perform(get(RUTA).param("desde", "2026-12-01").accept("application/hal+json"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void fechaConFormatoInvalidoRecibeBadRequest() throws Exception {
        mockMvc.perform(
                        get(RUTA)
                                .param("desde", "fecha-invalida")
                                .param("hasta", "2026-12-31")
                                .accept("application/hal+json"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void periodoRechazadoPorElServicioRecibeBadRequest() throws Exception {

        when(servicio.consultar(HASTA, DESDE, null))
                .thenThrow(
                        new IllegalArgumentException(
                                "La fecha desde no puede ser posterior a hasta"));

        mockMvc.perform(
                        get(RUTA)
                                .param("desde", "2026-12-31")
                                .param("hasta", "2026-12-01")
                                .accept("application/hal+json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(servicio).consultar(HASTA, DESDE, null);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void sucursalInexistenteRecibeNotFound() throws Exception {
        when(servicio.consultar(DESDE, HASTA, 99L))
                .thenThrow(new RecursoNoEncontradoException("Sucursal no encontrada"));

        mockMvc.perform(
                        get(RUTA)
                                .param("desde", "2026-12-01")
                                .param("hasta", "2026-12-31")
                                .param("sucursalId", "99")
                                .accept("application/hal+json"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        verify(servicio).consultar(DESDE, HASTA, 99L);
    }

    // Simula la proyección que devuelve el servicio.
    private ProductoVendidoResumen resumen() {
        ProductoVendidoResumen resumen = mock(ProductoVendidoResumen.class);

        when(resumen.getProductoId()).thenReturn(1L);
        when(resumen.getNombre()).thenReturn("Producto de prueba");
        when(resumen.getUnidadesVendidas()).thenReturn(4L);
        when(resumen.getNumeroVentas()).thenReturn(2L);
        when(resumen.getImporteVendido()).thenReturn(new BigDecimal("4000.00"));

        return resumen;
    }
}
