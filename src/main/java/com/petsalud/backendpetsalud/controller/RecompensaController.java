package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.entity.Recompensa;
import com.petsalud.backendpetsalud.hateoas.RecompensaModelAssembler;
import com.petsalud.backendpetsalud.service.RecompensaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/recompensas")
@Tag(
        name = "Recompensas",
        description = "Asignación administrativa de puntos y consultas por propiedad")
@SecurityRequirement(name = "bearerAuth")
public class RecompensaController {
    @Autowired private RecompensaService recompensaService;
    @Autowired private RecompensaModelAssembler recompensaModelAssembler;

    @Operation(
            summary = "Asignar una recompensa a un usuario",
            description =
                    "Operación exclusiva de ADMIN. El titular se indica en la ruta; el body incluye"
                        + " puntos y descripción. Los puntos son obligatorios entre 1 y 10000. La"
                        + " descripción es opcional, máximo 200 caracteres y sujeta al patrón"
                        + " permitido. El servicio asigna el usuario y la fecha. Usuario"
                        + " inexistente produce 400.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "201",
                headers =
                        @io.swagger.v3.oas.annotations.headers.Header(
                                name = "Location",
                                description = "URL del recurso creado",
                                schema = @Schema(type = "string", format = "uri")),
                description = "Recompensa con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con datos",
                                            description = "IDs ilustrativos y usuario ilustrativo.",
                                            value =
                                                    """
{
  "id": 1,
  "puntos": 100,
  "descripcion": "Compra de productos",
  "fecha": "2026-12-10T18:00:00",
  "usuario": {
    "id": 3,
    "email": "cliente@example.com",
    "nombre": "Usuario",
    "apellido": "Prueba",
    "telefono": "912345678",
    "direccion": "Calle Central 123",
    "rol": "CLIENTE"
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/recompensas/1"
    },
    "recompensas-usuario": {
      "href": "http://localhost:8080/api/recompensas/usuario/3"
    },
    "usuario": {
      "href": "http://localhost:8080/api/usuarios/3"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Parámetro mal formado o cuerpo inválido; puntos obligatorios de 1 a 10000"
                                + " y descripción opcional de hasta 200 caracteres",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Solicitud inválida",
  "path": "/api/recompensas/usuario/3"
}
"""))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente, inválido, vencido o revocado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Se requiere un token de acceso",
  "path": "/api/recompensas/usuario/3"
}
"""))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "El rol no tiene permiso o la recompensa o el titular no corresponden al"
                                + " solicitante",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos para este recurso",
  "path": "/api/recompensas/usuario/3"
}
"""))),
        @ApiResponse(
                responseCode = "406",
                description = "Accept no admite el formato HAL",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 406,
  "error": "Not Acceptable",
  "message": "Formato de respuesta no admitido. Revisa el encabezado Accept",
  "path": "/api/recompensas/usuario/3"
}
"""))),
        @ApiResponse(
                responseCode = "500",
                description = "Error interno inesperado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Error interno del servidor",
  "path": "/api/recompensas/usuario/3"
}
""")))
    })
    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping(value = "/usuario/{usuarioId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Recompensa>> agregarRecompensa(
            @Parameter(
                            description = "ID del usuario que recibirá la recompensa",
                            example = "3",
                            required = true)
                    @PathVariable
                    Long usuarioId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                            description = "Puntos obligatorios y descripción opcional",
                            required = true,
                            content =
                                    @Content(
                                            mediaType = "application/json",
                                            schema =
                                                    @Schema(
                                                            implementation =
                                                                    com.petsalud.backendpetsalud.dto
                                                                            .RecompensaAsignacionRequest
                                                                            .class),
                                            examples =
                                                    @ExampleObject(
                                                            value =
                                                                    """
{
  "puntos": 100,
  "descripcion": "Compra de productos"
}
""")))
                    @Valid
                    @RequestBody
                    com.petsalud.backendpetsalud.dto.RecompensaAsignacionRequest recompensa) {
        // El servicio conserva la asignación de puntos, titular y fecha.
        Recompensa nuevaRecompensa =
                recompensaService.agregarRecompensa(usuarioId, recompensa.toEntity());
        // La creación informa el recurso nuevo mediante 201 y Location.
        return ResponseEntity.created(
                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder
                                                .methodOn(RecompensaController.class)
                                                .obtenerRecompensaPorId(nuevaRecompensa.getId()))
                                .toUri())
                .body(recompensaModelAssembler.toModel(nuevaRecompensa));
    }

    @Operation(
            summary = "Consultar una recompensa por identificador",
            description =
                    "Un usuario autenticado consulta sus propias recompensas; ADMIN puede consultar"
                        + " cualquiera. Una recompensa ajena o inexistente produce 403 para quien"
                        + " no es ADMIN. ADMIN recibe 404 sin cuerpo si no existe. Los enlaces de"
                        + " destino mantienen sus permisos.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Recompensa con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con datos",
                                            description = "IDs ilustrativos y usuario ilustrativo.",
                                            value =
                                                    """
{
  "id": 1,
  "puntos": 100,
  "descripcion": "Compra de productos",
  "fecha": "2026-12-10T18:00:00",
  "usuario": {
    "id": 3,
    "email": "cliente@example.com",
    "nombre": "Usuario",
    "apellido": "Prueba",
    "telefono": "912345678",
    "direccion": "Calle Central 123",
    "rol": "CLIENTE"
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/recompensas/1"
    },
    "recompensas-usuario": {
      "href": "http://localhost:8080/api/recompensas/usuario/3"
    },
    "usuario": {
      "href": "http://localhost:8080/api/usuarios/3"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "404",
                description = "Recompensa inexistente consultada por ADMIN; sin cuerpo",
                content = @Content),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Parámetro mal formado o cuerpo inválido; puntos obligatorios de 1 a 10000"
                                + " y descripción opcional de hasta 200 caracteres",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Solicitud inválida",
  "path": "/api/recompensas/1"
}
"""))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente, inválido, vencido o revocado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Se requiere un token de acceso",
  "path": "/api/recompensas/1"
}
"""))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "El rol no tiene permiso o la recompensa o el titular no corresponden al"
                                + " solicitante",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos para este recurso",
  "path": "/api/recompensas/1"
}
"""))),
        @ApiResponse(
                responseCode = "406",
                description = "Accept no admite el formato HAL",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 406,
  "error": "Not Acceptable",
  "message": "Formato de respuesta no admitido. Revisa el encabezado Accept",
  "path": "/api/recompensas/1"
}
"""))),
        @ApiResponse(
                responseCode = "500",
                description = "Error interno inesperado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Error interno del servidor",
  "path": "/api/recompensas/1"
}
""")))
    })
    @PreAuthorize("hasAuthority('ADMIN') or @propiedad.esDuenoDeRecompensa(#id, authentication)")
    @GetMapping(value = "/{id}", produces = {MediaTypes.HAL_JSON_VALUE, "application/prs.hal-forms+json"})
    public ResponseEntity<EntityModel<Recompensa>> obtenerRecompensaPorId(
            @Parameter(description = "ID de la recompensa", example = "1", required = true)
                    @PathVariable
                    Long id) {
        // Conservamos la consulta y el 404 sin cuerpo para el perfil autorizado.
        return recompensaService
                .obtenerRecompensaPorId(id)
                .map(recompensaModelAssembler::toModel)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(
            summary = "Consultar las recompensas de un usuario",
            description =
                    "Un usuario autenticado consulta su propio ID; ADMIN puede consultar otros"
                        + " titulares. La colección HAL conserva self y puede omitir _embedded si"
                        + " está vacía. El servicio no verifica previamente la existencia del"
                        + " usuario del filtro.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección de recompensas con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con datos",
                                            description = "IDs ilustrativos y usuario ilustrativo.",
                                            value =
                                                    """
{
  "_embedded": {
    "recompensas": [
      {
        "id": 1,
        "puntos": 100,
        "descripcion": "Compra de productos",
        "fecha": "2026-12-10T18:00:00",
        "usuario": {
          "id": 3,
          "email": "cliente@example.com",
          "nombre": "Usuario",
          "apellido": "Prueba",
          "telefono": "912345678",
          "direccion": "Calle Central 123",
          "rol": "CLIENTE"
        },
        "_links": {
          "self": {
            "href": "http://localhost:8080/api/recompensas/1"
          },
          "recompensas-usuario": {
            "href": "http://localhost:8080/api/recompensas/usuario/3"
          },
          "usuario": {
            "href": "http://localhost:8080/api/usuarios/3"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/recompensas/usuario/3"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin recompensas",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/recompensas/usuario/3"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Parámetro mal formado o cuerpo inválido; puntos obligatorios de 1 a 10000"
                                + " y descripción opcional de hasta 200 caracteres",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Solicitud inválida",
  "path": "/api/recompensas/usuario/3"
}
"""))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente, inválido, vencido o revocado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Se requiere un token de acceso",
  "path": "/api/recompensas/usuario/3"
}
"""))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "El rol no tiene permiso o la recompensa o el titular no corresponden al"
                                + " solicitante",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos para este recurso",
  "path": "/api/recompensas/usuario/3"
}
"""))),
        @ApiResponse(
                responseCode = "406",
                description = "Accept no admite el formato HAL",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 406,
  "error": "Not Acceptable",
  "message": "Formato de respuesta no admitido. Revisa el encabezado Accept",
  "path": "/api/recompensas/usuario/3"
}
"""))),
        @ApiResponse(
                responseCode = "500",
                description = "Error interno inesperado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Error interno del servidor",
  "path": "/api/recompensas/usuario/3"
}
""")))
    })
    @PreAuthorize("hasAuthority('ADMIN') or @propiedad.esUsuario(#usuarioId, authentication)")
    @GetMapping(value = "/usuario/{usuarioId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<Recompensa>>> listarRecompensasPorUsuario(
            @Parameter(
                            description = "ID del titular cuyas recompensas se consultan",
                            example = "3",
                            required = true)
                    @PathVariable
                    Long usuarioId) {
        List<EntityModel<Recompensa>> modelos =
                recompensaService.listarRecompensasPorUsuario(usuarioId).stream()
                        .map(recompensaModelAssembler::toModel)
                        .toList();
        // self conserva el titular usado en la consulta, incluso sin resultados.
        return ResponseEntity.ok(
                CollectionModel.of(
                        modelos,
                        linkTo(
                                        methodOn(RecompensaController.class)
                                                .listarRecompensasPorUsuario(usuarioId))
                                .withSelfRel()));
    }

    @Operation(
            summary = "Eliminar una recompensa",
            description =
                    "Eliminación física de recompensas manuales, exclusiva de ADMIN. Devuelve 204"
                        + " sin contenido y 404 si no existe. Las recompensas automáticas de ventas"
                        + " y servicios se conservan para impedir una nueva asignación; intentar"
                        + " eliminarlas devuelve 400. Sus puntos pueden canjearse.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "El recurso que se intenta eliminar no existe",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "204",
                description = "Eliminación procesada sin cuerpo ni enlaces",
                content = @Content),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Identificador inválido o intento de eliminar una recompensa automática",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Solicitud inválida",
  "path": "/api/recompensas/1"
}
"""))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente, inválido, vencido o revocado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Se requiere un token de acceso",
  "path": "/api/recompensas/1"
}
"""))),
        @ApiResponse(
                responseCode = "403",
                description =
                        "El rol no tiene permiso o la recompensa o el titular no corresponden al"
                                + " solicitante",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos para este recurso",
  "path": "/api/recompensas/1"
}
"""))),
        @ApiResponse(
                responseCode = "500",
                description = "Error interno inesperado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T18:00:00Z",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Error interno del servidor",
  "path": "/api/recompensas/1"
}
""")))
    })
    @PreAuthorize("hasAuthority('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarRecompensa(
            @Parameter(
                            description = "ID de la recompensa que se eliminará",
                            example = "1",
                            required = true)
                    @PathVariable
                    Long id) {
        // Un 204 no devuelve cuerpo JSON ni enlaces HATEOAS.
        recompensaService.eliminarRecompensa(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Canjear puntos de una recompensa",
            description =
                    "El titular o ADMIN puede descontar puntos de una recompensa. La cantidad debe"
                        + " ser positiva y no superar el saldo. El servidor bloquea el registro"
                        + " durante la transacción. Devuelve el saldo restante; no crea un"
                        + " comprobante independiente. Repetir la solicitud ejecuta otro canje.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Canje aplicado y saldo restante con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{"id":1,"puntos":60,"descripcion":"Compra de productos","fecha":"2026-12-10T18:00:00","usuario":{"id":3,"email":"cliente@example.com","nombre":"Usuario","apellido":"Prueba","telefono":"912345678","direccion":"Calle Central 123","rol":"CLIENTE"},"_links":{"self":{"href":"http://localhost:8080/api/recompensas/1"},"canjear":{"href":"http://localhost:8080/api/recompensas/1/canjes"},"recompensas-usuario":{"href":"http://localhost:8080/api/recompensas/usuario/3"},"usuario":{"href":"http://localhost:8080/api/usuarios/3"}}}
"""))),
        @ApiResponse(
                responseCode = "400",
                description = "Cantidad inválida o saldo insuficiente",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "401",
                description = "Token ausente o inválido",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "403",
                description = "Recompensa ajena o inexistente para el titular",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Recompensa inexistente para ADMIN",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "406",
                description = "Accept no admite HAL",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "500",
                description = "Error interno",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('ADMIN') or @propiedad.esDuenoDeRecompensa(#id, authentication)")
    @PostMapping(value = "/{id}/canjes", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Recompensa>> canjearPuntos(
            @Parameter(
                            description = "Recompensa cuyo saldo se descontará",
                            example = "1",
                            required = true)
                    @PathVariable
                    Long id,
            @Valid @RequestBody com.petsalud.backendpetsalud.dto.CanjeRecompensaRequest solicitud) {
        return ResponseEntity.ok(
                recompensaModelAssembler.toModel(
                        recompensaService.canjearPuntos(id, solicitud.puntos())));
    }
}
