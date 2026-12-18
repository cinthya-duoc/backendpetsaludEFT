package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.ServicioClinicaRequest;
import com.petsalud.backendpetsalud.entity.ServicioClinica;
import com.petsalud.backendpetsalud.service.ServicioClinicaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.hateoas.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Catálogo consultable por los tres roles. Las operaciones de administración requieren ADMIN. */
@RestController
@RequestMapping("/api/servicios-clinica")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Servicios de clínica", description = "Catálogo y precios de servicios")
@ApiResponses({
    @ApiResponse(
            responseCode = "400",
            description = "Datos inválidos o nombre duplicado",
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
            description = "Rol sin permiso para la operación",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "404",
            description = "Servicio no encontrado",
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
public class ServicioClinicaController {

    private final ServicioClinicaService servicio;

    public ServicioClinicaController(ServicioClinicaService servicio) {
        this.servicio = servicio;
    }

    @Operation(
            summary = "Registrar un servicio",
            description =
                    """
                    Exclusivo de ADMIN.
                    El nombre no debe estar registrado y el precio debe ser positivo.
                    El servidor crea el servicio activo.
                    """)
    @ApiResponse(
            responseCode = "201",
            description = "Servicio creado con enlaces y Location",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping(consumes = "application/json", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ServicioClinica>> registrar(
            @Valid @RequestBody ServicioClinicaRequest solicitud) {
        ServicioClinica guardado = servicio.registrar(solicitud.toEntity());
        return ResponseEntity.created(
                        linkTo(
                                        methodOn(ServicioClinicaController.class)
                                                .obtenerPorId(guardado.getId()))
                                .toUri())
                .body(agregarEnlaces(guardado));
    }

    @Operation(
            summary = "Consultar el catálogo activo",
            description =
                    """
                    Disponible para CLIENTE, VETERINARIO y ADMIN.
                    Ordena por nombre e identificador.
                    Sin resultados conserva self y puede omitir _embedded.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Catálogo de servicios activos",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('CLIENTE','VETERINARIO','ADMIN')")
    @GetMapping(produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<ServicioClinica>>> listarActivos() {
        List<EntityModel<ServicioClinica>> modelos =
                servicio.listarActivos().stream().map(this::agregarEnlaces).toList();

        return ResponseEntity.ok(
                CollectionModel.of(
                        modelos,
                        linkTo(methodOn(ServicioClinicaController.class).listarActivos())
                                .withSelfRel()));
    }

    @Operation(
            summary = "Consultar un servicio por identificador",
            description =
                    """
                    Disponible para los tres roles.
                    También permite consultar servicios inactivos
                    para conservar las referencias del historial.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Servicio encontrado con enlaces",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('CLIENTE','VETERINARIO','ADMIN')")
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ServicioClinica>> obtenerPorId(
            @Parameter(description = "Identificador del servicio", example = "1") @PathVariable
                    Long id) {
        return ResponseEntity.ok(agregarEnlaces(servicio.obtenerPorId(id)));
    }

    @Operation(
            summary = "Desactivar un servicio",
            description =
                    """
                    Exclusivo de ADMIN. No requiere cuerpo.
                    Conserva el servicio y sus atenciones anteriores.
                    Repetir la operación mantiene el estado inactivo.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Servicio inactivo con enlaces",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAuthority('ADMIN')")
    @PutMapping(value = "/{id}/desactivacion", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ServicioClinica>> desactivar(@PathVariable Long id) {
        return ResponseEntity.ok(agregarEnlaces(servicio.desactivar(id)));
    }

    private EntityModel<ServicioClinica> agregarEnlaces(ServicioClinica registro) {
        // Ofrece navegación de consulta disponible para los tres roles.
        return EntityModel.of(
                registro,
                linkTo(methodOn(ServicioClinicaController.class).obtenerPorId(registro.getId()))
                        .withSelfRel(),
                linkTo(methodOn(ServicioClinicaController.class).listarActivos())
                        .withRel("catalogo"));
    }
}
