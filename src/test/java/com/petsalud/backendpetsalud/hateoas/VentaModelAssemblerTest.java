package com.petsalud.backendpetsalud.hateoas;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.*;

import java.util.List;

/** Verifica enlaces dinámicos sin alterar datos comerciales ni consultar repositorios. */
class VentaModelAssemblerTest {
    private final VentaModelAssembler assembler = new VentaModelAssembler(new com.petsalud.backendpetsalud.security.IdentidadActual());

    @BeforeEach
    void prepararPeticion() {
        SecurityContextHolder.clearContext();
        var request = new MockHttpServletRequest();
        request.setScheme("https");
        request.setServerName("api.petsalud.test");
        request.setServerPort(443);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void limpiarContextos() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLIENTE", "VETERINARIO", "ADMIN"})
    void generaEnlacesDesdeLosIdsDelRecursoYRespetaElRol(String rol) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                                "usuario",
                                "no-utilizada",
                                List.of(new SimpleGrantedAuthority(rol))));
        var primero = Producto.builder().id(91L).build();
        var segundo = Producto.builder().id(92L).build();
        var usuario = Usuario.builder().id(42L).build();
        var venta =
                Venta.builder()
                        .id(18L)
                        .usuario(usuario)
                        .productos(List.of(primero, segundo))
                        .build();
        var modelo = assembler.toModel(venta);
        assertSame(venta, modelo.getContent());
        assertEquals(
                "https://api.petsalud.test/api/ventas/18",
                modelo.getRequiredLink("self").getHref());
        assertEquals(
                "https://api.petsalud.test/api/ventas/usuario/42",
                modelo.getRequiredLink("ventas-usuario").getHref());
        var productos = modelo.getLinks("productos");
        assertEquals(2, productos.size());
        assertEquals("https://api.petsalud.test/api/productos/91", productos.get(0).getHref());
        assertEquals("https://api.petsalud.test/api/productos/92", productos.get(1).getHref());
        assertEquals(rol.equals("ADMIN"), modelo.hasLink("ventas"));
        // La construcción de enlaces no debe modificar las asociaciones.
        assertSame(usuario, venta.getUsuario());
        assertEquals(List.of(primero, segundo), venta.getProductos());
    }

    @Test
    void relacionesAusentesNoProducenEnlacesIncompletos() {
        var modelo = assembler.toModel(Venta.builder().id(18L).build());
        assertTrue(modelo.hasLink("self"));
        assertEquals(1, modelo.getLinks().toList().size());
    }

    @Test
    void ignoraProductosNulosOSinIdYUsuarioSinId() {
        var venta =
                Venta.builder()
                        .id(18L)
                        .usuario(new Usuario())
                        .productos(
                                java.util.Arrays.asList(
                                        null, new Producto(), Producto.builder().id(91L).build()))
                        .build();
        var modelo = assembler.toModel(venta);
        assertFalse(modelo.hasLink("ventas-usuario"));
        assertEquals(1, modelo.getLinks("productos").size());
        assertEquals(2, modelo.getLinks().toList().size());
    }
}
