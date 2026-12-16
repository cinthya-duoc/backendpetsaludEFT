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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Valida el contrato generado por la aplicación y permite exportarlo. La exportación es explícita:
 * -Dpetsalud.exportar-openapi=true. H2 y tareas desactivadas: no consulta ni modifica MySQL.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiEftContractTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;

    @Test
    void validaContratoEftYExportaSiSeSolicita() throws Exception {
        var respuesta =
                mvc.perform(
                                get("/v3/api-docs")
                                        .with(
                                                request -> {
                                                    // La exportación debe apuntar al puerto de
                                                    // desarrollo usado en Postman.
                                                    request.setServerPort(8080);
                                                    return request;
                                                }))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse();
        JsonNode doc = mapper.readTree(respuesta.getContentAsByteArray());
        assertEquals("EFT-1.0", doc.at("/info/version").asText());
        verificarReferencias(doc, doc);
        assertEquals("http://localhost:8080", doc.path("servers").get(0).path("url").asText());
        doc.path("paths")
                .forEach(
                        ruta ->
                                ruta.fields()
                                        .forEachRemaining(
                                                entrada -> {
                                                    if (List.of(
                                                                    "get", "post", "put", "delete",
                                                                    "patch")
                                                            .contains(entrada.getKey())) {
                                                        assertFalse(
                                                                entrada.getValue()
                                                                        .path("summary")
                                                                        .asText()
                                                                        .isBlank(),
                                                                "Falta resumen: "
                                                                        + entrada.getValue()
                                                                                .path("operationId")
                                                                                .asText());
                                                    }
                                                }));

        for (String ruta :
                List.of(
                        "/api/sucursales",
                        "/api/proveedores",
                        "/api/configuraciones-reposicion",
                        "/api/servicios-clinica",
                        "/api/servicios-realizados",
                        "/api/notificaciones/usuario/{usuarioId}",
                        "/api/vacunaciones/expediente/{expedienteId}",
                        "/api/resultados-laboratorio/expediente/{expedienteId}",
                        "/api/seguimientos-salud/expediente/{expedienteId}",
                        "/api/ventas")) {
            var op = doc.path("paths").path(ruta).path("post");
            assertFalse(op.isMissingNode(), ruta);
            assertFalse(op.path("security").isEmpty(), "Falta JWT: " + ruta);
            assertTrue(op.path("responses").has("201"), ruta);
            assertFalse(op.path("responses").has("200"), ruta);
            assertTrue(op.path("responses").path("201").path("headers").has("Location"), ruta);
        }

        for (String ruta :
                List.of(
                        "/api/reportes/productos-mas-vendidos",
                        "/api/reportes/tendencias-compras",
                        "/api/reportes/servicios-mas-demandados")) {
            var op = doc.path("paths").path(ruta).path("get");
            assertTrue(op.path("responses").has("200"), ruta);
            assertTrue(op.path("responses").has("403"), ruta);
            assertFalse(op.path("security").isEmpty(), ruta);
        }

        // La especificación no debe pedir ni exponer el stock histórico.
        assertFalse(doc.at("/components/schemas/Producto/properties").has("stock"));
        var venta = doc.path("paths").path("/api/ventas").path("post");
        assertTrue(venta.path("requestBody").path("required").asBoolean());
        String ref =
                venta.path("requestBody")
                        .path("content")
                        .path("application/json")
                        .path("schema")
                        .path("$ref")
                        .asText();
        assertTrue(ref.startsWith("#/"), "La venta debe utilizar un DTO");
        var esquema = doc.at(ref.substring(1));
        assertTrue(esquema.path("properties").has("sucursalId"));
        assertTrue(esquema.path("properties").has("detalles"));

        if (Boolean.getBoolean("petsalud.exportar-openapi")) {
            // No exporta credenciales ni respuestas obtenidas de la base real.
            Files.writeString(
                    Path.of("openapi.json"),
                    mapper.writerWithDefaultPrettyPrinter().writeValueAsString(doc) + "\n");
        }
    }

    private void verificarReferencias(JsonNode nodo, JsonNode raiz) {
        if (nodo.isObject()) {
            assertFalse(nodo.has("example") && nodo.has("examples"));
            if (nodo.path("$ref").asText().startsWith("#/")) {
                assertFalse(
                        raiz.at(nodo.path("$ref").asText().substring(1)).isMissingNode(),
                        nodo.path("$ref").asText());
            }
        }
        if (nodo.isContainerNode()) nodo.forEach(hijo -> verificarReferencias(hijo, raiz));
    }
}
