package com.petsalud.backendpetsalud.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

/** Comprueba el contrato generado por Spring, no una copia escrita a mano. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiContractTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test
    void especificacionMantieneReferenciasCreacionesYObligatorios() throws Exception {
        JsonNode doc =
                mapper.readTree(
                        mvc.perform(get("/v3/api-docs"))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString());
        verificarReferenciasYEjemplos(doc, doc);
        assertTrue(doc.at("/components/schemas").has("ErrorResponse"));
        for (String ruta :
                List.of(
                        "/api/citas",
                        "/api/mascotas/propietario/{propietarioId}",
                        "/api/expedientes",
                        "/api/productos",
                        "/api/ventas",
                        "/api/recompensas/usuario/{usuarioId}")) {
            var respuestas = doc.path("paths").path(ruta).path("post").path("responses");
            assertTrue(respuestas.has("201"), ruta);
            assertFalse(respuestas.has("200"), ruta);
            assertTrue(respuestas.path("201").path("headers").has("Location"), ruta);
        }
        int esquemasCita = 0;
        for (JsonNode esquema : doc.at("/components/schemas")) {
            if (esquema.path("properties").has("fechaHora")) {
                esquemasCita++;
                for (String campo :
                        List.of("fechaHora", "estado", "motivo", "mascota", "veterinario")) {
                    assertTrue(
                            esquema.path("required").toString().contains("\"" + campo + "\""),
                            campo);
                }
            }
        }
        assertTrue(esquemasCita > 0, "Debe publicarse el modelo de Cita");
        for (String campo : List.of("nombre", "especie")) {
            assertEquals(
                    1,
                    doc.at("/components/schemas/Mascota/properties/" + campo + "/minLength")
                            .asInt());
        }
        assertTrue(
                doc.path("paths")
                        .path("/api/citas")
                        .path("post")
                        .path("responses")
                        .path("400")
                        .path("content")
                        .path("application/json")
                        .path("examples")
                        .has("Fecha pasada"));
    }

    private void verificarReferenciasYEjemplos(JsonNode nodo, JsonNode raiz) {
        if (nodo.isObject()) {
            assertFalse(
                    nodo.has("example") && nodo.has("examples"),
                    "example y examples son excluyentes");
            if (nodo.has("$ref") && nodo.path("$ref").asText().startsWith("#/")) {
                String ref = nodo.path("$ref").asText();
                assertFalse(
                        raiz.at(ref.substring(1)).isMissingNode(),
                        "Referencia inexistente: " + ref);
            }
        }
        if (nodo.isContainerNode()) nodo.forEach(hijo -> verificarReferenciasYEjemplos(hijo, raiz));
    }
}
