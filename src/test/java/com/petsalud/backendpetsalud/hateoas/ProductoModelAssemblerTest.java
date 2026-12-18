package com.petsalud.backendpetsalud.hateoas;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.*;

import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.*;

/** Comprueba que los enlaces usan el servidor y los identificadores reales. */
class ProductoModelAssemblerTest {
    private final ProductoModelAssembler assembler = new ProductoModelAssembler();

    @BeforeEach
    void prepararPeticion() {
        var request = new MockHttpServletRequest();
        request.setScheme("https");
        request.setServerName("api.petsalud.test");
        request.setServerPort(443);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void limpiarPeticion() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void enlacesUsanServidorEIdentificadoresDinamicos() {
        var producto = Producto.builder().id(42L).categoria("Alimentos").stock(3).build();
        var modelo = assembler.toModel(producto);
        assertSame(producto, modelo.getContent());
        assertEquals(3, producto.getStock());
        assertEquals(
                "https://api.petsalud.test/api/productos/42",
                modelo.getRequiredLink("self").getHref());
        assertEquals(
                "https://api.petsalud.test/api/productos",
                modelo.getRequiredLink("productos").getHref());
        assertEquals(
                "https://api.petsalud.test/api/productos/categoria?categoria=Alimentos",
                modelo.getRequiredLink("categoria").getHref());
    }

    @Test
    void categoriaAusenteNoGeneraRutaIncompleta() {
        assertFalse(assembler.toModel(Producto.builder().id(42L).build()).hasLink("categoria"));
    }
}
