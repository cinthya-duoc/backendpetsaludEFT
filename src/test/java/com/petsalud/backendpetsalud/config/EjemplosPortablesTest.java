package com.petsalud.backendpetsalud.config;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.junit.jupiter.api.Test;

class EjemplosPortablesTest {
    @Test
    void personalizaAnotacionesSinAlterarFechasHistoricasNiDoblarEjemplosGenerados() throws Exception {
        var json = new ObjectMapper();
        var fijo = new Example().value("{\"href\":\"http://localhost:8080/api/citas/1\",\"fecha\":\"2026-12-10T10:00:00\",\"nacimiento\":\"2020-05-10\"}");
        var generado = new Example().description("Datos artificiales para explicar la estructura.").value(java.util.Map.of("fecha", "2027-02-01"));
        var media = new MediaType().addExamples("fijo", fijo).addExamples("generado", generado);
        var api = new OpenAPI().paths(new Paths().addPathItem("/api/citas", new PathItem().get(new Operation().responses(new ApiResponses().addApiResponse("200", new ApiResponse().content(new Content().addMediaType("application/json", media)))))));
        new EjemplosPortables(json, "https://api.ejemplo.cl", "2027-02-01").personalizarEjemplosFijos().customise(api);
        var resultado = json.readTree((String) fijo.getValue());
        assertEquals("https://api.ejemplo.cl/api/citas/1", resultado.get("href").asText());
        assertEquals("2027-02-01T10:00:00", resultado.get("fecha").asText());
        assertEquals("2020-05-10", resultado.get("nacimiento").asText());
        assertEquals("2027-02-01", ((java.util.Map<?, ?>) generado.getValue()).get("fecha"));
    }
}
