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

/** Comprueba el contrato generado: no basta con editar el JSON exportado. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDetallesContractTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;

    private JsonNode documento() throws Exception {
        return mapper.readTree(
                mvc.perform(get("/v3/api-docs"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
    }

    @Test
    void documentaElFormularioHalFormsDelCanje() throws Exception {
        var respuesta = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/v3/api-docs"))
                .andReturn().getResponse().getContentAsString();
        var doc = new com.fasterxml.jackson.databind.ObjectMapper().readTree(respuesta);
        var formato = doc.at("/paths/~1api~1recompensas~1{id}/get/responses/200/content/application~1prs.hal-forms+json");
        org.junit.jupiter.api.Assertions.assertFalse(formato.isMissingNode());
        org.junit.jupiter.api.Assertions.assertEquals("POST", formato.at("/example/_templates/canjearPuntos/method").asText());
    }

    @Test
    void todosLosParametrosYRespuestasExitosasTienenDetalles() throws Exception {
        JsonNode doc = documento();
        doc.path("paths")
                .fields()
                .forEachRemaining(
                        ruta ->
                                ruta.getValue()
                                        .fields()
                                        .forEachRemaining(
                                                entrada -> {
                                                    if (!List.of(
                                                                    "get", "post", "put", "delete",
                                                                    "patch")
                                                            .contains(entrada.getKey())) return;
                                                    JsonNode op = entrada.getValue();
                                                    String nombre =
                                                            entrada.getKey() + " " + ruta.getKey();
                                                    op.path("parameters")
                                                            .forEach(
                                                                    parametro ->
                                                                            assertFalse(
                                                                                    parametro
                                                                                            .path(
                                                                                                    "description")
                                                                                            .asText()
                                                                                            .isBlank(),
                                                                                    nombre));
                                                    op.path("responses")
                                                            .fields()
                                                            .forEachRemaining(
                                                                    respuesta -> {
                                                                        if (!respuesta
                                                                                        .getKey()
                                                                                        .startsWith(
                                                                                                "2")
                                                                                || respuesta
                                                                                        .getKey()
                                                                                        .equals(
                                                                                                "204"))
                                                                            return;
                                                                        respuesta
                                                                                .getValue()
                                                                                .path("content")
                                                                                .forEach(
                                                                                        contenido -> {
                                                                                            assertFalse(
                                                                                                    contenido
                                                                                                            .path(
                                                                                                                    "schema")
                                                                                                            .isMissingNode(),
                                                                                                    "Falta"
                                                                                                        + " esquema:"
                                                                                                        + " "
                                                                                                            + nombre);
                                                                                            assertTrue(
                                                                                                    contenido
                                                                                                                    .has(
                                                                                                                            "example")
                                                                                                            || contenido
                                                                                                                    .has(
                                                                                                                            "examples"),
                                                                                                    "Falta"
                                                                                                        + " ejemplo:"
                                                                                                        + " "
                                                                                                            + nombre);
                                                                                        });
                                                                    });
                                                }));
    }

    @Test
    void documentaElRegistroSeguroYLosErroresDeUsuarios() throws Exception {
        JsonNode doc = documento();
        JsonNode registro = doc.path("paths").path("/api/usuarios/registro").path("post");
        for (String codigo : List.of("200", "400", "409", "500")) {
            assertTrue(registro.path("responses").has(codigo), codigo);
        }
        for (String ruta : List.of("/api/usuarios", "/api/usuarios/{id}")) {
            doc.path("paths")
                    .path(ruta)
                    .forEach(
                            op -> {
                                assertTrue(op.path("responses").has("401"));
                                assertTrue(op.path("responses").has("403"));
                            });
        }
        assertTrue(doc.path("info").path("description").asText().contains("claim rol"));
        assertTrue(doc.at("/components/schemas/Usuario/properties/rol/readOnly").asBoolean());
        assertTrue(doc.at("/components/schemas/Usuario/properties/password/writeOnly").asBoolean());
        // La cuenta ilustrativa no publica la contraseña y conserva CLIENTE.
        JsonNode ejemplos =
                registro.path("responses")
                        .path("200")
                        .path("content")
                        .path("application/json")
                        .path("examples");
        ejemplos.forEach(
                e -> {
                    assertFalse(e.path("value").has("password"));
                    assertEquals("CLIENTE", e.path("value").path("rol").asText());
                });
    }
}
