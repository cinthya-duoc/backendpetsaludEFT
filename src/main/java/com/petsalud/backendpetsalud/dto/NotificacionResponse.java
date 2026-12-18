package com.petsalud.backendpetsalud.dto;

import com.petsalud.backendpetsalud.entity.Notificacion;

import org.springframework.hateoas.server.core.Relation;

import java.time.LocalDateTime;

/** Expone el aviso sin incluir la cuenta ni información de contacto. */
@Relation(itemRelation = "notificacion", collectionRelation = "notificaciones")
public record NotificacionResponse(
        Long id, String mensaje, String tipo, LocalDateTime fecha, Boolean leida) {
    public static NotificacionResponse desde(Notificacion aviso) {
        return new NotificacionResponse(
                aviso.getId(),
                aviso.getMensaje(),
                aviso.getTipo(),
                aviso.getFecha(),
                aviso.getLeida());
    }
}
