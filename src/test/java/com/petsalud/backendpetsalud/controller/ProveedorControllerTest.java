package com.petsalud.backendpetsalud.controller;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.petsalud.backendpetsalud.entity.Proveedor;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.ProveedorService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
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
import java.util.Optional;

/**
 * Pruebas HTTP de proveedores.
 *
 * <p>Conservan la seguridad, las validaciones y la representación HAL. El servicio se simula: estas
 * pruebas no consultan MySQL.
 */
@WebMvcTest(ProveedorController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class ProveedorControllerTest {

    private static final String RUTA = "/api/proveedores";
    private static final String HAL = "application/hal+json";

    private static final String BODY_VALIDO =
            """
            {
              "nombre": "Distribuidora Central",
              "email": "ventas@ejemplo.cl",
              "telefono": "+56912345678"
            }
            """;

    @Autowired private MockMvc mvc;

    @Autowired private ObjectMapper objectMapper;

    @MockBean private ProveedorService proveedorService;

    // Dependencias necesarias para cargar la seguridad del proyecto.
    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRegistraProveedorConLocationYEnlaces() throws Exception {

        when(proveedorService.registrarProveedor(any(Proveedor.class)))
                .thenReturn(proveedorGuardado());

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(header().string("Location", "http://localhost/api/proveedores/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.nombre").value("Distribuidora Central"))
                .andExpect(jsonPath("$.email").value("ventas@ejemplo.cl"))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/proveedores/1"))
                .andExpect(
                        jsonPath("$._links.proveedores.href")
                                .value("http://localhost/api/proveedores"));

        // Comprueba la conversión del DTO a una entidad nueva.
        ArgumentCaptor<Proveedor> captor = ArgumentCaptor.forClass(Proveedor.class);

        verify(proveedorService).registrarProveedor(captor.capture());

        Proveedor enviado = captor.getValue();

        assertNull(enviado.getId());
        assertEquals("Distribuidora Central", enviado.getNombre());
        assertEquals("ventas@ejemplo.cl", enviado.getEmail());
        assertEquals("+56912345678", enviado.getTelefono());
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorListaProveedoresConEnlaces() throws Exception {

        when(proveedorService.listarProveedores()).thenReturn(List.of(proveedorGuardado()));

        mvc.perform(get(RUTA).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(jsonPath("$._embedded.proveedores.length()").value(1))
                .andExpect(jsonPath("$._embedded.proveedores[0].id").value(1))
                .andExpect(
                        jsonPath("$._embedded.proveedores[0]._links.self.href")
                                .value("http://localhost/api/proveedores/1"))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/proveedores"));

        verify(proveedorService).listarProveedores();
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void listadoVacioConservaSuEnlaceSelf() throws Exception {

        when(proveedorService.listarProveedores()).thenReturn(List.of());

        mvc.perform(get(RUTA).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/proveedores"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorConsultaUnProveedor() throws Exception {

        when(proveedorService.obtenerProveedorPorId(1L))
                .thenReturn(Optional.of(proveedorGuardado()));

        mvc.perform(get(RUTA + "/1").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.telefono").value("+56912345678"))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/proveedores/1"))
                .andExpect(
                        jsonPath("$._links.proveedores.href")
                                .value("http://localhost/api/proveedores"));

        verify(proveedorService).obtenerProveedorPorId(1L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void proveedorInexistenteDevuelve404SinCuerpo() throws Exception {

        when(proveedorService.obtenerProveedorPorId(99L)).thenReturn(Optional.empty());

        mvc.perform(get(RUTA + "/99").accept(HAL))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    /*
     * Cada rol restringido se prueba en las tres operaciones.
     * El POST utiliza datos válidos para aislar el rechazo por rol.
     */
    @ParameterizedTest(name = "{0}: {1} {2} debe devolver 403")
    @CsvSource({
        "CLIENTE, GET, ''",
        "CLIENTE, GET, /1",
        "CLIENTE, POST, ''",
        "VETERINARIO, GET, ''",
        "VETERINARIO, GET, /1",
        "VETERINARIO, POST, ''"
    })
    void otrosRolesNoPuedenGestionarProveedores(String autoridad, String metodo, String sufijo)
            throws Exception {

        mvc.perform(
                        peticion(metodo, sufijo)
                                .with(
                                        user("persona")
                                                .authorities(
                                                        new SimpleGrantedAuthority(autoridad))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(proveedorService);
    }

    @ParameterizedTest(name = "Sin autenticación: {0} {1}")
    @CsvSource({"GET, ''", "GET, /1", "POST, ''"})
    void sinAutenticacionRecibe401(String metodo, String sufijo) throws Exception {

        mvc.perform(peticion(metodo, sufijo)).andExpect(status().isUnauthorized());

        verifyNoInteractions(proveedorService);
    }

    @ParameterizedTest(name = "Campo obligatorio ausente: {0}")
    @ValueSource(strings = {"nombre", "email", "telefono"})
    @WithMockUser(authorities = "ADMIN")
    void rechazaCamposObligatoriosAusentes(String campo) throws Exception {

        ObjectNode entrada = (ObjectNode) objectMapper.readTree(BODY_VALIDO);

        entrada.remove(campo);

        comprobarBodyInvalido(entrada, campo);
    }

    @ParameterizedTest(name = "Campo obligatorio nulo: {0}")
    @ValueSource(strings = {"nombre", "email", "telefono"})
    @WithMockUser(authorities = "ADMIN")
    void rechazaCamposObligatoriosNulos(String campo) throws Exception {

        ObjectNode entrada = (ObjectNode) objectMapper.readTree(BODY_VALIDO);

        entrada.putNull(campo);

        comprobarBodyInvalido(entrada, campo);
    }

    @ParameterizedTest(name = "Campo obligatorio en blanco: {0}")
    @ValueSource(strings = {"nombre", "email", "telefono"})
    @WithMockUser(authorities = "ADMIN")
    void rechazaCamposObligatoriosEnBlanco(String campo) throws Exception {

        ObjectNode entrada = (ObjectNode) objectMapper.readTree(BODY_VALIDO);

        entrada.put(campo, "   ");

        comprobarBodyInvalido(entrada, campo);
    }

    @ParameterizedTest(name = "Formato inválido en {0}: {1}")
    @CsvSource({
        "email, correo",
        "email, ventas@",
        "telefono, 12345678",
        "telefono, ABC123456",
        "telefono, 1234567890123456"
    })
    @WithMockUser(authorities = "ADMIN")
    void rechazaFormatosInvalidos(String campo, String valor) throws Exception {

        ObjectNode entrada = (ObjectNode) objectMapper.readTree(BODY_VALIDO);

        entrada.put(campo, valor);

        comprobarBodyInvalido(entrada, campo);
    }

    @ParameterizedTest(name = "Identificador inválido: {0}")
    @ValueSource(strings = {"0", "-1", "texto"})
    @WithMockUser(authorities = "ADMIN")
    void identificadorInvalidoDevuelve400(String id) throws Exception {

        mvc.perform(get(RUTA + "/" + id).accept(HAL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(proveedorService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void emailDuplicadoSeTraduceA400() throws Exception {

        when(proveedorService.registrarProveedor(any(Proveedor.class)))
                .thenThrow(new IllegalArgumentException("Ya existe un proveedor con ese email"));

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ya existe un proveedor con ese email"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void jsonMalFormadoDevuelve400() throws Exception {

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(proveedorService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void formatoNoAdmitidoDevuelve406() throws Exception {

        mvc.perform(get(RUTA).accept("application/xml"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406));

        verifyNoInteractions(proveedorService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void sigueElEnlaceDelListadoHastaElProveedor() throws Exception {

        when(proveedorService.listarProveedores()).thenReturn(List.of(proveedorGuardado()));

        when(proveedorService.obtenerProveedorPorId(1L))
                .thenReturn(Optional.of(proveedorGuardado()));

        String respuesta =
                mvc.perform(get(RUTA).accept(HAL))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        // La segunda petición usa el enlace recibido en la respuesta.
        String enlace =
                objectMapper
                        .readTree(respuesta)
                        .at("/_embedded/proveedores/0/_links/self/href")
                        .asText();

        assertFalse(enlace.isBlank());

        mvc.perform(get(URI.create(enlace)).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        verify(proveedorService).obtenerProveedorPorId(1L);
    }

    // Construye solicitudes comunes para las pruebas de seguridad.
    private MockHttpServletRequestBuilder peticion(String metodo, String sufijo) {
        MockHttpServletRequestBuilder solicitud =
                request(HttpMethod.valueOf(metodo), RUTA + sufijo).accept(HAL);

        if ("POST".equals(metodo)) {
            solicitud.contentType("application/json").content(BODY_VALIDO);
        }

        return solicitud;
    }

    private Proveedor proveedorGuardado() {
        return Proveedor.builder()
                .id(1L)
                .nombre("Distribuidora Central")
                .email("ventas@ejemplo.cl")
                .telefono("+56912345678")
                .build();
    }

    private void comprobarBodyInvalido(ObjectNode entrada, String campo) throws Exception {

        mvc.perform(
                        post(RUTA)
                                .contentType("application/json")
                                .accept(HAL)
                                .content(objectMapper.writeValueAsString(entrada)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message", containsString(campo + ":")));

        // El DTO debe rechazar la entrada antes de llamar al servicio.
        verifyNoInteractions(proveedorService);
    }
}
