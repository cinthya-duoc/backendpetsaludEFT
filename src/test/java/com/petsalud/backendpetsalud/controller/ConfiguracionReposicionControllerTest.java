package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.ConfiguracionReposicionService;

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
 * Pruebas HTTP de configuración de reposición.
 *
 * <p>Se mantienen la seguridad, las validaciones y HAL. El servicio se simula para aislar la capa
 * web.
 */
@WebMvcTest(ConfiguracionReposicionController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class ConfiguracionReposicionControllerTest {

    private static final String RUTA = "/api/configuraciones-reposicion";

    private static final String HAL = "application/hal+json";

    private static final String BODY_VALIDO =
            """
            {
              "inventarioId": 10,
              "proveedorId": 3,
              "cantidadReposicion": 20
            }
            """;

    @Autowired private MockMvc mvc;

    @Autowired private ObjectMapper objectMapper;

    @MockBean private ConfiguracionReposicionService servicio;

    // Dependencias requeridas por la seguridad del proyecto.
    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRegistraConfiguracionConLocationYEnlaces() throws Exception {

        when(servicio.registrarConfiguracion(10L, 3L, 20)).thenReturn(configuracionDePrueba());

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(
                        header().string("Location", "http://localhost" + RUTA + "/inventario/10"))
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.inventario.id").value(10))
                .andExpect(jsonPath("$.proveedor.id").value(3))
                .andExpect(jsonPath("$.cantidadReposicion").value(20))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost" + RUTA + "/inventario/10"))
                .andExpect(
                        jsonPath("$._links.inventario.href")
                                .value("http://localhost" + "/api/sucursales/1/inventario/2"))
                .andExpect(
                        jsonPath("$._links.proveedor.href")
                                .value("http://localhost/api/proveedores/3"))
                .andExpect(
                        jsonPath("$._links.configuraciones-sucursal.href")
                                .value("http://localhost" + RUTA + "/sucursal/1"));

        // Comprueba la transferencia de los datos del DTO al servicio.
        verify(servicio).registrarConfiguracion(10L, 3L, 20);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void consultaLaConfiguracionPorElIdDelInventario() throws Exception {

        when(servicio.obtenerPorInventario(10L)).thenReturn(configuracionDePrueba());

        mvc.perform(get(RUTA + "/inventario/10").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.inventario.id").value(10))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost" + RUTA + "/inventario/10"));

        /*
         * El identificador de la ruta es el del inventario (10),
         * no el ID interno de la configuración (100).
         */
        verify(servicio).obtenerPorInventario(10L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void listaConfiguracionesDeLaSucursalConEnlaces() throws Exception {

        when(servicio.listarPorSucursal(1L)).thenReturn(List.of(configuracionDePrueba()));

        mvc.perform(get(RUTA + "/sucursal/1").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(jsonPath("$._embedded.configuraciones.length()").value(1))
                .andExpect(jsonPath("$._embedded.configuraciones[0].inventario.id").value(10))
                .andExpect(
                        jsonPath("$._embedded.configuraciones[0]._links.self.href")
                                .value("http://localhost" + RUTA + "/inventario/10"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost" + RUTA + "/sucursal/1"));

        verify(servicio).listarPorSucursal(1L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void listadoVacioConservaSelf() throws Exception {

        when(servicio.listarPorSucursal(1L)).thenReturn(List.of());

        mvc.perform(get(RUTA + "/sucursal/1").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost" + RUTA + "/sucursal/1"));
    }

    // Los dos roles restringidos se comprueban en las tres operaciones.
    @ParameterizedTest(name = "{0}: {1} {2} debe devolver 403")
    @CsvSource({
        "CLIENTE, POST, ''",
        "CLIENTE, GET, /inventario/10",
        "CLIENTE, GET, /sucursal/1",
        "VETERINARIO, POST, ''",
        "VETERINARIO, GET, /inventario/10",
        "VETERINARIO, GET, /sucursal/1"
    })
    void otrosRolesNoPuedenGestionarConfiguraciones(String autoridad, String metodo, String sufijo)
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
    @CsvSource({"POST, ''", "GET, /inventario/10", "GET, /sucursal/1"})
    void sinAutenticacionRecibe401(String metodo, String sufijo) throws Exception {

        mvc.perform(peticion(metodo, sufijo)).andExpect(status().isUnauthorized());

        verifyNoInteractions(servicio);
    }

    /*
     * Cada entrada comprueba una ausencia o restricción del DTO.
     * Ninguna debe llegar al servicio.
     */
    @ParameterizedTest(name = "Body inválido: {0}")
    @ValueSource(
            strings = {
                "{}",
                "{\"proveedorId\":3,\"cantidadReposicion\":20}",
                "{\"inventarioId\":null,\"proveedorId\":3,\"cantidadReposicion\":20}",
                "{\"inventarioId\":0,\"proveedorId\":3,\"cantidadReposicion\":20}",
                "{\"inventarioId\":-1,\"proveedorId\":3,\"cantidadReposicion\":20}",
                "{\"inventarioId\":10,\"cantidadReposicion\":20}",
                "{\"inventarioId\":10,\"proveedorId\":null,\"cantidadReposicion\":20}",
                "{\"inventarioId\":10,\"proveedorId\":0,\"cantidadReposicion\":20}",
                "{\"inventarioId\":10,\"proveedorId\":-1,\"cantidadReposicion\":20}",
                "{\"inventarioId\":10,\"proveedorId\":3}",
                "{\"inventarioId\":10,\"proveedorId\":3,\"cantidadReposicion\":null}",
                "{\"inventarioId\":10,\"proveedorId\":3,\"cantidadReposicion\":0}",
                "{\"inventarioId\":10,\"proveedorId\":3,\"cantidadReposicion\":-1}",
                "{\"inventarioId\":10,\"proveedorId\":3,\"cantidadReposicion\":100001}"
            })
    @WithMockUser(authorities = "ADMIN")
    void rechazaDatosInvalidosAntesDelServicio(String body) throws Exception {

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(servicio);
    }

    @ParameterizedTest(name = "Ruta inválida: {0}")
    @ValueSource(
            strings = {
                "/inventario/0",
                "/inventario/-1",
                "/inventario/texto",
                "/sucursal/0",
                "/sucursal/-1",
                "/sucursal/texto"
            })
    @WithMockUser(authorities = "ADMIN")
    void identificadoresInvalidosDevuelven400(String sufijo) throws Exception {

        mvc.perform(get(RUTA + sufijo).accept(HAL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void configuracionDuplicadaDevuelve400() throws Exception {

        when(servicio.registrarConfiguracion(10L, 3L, 20))
                .thenThrow(
                        new IllegalArgumentException(
                                "El inventario ya tiene una configuración de reposición"));

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message")
                                .value("El inventario ya tiene una configuración de reposición"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void recursoInexistenteDuranteElRegistroDevuelve404() throws Exception {

        when(servicio.registrarConfiguracion(10L, 3L, 20))
                .thenThrow(new RecursoNoEncontradoException("Inventario no encontrado"));

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Inventario no encontrado"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void configuracionInexistenteDevuelve404Json() throws Exception {

        when(servicio.obtenerPorInventario(10L))
                .thenThrow(
                        new RecursoNoEncontradoException(
                                "Configuración de reposición no encontrada"));

        mvc.perform(get(RUTA + "/inventario/10").accept(HAL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(
                        jsonPath("$.message").value("Configuración de reposición no encontrada"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void sucursalInexistenteNoSeConfundeConListaVacia() throws Exception {

        when(servicio.listarPorSucursal(1L))
                .thenThrow(new RecursoNoEncontradoException("Sucursal no encontrada"));

        mvc.perform(get(RUTA + "/sucursal/1").accept(HAL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Sucursal no encontrada"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void jsonMalFormadoDevuelve400() throws Exception {

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content("{"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void formatoNoAdmitidoDevuelve406() throws Exception {

        mvc.perform(get(RUTA + "/sucursal/1").accept("application/xml"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406));

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void navegaDesdeElListadoHastaLaConfiguracion() throws Exception {

        when(servicio.listarPorSucursal(1L)).thenReturn(List.of(configuracionDePrueba()));

        when(servicio.obtenerPorInventario(10L)).thenReturn(configuracionDePrueba());

        String respuesta =
                mvc.perform(get(RUTA + "/sucursal/1").accept(HAL))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        // Extraemos el destino real anunciado por el listado.
        String enlace =
                objectMapper
                        .readTree(respuesta)
                        .at("/_embedded/configuraciones/0/_links/self/href")
                        .asText();

        assertFalse(enlace.isBlank());

        mvc.perform(get(URI.create(enlace)).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inventario.id").value(10));

        verify(servicio).obtenerPorInventario(10L);
    }

    // Prepara solicitudes comunes para las pruebas de seguridad.
    private MockHttpServletRequestBuilder peticion(String metodo, String sufijo) {
        MockHttpServletRequestBuilder solicitud =
                request(HttpMethod.valueOf(metodo), RUTA + sufijo).accept(HAL);

        if ("POST".equals(metodo)) {
            solicitud.contentType("application/json").content(BODY_VALIDO);
        }

        return solicitud;
    }

    /*
     * Incluimos las asociaciones necesarias para construir
     * los enlaces al inventario, proveedor y sucursal.
     */
    private ConfiguracionReposicion configuracionDePrueba() {
        Sucursal sucursal = Sucursal.builder().id(1L).nombre("PetSalud Santiago").build();

        Producto producto = Producto.builder().id(2L).nombre("Alimento").build();

        InventarioSucursal inventario =
                InventarioSucursal.builder()
                        .id(10L)
                        .sucursal(sucursal)
                        .producto(producto)
                        .stock(4)
                        .umbralReposicion(5)
                        .build();

        Proveedor proveedor = Proveedor.builder().id(3L).nombre("Distribuidora Central").build();

        return ConfiguracionReposicion.builder()
                .id(100L)
                .inventario(inventario)
                .proveedor(proveedor)
                .cantidadReposicion(20)
                .build();
    }
}
