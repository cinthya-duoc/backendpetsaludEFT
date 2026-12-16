package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.SeguimientoSaludRequest;
import com.petsalud.backendpetsalud.entity.SeguimientoSalud;
import com.petsalud.backendpetsalud.service.SeguimientoSaludService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Expone programaciones de salud con autorización por rol y propiedad. No reserva citas ni registra
 * atenciones realizadas.
 */
@RestController
@RequestMapping("/api/seguimientos-salud")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Seguimientos de salud",
        description = "Programación de controles médicos y desparasitaciones")
@ApiResponses({
    @ApiResponse(
            responseCode = "400",
            description = "Datos, fechas o identificadores inválidos",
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
            description = "Sin permiso por rol o propiedad de la mascota",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "404",
            description = "Recurso solicitado no encontrado",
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
public class SeguimientoSaludController {

    private final SeguimientoSaludService servicio;

    public SeguimientoSaludController(SeguimientoSaludService servicio) {
        this.servicio = servicio;
    }

    @Operation(
            summary = "Programar un seguimiento de salud",
            description =
                    """
                    VETERINARIO y ADMIN pueden programar controles
                    y desparasitaciones para una mascota mediante su expediente.
                    La fecha debe ser igual o posterior a hoy.
                    Esta operación no reserva una cita ni confirma una atención.
                    """)
    @ApiResponse(
            responseCode = "201",
            description = "Seguimiento registrado con enlaces y Location",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @PostMapping(
            value = "/expediente/{expedienteId}",
            consumes = "application/json",
            produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<SeguimientoSalud>> registrar(
            @Parameter(description = "Expediente existente", example = "2") @PathVariable
                    Long expedienteId,
            @Valid @RequestBody SeguimientoSaludRequest solicitud) {
        SeguimientoSalud guardado = servicio.registrar(expedienteId, solicitud.toEntity());

        return ResponseEntity.created(
                        linkTo(
                                        methodOn(SeguimientoSaludController.class)
                                                .obtenerPorId(guardado.getId()))
                                .toUri())
                .body(agregarEnlaces(guardado));
    }

    @Operation(
            summary = "Consultar un seguimiento por identificador",
            description =
                    """
                    Consulta individual reservada a VETERINARIO y ADMIN.
                    Permite consultar también seguimientos cuya fecha ya pasó.
                    CLIENTE utiliza la consulta por mascota.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Seguimiento encontrado con enlaces",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<SeguimientoSalud>> obtenerPorId(
            @Parameter(description = "Identificador de seguimiento", example = "1") @PathVariable
                    Long id) {
        return ResponseEntity.ok(agregarEnlaces(servicio.obtenerPorId(id)));
    }

    @Operation(
            summary = "Consultar los seguimientos de una mascota",
            description =
                    """
                    CLIENTE consulta únicamente sus propias mascotas.
                    VETERINARIO y ADMIN pueden consultar cualquier mascota.
                    Para CLIENTE, una mascota ajena o inexistente produce 403.
                    Para el personal, una mascota inexistente produce 404.
                    Incluye programaciones futuras y vencidas.
                    Ordena por fecha e identificador ascendentes.
                    Sin resultados conserva self y puede omitir _embedded.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Colección de seguimientos, posiblemente vacía",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize(
            """
            hasAnyAuthority('VETERINARIO','ADMIN')
            or @propiedad.esDuenoDeMascota(#mascotaId, authentication)
            """)
    @GetMapping(value = "/mascota/{mascotaId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<SeguimientoSalud>>> listarPorMascota(
            @Parameter(description = "Identificador de mascota", example = "9") @PathVariable
                    Long mascotaId) {
        List<EntityModel<SeguimientoSalud>> modelos =
                servicio.listarPorMascota(mascotaId).stream().map(this::agregarEnlaces).toList();

        return ResponseEntity.ok(
                CollectionModel.of(
                        modelos,
                        linkTo(
                                        methodOn(SeguimientoSaludController.class)
                                                .listarPorMascota(mascotaId))
                                .withSelfRel()));
    }

    private EntityModel<SeguimientoSalud> agregarEnlaces(SeguimientoSalud registro) {
        EntityModel<SeguimientoSalud> modelo = EntityModel.of(registro);

        // Solo el personal recibe enlaces a la consulta individual.
        if (esPersonalClinico()) {
            modelo.add(
                    linkTo(
                                    methodOn(SeguimientoSaludController.class)
                                            .obtenerPorId(registro.getId()))
                            .withSelfRel());
        }

        var expediente = registro.getExpediente();

        if (expediente != null && expediente.getMascota() != null) {
            Long mascotaId = expediente.getMascota().getId();

            if (mascotaId != null) {
                modelo.add(
                        linkTo(methodOn(MascotaController.class).obtenerMascotaPorId(mascotaId))
                                .withRel("mascota"));

                modelo.add(
                        linkTo(
                                        methodOn(SeguimientoSaludController.class)
                                                .listarPorMascota(mascotaId))
                                .withRel("seguimientos-mascota"));
            }
        }

        return modelo;
    }

    private boolean esPersonalClinico() {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();

        return autenticacion != null
                && autenticacion.getAuthorities().stream()
                        .anyMatch(
                                permiso ->
                                        permiso.getAuthority().equals("VETERINARIO")
                                                || permiso.getAuthority().equals("ADMIN"));
    }
}
