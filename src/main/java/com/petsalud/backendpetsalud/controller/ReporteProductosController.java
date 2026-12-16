package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.ProductoVendidoResponse;
import com.petsalud.backendpetsalud.dto.TendenciaCompraResponse;
import com.petsalud.backendpetsalud.service.ReporteProductosService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Expone el reporte sin trasladar cálculos ni consultas al controlador. */
@RestController
@RequestMapping("/api/reportes")
@PreAuthorize("hasAuthority('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Reportes", description = "Análisis de ventas reservado a ADMIN")
public class ReporteProductosController {

    private final ReporteProductosService servicio;

    public ReporteProductosController(ReporteProductosService servicio) {
        this.servicio = servicio;
    }

    @Operation(
            summary = "Consultar los productos más vendidos",
            description =
                    """
                    Acceso exclusivo de ADMIN.
                    Incluye ambos días del período.
                    Permite filtrar por sucursal; si se omite,
                    considera todas las sucursales.
                    Ordena por unidades vendidas, de mayor a menor.
                    Utiliza subtotales históricos.
                    Excluye ventas antiguas sin detalles.
                    Sin resultados devuelve 200 y el enlace self;
                    la colección HAL puede omitir _embedded.
                    """)
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Reporte con enlaces a los productos",
                useReturnTypeSchema = true,
                content = @Content(mediaType = "application/hal+json")),
        @ApiResponse(
                responseCode = "400",
                description =
                        """
                        Fechas ausentes, formato inválido,
                        período inválido o identificador no positivo
                        """,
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
                description = "El usuario no tiene el rol ADMIN",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "La sucursal indicada no existe",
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
    @GetMapping(value = "/productos-mas-vendidos", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<ProductoVendidoResponse>>> consultar(
            @Parameter(description = "Primer día incluido", example = "2026-12-01", required = true)
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate desde,
            @Parameter(description = "Último día incluido", example = "2026-12-31", required = true)
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate hasta,
            @Parameter(description = "Sucursal opcional; omitir para todas", example = "1")
                    @RequestParam(required = false)
                    Long sucursalId) {
        List<EntityModel<ProductoVendidoResponse>> modelos =
                servicio.consultar(desde, hasta, sucursalId).stream()
                        .map(ProductoVendidoResponse::desde)
                        .map(
                                resumen ->
                                        EntityModel.of(
                                                resumen,
                                                // Navega al producto que originó el resumen.
                                                linkTo(
                                                                methodOn(ProductoController.class)
                                                                        .obtenerProductoPorId(
                                                                                resumen
                                                                                        .productoId()))
                                                        .withRel("producto")))
                        .toList();

        /*
         * Conserva las fechas y el filtro utilizados.
         * El enlace self existe incluso cuando no hay resultados.
         */
        var self =
                linkTo(
                                methodOn(ReporteProductosController.class)
                                        .consultar(desde, hasta, sucursalId))
                        .withSelfRel()
                        // Elimina variables opcionales pendientes cuando no hay filtro.
                        .expand();

        return ResponseEntity.ok(CollectionModel.of(modelos, self));
    }

    @Operation(
            summary = "Consultar la tendencia diaria de compras",
            description =
                    """
                    Acceso exclusivo de ADMIN.
                    Incluye ambos días del período y permite filtrar por sucursal.
                    Cuenta cada venta una sola vez aunque tenga varios productos.
                    Suma unidades y subtotales históricos.
                    Devuelve únicamente días con compras.
                    Excluye ventas antiguas sin detalles.
                    Sin resultados conserva self y puede omitir _embedded.
                    """)
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Tendencias ordenadas cronológicamente",
                useReturnTypeSchema = true,
                content = @Content(mediaType = "application/hal+json")),
        @ApiResponse(
                responseCode = "400",
                description = "Fechas o identificador de sucursal inválidos",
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
                description = "El usuario no tiene el rol ADMIN",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "La sucursal indicada no existe",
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
    @GetMapping(value = "/tendencias-compras", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<TendenciaCompraResponse>>> consultarTendencia(
            @Parameter(description = "Primer día incluido", example = "2026-12-01", required = true)
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate desde,
            @Parameter(description = "Último día incluido", example = "2026-12-31", required = true)
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate hasta,
            @Parameter(description = "Sucursal opcional; omitir para todas", example = "1")
                    @RequestParam(required = false)
                    Long sucursalId) {
        List<EntityModel<TendenciaCompraResponse>> modelos =
                servicio.consultarTendencia(desde, hasta, sucursalId).stream()
                        .map(TendenciaCompraResponse::desde)
                        .map(
                                resumen ->
                                        EntityModel.of(
                                                resumen,
                                                /*
                                                 * Permite consultar qué productos se vendieron
                                                 * durante ese día, conservando la sucursal.
                                                 */
                                                linkTo(
                                                                methodOn(
                                                                                ReporteProductosController
                                                                                        .class)
                                                                        .consultar(
                                                                                resumen.fecha(),
                                                                                resumen.fecha(),
                                                                                sucursalId))
                                                        .withRel("productos-del-dia")
                                                        .expand()))
                        .toList();

        // Construye una dirección concreta incluso sin filtro de sucursal.
        var self =
                linkTo(
                                methodOn(ReporteProductosController.class)
                                        .consultarTendencia(desde, hasta, sucursalId))
                        .withSelfRel()
                        .expand();

        return ResponseEntity.ok(CollectionModel.of(modelos, self));
    }
}
