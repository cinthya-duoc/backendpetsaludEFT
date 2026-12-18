package com.petsalud.backendpetsalud.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.petsalud.backendpetsalud.dto.DetalleVentaRequest;
import com.petsalud.backendpetsalud.dto.VentaRequest;
import com.petsalud.backendpetsalud.entity.Venta;
import com.petsalud.backendpetsalud.hateoas.VentaModelAssembler;
import com.petsalud.backendpetsalud.security.Propiedad;
import com.petsalud.backendpetsalud.service.VentaService;
import com.petsalud.backendpetsalud.service.VentaSucursalService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.web.context.request.*;

import java.util.List;
import java.util.Optional;

/**
 * Ejecuta las reglas de @PreAuthorize del controlador con roles simulados. El servicio de ventas y
 * la consulta de propiedad se reemplazan por mocks.
 */
@SpringJUnitConfig(VentaPermisosTest.Config.class)
class VentaPermisosTest {

    // Carga la seguridad por método y el controlador sin iniciar la aplicación completa.
    @Configuration
    @EnableMethodSecurity
    @Import({VentaController.class, VentaModelAssembler.class, com.petsalud.backendpetsalud.security.IdentidadActual.class})
    static class Config {}

    @Autowired private VentaController controlador;

    @MockBean private VentaService ventaService;
    // Simula el registro de ventas con cantidades e inventario por sucursal.
    @MockBean private VentaSucursalService ventaSucursalService;

    @MockBean(name = "propiedad")
    private Propiedad propiedad;

    @BeforeEach
    void prepararPeticion() {
        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void limpiarPeticion() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clientePuedeComprarConSuPropioId() {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();

        VentaRequest solicitud = solicitudVenta(3L);

        when(propiedad.esUsuario(3L, autenticacion)).thenReturn(true);
        when(ventaSucursalService.realizarVenta(solicitud))
                .thenReturn(Venta.builder().id(10L).build());

        var respuesta = controlador.realizarVenta(solicitud);

        assertEquals(HttpStatus.CREATED, respuesta.getStatusCode());
        verify(ventaSucursalService).realizarVenta(solicitud);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeComprarConUnIdAjeno() {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();

        when(propiedad.esUsuario(4L, autenticacion)).thenReturn(false);

        // La autorización debe detener la llamada antes del servicio.
        assertThrows(
                AccessDeniedException.class, () -> controlador.realizarVenta(solicitudVenta(4L)));

        verifyNoInteractions(ventaSucursalService, ventaService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void veterinarioPuedeRegistrarUnaVentaParaOtroUsuario() {
        VentaRequest solicitud = solicitudVenta(4L);

        when(ventaSucursalService.realizarVenta(solicitud))
                .thenReturn(Venta.builder().id(10L).build());

        var respuesta = controlador.realizarVenta(solicitud);

        assertEquals(HttpStatus.CREATED, respuesta.getStatusCode());
        verify(ventaSucursalService).realizarVenta(solicitud);

        // El permiso del rol permite registrar sin consultar la propiedad.
        verifyNoInteractions(propiedad);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorPuedeRegistrarUnaVentaParaOtroUsuario() {
        VentaRequest solicitud = solicitudVenta(4L);

        when(ventaSucursalService.realizarVenta(solicitud))
                .thenReturn(Venta.builder().id(10L).build());

        var respuesta = controlador.realizarVenta(solicitud);

        assertEquals(HttpStatus.CREATED, respuesta.getStatusCode());
        verify(ventaSucursalService).realizarVenta(solicitud);
        verifyNoInteractions(propiedad);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clientePuedeConsultarUnaVentaPropia() {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();

        Venta venta = Venta.builder().id(10L).build();

        when(propiedad.esDuenoDeVenta(10L, autenticacion)).thenReturn(true);
        when(ventaService.obtenerVentaPorId(10L)).thenReturn(Optional.of(venta));

        var respuesta = controlador.obtenerVentaPorId(10L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        org.junit.jupiter.api.Assertions.assertNotNull(respuesta.getBody());
        assertSame(venta, respuesta.getBody().getContent());

        verify(propiedad).esDuenoDeVenta(10L, autenticacion);
        verify(ventaService).obtenerVentaPorId(10L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarUnaVentaAjena() {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();

        when(propiedad.esDuenoDeVenta(10L, autenticacion)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> controlador.obtenerVentaPorId(10L));

        // La venta ajena no debe consultarse después del rechazo.
        verifyNoInteractions(ventaService);
        verify(propiedad).esDuenoDeVenta(10L, autenticacion);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void empleadoRecibeNotFoundCuandoLaVentaNoExiste() {
        when(ventaService.obtenerVentaPorId(99L)).thenReturn(Optional.empty());

        var respuesta = controlador.obtenerVentaPorId(99L);

        assertEquals(HttpStatus.NOT_FOUND, respuesta.getStatusCode());
        org.junit.jupiter.api.Assertions.assertNull(respuesta.getBody());

        verify(ventaService).obtenerVentaPorId(99L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clientePuedeListarSusVentas() {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();

        List<Venta> ventas = List.of(Venta.builder().id(10L).build());

        when(propiedad.esUsuario(3L, autenticacion)).thenReturn(true);
        when(ventaService.listarVentasPorUsuario(3L)).thenReturn(ventas);

        var respuesta = controlador.listarVentasPorUsuario(3L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        org.junit.jupiter.api.Assertions.assertNotNull(respuesta.getBody());
        assertEquals(
                ventas,
                respuesta.getBody().getContent().stream()
                        .map(modelo -> modelo.getContent())
                        .toList());
        org.junit.jupiter.api.Assertions.assertTrue(respuesta.getBody().hasLink("self"));

        verify(propiedad).esUsuario(3L, autenticacion);
        verify(ventaService).listarVentasPorUsuario(3L);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeListarLasVentasDeOtraPersona() {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();

        when(propiedad.esUsuario(5L, autenticacion)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> controlador.listarVentasPorUsuario(5L));

        // La autorización debe impedir la consulta de compras ajenas.
        verifyNoInteractions(ventaService);
        verify(propiedad).esUsuario(5L, autenticacion);
    }

    @Test
    @WithMockUser(authorities = "CLIENTE")
    void clienteNoPuedeConsultarTodasLasVentasPorMetodo() {
        assertThrows(AccessDeniedException.class, () -> controlador.listarTodasLasVentas());
        verifyNoInteractions(ventaService);
    }

    @Test
    @WithMockUser(authorities = "VETERINARIO")
    void veterinarioNoPuedeConsultarTodasLasVentasPorMetodo() {
        assertThrows(AccessDeniedException.class, () -> controlador.listarTodasLasVentas());
        verifyNoInteractions(ventaService);
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void administradorRecibeListadoGeneralHal() {
        when(ventaService.listarTodasLasVentas())
                .thenReturn(List.of(Venta.builder().id(10L).build()));
        var respuesta = controlador.listarTodasLasVentas();
        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        org.junit.jupiter.api.Assertions.assertNotNull(respuesta.getBody());
        assertEquals(
                "http://localhost/api/ventas",
                respuesta.getBody().getRequiredLink("self").getHref());
        org.junit.jupiter.api.Assertions.assertTrue(
                respuesta.getBody().getContent().iterator().next().hasLink("ventas"));
        verify(ventaService).listarTodasLasVentas();
    }

    // Construye una compra válida para las pruebas de autorización.
    private VentaRequest solicitudVenta(Long usuarioId) {
        return new VentaRequest(usuarioId, 1L, List.of(new DetalleVentaRequest(1L, 2)));
    }
}
