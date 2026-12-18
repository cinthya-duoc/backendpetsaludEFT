package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petsalud.backendpetsalud.entity.InventarioSucursal;
import com.petsalud.backendpetsalud.entity.Producto;
import com.petsalud.backendpetsalud.entity.Sucursal;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.InventarioSucursalService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.net.URI;
import java.util.List;

/**
 * Pruebas de la capa web del inventario por sucursal.
 *
 * <p>Conservan seguridad, validación y representación HAL. No ejecutan las reglas internas del
 * servicio ni consultan MySQL.
 */
@WebMvcTest(InventarioSucursalController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class InventarioSucursalControllerTest {

    private static final String RUTA = "/api/sucursales/1/inventario";

    private static final String HAL = "application/hal+json";

    private static final String BODY_VALIDO =
            """
            {
              "productoId": 2,
              "stock": 20,
              "umbralReposicion": 5
            }
            """;

    @Autowired private MockMvc mvc;

    @Autowired private ObjectMapper objectMapper;

    @MockBean private InventarioSucursalService servicio;

    // Dependencias requeridas por la configuración de seguridad.
    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRegistraInventarioConLocationYEnlaces() throws Exception {

        when(servicio.registrarInventario(1L, 2L, 20, 5)).thenReturn(inventario(20, 5));

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(header().string("Location", "http://localhost" + RUTA + "/2"))
                .andExpect(jsonPath("$.stock").value(20))
                .andExpect(jsonPath("$.umbralReposicion").value(5))
                .andExpect(jsonPath("$.sucursal.id").value(1))
                .andExpect(jsonPath("$.producto.id").value(2))
                .andExpect(jsonPath("$._links.self.href").value("http://localhost" + RUTA + "/2"))
                .andExpect(
                        jsonPath("$._links.sucursal.href")
                                .value("http://localhost/api/sucursales/1"))
                .andExpect(
                        jsonPath("$._links.producto.href")
                                .value("http://localhost/api/productos/2"))
                .andExpect(
                        jsonPath("$._links.inventario-sucursal.href")
                                .value("http://localhost" + RUTA));

        // Comprueba los argumentos enviados desde el DTO al servicio.
        verify(servicio).registrarInventario(1L, 2L, 20, 5);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorConsultaElInventarioIndividual() throws Exception {

        when(servicio.obtenerInventario(1L, 2L)).thenReturn(inventario(20, 5));

        mvc.perform(get(RUTA + "/2").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.stock").value(20))
                .andExpect(jsonPath("$._links.self.href").value("http://localhost" + RUTA + "/2"));

        /*
         * La ruta usa el ID del producto (2),
         * no el ID interno del inventario (10).
         */
        verify(servicio).obtenerInventario(1L, 2L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorListaElInventarioDeLaSucursal() throws Exception {

        when(servicio.listarPorSucursal(1L)).thenReturn(List.of(inventario(20, 5)));

        mvc.perform(get(RUTA).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(jsonPath("$._embedded.inventarios.length()").value(1))
                .andExpect(jsonPath("$._embedded.inventarios[0].producto.id").value(2))
                .andExpect(
                        jsonPath("$._embedded.inventarios[0]._links.self.href")
                                .value("http://localhost" + RUTA + "/2"))
                .andExpect(jsonPath("$._links.self.href").value("http://localhost" + RUTA));

        verify(servicio).listarPorSucursal(1L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorConsultaStockBajoConSelfEspecifico() throws Exception {

        when(servicio.listarBajoUmbral(1L)).thenReturn(List.of(inventario(2, 5)));

        mvc.perform(get(RUTA + "/bajo-umbral").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.inventarios[0].stock").value(2))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost" + RUTA + "/bajo-umbral"));

        // Comprueba que se ejecutó la consulta de stock bajo.
        verify(servicio).listarBajoUmbral(1L);
        verify(servicio, never()).obtenerInventario(anyLong(), anyLong());
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void inventarioVacioConservaSelf() throws Exception {

        when(servicio.listarPorSucursal(1L)).thenReturn(List.of());

        mvc.perform(get(RUTA).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(jsonPath("$._links.self.href").value("http://localhost" + RUTA));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void consultaBajoUmbralVaciaConservaSelf() throws Exception {

        when(servicio.listarBajoUmbral(1L)).thenReturn(List.of());

        mvc.perform(get(RUTA + "/bajo-umbral").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost" + RUTA + "/bajo-umbral"));
    }

    /*
     * Cada rol restringido se comprueba en las cuatro operaciones.
     * Usamos un body válido para aislar el rechazo por permisos.
     */
    @ParameterizedTest(name = "{0}: {1} {2} debe devolver 403")
    @CsvSource({
        "CLIENTE, GET, ''",
        "CLIENTE, GET, /2",
        "CLIENTE, GET, /bajo-umbral",
        "CLIENTE, POST, ''",
        "VETERINARIO, GET, ''",
        "VETERINARIO, GET, /2",
        "VETERINARIO, GET, /bajo-umbral",
        "VETERINARIO, POST, ''"
    })
    void otrosRolesNoPuedenAccederAlInventario(String autoridad, String metodo, String sufijo)
            throws Exception {

        mvc.perform(
                        peticion(metodo, sufijo)
                                .with(
                                        user("persona")
                                                .authorities(
                                                        new SimpleGrantedAuthority(autoridad))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(servicio);
    }

    @ParameterizedTest(name = "Sin autenticación: {0} {1}")
    @CsvSource({"GET, ''", "GET, /2", "GET, /bajo-umbral", "POST, ''"})
    void sinAutenticacionRecibe401(String metodo, String sufijo) throws Exception {

        mvc.perform(peticion(metodo, sufijo)).andExpect(status().isUnauthorized());

        verifyNoInteractions(servicio);
    }

    /*
     * Casos identificados por campo:
     * ausencia, null, negativos y límites excedidos.
     */
    @ParameterizedTest(name = "Body inválido: {0}")
    @ValueSource(
            strings = {
                "{}",
                "{\"stock\":20,\"umbralReposicion\":5}",
                "{\"productoId\":null,\"stock\":20,\"umbralReposicion\":5}",
                "{\"productoId\":0,\"stock\":20,\"umbralReposicion\":5}",
                "{\"productoId\":-1,\"stock\":20,\"umbralReposicion\":5}",
                "{\"productoId\":2,\"umbralReposicion\":5}",
                "{\"productoId\":2,\"stock\":null,\"umbralReposicion\":5}",
                "{\"productoId\":2,\"stock\":-1,\"umbralReposicion\":5}",
                "{\"productoId\":2,\"stock\":100001,\"umbralReposicion\":5}",
                "{\"productoId\":2,\"stock\":20}",
                "{\"productoId\":2,\"stock\":20,\"umbralReposicion\":null}",
                "{\"productoId\":2,\"stock\":20,\"umbralReposicion\":-1}",
                "{\"productoId\":2,\"stock\":20,\"umbralReposicion\":100001}"
            })
    @WithMockUser(authorities = "ADMIN")
    void bodyInvalidoSeRechazaAntesDelServicio(String body) throws Exception {

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(servicio);
    }

    @ParameterizedTest(name = "Ruta inválida: {0}")
    @ValueSource(
            strings = {
                "/api/sucursales/0/inventario",
                "/api/sucursales/-1/inventario",
                "/api/sucursales/texto/inventario",
                "/api/sucursales/1/inventario/0",
                "/api/sucursales/1/inventario/-1",
                "/api/sucursales/1/inventario/texto"
            })
    @WithMockUser(authorities = "ADMIN")
    void identificadoresInvalidosDevuelven400(String ruta) throws Exception {

        mvc.perform(get(ruta).accept(HAL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void registroDuplicadoDevuelve400() throws Exception {

        when(servicio.registrarInventario(1L, 2L, 20, 5))
                .thenThrow(
                        new IllegalArgumentException(
                                "El producto ya tiene inventario en esta sucursal"));

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message")
                                .value("El producto ya tiene inventario en esta sucursal"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void inventarioInexistenteDevuelve404Json() throws Exception {

        when(servicio.obtenerInventario(1L, 2L))
                .thenThrow(new RecursoNoEncontradoException("Inventario no encontrado"));

        mvc.perform(get(RUTA + "/2").accept(HAL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Inventario no encontrado"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void sucursalInexistenteNoSeConfundeConListaVacia() throws Exception {

        when(servicio.listarPorSucursal(1L))
                .thenThrow(new RecursoNoEncontradoException("Sucursal no encontrada"));

        mvc.perform(get(RUTA).accept(HAL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Sucursal no encontrada"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void formatoNoAdmitidoDevuelve406() throws Exception {

        mvc.perform(get(RUTA).accept("application/xml"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406));

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void navegaDesdeElListadoHastaElInventarioIndividual() throws Exception {

        when(servicio.listarPorSucursal(1L)).thenReturn(List.of(inventario(20, 5)));

        when(servicio.obtenerInventario(1L, 2L)).thenReturn(inventario(20, 5));

        String respuesta =
                mvc.perform(get(RUTA).accept(HAL))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        // La segunda petición utiliza el enlace recibido en el JSON.
        String enlace =
                objectMapper
                        .readTree(respuesta)
                        .at("/_embedded/inventarios/0/_links/self/href")
                        .asText();

        assertFalse(enlace.isBlank());

        mvc.perform(get(URI.create(enlace)).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.producto.id").value(2))
                .andExpect(jsonPath("$.sucursal.id").value(1));

        verify(servicio).obtenerInventario(1L, 2L);
    }

    /** Prepara solicitudes iguales para las pruebas de seguridad. */
    private MockHttpServletRequestBuilder peticion(String metodo, String sufijo) {
        MockHttpServletRequestBuilder solicitud =
                request(HttpMethod.valueOf(metodo), RUTA + sufijo).accept(HAL);

        if ("POST".equals(metodo)) {
            solicitud.contentType("application/json").content(BODY_VALIDO);
        }

        return solicitud;
    }

    /** Registro simulado con asociaciones que permiten crear enlaces. */
    private InventarioSucursal inventario(int stock, int umbral) {
        Sucursal sucursal =
                Sucursal.builder()
                        .id(1L)
                        .nombre("PetSalud Santiago")
                        .direccion("Avenida Central 123")
                        .ciudad("Santiago")
                        .build();

        Producto producto = Producto.builder().id(2L).nombre("Alimento").build();

        return InventarioSucursal.builder()
                .id(10L)
                .sucursal(sucursal)
                .producto(producto)
                .stock(stock)
                .umbralReposicion(umbral)
                .version(0L)
                .build();
    }
}
