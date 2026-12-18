package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.entity.*;
import com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException;
import com.petsalud.backendpetsalud.jwt.*;
import com.petsalud.backendpetsalud.security.*;
import com.petsalud.backendpetsalud.security.monitor.ActividadSospechosaService;
import com.petsalud.backendpetsalud.service.PedidoReposicionService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Pruebas HTTP de pedidos de reposición.
 *
 * <p>Conservan seguridad, validación de parámetros y HAL. El servicio se simula; no se utiliza una
 * base de datos.
 */
@WebMvcTest(PedidoReposicionController.class)
@Import({
    SecurityConfig.class,
    JwtAuthFilter.class,
    JwtAuthenticationEntryPoint.class,
    JwtAccessDeniedHandler.class
})
class PedidoReposicionControllerTest {

    private static final String RUTA = "/api/pedidos-reposicion";
    private static final String HAL = "application/hal+json";

    @Autowired private MockMvc mvc;

    @MockBean private PedidoReposicionService servicio;

    // Dependencias necesarias para cargar la seguridad del proyecto.
    @MockBean private JwtUtil jwtUtil;

    @MockBean private JwtRevocations revocations;

    @MockBean private UsuarioDetailsService usuarioDetailsService;

    @MockBean private ActividadSospechosaService actividadSospechosaService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @Test
    @WithMockUser(authorities = "ADMIN")
    void generarPedidoDevuelve201ConLocation() throws Exception {

        when(servicio.generarSiEsNecesario(10L))
                .thenReturn(Optional.of(pedido(EstadoPedidoReposicion.PENDIENTE, 4)));

        mvc.perform(post(RUTA + "/inventario/10").accept(HAL))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(header().string("Location", "http://localhost" + RUTA + "/100"))
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.cantidadSolicitada").value(20))
                .andExpect(jsonPath("$._links.self.href").value("http://localhost" + RUTA + "/100"))
                .andExpect(
                        jsonPath("$._links.recibir.href")
                                .value("http://localhost" + RUTA + "/100/recepcion"))
                .andExpect(
                        jsonPath("$._links.cancelar.href")
                                .value("http://localhost" + RUTA + "/100/cancelacion"));

        verify(servicio).generarSiEsNecesario(10L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void siNoCorrespondeGenerarDevuelve204SinCuerpo() throws Exception {

        when(servicio.generarSiEsNecesario(10L)).thenReturn(Optional.empty());

        mvc.perform(post(RUTA + "/inventario/10").accept(HAL))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(header().doesNotExist("Location"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void consultaPedidoPendienteConEnlacesDeNavegacionYAcciones() throws Exception {

        when(servicio.obtenerPedidoPorId(100L))
                .thenReturn(pedido(EstadoPedidoReposicion.PENDIENTE, 4));

        mvc.perform(get(RUTA + "/100").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inventario.id").value(10))
                .andExpect(jsonPath("$.proveedor.id").value(3))
                .andExpect(
                        jsonPath("$._links.inventario.href")
                                .value("http://localhost" + "/api/sucursales/1/inventario/2"))
                .andExpect(
                        jsonPath("$._links.proveedor.href")
                                .value("http://localhost/api/proveedores/3"))
                .andExpect(
                        jsonPath("$._links.pedidos-sucursal.href")
                                .value("http://localhost" + RUTA + "/sucursal/1"))
                .andExpect(jsonPath("$._links.recibir").exists())
                .andExpect(jsonPath("$._links.cancelar").exists());
    }

    @ParameterizedTest(name = "Pedido {0}: sin acciones pendientes")
    @EnumSource(
            value = EstadoPedidoReposicion.class,
            names = {"RECIBIDO", "CANCELADO"})
    @WithMockUser(authorities = "ADMIN")
    void pedidoProcesadoNoOfreceRecibirNiCancelar(EstadoPedidoReposicion estado) throws Exception {

        when(servicio.obtenerPedidoPorId(100L)).thenReturn(pedido(estado, 24));

        mvc.perform(get(RUTA + "/100").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value(estado.name()))
                .andExpect(jsonPath("$._links.self").exists())
                .andExpect(jsonPath("$._links.recibir").doesNotExist())
                .andExpect(jsonPath("$._links.cancelar").doesNotExist());
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void listaElHistorialDeUnaSucursalConEnlaces() throws Exception {

        when(servicio.listarPorSucursal(1L))
                .thenReturn(List.of(pedido(EstadoPedidoReposicion.PENDIENTE, 4)));

        mvc.perform(get(RUTA + "/sucursal/1").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(HAL))
                .andExpect(jsonPath("$._embedded.pedidos.length()").value(1))
                .andExpect(
                        jsonPath("$._embedded.pedidos[0]._links.self.href")
                                .value("http://localhost" + RUTA + "/100"))
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost" + RUTA + "/sucursal/1"));

        verify(servicio).listarPorSucursal(1L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void historialVacioConservaSelf() throws Exception {

        when(servicio.listarPorSucursal(1L)).thenReturn(List.of());

        mvc.perform(get(RUTA + "/sucursal/1").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded").doesNotExist())
                .andExpect(
                        jsonPath("$._links.self.href")
                                .value("http://localhost" + RUTA + "/sucursal/1"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void recepcionDevuelveElResultadoDelServicio() throws Exception {

        /*
         * Simulamos el resultado ya procesado por el servicio.
         * Esta prueba no demuestra el cálculo real del stock.
         */
        when(servicio.recibirPedido(100L)).thenReturn(pedido(EstadoPedidoReposicion.RECIBIDO, 24));

        mvc.perform(post(RUTA + "/100/recepcion").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECIBIDO"))
                .andExpect(jsonPath("$.inventario.stock").value(24))
                .andExpect(jsonPath("$.fechaRecepcion").isNotEmpty())
                .andExpect(jsonPath("$._links.recibir").doesNotExist())
                .andExpect(jsonPath("$._links.cancelar").doesNotExist());

        verify(servicio).recibirPedido(100L);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void cancelacionDevuelveElResultadoDelServicio() throws Exception {

        when(servicio.cancelarPedido(100L)).thenReturn(pedido(EstadoPedidoReposicion.CANCELADO, 4));

        mvc.perform(post(RUTA + "/100/cancelacion").accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADO"))
                .andExpect(jsonPath("$.inventario.stock").value(4))
                .andExpect(jsonPath("$._links.recibir").doesNotExist())
                .andExpect(jsonPath("$._links.cancelar").doesNotExist());

        verify(servicio).cancelarPedido(100L);
    }

    // CLIENTE y VETERINARIO se comprueban en las cinco operaciones.
    @ParameterizedTest(name = "{0}: {1} {2} debe devolver 403")
    @CsvSource({
        "CLIENTE, POST, /inventario/10",
        "CLIENTE, GET, /100",
        "CLIENTE, GET, /sucursal/1",
        "CLIENTE, POST, /100/recepcion",
        "CLIENTE, POST, /100/cancelacion",
        "VETERINARIO, POST, /inventario/10",
        "VETERINARIO, GET, /100",
        "VETERINARIO, GET, /sucursal/1",
        "VETERINARIO, POST, /100/recepcion",
        "VETERINARIO, POST, /100/cancelacion"
    })
    void otrosRolesNoPuedenGestionarPedidos(String autoridad, String metodo, String sufijo)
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
    @CsvSource({
        "POST, /inventario/10",
        "GET, /100",
        "GET, /sucursal/1",
        "POST, /100/recepcion",
        "POST, /100/cancelacion"
    })
    void sinAutenticacionRecibe401(String metodo, String sufijo) throws Exception {

        mvc.perform(peticion(metodo, sufijo)).andExpect(status().isUnauthorized());

        verifyNoInteractions(servicio);
    }

    @ParameterizedTest(name = "Ruta inválida: {0} {1}")
    @CsvSource({
        "POST, /inventario/0",
        "POST, /inventario/texto",
        "GET, /0",
        "GET, /-1",
        "GET, /sucursal/0",
        "GET, /sucursal/texto",
        "POST, /0/recepcion",
        "POST, /-1/cancelacion"
    })
    @WithMockUser(authorities = "ADMIN")
    void identificadoresInvalidosDevuelven400(String metodo, String sufijo) throws Exception {

        mvc.perform(peticion(metodo, sufijo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void pedidoConsultadoInexistenteDevuelve404() throws Exception {

        when(servicio.obtenerPedidoPorId(100L))
                .thenThrow(new RecursoNoEncontradoException("Pedido de reposición no encontrado"));

        mvc.perform(get(RUTA + "/100").accept(HAL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Pedido de reposición no encontrado"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void inventarioInexistenteAlGenerarDevuelve404() throws Exception {

        when(servicio.generarSiEsNecesario(10L))
                .thenThrow(new RecursoNoEncontradoException("Inventario no encontrado"));

        mvc.perform(post(RUTA + "/inventario/10").accept(HAL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Inventario no encontrado"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void sucursalInexistenteNoSeConfundeConHistorialVacio() throws Exception {

        when(servicio.listarPorSucursal(1L))
                .thenThrow(new RecursoNoEncontradoException("Sucursal no encontrada"));

        mvc.perform(get(RUTA + "/sucursal/1").accept(HAL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Sucursal no encontrada"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void recepcionDePedidoYaProcesadoDevuelve400() throws Exception {

        when(servicio.recibirPedido(100L))
                .thenThrow(
                        new IllegalArgumentException("Solo se pueden procesar pedidos pendientes"));

        mvc.perform(post(RUTA + "/100/recepcion").accept(HAL))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message").value("Solo se pueden procesar pedidos pendientes"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void cancelacionDePedidoYaProcesadoDevuelve400() throws Exception {

        when(servicio.cancelarPedido(100L))
                .thenThrow(
                        new IllegalArgumentException("Solo se pueden procesar pedidos pendientes"));

        mvc.perform(post(RUTA + "/100/cancelacion").accept(HAL))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void recepcionQueExcedeElStockMaximoDevuelve400() throws Exception {

        when(servicio.recibirPedido(100L))
                .thenThrow(
                        new IllegalArgumentException(
                                "La recepción superaría el stock máximo de 100000"));

        mvc.perform(post(RUTA + "/100/recepcion").accept(HAL))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message")
                                .value("La recepción superaría el stock máximo de 100000"));
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void formatoNoAdmitidoDevuelve406() throws Exception {

        mvc.perform(get(RUTA + "/100").accept("application/xml"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406));

        verifyNoInteractions(servicio);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void locationPermiteConsultarElPedidoGenerado() throws Exception {

        when(servicio.generarSiEsNecesario(10L))
                .thenReturn(Optional.of(pedido(EstadoPedidoReposicion.PENDIENTE, 4)));

        when(servicio.obtenerPedidoPorId(100L))
                .thenReturn(pedido(EstadoPedidoReposicion.PENDIENTE, 4));

        String ubicacion =
                mvc.perform(post(RUTA + "/inventario/10").accept(HAL))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getHeader("Location");

        assertNotNull(ubicacion);

        // Utilizamos la dirección recibida, sin construirla manualmente.
        mvc.perform(get(URI.create(ubicacion)).accept(HAL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100));

        verify(servicio).obtenerPedidoPorId(100L);
    }

    private MockHttpServletRequestBuilder peticion(String metodo, String sufijo) {
        // Estas operaciones no necesitan body.
        return request(HttpMethod.valueOf(metodo), RUTA + sufijo).accept(HAL);
    }

    /** Prepara un pedido con las asociaciones necesarias para construir sus enlaces. */
    private PedidoReposicion pedido(EstadoPedidoReposicion estado, int stock) {
        Sucursal sucursal = Sucursal.builder().id(1L).nombre("PetSalud Santiago").build();

        Producto producto = Producto.builder().id(2L).nombre("Alimento").build();

        InventarioSucursal inventario =
                InventarioSucursal.builder()
                        .id(10L)
                        .sucursal(sucursal)
                        .producto(producto)
                        .stock(stock)
                        .umbralReposicion(5)
                        .build();

        Proveedor proveedor = Proveedor.builder().id(3L).nombre("Distribuidora Central").build();

        PedidoReposicion pedido =
                PedidoReposicion.builder()
                        .id(100L)
                        .inventario(inventario)
                        .proveedor(proveedor)
                        .cantidadSolicitada(20)
                        .estado(estado)
                        .fechaCreacion(LocalDateTime.of(2026, 1, 10, 10, 0))
                        .build();

        if (estado == EstadoPedidoReposicion.RECIBIDO) {
            pedido.setFechaRecepcion(LocalDateTime.of(2026, 1, 11, 10, 0));
        }

        return pedido;
    }
}
