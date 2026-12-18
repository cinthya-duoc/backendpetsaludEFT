package com.petsalud.backendpetsalud.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.Schema;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Completa la lectura del contrato sin cambiar las respuestas HTTP de la aplicación. */
@Configuration
public class OpenApiDetallesConfig {
    // Valores ilustrativos configurables para otros entornos; no cambian enlaces reales.
    @org.springframework.beans.factory.annotation.Value("${app.openapi.ejemplo-base-url:http://localhost:8080}")
    private String baseEjemplo;
    @org.springframework.beans.factory.annotation.Value("${app.openapi.ejemplo-fecha:2026-12-15}")
    private String fechaEjemplo;

    @Bean
    @Order(100)
    public OpenApiCustomizer parametrosYEjemplosDeRespuesta() {
        return api ->
                api.getPaths()
                        .forEach(
                                (ruta, detalle) ->
                                        detalle.readOperations()
                                                .forEach(
                                                        operacion -> {
                                                            if (operacion.getParameters() != null) {
                                                                operacion
                                                                        .getParameters()
                                                                        .forEach(
                                                                                parametro -> {
                                                                                    if (parametro
                                                                                                            .getDescription()
                                                                                                    == null
                                                                                            || parametro
                                                                                                    .getDescription()
                                                                                                    .isBlank()) {
                                                                                        parametro
                                                                                                .setDescription(
                                                                                                        describirParametro(
                                                                                                                ruta,
                                                                                                                parametro
                                                                                                                        .getName()));
                                                                                    }
                                                                                });
                                                            }
                                                            if (operacion.getResponses() == null)
                                                                return;
                                                            operacion
                                                                    .getResponses()
                                                                    .forEach(
                                                                            (codigo, respuesta) -> {
                                                                                if (respuesta
                                                                                                        .getContent()
                                                                                                == null
                                                                                        || !codigo
                                                                                                .startsWith(
                                                                                                        "2")
                                                                                        || "204"
                                                                                                .equals(
                                                                                                        codigo))
                                                                                    return;
                                                                                // Las cuentas y el
                                                                                // login utilizan
                                                                                // JSON
                                                                                // convencional.
                                                                                if (respuesta
                                                                                        .getContent()
                                                                                        .containsKey(
                                                                                                "*/*")) {
                                                                                    respuesta
                                                                                            .getContent()
                                                                                            .addMediaType(
                                                                                                    "application/json",
                                                                                                    respuesta
                                                                                                            .getContent()
                                                                                                            .remove(
                                                                                                                    "*/*"));
                                                                                }
                                                                                respuesta
                                                                                        .getContent()
                                                                                        .forEach(
                                                                                                (formato,
                                                                                                        contenido) -> {
                                                                                                    if (contenido
                                                                                                                            .getExample()
                                                                                                                    != null
                                                                                                            || contenido
                                                                                                                            .getExamples()
                                                                                                                    != null)
                                                                                                        return;
                                                                                                    if (contenido
                                                                                                                    .getSchema()
                                                                                                            == null) {
                                                                                                        throw new IllegalStateException(
                                                                                                                "Falta"
                                                                                                                    + " esquema"
                                                                                                                    + " de respuesta:"
                                                                                                                    + " "
                                                                                                                        + ruta);
                                                                                                    }
                                                                                                    // Son datos artificiales; no se exportan respuestas de la base real.
                                                                                                    Object
                                                                                                            cuerpo =
                                                                                                                    ejemplo(
                                                                                                                            contenido
                                                                                                                                    .getSchema(),
                                                                                                                            api,
                                                                                                                            rutaEjemplo(
                                                                                                                                    ruta),
                                                                                                                            0);
                                                                                                    contenido
                                                                                                            .addExamples(
                                                                                                                    "Respuesta"
                                                                                                                        + " ilustrativa",
                                                                                                                    new Example()
                                                                                                                            .description(
                                                                                                                                    "Datos"
                                                                                                                                        + " artificiales"
                                                                                                                                        + " para"
                                                                                                                                        + " explicar"
                                                                                                                                        + " la estructura."
                                                                                                                                        + " Los identificadores"
                                                                                                                                        + " son ilustrativos"
                                                                                                                                        + " y los"
                                                                                                                                        + " enlaces"
                                                                                                                                        + " dependen"
                                                                                                                                        + " del rol"
                                                                                                                                        + " autorizado.")
                                                                                                                            .value(
                                                                                                                                    cuerpo));
                                                                                                });
                                                                            });
                                                        }));
    }

    /** Documenta el formato que permite descubrir el método y los datos del canje. */
    @Bean
    @Order(200)
    public OpenApiCustomizer respuestaHalFormsCanje() {
        return api -> {
            var ruta = api.getPaths().get("/api/recompensas/{id}");
            if (ruta == null || ruta.getGet() == null) return;
            var respuesta = ruta.getGet().getResponses().get("200");
            if (respuesta == null || respuesta.getContent() == null) return;
            var media = new io.swagger.v3.oas.models.media.MediaType();
            media.setSchema(new io.swagger.v3.oas.models.media.ObjectSchema()
                    .description("Recurso con _links y _templates. Con saldo positivo, canjearPuntos indica POST, destino y campo puntos."));
            media.setExample(java.util.Map.of(
                    "id", 1, "puntos", 100,
                    "_links", java.util.Map.of("self", java.util.Map.of("href", baseEjemplo + "/api/recompensas/1")),
                    "_templates", java.util.Map.of("canjearPuntos", java.util.Map.of(
                            "method", "POST", "target", baseEjemplo + "/api/recompensas/1/canjes",
                            "properties", java.util.List.of(java.util.Map.of("name", "puntos", "required", true, "min", 1, "max", 10000))))));
            respuesta.getContent().addMediaType("application/prs.hal-forms+json", media);
        };
    }

    private String describirParametro(String ruta, String nombre) {
        if (!"id".equals(nombre))
            return "Identificador " + nombre + " utilizado para seleccionar el recurso";
        String recurso =
                ruta.contains("servicios-realizados")
                        ? "la atención realizada"
                        : ruta.contains("servicios-clinica")
                                ? "el servicio del catálogo"
                                : ruta.contains("notificaciones")
                                        ? "el aviso"
                                        : ruta.contains("usuarios")
                                                ? "la cuenta de usuario"
                                                : "el recurso";
        return "Identificador de " + recurso;
    }

    private String rutaEjemplo(String ruta) {
        String concreta =
                ruta.replace("{usuarioId}", "3")
                        .replace("{mascotaId}", "9")
                        .replace("{expedienteId}", "2")
                        .replaceAll("\\{[^}]+}", "1");
        return concreta.startsWith("/api/reportes/")
                ? concreta + "?desde=" + fechaEjemplo + "&hasta=" + fechaEjemplo
                : concreta;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private Object ejemplo(Schema esquema, OpenAPI api, String ruta, int profundidad) {
        if (profundidad > 12) return Map.of();
        if (esquema.get$ref() != null) {
            String nombre = esquema.get$ref().substring(esquema.get$ref().lastIndexOf('/') + 1);
            Schema resuelto = api.getComponents().getSchemas().get(nombre);
            if (resuelto == null) throw new IllegalStateException("Esquema inexistente: " + nombre);
            // Un elemento embebido enlaza a su recurso individual, no a la colección.
            if (profundidad > 0 && nombre.startsWith("EntityModel")) {
                ruta = rutaDelModelo(nombre.substring("EntityModel".length()), ruta);
            }
            Object muestra = ejemplo(resuelto, api, ruta, profundidad + 1);
            if (nombre.startsWith("EntityModel")
                    && ruta.startsWith("/api/reportes/")
                    && muestra instanceof Map mapa) {
                String relacion =
                        ruta.contains("servicios-mas-demandados")
                                ? "servicio"
                                : ruta.contains("tendencias-compras")
                                        ? "productos-del-dia"
                                        : "producto";
                String enlace =
                        "servicio".equals(relacion)
                                ? "/api/servicios-clinica/1"
                                : "producto".equals(relacion)
                                        ? "/api/productos/1"
                                        : "/api/reportes/productos-mas-vendidos?desde="
                                                + mapa.get("fecha")
                                                + "&hasta="
                                                + mapa.get("fecha");
                mapa.put(
                        "_links",
                        Map.of(relacion, Map.of("href", baseEjemplo + enlace)));
            }
            return muestra;
        }
        if (esquema.getExample() != null) {
            Object valor = esquema.getExample();
            // DateSchema puede convertir su ejemplo en java.util.Date;
            // al publicarlo debe seguir siendo una fecha ISO, sin hora.
            if ("date".equals(esquema.getFormat()) && valor instanceof java.util.Date fecha) {
                return fecha.toInstant().atZone(java.time.ZoneOffset.UTC).toLocalDate().toString();
            }
            return valor;
        }
        if (esquema.getEnum() != null && !esquema.getEnum().isEmpty())
            return esquema.getEnum().get(0);
        if (esquema.getItems() != null) {
            return List.of(ejemplo(esquema.getItems(), api, ruta, profundidad + 1));
        }
        if (esquema.getProperties() != null) {
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            final String destino = ruta;
            esquema.getProperties()
                    .forEach(
                            (clave, valor) -> {
                                Schema propiedad = (Schema) valor;
                                String campo = clave.toString();
                                // Las contraseñas son de escritura y nunca forman parte de las
                                // respuestas.
                                if (Boolean.TRUE.equals(propiedad.getWriteOnly())
                                        || "password".equals(campo)) return;
                                Object muestra =
                                        "_links".equals(campo)
                                                ? Map.of(
                                                        "self",
                                                        Map.of(
                                                                "href",
                                                                baseEjemplo + destino))
                                                : ejemplo(propiedad, api, destino, profundidad + 1);
                                if ("token".equals(campo)) muestra = "JWT_ILUSTRATIVO_NO_VALIDO";
                                if ("email".equals(campo)) muestra = "cliente@example.test";
                                if ("telefono".equals(campo)) muestra = "912345678";
                                if ("tipo".equals(campo) && destino.contains("notificaciones"))
                                    muestra = "Recordatorio";
                                if ("veterinario".equals(campo) && muestra instanceof Map mapa) {
                                    mapa.put("id", 4);
                                    mapa.put("rol", "VETERINARIO");
                                }
                                cuerpo.put(campo, muestra);
                            });
            return cuerpo;
        }
        if ("boolean".equals(esquema.getType())) return true;
        if ("integer".equals(esquema.getType()))
            return esquema.getMinimum() == null ? 1 : esquema.getMinimum();
        if ("number".equals(esquema.getType())) return new java.math.BigDecimal("1000.00");
        if ("date".equals(esquema.getFormat())) return fechaEjemplo;
        if ("date-time".equals(esquema.getFormat())) return fechaEjemplo + "T10:00:00";
        if ("email".equals(esquema.getFormat())) return "cliente@example.test";
        if ("uri".equals(esquema.getFormat())) return baseEjemplo + ruta;
        if (esquema.getAdditionalProperties() != null || "object".equals(esquema.getType()))
            return Map.of();
        return "Ejemplo";
    }

    private String rutaDelModelo(String modelo, String rutaActual) {
        String area =
                switch (modelo) {
                    case "Sucursal" -> "sucursales";
                    case "Mascota" -> "mascotas";
                    case "Cita" -> "citas";
                    case "ExpedienteMedico" -> "expedientes";
                    case "Producto" -> "productos";
                    case "Venta" -> "ventas";
                    case "Recompensa" -> "recompensas";
                    case "Proveedor" -> "proveedores";
                    case "PedidoReposicion" -> "pedidos-reposicion";
                    case "ConfiguracionReposicion" -> "configuraciones-reposicion";
                    case "RegistroVacunacion" -> "vacunaciones";
                    case "ResultadoLaboratorio" -> "resultados-laboratorio";
                    case "SeguimientoSalud" -> "seguimientos-salud";
                    case "ServicioClinica" -> "servicios-clinica";
                    case "ServicioRealizadoResponse" -> "servicios-realizados";
                    case "NotificacionResponse" -> "notificaciones";
                    case "InventarioSucursal" -> "sucursales/1/inventario";
                    default -> null;
                };
        // Los registros de reportes no tienen un endpoint individual propio.
        return area == null ? rutaActual : "/api/" + area + "/1";
    }
}
