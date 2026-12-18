package com.petsalud.backendpetsalud.hateoas;

import static org.junit.jupiter.api.Assertions.*;

import com.petsalud.backendpetsalud.entity.Sucursal;
import com.petsalud.backendpetsalud.entity.Venta;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Comprueba los enlaces generados por el ensamblador real. No inicia Spring ni utiliza una base de
 * datos.
 */
class VentaSucursalEnlacesTest {

    private VentaModelAssembler assembler;

    @BeforeEach
    void prepararPeticion() {
        assembler = new VentaModelAssembler(new com.petsalud.backendpetsalud.security.IdentidadActual());

        /*
         * El ensamblador necesita una petición para construir
         * las direcciones absolutas de los enlaces.
         */
        MockHttpServletRequest peticion = new MockHttpServletRequest();
        peticion.setScheme("http");
        peticion.setServerName("localhost");
        peticion.setServerPort(8080);

        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(peticion));
    }

    @AfterEach
    void limpiarPeticion() {
        // Evita que la petición simulada afecte a otras pruebas.
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void ventaConSucursalIncluyeElEnlaceCorrespondiente() {
        Sucursal sucursal = Sucursal.builder().id(2L).nombre("PetSalud Valparaiso").build();

        Venta venta = Venta.builder().id(10L).sucursal(sucursal).build();

        var modelo = assembler.toModel(venta);

        assertAll(
                // El ensamblador conserva la venta recibida.
                () -> assertSame(venta, modelo.getContent()),
                () ->
                        assertEquals(
                                "http://localhost:8080/api/ventas/10",
                                modelo.getRequiredLink("self").getHref()),
                // El enlace utiliza el ID de la sucursal, no el de la venta.
                () ->
                        assertEquals(
                                "http://localhost:8080/api/sucursales/2",
                                modelo.getRequiredLink("sucursal").getHref()));
    }

    @Test
    void ventaHistoricaSinSucursalNoIncluyeEseEnlace() {
        Venta venta = Venta.builder().id(10L).build();

        var modelo = assembler.toModel(venta);

        assertTrue(modelo.hasLink("self"));
        assertFalse(modelo.hasLink("sucursal"));
    }

    @Test
    void sucursalSinIdentificadorNoGeneraUnDestinoInvalido() {
        Venta venta = Venta.builder().id(10L).sucursal(new Sucursal()).build();

        var modelo = assembler.toModel(venta);

        // No debe generar una dirección como /api/sucursales/null.
        assertFalse(modelo.hasLink("sucursal"));
    }
}
