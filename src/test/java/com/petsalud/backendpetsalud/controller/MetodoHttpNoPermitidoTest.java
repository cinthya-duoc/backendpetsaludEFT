package com.petsalud.backendpetsalud.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.petsalud.backendpetsalud.exception.GlobalExceptionHandler;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Verifica el contrato MVC de métodos HTTP; no sustituye las pruebas de seguridad. */
class MetodoHttpNoPermitidoTest {
    @Test
    void informa405YMetodoPermitidoEnLugarDe500() throws Exception {
        // Mascotas permite GET y POST en esta ruta, pero no PATCH.
        // El caso se mantiene válido aunque se agregue el listado general de citas.
        var mvc =
                MockMvcBuilders.standaloneSetup(new MascotaController())
                        .setControllerAdvice(new GlobalExceptionHandler())
                        .build();
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                                        "/api/mascotas/propietario/3")
                                .accept("application/hal+json"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("POST")))
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.path").value("/api/mascotas/propietario/3"));
    }
}
