package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.ResultadoLaboratorioRequest;
import com.petsalud.backendpetsalud.entity.ResultadoLaboratorio;
import com.petsalud.backendpetsalud.service.ResultadoLaboratorioService;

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
 * Expone resultados clínicos con permisos por rol y propiedad. Las validaciones de negocio
 * permanecen en el servicio.
 */
@RestController
@RequestMapping("/api/resultados-laboratorio")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Resultados de laboratorio",
        description = "Resultados asociados al expediente de una mascota")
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
public class ResultadoLaboratorioController {

    private final ResultadoLaboratorioService servicio;

    public ResultadoLaboratorioController(ResultadoLaboratorioService servicio) {
        this.servicio = servicio;
    }

    @Operation(
            summary = "Registrar un resultado en un expediente",
            description =
                    """
                    VETERINARIO y ADMIN pueden registrar resultados.
                    Las fechas no pueden ser futuras.
                    El resultado debe ser del mismo día o posterior
                    a la toma de muestra.
                    El expediente identifica la mascota y el veterinario.
                    """)
    @ApiResponse(
            responseCode = "201",
            description = "Resultado registrado con enlaces y Location",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @PostMapping(
            value = "/expediente/{expedienteId}",
            consumes = "application/json",
            produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ResultadoLaboratorio>> registrar(
            @Parameter(description = "Expediente existente", example = "2") @PathVariable
                    Long expedienteId,
            @Valid @RequestBody ResultadoLaboratorioRequest solicitud) {
        ResultadoLaboratorio guardado = servicio.registrar(expedienteId, solicitud.toEntity());

        return ResponseEntity.created(
                        linkTo(
                                        methodOn(ResultadoLaboratorioController.class)
                                                .obtenerPorId(guardado.getId()))
                                .toUri())
                .body(agregarEnlaces(guardado));
    }

    @Operation(
            summary = "Consultar un resultado por identificador",
            description =
                    """
                    Consulta individual reservada a VETERINARIO y ADMIN.
                    CLIENTE consulta mediante el historial por mascota.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Resultado encontrado con enlaces",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ResultadoLaboratorio>> obtenerPorId(
            @Parameter(description = "Identificador del resultado", example = "1") @PathVariable
                    Long id) {
        return ResponseEntity.ok(agregarEnlaces(servicio.obtenerPorId(id)));
    }

    @Operation(
            summary = "Consultar resultados de una mascota",
            description =
                    """
                    CLIENTE consulta únicamente sus propias mascotas.
                    VETERINARIO y ADMIN pueden consultar cualquier mascota.
                    Para CLIENTE, una mascota ajena o inexistente produce 403.
                    Para el personal, una mascota inexistente produce 404.
                    Sin resultados devuelve 200 y conserva self.
                    Ordena por fecha del resultado e identificador descendentes.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Historial de resultados, posiblemente vacío",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize(
            """
            hasAnyAuthority('VETERINARIO','ADMIN')
            or @propiedad.esDuenoDeMascota(#mascotaId, authentication)
            """)
    @GetMapping(value = "/mascota/{mascotaId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<ResultadoLaboratorio>>> listarPorMascota(
            @Parameter(description = "Identificador de mascota", example = "9") @PathVariable
                    Long mascotaId) {
        List<EntityModel<ResultadoLaboratorio>> modelos =
                servicio.listarPorMascota(mascotaId).stream().map(this::agregarEnlaces).toList();

        return ResponseEntity.ok(
                CollectionModel.of(
                        modelos,
                        linkTo(
                                        methodOn(ResultadoLaboratorioController.class)
                                                .listarPorMascota(mascotaId))
                                .withSelfRel()));
    }

    private EntityModel<ResultadoLaboratorio> agregarEnlaces(ResultadoLaboratorio registro) {
        EntityModel<ResultadoLaboratorio> modelo = EntityModel.of(registro);

        // No ofrece al cliente una ruta individual reservada al personal.
        if (esPersonalClinico()) {
            modelo.add(
                    linkTo(
                                    methodOn(ResultadoLaboratorioController.class)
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
                                        methodOn(ResultadoLaboratorioController.class)
                                                .listarPorMascota(mascotaId))
                                .withRel("resultados-mascota"));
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
