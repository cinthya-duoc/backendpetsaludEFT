package com.petsalud.backendpetsalud.config;

import static org.junit.jupiter.api.Assertions.*;
import io.swagger.v3.oas.models.PathItem.HttpMethod;
import org.junit.jupiter.api.Test;

/** El catálogo conserva causas propias de cada operación, sin contaminar otras rutas. */
class EjemplosErrorTest {
    @Test
    void citasYCanjesTienenCausasEspecificas() {
        var cita = EjemplosError.invalidos(HttpMethod.POST, "/api/citas");
        assertTrue(cita.containsKey("Fecha pasada"));
        assertTrue(cita.containsKey("Horario ocupado"));
        assertFalse(cita.containsKey("Saldo insuficiente"));
        var canje = EjemplosError.invalidos(HttpMethod.POST, "/api/recompensas/{id}/canjes");
        assertTrue(canje.containsKey("Saldo insuficiente"));
        assertFalse(canje.containsKey("Fecha pasada"));
    }
    @Test
    void otroMetodoNoHeredaErroresDeCreacion() {
        assertFalse(EjemplosError.invalidos(HttpMethod.GET, "/api/citas").containsKey("Fecha pasada"));
        assertTrue(EjemplosError.invalidos(HttpMethod.GET, "/api/citas").containsKey("Solicitud inválida"));
    }
}
