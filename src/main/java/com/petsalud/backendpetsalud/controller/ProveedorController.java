package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.ProveedorRequest;
import com.petsalud.backendpetsalud.entity.Proveedor;
import com.petsalud.backendpetsalud.service.ProveedorService;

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
 * Gestión de proveedores mediante HTTP.
 *
 * <p>Todas las operaciones requieren ADMIN. El servicio valida y guarda; el controlador prepara la
 * respuesta.
 */
@RestController
@RequestMapping(value = "/api/proveedores", produces = MediaTypes.HAL_JSON_VALUE)
@PreAuthorize("hasAuthority('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Proveedores", description = "Registro y consulta de proveedores. Solo ADMIN.")
@ApiResponses({
    @ApiResponse(
            responseCode = "401",
            description = "Token ausente, inválido, vencido o revocado",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "403",
            description = "La operación requiere el rol ADMIN",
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
public class ProveedorController {

    private final ProveedorService proveedorService;

    public ProveedorController(ProveedorService proveedorService) {
        this.proveedorService = proveedorService;
    }

    @Operation(
            summary = "Registrar un proveedor",
            description =
                    "Solo ADMIN. Nombre, email y teléfono son "
                            + "obligatorios. El servicio normaliza el email "
                            + "y rechaza los contactos ya registrados.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "201",
                description = "Proveedor creado con enlaces y Location",
                useReturnTypeSchema = true),
        @ApiResponse(
                responseCode = "400",
                description = "Datos inválidos o email ya registrado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EntityModel<Proveedor>> registrarProveedor(
            @Valid @RequestBody ProveedorRequest solicitud) {
        Proveedor guardado = proveedorService.registrarProveedor(solicitud.toEntity());

        EntityModel<Proveedor> modelo = agregarEnlaces(guardado);

        // Location identifica dónde consultar el proveedor creado.
        URI ubicacion = modelo.getRequiredLink("self").toUri();

        return ResponseEntity.created(ubicacion).body(modelo);
    }

    @Operation(
            summary = "Listar proveedores",
            description =
                    "Solo ADMIN. Devuelve una colección HAL. "
                            + "Si no existen proveedores, conserva self.")
    @ApiResponse(
            responseCode = "200",
            description = "Colección de proveedores; puede estar vacía",
            useReturnTypeSchema = true)
    @GetMapping
    public ResponseEntity<CollectionModel<EntityModel<Proveedor>>> listarProveedores() {

        List<EntityModel<Proveedor>> proveedores =
                proveedorService.listarProveedores().stream().map(this::agregarEnlaces).toList();

        CollectionModel<EntityModel<Proveedor>> coleccion =
                CollectionModel.of(
                        proveedores,
                        linkTo(methodOn(ProveedorController.class).listarProveedores())
                                .withSelfRel());

        return ResponseEntity.ok(coleccion);
    }

    @Operation(
            summary = "Consultar un proveedor por su identificador",
            description = "Solo ADMIN. Si el proveedor no existe, " + "devuelve 404 sin cuerpo.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Proveedor encontrado con enlaces",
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
                description = "Proveedor no encontrado",
                content = @Content)
    })
    @GetMapping("/{id}")
    public ResponseEntity<EntityModel<Proveedor>> obtenerProveedorPorId(
            @Parameter(
                            description = "Identificador positivo del proveedor",
                            example = "1",
                            required = true)
                    @PathVariable
                    @Positive
                    Long id) {
        return proveedorService
                .obtenerProveedorPorId(id)
                .map(this::agregarEnlaces)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Añade enlaces al recurso y al listado de proveedores. Se construyen desde los métodos, sin
     * fijar servidor ni puerto.
     */
    private EntityModel<Proveedor> agregarEnlaces(Proveedor proveedor) {
        return EntityModel.of(
                proveedor,
                linkTo(methodOn(ProveedorController.class).obtenerProveedorPorId(proveedor.getId()))
                        .withSelfRel(),
                linkTo(methodOn(ProveedorController.class).listarProveedores())
                        .withRel("proveedores"));
    }
}
