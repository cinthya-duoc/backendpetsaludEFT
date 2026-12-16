package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.RegistroVacunacionRequest;
import com.petsalud.backendpetsalud.entity.RegistroVacunacion;
import com.petsalud.backendpetsalud.service.RegistroVacunacionService;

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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Publica el historial de vacunas con autorización por rol y propiedad. */
@RestController
@RequestMapping("/api/vacunaciones")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Vacunaciones", description = "Registro e historial de vacunas de las mascotas")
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
public class RegistroVacunacionController {

    private final RegistroVacunacionService servicio;

    public RegistroVacunacionController(RegistroVacunacionService servicio) {
        this.servicio = servicio;
    }

    @Operation(
            summary = "Registrar una vacuna en un expediente",
            description =
                    """
                    VETERINARIO y ADMIN pueden registrar vacunas.
                    El expediente identifica la mascota y el veterinario.
                    La aplicación no puede ser futura y la próxima dosis,
                    cuando se informa, debe ser posterior a la aplicación.
                    """)
    @ApiResponse(
            responseCode = "201",
            description = "Vacunación registrada con enlaces y Location",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @PostMapping(
            value = "/expediente/{expedienteId}",
            consumes = "application/json",
            produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<RegistroVacunacion>> registrar(
            @Parameter(description = "Expediente existente", example = "2") @PathVariable
                    Long expedienteId,
            @Valid @RequestBody RegistroVacunacionRequest solicitud) {
        RegistroVacunacion guardada = servicio.registrar(expedienteId, solicitud.toEntity());

        return ResponseEntity.created(
                        linkTo(
                                        methodOn(RegistroVacunacionController.class)
                                                .obtenerPorId(guardada.getId()))
                                .toUri())
                .body(agregarEnlaces(guardada));
    }

    @Operation(
            summary = "Consultar una vacunación por identificador",
            description =
                    """
                    Consulta individual reservada a VETERINARIO y ADMIN.
                    CLIENTE consulta el historial mediante la ruta por mascota.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Vacunación encontrada con enlaces",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<RegistroVacunacion>> obtenerPorId(
            @Parameter(description = "Identificador de vacunación", example = "1") @PathVariable
                    Long id) {
        return ResponseEntity.ok(agregarEnlaces(servicio.obtenerPorId(id)));
    }

    @Operation(
            summary = "Consultar las vacunas de una mascota",
            description =
                    """
                    CLIENTE consulta únicamente sus propias mascotas.
                    VETERINARIO y ADMIN pueden consultar cualquier mascota.
                    Para CLIENTE, una mascota ajena o inexistente produce 403.
                    Para el personal, una mascota inexistente produce 404.
                    Sin vacunas devuelve 200 y conserva el enlace self.
                    Ordena por fecha de aplicación e identificador descendentes.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Historial de vacunaciones, posiblemente vacío",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize(
            """
            hasAnyAuthority('VETERINARIO','ADMIN')
            or @propiedad.esDuenoDeMascota(#mascotaId, authentication)
            """)
    @GetMapping(value = "/mascota/{mascotaId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<RegistroVacunacion>>> listarPorMascota(
            @Parameter(description = "Identificador de mascota", example = "9") @PathVariable
                    Long mascotaId) {
        List<EntityModel<RegistroVacunacion>> modelos =
                servicio.listarPorMascota(mascotaId).stream().map(this::agregarEnlaces).toList();

        return ResponseEntity.ok(
                CollectionModel.of(
                        modelos,
                        linkTo(
                                        methodOn(RegistroVacunacionController.class)
                                                .listarPorMascota(mascotaId))
                                .withSelfRel()));
    }

    private EntityModel<RegistroVacunacion> agregarEnlaces(RegistroVacunacion registro) {
        EntityModel<RegistroVacunacion> modelo = EntityModel.of(registro);

        /*
         * El cliente puede leer el historial de su mascota,
         * pero no recibe enlaces a operaciones individuales del personal.
         */
        if (esPersonalClinico()) {
            modelo.add(
                    linkTo(
                                    methodOn(RegistroVacunacionController.class)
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
                                        methodOn(RegistroVacunacionController.class)
                                                .listarPorMascota(mascotaId))
                                .withRel("vacunas-mascota"));
            }
        }

        return modelo;
    }

    private boolean esPersonalClinico() {
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();

        return autenticacion != null
                && autenticacion.getAuthorities().stream()
                        .anyMatch(
                                permiso ->
                                        permiso.getAuthority().equals("VETERINARIO")
                                                || permiso.getAuthority().equals("ADMIN"));
    }
}
