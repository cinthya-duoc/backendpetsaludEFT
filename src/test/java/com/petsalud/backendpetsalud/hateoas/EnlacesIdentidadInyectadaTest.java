package com.petsalud.backendpetsalud.hateoas;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.entity.Venta;
import com.petsalud.backendpetsalud.security.IdentidadActual;
import org.junit.jupiter.api.Test;

/** Comprueba los enlaces por rol sin preparar un SecurityContext. */
class EnlacesIdentidadInyectadaTest {
    @Test
    void soloAdminRecibeElEnlaceAlListadoGeneralDeVentas() {
        IdentidadActual identidad = mock(IdentidadActual.class);
        VentaModelAssembler ensamblador = new VentaModelAssembler(identidad);
        Venta venta = Venta.builder().id(7L).build();
        assertFalse(ensamblador.toModel(venta).hasLink("ventas"));
        when(identidad.tieneAlguno("ADMIN")).thenReturn(true);
        assertTrue(ensamblador.toModel(venta).hasLink("ventas"));
    }

    @Test
    void soloPersonalRecibeElEnlaceIndividualAlExpediente() {
        IdentidadActual identidad = mock(IdentidadActual.class);
        ExpedienteMedicoModelAssembler ensamblador = new ExpedienteMedicoModelAssembler(identidad);
        ExpedienteMedico expediente = ExpedienteMedico.builder().id(2L).build();
        assertFalse(ensamblador.toModel(expediente).hasLink("self"));
        when(identidad.tieneAlguno("VETERINARIO", "ADMIN")).thenReturn(true);
        assertTrue(ensamblador.toModel(expediente).hasLink("self"));
    }
}
