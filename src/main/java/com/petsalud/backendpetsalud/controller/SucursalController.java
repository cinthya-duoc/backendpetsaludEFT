package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.SucursalRequest;
import com.petsalud.backendpetsalud.entity.Sucursal;
import com.petsalud.backendpetsalud.service.SucursalService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

/**
 * Recibe las solicitudes HTTP relacionadas con las sucursales.
 *
 * <p>Delega las reglas al servicio y devuelve representaciones HAL. Los enlaces se construyen desde
 * los métodos del controlador, sin escribir manualmente el servidor o el puerto.
 */
@RestController
@RequestMapping(value = "/api/sucursales", produces = MediaTypes.HAL_JSON_VALUE)
@Tag(name = "Sucursales", description = "Registro y consulta de las sedes de PetSalud")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses({
    // Respuestas comunes a las operaciones de este controlador.
    @ApiResponse(
            responseCode = "401",
            description = "Token ausente, inválido, vencido o revocado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "403",
            description = "El usuario no tiene permisos para la operación",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "406",
            description = "El encabezado Accept no admite HAL",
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
public class SucursalController {

    private final SucursalService sucursalService;

    // Spring proporciona el servicio mediante el constructor.
    public SucursalController(SucursalService sucursalService) {
        this.sucursalService = sucursalService;
    }

    @Operation(
            summary = "Registrar una sucursal",
            description =
                    "Solo ADMIN puede crear una sede. "
                            + "Nombre, dirección y ciudad son obligatorios. "
                            + "El servidor genera el identificador.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "201",
                description =
                        "Sucursal creada con enlaces. " + "Location identifica el nuevo recurso.",
                useReturnTypeSchema = true),
        @ApiResponse(
                responseCode = "400",
                description = "Datos obligatorios ausentes o inválidos",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "415",
                description = "El cuerpo debe enviarse como application/json",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EntityModel<Sucursal>> crearSucursal(
            @Valid @RequestBody SucursalRequest solicitud) {
        /*
         * El DTO se convierte en una entidad nueva.
         * El servicio valida y guarda la sucursal.
         */
        Sucursal guardada = sucursalService.crearSucursal(solicitud.toEntity());

        EntityModel<Sucursal> modelo = agregarEnlaces(guardada);

        // La dirección del recurso creado también viaja en Location.
        URI ubicacion = modelo.getRequiredLink("self").toUri();

        return ResponseEntity.created(ubicacion).body(modelo);
    }

    @Operation(
            summary = "Listar las sucursales",
            description =
                    "Disponible para CLIENTE, VETERINARIO y ADMIN. "
                            + "Devuelve una colección HAL con enlaces. "
                            + "Si no hay sucursales, conserva el enlace self.")
    @ApiResponse(
            responseCode = "200",
            description = "Colección de sucursales; puede estar vacía",
            useReturnTypeSchema = true)
    @PreAuthorize("hasAnyAuthority('CLIENTE','VETERINARIO','ADMIN')")
    @GetMapping
    public ResponseEntity<CollectionModel<EntityModel<Sucursal>>> listarSucursales() {

        List<EntityModel<Sucursal>> sucursales =
                sucursalService.listarSucursales().stream().map(this::agregarEnlaces).toList();

        /*
         * Cada elemento lleva sus propios enlaces.
         * La colección tiene además un self que permite consultarla.
         */
        CollectionModel<EntityModel<Sucursal>> coleccion =
                CollectionModel.of(
                        sucursales,
                        linkTo(methodOn(SucursalController.class).listarSucursales())
                                .withSelfRel());

        return ResponseEntity.ok(coleccion);
    }

    @Operation(
            summary = "Consultar una sucursal por su identificador",
            description =
                    "Disponible para CLIENTE, VETERINARIO y ADMIN. "
                            + "Devuelve la sede con enlaces a sí misma y al listado.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Sucursal encontrada con enlaces",
                useReturnTypeSchema = true),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador inválido o no positivo",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Sucursal no encontrada; respuesta sin cuerpo",
                content = @Content)
    })
    @PreAuthorize("hasAnyAuthority('CLIENTE','VETERINARIO','ADMIN')")
    @GetMapping("/{id}")
    public ResponseEntity<EntityModel<Sucursal>> obtenerSucursalPorId(
            @Parameter(
                            description = "Identificador positivo de la sucursal",
                            example = "1",
                            required = true)
                    @PathVariable
                    @Positive
                    Long id) {
        return sucursalService
                .obtenerSucursalPorId(id)
                .map(this::agregarEnlaces)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Centraliza los enlaces utilizados por los tres endpoints. Solo enlazamos rutas que ya
     * existen.
     */
    private EntityModel<Sucursal> agregarEnlaces(Sucursal sucursal) {
        return EntityModel.of(
                sucursal,
                linkTo(methodOn(SucursalController.class).obtenerSucursalPorId(sucursal.getId()))
                        .withSelfRel(),
                linkTo(methodOn(SucursalController.class).listarSucursales())
                        .withRel("sucursales"));
    }
}
