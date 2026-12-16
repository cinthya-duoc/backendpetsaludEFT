package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.InventarioSucursalRequest;
import com.petsalud.backendpetsalud.entity.InventarioSucursal;
import com.petsalud.backendpetsalud.service.InventarioSucursalService;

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
import org.springframework.hateoas.Link;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

/**
 * Expone el inventario de productos de cada sede.
 *
 * <p>La sucursal se identifica en la ruta. Todos los métodos requieren el rol ADMIN.
 */
@RestController
@RequestMapping(
        value = "/api/sucursales/{sucursalId}/inventario",
        produces = MediaTypes.HAL_JSON_VALUE)
@PreAuthorize("hasAuthority('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Inventario por sucursal",
        description = "Administración de existencias por sede. Solo ADMIN.")
@ApiResponses({
    // Respuestas comunes a las operaciones de este controlador.
    @ApiResponse(
            responseCode = "400",
            description =
                    "Identificadores o cantidades inválidos. "
                            + "En el registro, también combinación duplicada.",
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
            description = "Sucursal, producto o inventario requerido " + "no encontrado",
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
public class InventarioSucursalController {

    private final InventarioSucursalService inventarioService;

    public InventarioSucursalController(InventarioSucursalService inventarioService) {
        this.inventarioService = inventarioService;
    }

    @Operation(
            summary = "Registrar existencias de un producto en una sede",
            description =
                    "Solo ADMIN. La sucursal y el producto deben "
                            + "existir y su combinación no debe estar registrada. "
                            + "Stock y umbral admiten valores entre 0 y 100000.")
    @ApiResponse(
            responseCode = "201",
            description =
                    "Inventario registrado con enlaces. "
                            + "Location identifica la consulta del recurso.",
            useReturnTypeSchema = true)
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EntityModel<InventarioSucursal>> registrarInventario(
            @Parameter(description = "Identificador de la sede", example = "1", required = true)
                    @PathVariable
                    @Positive
                    Long sucursalId,
            @Valid @RequestBody InventarioSucursalRequest solicitud) {

        /*
         * El servicio busca las entidades por sus identificadores.
         * El cliente no envía objetos completos de Sucursal o Producto.
         */
        InventarioSucursal guardado =
                inventarioService.registrarInventario(
                        sucursalId,
                        solicitud.productoId(),
                        solicitud.stock(),
                        solicitud.umbralReposicion());

        EntityModel<InventarioSucursal> modelo = agregarEnlaces(guardado);

        URI ubicacion = modelo.getRequiredLink("self").toUri();

        return ResponseEntity.created(ubicacion).body(modelo);
    }

    @Operation(
            summary = "Listar el inventario de una sucursal",
            description =
                    "Solo ADMIN. Una sede existente sin inventario "
                            + "devuelve una colección vacía con self. "
                            + "Una sede inexistente produce 404.")
    @ApiResponse(
            responseCode = "200",
            description = "Colección HAL de existencias de la sede",
            useReturnTypeSchema = true)
    @GetMapping
    public ResponseEntity<CollectionModel<EntityModel<InventarioSucursal>>> listarInventario(
            @Parameter(description = "Identificador de la sede", example = "1", required = true)
                    @PathVariable
                    @Positive
                    Long sucursalId) {

        List<InventarioSucursal> inventarios = inventarioService.listarPorSucursal(sucursalId);

        Link self =
                linkTo(methodOn(InventarioSucursalController.class).listarInventario(sucursalId))
                        .withSelfRel();

        return ResponseEntity.ok(crearColeccion(inventarios, self));
    }

    @Operation(
            summary = "Consultar un producto en el inventario de una sede",
            description =
                    "Solo ADMIN. Busca la combinación exacta de "
                            + "sucursal y producto. Si no existe, devuelve 404.")
    @ApiResponse(
            responseCode = "200",
            description = "Existencias encontradas con enlaces",
            useReturnTypeSchema = true)
    @GetMapping("/{productoId}")
    public ResponseEntity<EntityModel<InventarioSucursal>> obtenerInventario(
            @Parameter(description = "Identificador de la sede", example = "1", required = true)
                    @PathVariable
                    @Positive
                    Long sucursalId,
            @Parameter(description = "Identificador del producto", example = "1", required = true)
                    @PathVariable
                    @Positive
                    Long productoId) {

        InventarioSucursal inventario = inventarioService.obtenerInventario(sucursalId, productoId);

        return ResponseEntity.ok(agregarEnlaces(inventario));
    }

    @Operation(
            summary = "Consultar existencias bajo el umbral de reposición",
            description =
                    "Solo ADMIN. Compara el stock de cada producto "
                            + "con su propio umbral, dentro de la sede indicada. "
                            + "Si son iguales, no se considera bajo umbral. "
                            + "Esta consulta todavía no genera pedidos.")
    @ApiResponse(
            responseCode = "200",
            description = "Colección HAL; puede estar vacía",
            useReturnTypeSchema = true)
    @GetMapping("/bajo-umbral")
    public ResponseEntity<CollectionModel<EntityModel<InventarioSucursal>>> listarBajoUmbral(
            @Parameter(description = "Identificador de la sede", example = "1", required = true)
                    @PathVariable
                    @Positive
                    Long sucursalId) {

        List<InventarioSucursal> inventarios = inventarioService.listarBajoUmbral(sucursalId);

        // El self conserva la consulta específica de stock bajo.
        Link self =
                linkTo(methodOn(InventarioSucursalController.class).listarBajoUmbral(sucursalId))
                        .withSelfRel();

        return ResponseEntity.ok(crearColeccion(inventarios, self));
    }

    /**
     * Relaciona el registro con su sede, producto y listado.
     *
     * <p>El self usa sucursalId y productoId porque esa es la combinación identificada por nuestra
     * ruta de consulta.
     */
    private EntityModel<InventarioSucursal> agregarEnlaces(InventarioSucursal inventario) {
        Long sucursalId = inventario.getSucursal().getId();
        Long productoId = inventario.getProducto().getId();

        return EntityModel.of(
                inventario,
                linkTo(
                                methodOn(InventarioSucursalController.class)
                                        .obtenerInventario(sucursalId, productoId))
                        .withSelfRel(),
                linkTo(methodOn(InventarioSucursalController.class).listarInventario(sucursalId))
                        .withRel("inventario-sucursal"),
                linkTo(methodOn(SucursalController.class).obtenerSucursalPorId(sucursalId))
                        .withRel("sucursal"),
                linkTo(methodOn(ProductoController.class).obtenerProductoPorId(productoId))
                        .withRel("producto"));
    }

    /**
     * Reutiliza la conversión de los registros a modelos HAL. Una colección vacía conserva su
     * enlace self.
     */
    private CollectionModel<EntityModel<InventarioSucursal>> crearColeccion(
            List<InventarioSucursal> inventarios, Link self) {

        List<EntityModel<InventarioSucursal>> modelos =
                inventarios.stream().map(this::agregarEnlaces).toList();

        return CollectionModel.of(modelos, self);
    }
}
