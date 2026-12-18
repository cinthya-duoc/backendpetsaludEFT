package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ConfiguracionReposicionRequest;
import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.entity.ConfiguracionReposicion;
import com.petsalud.backendpetsalud.service.ConfiguracionReposicionService;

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
 * Expone las reglas de abastecimiento mediante HTTP.
 *
 * <p>Todas las operaciones requieren ADMIN. Registrar una configuración no genera un pedido ni
 * aumenta stock.
 */
@RestController
@RequestMapping(value = "/api/configuraciones-reposicion", produces = MediaTypes.HAL_JSON_VALUE)
@PreAuthorize("hasAuthority('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Configuración de reposición",
        description = "Proveedor y cantidad de reposición por inventario")
@ApiResponses({
    @ApiResponse(
            responseCode = "400",
            description = "Datos inválidos o inventario ya configurado",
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
            description = "La operación requiere el rol ADMIN",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "404",
            description = "Recurso requerido no encontrado",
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
public class ConfiguracionReposicionController {

    private final ConfiguracionReposicionService configuracionService;

    public ConfiguracionReposicionController(ConfiguracionReposicionService configuracionService) {
        this.configuracionService = configuracionService;
    }

    @Operation(
            summary = "Registrar una configuración de reposición",
            description =
                    "Solo ADMIN. El inventario y el proveedor deben "
                            + "existir. Se permite una configuración por inventario. "
                            + "La cantidad debe estar entre 1 y 100000.")
    @ApiResponse(
            responseCode = "201",
            description = "Configuración creada con enlaces y Location",
            useReturnTypeSchema = true)
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EntityModel<ConfiguracionReposicion>> registrarConfiguracion(
            @Valid @RequestBody ConfiguracionReposicionRequest solicitud) {

        ConfiguracionReposicion guardada =
                configuracionService.registrarConfiguracion(
                        solicitud.inventarioId(),
                        solicitud.proveedorId(),
                        solicitud.cantidadReposicion());

        EntityModel<ConfiguracionReposicion> modelo = agregarEnlaces(guardada);

        // La consulta del nuevo recurso se identifica por su inventario.
        URI ubicacion = modelo.getRequiredLink("self").toUri();

        return ResponseEntity.created(ubicacion).body(modelo);
    }

    @Operation(
            summary = "Consultar la configuración de un inventario",
            description =
                    "Solo ADMIN. Recibe el ID interno del inventario. "
                            + "Si no tiene configuración, devuelve 404.")
    @ApiResponse(
            responseCode = "200",
            description = "Configuración encontrada con enlaces",
            useReturnTypeSchema = true)
    @GetMapping("/inventario/{inventarioId}")
    public ResponseEntity<EntityModel<ConfiguracionReposicion>> obtenerPorInventario(
            @Parameter(description = "ID interno del inventario", example = "10", required = true)
                    @PathVariable
                    @Positive
                    Long inventarioId) {

        ConfiguracionReposicion configuracion =
                configuracionService.obtenerPorInventario(inventarioId);

        return ResponseEntity.ok(agregarEnlaces(configuracion));
    }

    @Operation(
            summary = "Listar configuraciones de una sucursal",
            description =
                    "Solo ADMIN. Si la sede existe pero no tiene "
                            + "configuraciones, devuelve una colección vacía "
                            + "con self. Una sede inexistente produce 404.")
    @ApiResponse(
            responseCode = "200",
            description = "Colección HAL de configuraciones",
            useReturnTypeSchema = true)
    @GetMapping("/sucursal/{sucursalId}")
    public ResponseEntity<CollectionModel<EntityModel<ConfiguracionReposicion>>> listarPorSucursal(
            @Parameter(description = "Identificador de la sede", example = "1", required = true)
                    @PathVariable
                    @Positive
                    Long sucursalId) {

        List<EntityModel<ConfiguracionReposicion>> modelos =
                configuracionService.listarPorSucursal(sucursalId).stream()
                        .map(this::agregarEnlaces)
                        .toList();

        CollectionModel<EntityModel<ConfiguracionReposicion>> coleccion =
                CollectionModel.of(
                        modelos,
                        linkTo(
                                        methodOn(ConfiguracionReposicionController.class)
                                                .listarPorSucursal(sucursalId))
                                .withSelfRel());

        return ResponseEntity.ok(coleccion);
    }

    /**
     * Permite navegar a la configuración, al inventario, al proveedor y a las configuraciones de la
     * misma sede.
     */
    private EntityModel<ConfiguracionReposicion> agregarEnlaces(
            ConfiguracionReposicion configuracion) {
        Long inventarioId = configuracion.getInventario().getId();

        Long sucursalId = configuracion.getInventario().getSucursal().getId();

        Long productoId = configuracion.getInventario().getProducto().getId();

        Long proveedorId = configuracion.getProveedor().getId();

        return EntityModel.of(
                configuracion,
                linkTo(
                                methodOn(ConfiguracionReposicionController.class)
                                        .obtenerPorInventario(inventarioId))
                        .withSelfRel(),
                linkTo(
                                methodOn(InventarioSucursalController.class)
                                        .obtenerInventario(sucursalId, productoId))
                        .withRel("inventario"),
                linkTo(methodOn(ProveedorController.class).obtenerProveedorPorId(proveedorId))
                        .withRel("proveedor"),
                linkTo(
                                methodOn(ConfiguracionReposicionController.class)
                                        .listarPorSucursal(sucursalId))
                        .withRel("configuraciones-sucursal"));
    }
}
