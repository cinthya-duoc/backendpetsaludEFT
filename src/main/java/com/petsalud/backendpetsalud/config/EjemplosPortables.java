package com.petsalud.backendpetsalud.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.MediaType;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.regex.Pattern;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

/** Ajusta los datos ilustrativos de anotaciones; nunca modifica respuestas ni enlaces reales. */
@Configuration
public class EjemplosPortables {
    private static final Pattern FECHA = Pattern.compile("(?<!\\d)(202[6-9]-\\d{2}-\\d{2})(?!\\d)");
    private final ObjectMapper mapper;
    private final String base;
    private final long desplazamientoDias;
    public EjemplosPortables(ObjectMapper mapper,
            @Value("${app.openapi.ejemplo-base-url:http://localhost:8080}") String base,
            @Value("${app.openapi.ejemplo-fecha:2026-12-15}") String fecha) {
        this.mapper = mapper;
        this.base = base.replaceAll("/$", "");
        this.desplazamientoDias = ChronoUnit.DAYS.between(LocalDate.of(2026, 12, 10), LocalDate.parse(fecha));
    }
    @Bean
    @Order(300)
    public OpenApiCustomizer personalizarEjemplosFijos() {
        return api -> api.getPaths().values().forEach(item -> item.readOperations().forEach(op -> {
            if (op.getParameters() != null) op.getParameters().forEach(p -> {
                if (p.getExample() != null) p.setExample(ajustar(p.getExample()));
                if (p.getExamples() != null) p.getExamples().values().forEach(this::ajustarEjemplo);
            });
            if (op.getRequestBody() != null && op.getRequestBody().getContent() != null)
                op.getRequestBody().getContent().values().forEach(this::ajustarMedia);
            if (op.getResponses() != null) op.getResponses().values().forEach(r -> {
                if (r.getContent() != null) r.getContent().values().forEach(this::ajustarMedia);
            });
        }));
    }
    private void ajustarMedia(MediaType media) {
        if (media.getExample() != null) media.setExample(ajustar(media.getExample()));
        if (media.getExamples() != null) media.getExamples().values().forEach(this::ajustarEjemplo);
    }
    private void ajustarEjemplo(Example e) {
        // Los ejemplos generados ya emplean la configuración; no desplazar su fecha dos veces.
        String descripcion = e.getDescription();
        if (descripcion != null && (descripcion.startsWith("Datos artificiales")
                || descripcion.startsWith("Ejemplo de una causa posible"))) return;
        if (e.getValue() != null) e.setValue(ajustar(e.getValue()));
    }
    private Object ajustar(Object valor) {
        // Los ejemplos de @ExampleObject llegan a veces como texto JSON y otras como mapas.
        if (valor instanceof String texto) {
            try { return mapper.writeValueAsString(recorrer(mapper.readTree(texto))); }
            catch (Exception noEsJson) { return reemplazar(texto); }
        }
        return mapper.convertValue(recorrer(mapper.valueToTree(valor)), Object.class);
    }
    private JsonNode recorrer(JsonNode nodo) {
        if (nodo == null) return null;
        if (nodo.isTextual()) return TextNode.valueOf(reemplazar(nodo.textValue()));
        if (nodo instanceof ObjectNode objeto) {
            objeto.properties().forEach(e -> objeto.set(e.getKey(), recorrer(e.getValue())));
        } else if (nodo instanceof ArrayNode lista) {
            for (int i = 0; i < lista.size(); i++) lista.set(i, recorrer(lista.get(i)));
        }
        return nodo;
    }
    private String reemplazar(String texto) {
        String valor = texto.replace("http://localhost:8080", base);
        // Desplaza fechas de escenarios, preservando diferencias y fechas de nacimiento históricas.
        return FECHA.matcher(valor).replaceAll(m -> {
            try { return LocalDate.parse(m.group(1)).plusDays(desplazamientoDias).toString(); }
            catch (java.time.DateTimeException ex) { return m.group(); }
        });
    }
}
