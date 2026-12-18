package com.petsalud.backendpetsalud.config;

import io.swagger.v3.oas.models.PathItem.HttpMethod;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Catálogo declarativo de ejemplos: el contrato HTTP sigue siendo responsabilidad del controlador. */
final class EjemplosError {
    private record Regla(HttpMethod metodo, Predicate<String> ruta, Map<String, String> ejemplos) {}
    private static Regla exacta(HttpMethod metodo, String ruta, Map<String, String> ejemplos) {
        return new Regla(metodo, ruta::equals, ejemplos);
    }
    private static final List<Regla> REGLAS = List.of(
        exacta(HttpMethod.POST, "/api/citas", Map.of(
            "Fecha pasada", "La fecha de la cita es obligatoria y no puede estar en el pasado",
            "Rol inválido", "El usuario asignado debe tener rol VETERINARIO",
            "Horario ocupado", "El veterinario ya tiene una cita en ese horario")),
        new Regla(null, p -> p.endsWith("/canjes"), Map.of(
            "Saldo insuficiente", "Saldo de puntos insuficiente",
            "Cantidad inválida", "El canje requiere entre 1 y 10000 puntos")),
        new Regla(null, p -> p.endsWith("/estado"), Map.of("Estado inválido", "Estado de cita no permitido")),
        exacta(HttpMethod.POST, "/api/ventas", Map.of("Stock insuficiente", "Stock insuficiente para el producto 1")),
        new Regla(HttpMethod.POST, p -> p.startsWith("/api/mascotas"), Map.of("Propietario inexistente", "Propietario no encontrado")),
        exacta(HttpMethod.POST, "/api/expedientes", Map.of("Profesional inválido", "El usuario asignado debe tener rol VETERINARIO")),
        exacta(HttpMethod.POST, "/api/productos", Map.of("Nombre repetido", "El producto ya existe")),
        new Regla(HttpMethod.POST, p -> p.startsWith("/api/recompensas"), Map.of("Titular inexistente", "Usuario no encontrado"))
    );
    private EjemplosError() {}
    static Map<String, String> invalidos(HttpMethod metodo, String ruta) {
        Map<String, String> mensajes = new LinkedHashMap<>();
        mensajes.put("Solicitud inválida", "Solicitud mal formada");
        REGLAS.stream().filter(r -> (r.metodo() == null || r.metodo() == metodo) && r.ruta().test(ruta))
                .findFirst().ifPresent(r -> mensajes.putAll(r.ejemplos()));
        return mensajes;
    }
}
