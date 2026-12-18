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
import com.petsalud.backendpetsalud.entity.Sucursal;
import com.petsalud.backendpetsalud.jwt.JwtAuthFilter;
import com.petsalud.backendpetsalud.jwt.JwtRevocations;
import com.petsalud.backendpetsalud.jwt.JwtUtil;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.SucursalService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;
import java.util.List;
import java.util.Optional;

/**
 * Pruebas HTTP de sucursales con MockMvc.
 *
 * <p>Se conservan la cadena de seguridad, la autorización por método, las validaciones del DTO y la
 * representación HAL.
 *
 * <p>El servicio se simula para aislar la capa web.
 */
@WebMvcTest(SucursalController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class SucursalControllerTest {

    private static final String RUTA = "/api/sucursales";
    private static final String HAL = "application/hal+json";

    private static final String BODY_VALIDO =
            """
            {
              "nombre": "PetSalud Santiago",
              "direccion": "Avenida Central 123",
              "ciudad": "Santiago"
            }
            """;

    @Autowired private MockMvc mvc;

    @Autowired private ObjectMapper objectMapper;

    @MockBean private SucursalService sucursalService;

    /*
     * Dependencias de la seguridad.
     * Las identidades de prueba se proporcionan con WithMockUser
     * o con el procesador user de Spring Security.
     */
    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorCreaSucursalConLocationYEnlaces() throws Exception {

        when(sucursalService.crearSucursal(any(Sucursal.class))).thenReturn(sucursalGuardada());

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/sucursales/1"))
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.nombre").value("PetSalud Santiago"))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/sucursales/1"))
                .andExpect(
                        jsonPath("$._links.sucursales.href")
                                .value("http://localhost/api/sucursales"));

        /*
         * Comprobamos que el controlador convirtió el DTO
         * y entregó al servicio únicamente los datos editables.
         */
        ArgumentCaptor<Sucursal> captor = ArgumentCaptor.forClass(Sucursal.class);

        verify(sucursalService).crearSucursal(captor.capture());

        Sucursal enviada = captor.getValue();

        assertNull(enviada.getId());
        assertEquals("PetSalud Santiago", enviada.getNombre());
        assertEquals("Avenida Central 123", enviada.getDireccion());
        assertEquals("Santiago", enviada.getCiudad());
    }

    @ParameterizedTest(name = "{0} no puede crear sucursales")
    @ValueSource(strings = {"CLIENTE", "VETERINARIO"})
    void otrosRolesNoPuedenCrearSucursales(String autoridad) throws Exception {

        /*
         * El body es válido: el rechazo debe deberse al permiso,
         * no a un error en los datos.
         */
        mvc.perform(
                        post(RUTA)
                                .with(
                                        user("persona")
                                                .authorities(new SimpleGrantedAuthority(autoridad)))
                                .contentType("application/json")
                                .accept(HAL)
                                .content(BODY_VALIDO))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(sucursalService);
    }

    @Test
    void sinAutenticacionNoPuedeListarSucursales() throws Exception {

        mvc.perform(get(RUTA).accept(HAL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        verifyNoInteractions(sucursalService);
    }

    @Test
    void sinAutenticacionNoPuedeCrearSucursales() throws Exception {

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(sucursalService);
    }

    @ParameterizedTest(name = "{0} puede listar sucursales")
    @ValueSource(strings = {"CLIENTE", "VETERINARIO", "ADMIN"})
    void rolesPermitidosConsultanElListado(String autoridad) throws Exception {

        when(sucursalService.listarSucursales()).thenReturn(List.of(sucursalGuardada()));

        mvc.perform(
                        get(RUTA)
                                .with(
                                        user("persona")
                                                .authorities(new SimpleGrantedAuthority(autoridad)))
                                .accept(HAL))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(jsonPath("$._embedded.sucursales.length()").value(1))
                .andExpect(jsonPath("$._embedded.sucursales[0].id").value(1))
                .andExpect(
                        jsonPath("$._embedded.sucursales[0]._links.self.href")
                                .value("http://localhost/api/sucursales/1"))
                .andExpect(jsonPath("$._links.self.href").value("http://localhost/api/sucursales"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void listadoVacioConservaSuEnlaceSelf() throws Exception {

        when(sucursalService.listarSucursales()).thenReturn(List.of());

        mvc.perform(get(RUTA).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(jsonPath("$._links.self.href").value("http://localhost/api/sucursales"));
    }

    @ParameterizedTest(name = "{0} puede consultar una sucursal")
    @ValueSource(strings = {"CLIENTE", "VETERINARIO", "ADMIN"})
    void rolesPermitidosConsultanUnaSucursal(String autoridad) throws Exception {

        when(sucursalService.obtenerSucursalPorId(1L)).thenReturn(Optional.of(sucursalGuardada()));

        mvc.perform(
                        get(RUTA + "/1")
                                .with(
                                        user("persona")
                                                .authorities(new SimpleGrantedAuthority(autoridad)))
                                .accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.ciudad").value("Santiago"))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/sucursales/1"))
                .andExpect(
                        jsonPath("$._links.sucursales.href")
                                .value("http://localhost/api/sucursales"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void sucursalInexistenteDevuelve404SinCuerpo() throws Exception {

        when(sucursalService.obtenerSucursalPorId(99L)).thenReturn(Optional.empty());

        mvc.perform(get(RUTA + "/99").accept(HAL))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @ParameterizedTest(name = "Identificador inválido: {0}")
    @ValueSource(strings = {"0", "-1", "texto"})
    @WithMockUser(authorities = "CLIENTE")
    void identificadorInvalidoDevuelve400(String id) throws Exception {

        mvc.perform(get(RUTA + "/" + id).accept(HAL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(sucursalService);
    }

    @ParameterizedTest(name = "Campo ausente: {0}")
    @ValueSource(strings = {"nombre", "direccion", "ciudad"})
    @WithMockUser(authorities = "ADMIN")
    void rechazaUnCampoObligatorioAusente(String campo) throws Exception {

        ObjectNode entrada = (ObjectNode) objectMapper.readTree(BODY_VALIDO);

        entrada.remove(campo);

        comprobarBodyInvalido(entrada, campo);
    }

    @ParameterizedTest(name = "Campo en blanco: {0}")
    @ValueSource(strings = {"nombre", "direccion", "ciudad"})
    @WithMockUser(authorities = "ADMIN")
    void rechazaUnCampoObligatorioEnBlanco(String campo) throws Exception {

        ObjectNode entrada = (ObjectNode) objectMapper.readTree(BODY_VALIDO);

        entrada.put(campo, "   ");

        comprobarBodyInvalido(entrada, campo);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void jsonMalFormadoDevuelve400() throws Exception {

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(sucursalService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void rechazoDelServicioSeTraduceA400() throws Exception {

        when(sucursalService.crearSucursal(any(Sucursal.class)))
                .thenThrow(new IllegalArgumentException("Datos de sucursal inválidos"));

        mvc.perform(post(RUTA).contentType("application/json").accept(HAL).content(BODY_VALIDO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Datos de sucursal inválidos"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void formatoNoAdmitidoDevuelve406() throws Exception {

        mvc.perform(get(RUTA).accept("application/xml"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406));

        // La negociación de formato rechaza antes de llamar al servicio.
        verifyNoInteractions(sucursalService);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void sigueElEnlaceDelListadoHastaLaSucursal() throws Exception {

        when(sucursalService.listarSucursales()).thenReturn(List.of(sucursalGuardada()));

        when(sucursalService.obtenerSucursalPorId(1L)).thenReturn(Optional.of(sucursalGuardada()));

        String respuesta =
                mvc.perform(get(RUTA).accept(HAL))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        /*
         * Extraemos el enlace real de la respuesta.
         * No construimos manualmente la ruta de la segunda petición.
         */
        String enlace =
                objectMapper
                        .readTree(respuesta)
                        .at("/_embedded/sucursales/0/_links/self/href")
                        .asText();

        assertFalse(enlace.isBlank());

        mvc.perform(get(URI.create(enlace)).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        verify(sucursalService).obtenerSucursalPorId(1L);
    }

    private Sucursal sucursalGuardada() {
        return Sucursal.builder()
                .id(1L)
                .nombre("PetSalud Santiago")
                .direccion("Avenida Central 123")
                .ciudad("Santiago")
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

        verifyNoInteractions(sucursalService);
    }
}
