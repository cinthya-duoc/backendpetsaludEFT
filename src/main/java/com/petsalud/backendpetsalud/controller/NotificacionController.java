package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.*;
import com.petsalud.backendpetsalud.entity.Notificacion;
import com.petsalud.backendpetsalud.service.NotificacionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.hateoas.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Avisos internos con autorización por destinatario y navegación HAL. */
@RestController
@RequestMapping("/api/notificaciones")
@Tag(
        name = "Notificaciones",
        description = "Promociones, adopción, eventos y recordatorios internos")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
    @ApiResponse(
            responseCode = "400",
            description = "Datos inválidos o intento de eliminar un aviso automático",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "401",
            description = "Token ausente, inválido, vencido o revocado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "403",
            description = "Sin permiso por rol o destinatario",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "404",
            description = "Usuario o notificación no encontrados; GET individual sin cuerpo",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "406",
            description = "Accept no admite el formato HAL",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "500",
            description = "Error interno inesperado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class)))
})
public class NotificacionController {
    private final NotificacionService servicio;

    public NotificacionController(NotificacionService servicio) {
        this.servicio = servicio;
    }

    @Operation(
            summary = "Enviar un aviso interno a un usuario",
            description =
                    """
                    Exclusivo de ADMIN. Tipos: Promoción, Adopción, Evento y Recordatorio.
                    El servidor asigna destinatario, fecha y estado no leído.
                    No envía correos ni mensajes externos.
                    """)
    @ApiResponse(
            responseCode = "201",
            description = "Aviso creado con Location y enlaces",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping(
            value = "/usuario/{usuarioId}",
            consumes = "application/json",
            produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<NotificacionResponse>> enviarNotificacion(
            @PathVariable Long usuarioId, @Valid @RequestBody NotificacionRequest solicitud) {
        var aviso = servicio.enviarNotificacion(usuarioId, solicitud.toEntity());
        return ResponseEntity.created(
                        linkTo(
                                        methodOn(NotificacionController.class)
                                                .obtenerNotificacionPorId(aviso.getId()))
                                .toUri())
                .body(modelo(aviso));
    }

    @Operation(
            summary = "Consultar un aviso",
            description = "ADMIN o destinatario. Para otros usuarios responde 403.")
    @ApiResponse(
            responseCode = "200",
            description = "Aviso con enlaces",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @ApiResponse(
            responseCode = "404",
            description = "Aviso inexistente para ADMIN; sin cuerpo",
            content = @Content)
    @PreAuthorize("hasAuthority('ADMIN') or @propiedad.esDuenoDeNotificacion(#id, authentication)")
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<NotificacionResponse>> obtenerNotificacionPorId(
            @PathVariable Long id) {
        return servicio.obtenerNotificacionPorId(id)
                .map(this::modelo)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(
            summary = "Consultar los avisos de un usuario",
            description =
                    """
ADMIN o el propio destinatario. Sin avisos conserva self y puede omitir _embedded.
Incluye avisos manuales y recordatorios automáticos.
""")
    @ApiResponse(
            responseCode = "200",
            description = "Colección de avisos",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAuthority('ADMIN') or @propiedad.esUsuario(#usuarioId, authentication)")
    @GetMapping(value = "/usuario/{usuarioId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<NotificacionResponse>>>
            listarNotificacionesPorUsuario(@PathVariable Long usuarioId) {
        return ResponseEntity.ok(
                CollectionModel.of(
                        modelos(servicio.listarNotificacionesPorUsuario(usuarioId)),
                        linkTo(
                                        methodOn(NotificacionController.class)
                                                .listarNotificacionesPorUsuario(usuarioId))
                                .withSelfRel()));
    }

    @Operation(
            summary = "Consultar avisos no leídos",
            description = "ADMIN o el propio destinatario.")
    @ApiResponse(
            responseCode = "200",
            description = "Colección de avisos pendientes",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAuthority('ADMIN') or @propiedad.esUsuario(#usuarioId, authentication)")
    @GetMapping(value = "/usuario/{usuarioId}/no-leidas", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<NotificacionResponse>>>
            listarNotificacionesNoLeidas(@PathVariable Long usuarioId) {
        return ResponseEntity.ok(
                CollectionModel.of(
                        modelos(servicio.listarNotificacionesNoLeidas(usuarioId)),
                        linkTo(
                                        methodOn(NotificacionController.class)
                                                .listarNotificacionesNoLeidas(usuarioId))
                                .withSelfRel()));
    }

    @Operation(
            summary = "Marcar un aviso como leído",
            description = "ADMIN o destinatario. No requiere cuerpo.")
    @ApiResponse(responseCode = "204", description = "Aviso leído; sin cuerpo", content = @Content)
    @PreAuthorize("hasAuthority('ADMIN') or @propiedad.esDuenoDeNotificacion(#id, authentication)")
    @PutMapping("/{id}/leida")
    public ResponseEntity<Void> marcarComoLeida(@PathVariable Long id) {
        servicio.marcarComoLeida(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Eliminar un aviso manual",
            description =
                    """
                    Exclusivo de ADMIN. Los recordatorios automáticos se conservan
                    para evitar su regeneración; pueden marcarse como leídos.
                    """)
    @ApiResponse(
            responseCode = "204",
            description = "Aviso manual eliminado; sin cuerpo",
            content = @Content)
    @PreAuthorize("hasAuthority('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarNotificacion(@PathVariable Long id) {
        servicio.eliminarNotificacion(id);
        return ResponseEntity.noContent().build();
    }

    private List<EntityModel<NotificacionResponse>> modelos(List<Notificacion> avisos) {
        return avisos.stream().map(this::modelo).toList();
    }

    private EntityModel<NotificacionResponse> modelo(Notificacion aviso) {
        return EntityModel.of(
                NotificacionResponse.desde(aviso),
                linkTo(
                                methodOn(NotificacionController.class)
                                        .obtenerNotificacionPorId(aviso.getId()))
                        .withSelfRel(),
                linkTo(
                                methodOn(NotificacionController.class)
                                        .listarNotificacionesPorUsuario(aviso.getUsuario().getId()))
                        .withRel("avisos-usuario"));
    }
}
