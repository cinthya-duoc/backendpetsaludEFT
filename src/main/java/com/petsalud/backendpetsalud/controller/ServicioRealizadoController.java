package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.ServicioRealizadoRequest;
import com.petsalud.backendpetsalud.dto.ServicioRealizadoResponse;
import com.petsalud.backendpetsalud.entity.ServicioRealizado;
import com.petsalud.backendpetsalud.service.ServicioRealizadoService;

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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Registra atenciones y publica su historial con enlaces. El servicio conserva las validaciones, la
 * transacción y los puntos.
 */
@RestController
@RequestMapping("/api/servicios-realizados")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Servicios realizados", description = "Atenciones realizadas en citas completadas")
@ApiResponses({
    @ApiResponse(
            responseCode = "400",
            description =
                    "Datos inválidos, cita no completada o futura, servicio inactivo o duplicado",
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
            description = "Sin permiso por rol o propiedad de la cita",
            content =
                    @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class))),
    @ApiResponse(
            responseCode = "404",
            description = "Cita, servicio o atención no encontrados",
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
public class ServicioRealizadoController {

    private final ServicioRealizadoService servicio;

    public ServicioRealizadoController(ServicioRealizadoService servicio) {
        this.servicio = servicio;
    }

    @Operation(
            summary = "Registrar un servicio realizado",
            description =
                    """
VETERINARIO y ADMIN registran servicios en citas completadas cuya fecha ya llegó.
El servidor copia el precio del catálogo y obtiene al titular desde la mascota.
Atención y puntos se guardan en la misma transacción.
No admite repetir el mismo servicio en una cita.
""")
    @ApiResponse(
            responseCode = "201",
            description = "Atención registrada con enlaces y Location",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @PostMapping(consumes = "application/json", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ServicioRealizadoResponse>> registrar(
            @Valid @RequestBody ServicioRealizadoRequest solicitud) {
        ServicioRealizado guardado = servicio.registrar(solicitud.citaId(), solicitud.servicioId());
        return ResponseEntity.created(
                        linkTo(
                                        methodOn(ServicioRealizadoController.class)
                                                .obtenerPorId(guardado.getId()))
                                .toUri())
                .body(agregarEnlaces(guardado));
    }

    @Operation(
            summary = "Consultar una atención por identificador",
            description =
                    """
                    Consulta individual reservada a VETERINARIO y ADMIN.
                    CLIENTE consulta las atenciones mediante la ruta por cita.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Atención con importe histórico y enlaces",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ServicioRealizadoResponse>> obtenerPorId(
            @Parameter(example = "1") @PathVariable Long id) {
        return ResponseEntity.ok(agregarEnlaces(servicio.obtenerPorId(id)));
    }

    @Operation(
            summary = "Consultar los servicios realizados en una cita",
            description =
                    """
                    CLIENTE consulta citas de sus mascotas mediante la propiedad actual.
                    VETERINARIO y ADMIN pueden consultar cualquier cita.
                    Para CLIENTE una cita ajena o inexistente devuelve 403; para el personal,
                    una cita inexistente devuelve 404.
                    Sin atenciones conserva self y puede omitir _embedded.
                    El titular histórico de los puntos no cambia si cambia el propietario.
                    """)
    @ApiResponse(
            responseCode = "200",
            description = "Atenciones ordenadas por identificador",
            useReturnTypeSchema = true,
            content = @Content(mediaType = "application/hal+json"))
    @PreAuthorize(
            """
            hasAnyAuthority('VETERINARIO','ADMIN')
            or @propiedad.esDuenoDeCita(#citaId, authentication)
            """)
    @GetMapping(value = "/cita/{citaId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<ServicioRealizadoResponse>>> listarPorCita(
            @Parameter(example = "5") @PathVariable Long citaId) {
        List<EntityModel<ServicioRealizadoResponse>> modelos =
                servicio.listarPorCita(citaId).stream().map(this::agregarEnlaces).toList();
        return ResponseEntity.ok(
                CollectionModel.of(
                        modelos,
                        linkTo(methodOn(ServicioRealizadoController.class).listarPorCita(citaId))
                                .withSelfRel()));
    }

    private EntityModel<ServicioRealizadoResponse> agregarEnlaces(ServicioRealizado registro) {
        var respuesta = ServicioRealizadoResponse.desde(registro);
        var modelo =
                EntityModel.of(
                        respuesta,
                        linkTo(
                                        methodOn(ServicioClinicaController.class)
                                                .obtenerPorId(respuesta.servicioId()))
                                .withRel("servicio"),
                        linkTo(methodOn(CitaController.class).obtenerCitaPorId(respuesta.citaId()))
                                .withRel("cita"),
                        linkTo(
                                        methodOn(ServicioRealizadoController.class)
                                                .listarPorCita(respuesta.citaId()))
                                .withRel("servicios-cita"));

        // No ofrece a CLIENTE la ruta individual reservada al personal.
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion != null
                && autenticacion.getAuthorities().stream()
                        .anyMatch(
                                a ->
                                        a.getAuthority().equals("ADMIN")
                                                || a.getAuthority().equals("VETERINARIO"))) {
            modelo.add(
                    linkTo(
                                    methodOn(ServicioRealizadoController.class)
                                            .obtenerPorId(registro.getId()))
                            .withSelfRel());
        }
        return modelo;
    }
}
