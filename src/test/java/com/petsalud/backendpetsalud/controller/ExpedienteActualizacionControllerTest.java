package com.petsalud.backendpetsalud.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petsalud.backendpetsalud.dto.ExpedienteActualizacionRequest;
import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.entity.Rol;
import com.petsalud.backendpetsalud.entity.Usuario;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.hateoas.ExpedienteMedicoModelAssembler;
import com.petsalud.backendpetsalud.jwt.JwtAuthFilter;
import com.petsalud.backendpetsalud.jwt.JwtRevocations;
import com.petsalud.backendpetsalud.jwt.JwtUtil;
import com.petsalud.backendpetsalud.security.JwtAccessDeniedHandler;
import com.petsalud.backendpetsalud.security.JwtAuthenticationEntryPoint;
import com.petsalud.backendpetsalud.security.Propiedad;
import com.petsalud.backendpetsalud.security.SecurityConfig;
import com.petsalud.backendpetsalud.security.UsuarioDetailsService;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.ExpedienteMedicoService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.stream.Stream;

/**
 * Pruebas HTTP de la actualización de expedientes.
 *
 * <p>Se conservan el controlador, el ensamblador HAL y la seguridad. El servicio se simula para
 * observar exclusivamente la capa web.
 *
 * <p>Los usuarios de prueba representan autoridades ya autenticadas; no requieren contraseñas ni
 * JWT reales.
 */
@WebMvcTest(ExpedienteMedicoController.class)
@Import({
    ExpedienteMedicoModelAssembler.class, com.petsalud.backendpetsalud.security.IdentidadActual.class,
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class ExpedienteActualizacionControllerTest {

    private static final String RUTA = "/api/expedientes/2";
    private static final String HAL = "application/hal+json";

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @MockBean private ExpedienteMedicoService expedienteMedicoService;

    // Dependencias externas del filtro JWT y de la configuración de seguridad.
    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @ParameterizedTest(name = "{0} puede actualizar el expediente")
    @ValueSource(strings = {"VETERINARIO", "ADMIN"})
    void personalAutorizadoRecibe200ConContenidoYEnlaces(String autoridad) throws Exception {

        ExpedienteActualizacionRequest solicitud = solicitudValida();

        when(expedienteMedicoService.actualizarRegistro(
                        eq(2L), any(ExpedienteActualizacionRequest.class)))
                .thenReturn(expedienteActualizado());

        mockMvc.perform(
                        put(RUTA)
                                .with(
                                        user("personal@example.test")
                                                .authorities(new SimpleGrantedAuthority(autoridad)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(HAL)
                                .content(json(solicitud)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.descripcion").value(solicitud.descripcion()))
                .andExpect(jsonPath("$.diagnostico").value(solicitud.diagnostico()))
                .andExpect(jsonPath("$.tratamiento").value(solicitud.tratamiento()))
                .andExpect(jsonPath("$.mascota.id").value(9))
                .andExpect(jsonPath("$.veterinario.id").value(4))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/expedientes/2"))
                .andExpect(
                        jsonPath("$._links.mascota.href").value("http://localhost/api/mascotas/9"))
                .andExpect(
                        jsonPath("$._links.historial-mascota.href")
                                .value("http://localhost/api/expedientes/mascota/9"));

        // El controlador debe enviar al servicio el ID y los tres campos.
        verify(expedienteMedicoService).actualizarRegistro(2L, solicitud);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void rechazaUnTipoDeContenidoDistintoDeJson() throws Exception {
        // El endpoint recibe JSON; texto plano debe producir 415.
        mockMvc.perform(
                        put(RUTA)
                                .contentType(MediaType.TEXT_PLAIN)
                                .accept(HAL)
                                .content("Contenido de prueba"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.path").value(RUTA));

        // El rechazo debe ocurrir antes de modificar datos.
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void rechazaUnFormatoDeRespuestaNoAdmitido() throws Exception {
        // El endpoint produce HAL, no XML.
        mockMvc.perform(
                        put(RUTA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(MediaType.APPLICATION_XML)
                                .content(json(solicitudValida())))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406));

        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    void solicitudSinAutenticacionRecibe401() throws Exception {
        mockMvc.perform(
                        put(RUTA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(HAL)
                                .content(json(solicitudValida())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // La seguridad debe impedir llegar al servicio.
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeActualizarAunqueElRegistroSeaDeSuMascota() throws Exception {

        /*
         * PUT requiere un rol clínico o administrativo.
         * Ser propietario de la mascota no concede permiso de edición.
         */
        mockMvc.perform(
                        put(RUTA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(HAL)
                                .content(json(solicitudValida())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(expedienteMedicoService);
    }

    @ParameterizedTest(name = "{0}: devuelve 400 para {1}")
    @MethodSource("camposInvalidos")
    @WithMockUser(authorities = "VETERINARIO")
    void rechazaCamposInvalidosAntesDeInvocarAlServicio(
            String campo, String escenario, String valor) throws Exception {

        mockMvc.perform(
                        put(RUTA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(HAL)
                                .content(json(solicitudConCampo(campo, valor))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(
                        jsonPath("$.message")
                                .value(org.hamcrest.Matchers.containsString(campo + ":")));

        // @Valid debe rechazar el cuerpo en la capa web.
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void rechazaUnCuerpoVacio() throws Exception {
        mockMvc.perform(put(RUTA).contentType(MediaType.APPLICATION_JSON).accept(HAL).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void rechazaUnaSolicitudSinBody() throws Exception {
        mockMvc.perform(put(RUTA).contentType(MediaType.APPLICATION_JSON).accept(HAL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void rechazaJsonMalFormado() throws Exception {
        mockMvc.perform(
                        put(RUTA)
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(HAL)
                                .content("{\"descripcion\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void rechazaUnIdentificadorQueNoEsNumerico() throws Exception {
        mockMvc.perform(
                        put("/api/expedientes/texto")
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(HAL)
                                .content(json(solicitudValida())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void devuelve404CuandoElServicioNoEncuentraElExpediente() throws Exception {

        when(expedienteMedicoService.actualizarRegistro(
                        eq(99L), any(ExpedienteActualizacionRequest.class)))
                .thenThrow(new RecursoNoEncontradoException("Expediente no encontrado"));

        mockMvc.perform(
                        put("/api/expedientes/99")
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(HAL)
                                .content(json(solicitudValida())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Expediente no encontrado"))
                .andExpect(jsonPath("$.path").value("/api/expedientes/99"));

        verify(expedienteMedicoService).actualizarRegistro(99L, solicitudValida());
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void convierteLaValidacionDelServicioEn400() throws Exception {
        /*
         * El body supera @Valid, pero el servicio detecta un ID inválido.
         * Comprobamos la traducción de IllegalArgumentException a HTTP 400.
         */
        when(expedienteMedicoService.actualizarRegistro(
                        eq(0L), any(ExpedienteActualizacionRequest.class)))
                .thenThrow(
                        new IllegalArgumentException(
                                "El identificador del expediente debe ser positivo"));

        mockMvc.perform(
                        put("/api/expedientes/0")
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(HAL)
                                .content(json(solicitudValida())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(
                        jsonPath("$.message")
                                .value("El identificador del expediente debe ser positivo"));

        verify(expedienteMedicoService).actualizarRegistro(0L, solicitudValida());
    }

    static Stream<Arguments> camposInvalidos() {
        return Stream.of("descripcion", "diagnostico", "tratamiento")
                .flatMap(
                        campo ->
                                Stream.of(
                                        Arguments.of(campo, "valor nulo", (String) null),
                                        Arguments.of(campo, "texto vacío", ""),
                                        Arguments.of(campo, "solo espacios", "   "),
                                        Arguments.of(
                                                campo,
                                                "longitud superior al máximo",
                                                "a".repeat(1001)),
                                        Arguments.of(
                                                campo, "caracteres no permitidos", "<script>")));
    }

    private String json(Object objeto) throws Exception {
        return objectMapper.writeValueAsString(objeto);
    }

    private ExpedienteActualizacionRequest solicitudValida() {
        return new ExpedienteActualizacionRequest(
                "Control de seguimiento", "Paciente estable", "Mantener controles preventivos");
    }

    private ExpedienteActualizacionRequest solicitudConCampo(String campo, String valor) {
        ExpedienteActualizacionRequest base = solicitudValida();

        return switch (campo) {
            case "descripcion" ->
                    new ExpedienteActualizacionRequest(
                            valor, base.diagnostico(), base.tratamiento());
            case "diagnostico" ->
                    new ExpedienteActualizacionRequest(
                            base.descripcion(), valor, base.tratamiento());
            case "tratamiento" ->
                    new ExpedienteActualizacionRequest(
                            base.descripcion(), base.diagnostico(), valor);
            default -> throw new IllegalArgumentException("Campo de prueba desconocido: " + campo);
        };
    }

    private ExpedienteMedico expedienteActualizado() {
        ExpedienteActualizacionRequest solicitud = solicitudValida();

        return ExpedienteMedico.builder()
                .id(2L)
                .fecha(LocalDateTime.of(2026, 12, 10, 10, 0))
                .descripcion(solicitud.descripcion())
                .diagnostico(solicitud.diagnostico())
                .tratamiento(solicitud.tratamiento())
                .mascota(Mascota.builder().id(9L).nombre("Luna").build())
                .veterinario(Usuario.builder().id(4L).rol(Rol.VETERINARIO).build())
                .build();
    }
}
