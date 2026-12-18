package com.petsalud.backendpetsalud.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.hateoas.ProductoModelAssembler;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.ProductoService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;

/** Ejercita HAL y seguridad reales de la capa web; el servicio está aislado. */
@WebMvcTest(ProductoController.class)
@Import({
    ProductoModelAssembler.class,
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class ProductoHttpTest {
    @Autowired private MockMvc mvc;
    @MockBean private ProductoService servicio;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private JwtRevocations revocations;
    @MockBean private UsuarioDetailsService usuarioDetailsService;
    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    private Producto producto() {
        return Producto.builder()
                .id(7L)
                .nombre("Alimento")
                .precio(new java.math.BigDecimal("1000.00"))
                .stock(3)
                .categoria("Alimentos")
                .build();
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNavegaDesdeCatalogoAlProducto() throws Exception {
        when(servicio.listarProductos()).thenReturn(List.of(producto()));
        when(servicio.obtenerProductoPorId(7L)).thenReturn(Optional.of(producto()));
        mvc.perform(get("/api/productos").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(
                        jsonPath("$._embedded.productos[0]._links.self.href")
                                .value("http://localhost/api/productos/7"));
        mvc.perform(get("/api/productos/7").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").doesNotExist())
                .andExpect(
                        jsonPath("$._links.productos.href").value("http://localhost/api/productos"))
                .andExpect(
                        jsonPath("$._links.categoria.href")
                                .value(
                                        "http://localhost/api/productos/categoria?categoria=Alimentos"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void categoriaVaciaConservaFiltroEnSelf() throws Exception {
        when(servicio.listarProductosPorCategoria("Alimentos")).thenReturn(List.of());
        mvc.perform(
                        get("/api/productos/categoria")
                                .param("categoria", "Alimentos")
                                .accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value(
                                        "http://localhost/api/productos/categoria?categoria=Alimentos"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorConsultaStockConEnlaces() throws Exception {
        when(servicio.listarProductosConStockBajo(10)).thenReturn(List.of(producto()));
        mvc.perform(
                        get("/api/productos/stock-bajo")
                                .param("cantidad", "10")
                                .accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.productos[0].id").value(7))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/productos/stock-bajo?cantidad=10"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoConsultaReporteAdministrativo() throws Exception {
        mvc.perform(get("/api/productos/stock-bajo").param("cantidad", "10"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoCreaProducto() throws Exception {
        mvc.perform(post("/api/productos").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRegistraYActualizaConHal() throws Exception {
        when(servicio.agregarProducto(any())).thenReturn(producto());
        when(servicio.actualizarProducto(eq(7L), any())).thenReturn(producto());
        String body = "{\"nombre\":\"Alimento\",\"precio\":1000,\"categoria\":\"Alimentos\"}";
        mvc.perform(
                        post("/api/productos")
                                .contentType("application/json")
                                .content(body)
                                .accept("application/hal+json"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/productos/7"))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/productos/7"));
        mvc.perform(
                        put("/api/productos/7")
                                .contentType("application/json")
                                .content(body)
                                .accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._links.categoria").exists());
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void eliminarConserva204SinCuerpo() throws Exception {
        mvc.perform(delete("/api/productos/7"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(servicio).eliminarProducto(7L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void inexistenteConserva404() throws Exception {
        when(servicio.obtenerProductoPorId(7L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/productos/7")).andExpect(status().isNotFound());
    }

    @Test
    void sinTokenConserva401() throws Exception {
        mvc.perform(get("/api/productos")).andExpect(status().isUnauthorized());
        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void eliminarInexistenteDevuelve404Json() throws Exception {
        doThrow(
                        new com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException(
                                "Recurso no encontrado"))
                .when(servicio)
                .eliminarProducto(99L);
        mvc.perform(delete("/api/productos/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.path").value("/api/productos/99"));
    }
}
