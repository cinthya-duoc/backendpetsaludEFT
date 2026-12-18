package com.petsalud.backendpetsalud.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Comprueba el OpenAPI completo servido por Spring con valores distintos a los de desarrollo. */
@SpringBootTest(properties = {"app.openapi.ejemplo-base-url=https://api.ejemplo.test", "app.openapi.ejemplo-fecha=2028-03-20", "app.openapi.ejemplo-instante=2028-03-20T12:00:00Z"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiConfiguracionPortableTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Test
    void ejemplosReflejanDireccionYFechasConfiguradas() throws Exception {
        var respuesta = mvc.perform(get("/v3/api-docs")).andReturn().getResponse();
        assertEquals(200, respuesta.getStatus());
        JsonNode doc = mapper.readTree(respuesta.getContentAsString());
        var halForms = doc.at("/paths/~1api~1recompensas~1{id}/get/responses/200/content/application~1prs.hal-forms+json/example");
        assertEquals("https://api.ejemplo.test/api/recompensas/1/canjes", halForms.at("/_templates/canjearPuntos/target").asText());
        var error = doc.at("/paths/~1api~1citas~1{id}/get/responses/404/content/application~1json/examples/Error 404/value/timestamp");
        assertEquals("2028-03-20T12:00:00Z", error.asText());
        // Ejemplo definido en CitaController: comprueba URL y desplazamiento de fecha reales.
        var cita = doc.at("/paths/~1api~1citas~1{id}/get/responses/200/content/application~1hal+json/examples/Cita con enlaces HATEOAS/value");
        assertEquals("https://api.ejemplo.test/api/citas/3", cita.at("/_links/self/href").asText());
        assertEquals("2028-04-30T10:00:00", cita.path("fechaHora").asText());
    }
}
