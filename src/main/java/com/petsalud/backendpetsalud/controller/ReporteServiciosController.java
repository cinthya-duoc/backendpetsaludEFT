package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.ServicioDemandadoResponse;
import com.petsalud.backendpetsalud.service.ReporteServiciosService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.hateoas.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Reporte general: las citas actuales no identifican una sucursal. */
@RestController
@RequestMapping("/api/reportes")
@PreAuthorize("hasAuthority('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Reportes", description = "Análisis reservado a ADMIN")
public class ReporteServiciosController {

    private final ReporteServiciosService servicio;

    public ReporteServiciosController(ReporteServiciosService servicio) {
        this.servicio = servicio;
    }

    @Operation(
            summary = "Consultar los servicios más demandados",
            description =
                    """
                    Exclusivo de ADMIN. Incluye ambos días del período.
                    Utiliza la fecha de atención, no la fecha de registro.
                    Ordena por cantidad realizada descendente y resuelve empates por ID.
                    Suma los importes históricos e incluye servicios ahora inactivos.
                    Reporte general sin filtro de sucursal: las citas no registran sede.
                    Sin resultados conserva self y puede omitir _embedded.
                    """)
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Demanda de servicios con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Sin atenciones",
                                                value =
                                                        """
{"_links":{"self":{"href":"http://localhost:8080/api/reportes/servicios-mas-demandados?desde=2026-11-01&hasta=2026-11-30"}}}
"""))),
        @ApiResponse(
                responseCode = "400",
                description = "Fechas ausentes, formato o período inválidos",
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
                description = "El usuario no tiene rol ADMIN",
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
    @GetMapping(value = "/servicios-mas-demandados", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<ServicioDemandadoResponse>>> consultar(
            @Parameter(description = "Primer día incluido", example = "2026-11-01", required = true)
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate desde,
            @Parameter(description = "Último día incluido", example = "2026-11-30", required = true)
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate hasta) {
        List<EntityModel<ServicioDemandadoResponse>> modelos =
                servicio.consultar(desde, hasta).stream()
                        .map(ServicioDemandadoResponse::desde)
                        .map(
                                resumen ->
                                        EntityModel.of(
                                                resumen,
                                                linkTo(
                                                                methodOn(
                                                                                ServicioClinicaController
                                                                                        .class)
                                                                        .obtenerPorId(
                                                                                resumen
                                                                                        .servicioId()))
                                                        .withRel("servicio")))
                        .toList();

        // Conserva el período utilizado incluso si la colección está vacía.
        return ResponseEntity.ok(
                CollectionModel.of(
                        modelos,
                        linkTo(methodOn(ReporteServiciosController.class).consultar(desde, hasta))
                                .withSelfRel()));
    }
}
