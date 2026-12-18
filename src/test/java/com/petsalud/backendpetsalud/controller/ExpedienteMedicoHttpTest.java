package com.petsalud.backendpetsalud.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.dto.DetalleVentaRequest;
import com.petsalud.backendpetsalud.dto.VentaRequest;
import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.hateoas.ExpedienteMedicoModelAssembler;
import com.petsalud.backendpetsalud.hateoas.VentaModelAssembler;
import com.petsalud.backendpetsalud.jwt.JwtAuthFilter;
import com.petsalud.backendpetsalud.jwt.JwtRevocations;
import com.petsalud.backendpetsalud.jwt.JwtUtil;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.ExpedienteMedicoService;
import com.petsalud.backendpetsalud.service.VentaSucursalService;

import io.jsonwebtoken.JwtException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

@WebMvcTest({ExpedienteMedicoController.class, VentaController.class})
@Import({
    VentaModelAssembler.class, com.petsalud.backendpetsalud.security.IdentidadActual.class,
    ExpedienteMedicoModelAssembler.class,
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class ExpedienteMedicoHttpTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private ExpedienteMedicoService expedienteMedicoService;

    // Conservamos el filtro real y simulamos sus dependencias externas.
    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @MockBean private com.petsalud.backendpetsalud.service.VentaService ventaService;

    // El controlador utiliza este servicio para registrar compras.
    @MockBean private VentaSucursalService ventaSucursalService;

    @Test
    void solicitudSinTokenRecibeUnauthorized() throws Exception {
        mockMvc.perform(get("/api/expedientes/10").accept("application/hal+json"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.status").value(401));

        // Una solicitud no autenticada no debe consultar datos clínicos.
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteRecibeForbiddenAlConsultarExpedientePorId() throws Exception {

        mockMvc.perform(get("/api/expedientes/10").accept("application/hal+json"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    void tokenRechazadoPorElValidadorRecibeUnauthorized() throws Exception {
        // Simulamos el rechazo del validador y ejercitamos el filtro JWT real.
        when(jwtUtil.validate("token-invalido")).thenThrow(new JwtException("Token inválido"));

        mockMvc.perform(
                        get("/api/expedientes/10")
                                .accept("application/hal+json")
                                .header("Authorization", "Bearer token-invalido"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Token inválido o expirado"));

        verify(jwtUtil).validate("token-invalido");
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoPuedeConsultarUnExpedientePorHttp() throws Exception {
        ExpedienteMedico registro = new ExpedienteMedico();
        registro.setId(10L);
        registro.setDescripcion("Control general");
        registro.setDiagnostico("Paciente saludable");
        registro.setTratamiento("Mantener controles preventivos");

        when(expedienteMedicoService.obtenerRegistroPorId(10L)).thenReturn(Optional.of(registro));

        mockMvc.perform(get("/api/expedientes/10").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/expedientes/10"))
                .andExpect(jsonPath("$.diagnostico").value("Paciente saludable"));

        verify(expedienteMedicoService).obtenerRegistroPorId(10L);
    }

    @Test
    void tokenRevocadoRecibeUnauthorized() throws Exception {
        String jti = "11111111-1111-4111-8111-111111111111";

        var claims = io.jsonwebtoken.Jwts.claims().id(jti).subject("empleado@example.test").build();

        // El token supera la validación, pero su identificador está revocado.
        when(jwtUtil.validate("token-revocado")).thenReturn(claims);
        when(revocations.isRevoked(jti)).thenReturn(true);

        mockMvc.perform(
                        get("/api/expedientes/10")
                                .accept("application/hal+json")
                                .header("Authorization", "Bearer token-revocado"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Token inválido o expirado"));

        verify(jwtUtil).validate("token-revocado");
        verify(revocations).isRevoked(jti);

        // Un token revocado no debe cargar la cuenta ni consultar expedientes.
        verifyNoInteractions(usuarioDetailsService, expedienteMedicoService);
    }

    @Test
    void tokenAceptadoAutenticaAlEmpleadoYPermiteConsultar() throws Exception {
        String jti = "22222222-2222-4222-8222-222222222222";

        var claims = io.jsonwebtoken.Jwts.claims().id(jti).subject("empleado@example.test").build();

        var empleado =
                org.springframework.security.core.userdetails.User.withUsername(
                                "empleado@example.test")
                        .password("hash-de-prueba")
                        .authorities("VETERINARIO")
                        .build();

        ExpedienteMedico registro = new ExpedienteMedico();
        registro.setId(10L);
        registro.setDescripcion("Control general");
        registro.setDiagnostico("Paciente saludable");
        registro.setTratamiento("Mantener controles preventivos");

        when(jwtUtil.validate("token-aceptado")).thenReturn(claims);
        when(revocations.isRevoked(jti)).thenReturn(false);
        when(usuarioDetailsService.loadUserByUsername("empleado@example.test"))
                .thenReturn(empleado);
        when(jwtUtil.matchesCurrentCredentials(claims, empleado)).thenReturn(true);
        when(expedienteMedicoService.obtenerRegistroPorId(10L)).thenReturn(Optional.of(registro));

        // Sin @WithMockUser: la identidad debe establecerla el filtro JWT.
        mockMvc.perform(
                        get("/api/expedientes/10")
                                .accept("application/hal+json")
                                .header("Authorization", "Bearer token-aceptado"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/expedientes/10"))
                .andExpect(jsonPath("$.diagnostico").value("Paciente saludable"));

        verify(jwtUtil).validate("token-aceptado");
        verify(revocations).isRevoked(jti);
        verify(usuarioDetailsService).loadUserByUsername("empleado@example.test");
        verify(jwtUtil).matchesCurrentCredentials(claims, empleado);
        verify(expedienteMedicoService).obtenerRegistroPorId(10L);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void registroSinDiagnosticoRecibeBadRequest() throws Exception {
        // El cuerpo omite un campo obligatorio.
        String cuerpo =
                """
                {
                    "descripcion": "Control general",
                    "tratamiento": "Mantener controles preventivos"
                }
                """;

        mockMvc.perform(
                        post("/api/expedientes")
                                .accept("application/hal+json")
                                .param("mascotaId", "2")
                                .param("veterinarioId", "4")
                                .contentType("application/json")
                                .content(cuerpo))
                .andExpect(status().isBadRequest());

        // @Valid debe rechazar el cuerpo antes de invocar el servicio.
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void registroCompletoLlegaAlServicioYRecibeOk() throws Exception {
        String cuerpo =
                """
                {
                    "descripcion": "Control general",
                    "diagnostico": "Paciente saludable",
                    "tratamiento": "Mantener controles preventivos"
                }
                """;

        when(expedienteMedicoService.agregarRegistro(
                        org.mockito.ArgumentMatchers.eq(2L),
                        org.mockito.ArgumentMatchers.eq(4L),
                        org.mockito.ArgumentMatchers.any(ExpedienteMedico.class)))
                .thenAnswer(
                        invocacion -> {
                            ExpedienteMedico registro = invocacion.getArgument(2);
                            registro.setId(10L);
                            return registro;
                        });

        mockMvc.perform(
                        post("/api/expedientes")
                                .accept("application/hal+json")
                                .param("mascotaId", "2")
                                .param("veterinarioId", "4")
                                .contentType("application/json")
                                .content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(
                        jsonPath("$._links.self.href").value("http://localhost/api/expedientes/10"))
                .andExpect(jsonPath("$.diagnostico").value("Paciente saludable"));

        // Inspeccionamos lo que realmente recibió el servicio desde el JSON.
        var captor = org.mockito.ArgumentCaptor.forClass(ExpedienteMedico.class);

        verify(expedienteMedicoService)
                .agregarRegistro(
                        org.mockito.ArgumentMatchers.eq(2L),
                        org.mockito.ArgumentMatchers.eq(4L),
                        captor.capture());

        org.junit.jupiter.api.Assertions.assertAll(
                () ->
                        org.junit.jupiter.api.Assertions.assertEquals(
                                "Control general", captor.getValue().getDescripcion()),
                () ->
                        org.junit.jupiter.api.Assertions.assertEquals(
                                "Paciente saludable", captor.getValue().getDiagnostico()),
                () ->
                        org.junit.jupiter.api.Assertions.assertEquals(
                                "Mantener controles preventivos",
                                captor.getValue().getTratamiento()));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeListarTodasLasVentasPorHttp() throws Exception {
        mockMvc.perform(get("/api/ventas"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(ventaService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoNoPuedeListarTodasLasVentasPorHttp() throws Exception {
        mockMvc.perform(get("/api/ventas"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(ventaService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void gerentePuedeListarTodasLasVentasPorHttp() throws Exception {
        when(ventaService.listarTodasLasVentas()).thenReturn(java.util.List.of());

        mockMvc.perform(get("/api/ventas"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(jsonPath("$._links.self.href").value("http://localhost/api/ventas"))
                .andExpect(jsonPath("$._embedded.ventas").doesNotExist());

        verify(ventaService).listarTodasLasVentas();
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarListadoGeneralPorHttp() throws Exception {
        mockMvc.perform(get("/api/expedientes").accept("application/hal+json"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(expedienteMedicoService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void veterinarioObtieneColeccionHalConEnlaceIndividual() throws Exception {
        ExpedienteMedico registro = registroConMascota();
        when(expedienteMedicoService.listarTodosLosRegistros())
                .thenReturn(java.util.List.of(registro));
        mockMvc.perform(get("/api/expedientes").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(jsonPath("$._links.self.href").value("http://localhost/api/expedientes"))
                .andExpect(jsonPath("$._embedded.expedientes[0].id").value(10))
                .andExpect(
                        jsonPath("$._embedded.expedientes[0]._links.self.href")
                                .value("http://localhost/api/expedientes/10"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteRecibeHistorialHalSinEnlaceIndividualProhibido() throws Exception {
        when(propiedad.esDuenoDeMascota(
                        org.mockito.ArgumentMatchers.eq(2L), org.mockito.ArgumentMatchers.any()))
                .thenReturn(true);
        when(expedienteMedicoService.listarRegistrosPorMascota(2L))
                .thenReturn(java.util.List.of(registroConMascota()));
        mockMvc.perform(get("/api/expedientes/mascota/2").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost/api/expedientes/mascota/2"))
                .andExpect(jsonPath("$._embedded.expedientes[0].id").value(10))
                .andExpect(jsonPath("$._embedded.expedientes[0]._links.self").doesNotExist())
                .andExpect(
                        jsonPath("$._embedded.expedientes[0]._links.mascota.href")
                                .value("http://localhost/api/mascotas/2"))
                .andExpect(jsonPath("$._embedded.expedientes[0]._links.historial-mascota").exists())
                .andExpect(jsonPath("$._embedded.expedientes[0]._links.citas-mascota").exists());
    }

    private ExpedienteMedico registroConMascota() {
        Mascota mascota = new Mascota();
        mascota.setId(2L);
        return ExpedienteMedico.builder()
                .id(10L)
                .mascota(mascota)
                .descripcion("Control general")
                .diagnostico("Paciente saludable")
                .tratamiento("Mantener controles preventivos")
                .build();
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteRecibeVentasPropiasConEnlacesAProductosSinListadoGeneral() throws Exception {
        when(propiedad.esUsuario(
                        org.mockito.ArgumentMatchers.eq(3L), org.mockito.ArgumentMatchers.any()))
                .thenReturn(true);
        when(ventaService.listarVentasPorUsuario(3L))
                .thenReturn(java.util.List.of(ventaConProductos()));
        mockMvc.perform(get("/api/ventas/usuario/3").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.ventas[0].id").value(10))
                .andExpect(jsonPath("$._embedded.ventas[0]._links.ventas").doesNotExist())
                .andExpect(
                        jsonPath("$._embedded.ventas[0]._links.productos[0].href")
                                .value("http://localhost/api/productos/1"))
                .andExpect(
                        jsonPath("$._embedded.ventas[0]._links.productos[1].href")
                                .value("http://localhost/api/productos/2"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRecibeEnlaceAlListadoGeneralEnVentaIndividual() throws Exception {
        when(ventaService.obtenerVentaPorId(10L)).thenReturn(Optional.of(ventaConProductos()));
        mockMvc.perform(get("/api/ventas/10").accept("application/hal+json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._links.ventas.href").value("http://localhost/api/ventas"))
                .andExpect(
                        jsonPath("$._links.ventas-usuario.href")
                                .value("http://localhost/api/ventas/usuario/3"));
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteRegistraVentaYRecibeHalConDatosDelServicio() throws Exception {

        VentaRequest solicitud =
                new VentaRequest(
                        3L,
                        1L,
                        java.util.List.of(
                                new DetalleVentaRequest(1L, 2), new DetalleVentaRequest(2L, 1)));

        when(propiedad.esUsuario(eq(3L), any())).thenReturn(true);
        when(ventaSucursalService.realizarVenta(solicitud)).thenReturn(ventaConProductos());

        mockMvc.perform(
                        post("/api/ventas")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {
                                          "usuarioId": 3,
                                          "sucursalId": 1,
                                          "detalles": [
                                            {"productoId": 1, "cantidad": 2},
                                            {"productoId": 2, "cantidad": 1}
                                          ]
                                        }
                                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/ventas/10"))
                .andExpect(content().contentTypeCompatibleWith("application/hal+json"))
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.total").value(3700.00))
                .andExpect(jsonPath("$._links.self.href").value("http://localhost/api/ventas/10"))
                .andExpect(jsonPath("$._links.ventas").doesNotExist());

        // Comprueba la conversión del JSON al DTO, incluidas las cantidades.
        verify(ventaSucursalService).realizarVenta(solicitud);

        // La creación ya no debe utilizar el servicio anterior.
        verifyNoInteractions(ventaService);
    }

    @Test
    void ventaSinAutenticacionRecibeUnauthorized() throws Exception {
        mockMvc.perform(
                        post("/api/ventas")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoVentaValido()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(ventaSucursalService);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeRegistrarVentaParaOtraPersonaPorHttp() throws Exception {

        when(propiedad.esUsuario(eq(3L), any())).thenReturn(false);

        mockMvc.perform(
                        post("/api/ventas")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(cuerpoVentaValido()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(ventaSucursalService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void ventaSinSucursalRecibeBadRequest() throws Exception {
        // @Valid debe rechazar el cuerpo antes de ejecutar el servicio.
        mockMvc.perform(
                        post("/api/ventas")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {
                                          "usuarioId": 3,
                                          "detalles": [
                                            {"productoId": 1, "cantidad": 2}
                                          ]
                                        }
                                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(ventaSucursalService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void ventaSinProductosRecibeBadRequest() throws Exception {
        mockMvc.perform(
                        post("/api/ventas")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {
                                          "usuarioId": 3,
                                          "sucursalId": 1,
                                          "detalles": []
                                        }
                                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(ventaSucursalService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void ventaConCantidadCeroRecibeBadRequest() throws Exception {
        // Comprueba la validación del detalle anidado dentro de la lista.
        mockMvc.perform(
                        post("/api/ventas")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content(
                                        """
                                        {
                                          "usuarioId": 3,
                                          "sucursalId": 1,
                                          "detalles": [
                                            {"productoId": 1, "cantidad": 0}
                                          ]
                                        }
                                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(ventaSucursalService);
    }

    // Cuerpo común para las pruebas de autenticación y propiedad.
    private String cuerpoVentaValido() {
        return """
               {
                 "usuarioId": 3,
                 "sucursalId": 1,
                 "detalles": [
                   {"productoId": 1, "cantidad": 2}
                 ]
               }
               """;
    }

    /**
     * Construye la respuesta simulada del servicio. Estas pruebas comprueban la respuesta HTTP y
     * sus enlaces; el cálculo real se verifica en las pruebas del servicio.
     */
    private com.petsalud.backendpetsalud.entity.Venta ventaConProductos() {
        var usuario = com.petsalud.backendpetsalud.entity.Usuario.builder().id(3L).build();

        var primero = com.petsalud.backendpetsalud.entity.Producto.builder().id(1L).build();

        var segundo = com.petsalud.backendpetsalud.entity.Producto.builder().id(2L).build();

        return com.petsalud.backendpetsalud.entity.Venta.builder()
                .id(10L)
                .usuario(usuario)
                .productos(java.util.List.of(primero, segundo))
                .total(new java.math.BigDecimal("3700.00"))
                .build();
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void formatoAntiguoDeVentaNoPuedeDescontarStockGlobal() throws Exception {
        // Solo se admite el DTO con sucursal y cantidades.
        mockMvc.perform(
                        post("/api/ventas")
                                .param("usuarioId", "3")
                                .contentType("application/json")
                                .accept("application/hal+json")
                                .content("[1,2]"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(ventaService, ventaSucursalService);
    }
}
