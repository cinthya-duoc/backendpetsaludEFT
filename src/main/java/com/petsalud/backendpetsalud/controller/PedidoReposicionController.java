package com.petsalud.backendpetsalud.controller;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.entity.EstadoPedidoReposicion;
import com.petsalud.backendpetsalud.entity.PedidoReposicion;
import com.petsalud.backendpetsalud.service.PedidoReposicionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.constraints.Positive;

import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

/**
 * Expone consultas y acciones sobre pedidos de reposición.
 *
 * <p>Todas las operaciones requieren ADMIN. Las decisiones y cambios de stock pertenecen al
 * servicio.
 */
@RestController
@RequestMapping(value = "/api/pedidos-reposicion", produces = MediaTypes.HAL_JSON_VALUE)
@PreAuthorize("hasAuthority('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Pedidos de reposición",
        description = "Generación, consulta, recepción y cancelación. Solo ADMIN.")
@ApiResponses({
    @ApiResponse(
            responseCode = "400",
            description =
                    "Identificador inválido, estado no permitido "
                            + "o recepción que excede el stock máximo",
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
            description = "Pedido, inventario o sucursal no encontrado",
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
public class PedidoReposicionController {

    private final PedidoReposicionService pedidoService;

    public PedidoReposicionController(PedidoReposicionService pedidoService) {
        this.pedidoService = pedidoService;
    }

    @Operation(
            summary = "Evaluar la generación de un pedido",
            description =
                    "Solo ADMIN. No recibe body. Genera un pedido "
                            + "si el stock está bajo el umbral, existe configuración "
                            + "y no hay otro pendiente. No aumenta el stock ni "
                            + "envía comunicaciones externas al proveedor.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "201",
                description = "Pedido generado con enlaces y Location",
                useReturnTypeSchema = true),
        @ApiResponse(
                responseCode = "204",
                description =
                        "No se generó un pedido: stock suficiente, "
                                + "configuración ausente o pedido pendiente existente",
                content = @Content)
    })
    @PostMapping("/inventario/{inventarioId}")
    public ResponseEntity<EntityModel<PedidoReposicion>> generarPedido(
            @Parameter(description = "ID interno del inventario", example = "10", required = true)
                    @PathVariable
                    @Positive
                    Long inventarioId) {
        /*
         * Optional.empty indica que no corresponde generar.
         * No significa que el inventario sea inexistente:
         * ese caso produce una excepción y se traduce a 404.
         */
        return pedidoService
                .generarSiEsNecesario(inventarioId)
                .map(
                        pedido -> {
                            EntityModel<PedidoReposicion> modelo = agregarEnlaces(pedido);

                            URI ubicacion = modelo.getRequiredLink("self").toUri();

                            return ResponseEntity.created(ubicacion).body(modelo);
                        })
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Operation(
            summary = "Consultar un pedido de reposición",
            description =
                    "Solo ADMIN. Devuelve el estado, los datos "
                            + "solicitados y los enlaces disponibles.")
    @ApiResponse(
            responseCode = "200",
            description = "Pedido encontrado con enlaces",
            useReturnTypeSchema = true)
    @GetMapping("/{id}")
    public ResponseEntity<EntityModel<PedidoReposicion>> obtenerPedido(
            @Parameter(description = "Identificador del pedido", example = "1", required = true)
                    @PathVariable
                    @Positive
                    Long id) {
        return ResponseEntity.ok(agregarEnlaces(pedidoService.obtenerPedidoPorId(id)));
    }

    @Operation(
            summary = "Consultar el historial de pedidos de una sucursal",
            description =
                    "Solo ADMIN. Devuelve primero los pedidos "
                            + "más recientes. Una sede existente sin pedidos "
                            + "devuelve una colección vacía con self.")
    @ApiResponse(
            responseCode = "200",
            description = "Colección HAL de pedidos",
            useReturnTypeSchema = true)
    @GetMapping("/sucursal/{sucursalId}")
    public ResponseEntity<CollectionModel<EntityModel<PedidoReposicion>>> listarPorSucursal(
            @Parameter(description = "Identificador de la sede", example = "1", required = true)
                    @PathVariable
                    @Positive
                    Long sucursalId) {

        List<EntityModel<PedidoReposicion>> modelos =
                pedidoService.listarPorSucursal(sucursalId).stream()
                        .map(this::agregarEnlaces)
                        .toList();

        CollectionModel<EntityModel<PedidoReposicion>> coleccion =
                CollectionModel.of(
                        modelos,
                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder
                                                .methodOn(PedidoReposicionController.class)
                                                .listarPorSucursal(sucursalId))
                                .withSelfRel());

        return ResponseEntity.ok(coleccion);
    }

    @Operation(
            summary = "Confirmar la recepción de un pedido",
            description =
                    "Solo ADMIN. No recibe body. Si el pedido está "
                            + "pendiente, suma sus unidades al inventario y cambia "
                            + "a RECIBIDO en una misma transacción. Rechaza pedidos "
                            + "ya procesados y recepciones que superen 100000 unidades.")
    @ApiResponse(
            responseCode = "200",
            description = "Pedido recibido y stock actualizado",
            useReturnTypeSchema = true)
    @PostMapping("/{id}/recepcion")
    public ResponseEntity<EntityModel<PedidoReposicion>> recibirPedido(
            @Parameter(
                            description = "Identificador del pedido pendiente",
                            example = "1",
                            required = true)
                    @PathVariable
                    @Positive
                    Long id) {
        return ResponseEntity.ok(agregarEnlaces(pedidoService.recibirPedido(id)));
    }

    @Operation(
            summary = "Cancelar un pedido pendiente",
            description =
                    "Solo ADMIN. No recibe body. Cambia a CANCELADO "
                            + "sin incorporar unidades al inventario. "
                            + "Rechaza pedidos ya recibidos o cancelados.")
    @ApiResponse(
            responseCode = "200",
            description = "Pedido cancelado sin modificar el stock",
            useReturnTypeSchema = true)
    @PostMapping("/{id}/cancelacion")
    public ResponseEntity<EntityModel<PedidoReposicion>> cancelarPedido(
            @Parameter(
                            description = "Identificador del pedido pendiente",
                            example = "1",
                            required = true)
                    @PathVariable
                    @Positive
                    Long id) {
        return ResponseEntity.ok(agregarEnlaces(pedidoService.cancelarPedido(id)));
    }

    /**
     * Añade enlaces de consulta y acciones según el estado. Los destinos de recibir y cancelar
     * requieren POST.
     */
    private EntityModel<PedidoReposicion> agregarEnlaces(PedidoReposicion pedido) {
        Long sucursalId = pedido.getInventario().getSucursal().getId();

        Long productoId = pedido.getInventario().getProducto().getId();

        Long proveedorId = pedido.getProveedor().getId();

        EntityModel<PedidoReposicion> modelo = EntityModel.of(pedido);

        modelo.add(
                org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn(
                                                PedidoReposicionController.class)
                                        .obtenerPedido(pedido.getId()))
                        .withSelfRel());

        modelo.add(
                org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn(
                                                InventarioSucursalController.class)
                                        .obtenerInventario(sucursalId, productoId))
                        .withRel("inventario"));

        modelo.add(
                org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn(
                                                ProveedorController.class)
                                        .obtenerProveedorPorId(proveedorId))
                        .withRel("proveedor"));

        modelo.add(
                org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn(
                                                PedidoReposicionController.class)
                                        .listarPorSucursal(sucursalId))
                        .withRel("pedidos-sucursal"));

        /*
         * Ocultamos acciones que ya no corresponden al estado.
         * La seguridad y las reglas del servicio siguen siendo
         * necesarias aunque alguien invoque la ruta directamente.
         */
        if (pedido.getEstado() == EstadoPedidoReposicion.PENDIENTE) {
            modelo.add(
                    org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                    org.springframework.hateoas.server.mvc.WebMvcLinkBuilder
                                            .methodOn(PedidoReposicionController.class)
                                            .recibirPedido(pedido.getId()))
                            .withRel("recibir"));

            modelo.add(
                    org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                    org.springframework.hateoas.server.mvc.WebMvcLinkBuilder
                                            .methodOn(PedidoReposicionController.class)
                                            .cancelarPedido(pedido.getId()))
                            .withRel("cancelar"));
        }

        return modelo;
    }
}
