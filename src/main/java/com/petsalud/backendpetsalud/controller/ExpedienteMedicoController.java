package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.dto.ExpedienteActualizacionRequest;
import com.petsalud.backendpetsalud.entity.ExpedienteMedico;
import com.petsalud.backendpetsalud.hateoas.ExpedienteMedicoModelAssembler;
import com.petsalud.backendpetsalud.service.ExpedienteMedicoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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
@RequestMapping("/api/expedientes")
// Agrupa la documentación clínica y declara la autenticación JWT.
@Tag(
        name = "Expedientes médicos",
        description = "Registros clínicos e historial médico de las mascotas")
@SecurityRequirement(name = "bearerAuth")
public class ExpedienteMedicoController {

    @Autowired private ExpedienteMedicoService expedienteMedicoService;
    @Autowired private ExpedienteMedicoModelAssembler expedienteMedicoModelAssembler;

    @Operation(
            summary = "Crear un registro en el expediente médico",
            description =
                    "Disponible para VETERINARIO y ADMIN. mascotaId y veterinarioId se envían por"
                        + " query. El profesional asignado debe tener rol VETERINARIO. El body"
                        + " contiene descripción, diagnóstico y tratamiento. El servidor asigna la"
                        + " fecha y devuelve el registro con enlaces.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "201",
                headers =
                        @io.swagger.v3.oas.annotations.headers.Header(
                                name = "Location",
                                description = "URL del recurso creado",
                                schema = @Schema(type = "string", format = "uri")),
                description = "Registro clínico creado con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Registro creado con HATEOAS",
                                                description =
                                                        "IDs ilustrativos y relaciones abreviadas.",
                                                value =
                                                        """
{
  "id": 3,
  "fecha": "2026-12-10T10:00:00",
  "descripcion": "Seguimiento clinico",
  "diagnostico": "Paciente estable",
  "tratamiento": "Mantener controles",
  "mascota": {
    "id": 9,
    "nombre": "Lunita",
    "especie": "Canino",
    "raza": "Mestizo",
    "fechaNacimiento": "2020-05-10",
    "sexo": "Hembra"
  },
  "veterinario": {
    "id": 4,
    "email": "veterinario@example.com",
    "nombre": "Usuario",
    "apellido": "Prueba",
    "telefono": "912345678",
    "direccion": "Calle Central 123",
    "rol": "VETERINARIO"
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/expedientes/3"
    },
    "mascota": {
      "href": "http://localhost:8080/api/mascotas/9"
    },
    "historial-mascota": {
      "href": "http://localhost:8080/api/expedientes/mascota/9"
    },
    "citas-mascota": {
      "href": "http://localhost:8080/api/citas/mascota/9"
    }
  }
}
"""))),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Datos clínicos inválidos, parámetros ausentes, mascota o profesional"
                                + " inexistente o profesional sin rol VETERINARIO",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Datos de registro inválidos",
  "path": "/api/expedientes"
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Se requiere un token de acceso",
  "path": "/api/expedientes"
}
"""))),
        @ApiResponse(
                responseCode = "403",
                description = "El usuario no tiene rol VETERINARIO ni ADMIN",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos para este recurso",
  "path": "/api/expedientes"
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 406,
  "error": "Not Acceptable",
  "message": "Formato de respuesta no admitido. Revisa el encabezado Accept",
  "path": "/api/expedientes"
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Error interno del servidor",
  "path": "/api/expedientes"
}
""")))
    })
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @PostMapping(produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ExpedienteMedico>> agregarRegistro(
            @Parameter(
                            description = "Identificador de la mascota atendida",
                            example = "9",
                            required = true)
                    @RequestParam
                    Long mascotaId,
            @Parameter(
                            description = "Identificador del profesional con rol VETERINARIO",
                            example = "4",
                            required = true)
                    @RequestParam
                    Long veterinarioId,
            // La anotación OpenAPI documenta el JSON; @RequestBody de Spring lo recibe.
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                            description = "Datos clínicos obligatorios del nuevo registro",
                            required = true,
                            content =
                                    @Content(
                                            mediaType = "application/json",
                                            schema =
                                                    @Schema(
                                                            implementation =
                                                                    ExpedienteMedico.class),
                                            examples =
                                                    @ExampleObject(
                                                            value =
                                                                    """
{
  "descripcion": "Seguimiento clinico",
  "diagnostico": "Paciente estable",
  "tratamiento": "Mantener controles"
}
""")))
                    @Valid
                    @RequestBody
                    ExpedienteMedico registro) {
        ExpedienteMedico nuevoRegistro =
                expedienteMedicoService.agregarRegistro(mascotaId, veterinarioId, registro);
        // El registro creado incluye enlaces según los permisos del solicitante.
        return ResponseEntity.created(
                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder
                                                .methodOn(ExpedienteMedicoController.class)
                                                .obtenerRegistroPorId(nuevoRegistro.getId()))
                                .toUri())
                .body(expedienteMedicoModelAssembler.toModel(nuevoRegistro));
    }

    @Operation(
            summary = "Consultar un expediente médico por su identificador",
            description =
                    "Disponible para VETERINARIO y ADMIN. Devuelve un registro HAL con enlaces al"
                        + " expediente, mascota, historial y citas. Un registro inexistente"
                        + " responde 404 sin cuerpo. CLIENTE consulta el historial de su mascota"
                        + " por /api/expedientes/mascota/{mascotaId}, pero no tiene acceso a esta"
                        + " consulta individual.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Expediente encontrado con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Expediente con HATEOAS",
                                                description =
                                                        "IDs ilustrativos; relaciones abreviadas.",
                                                value =
                                                        """
{
  "id": 1,
  "fecha": "2026-12-10T10:00:00",
  "descripcion": "Control general",
  "diagnostico": "Paciente estable",
  "tratamiento": "Mantener controles",
  "mascota": {
    "id": 9,
    "nombre": "Lunita",
    "especie": "Canino",
    "raza": "Mestizo",
    "fechaNacimiento": "2020-05-10",
    "sexo": "Hembra"
  },
  "veterinario": {
    "id": 4,
    "email": "veterinario@example.com",
    "nombre": "Usuario",
    "apellido": "Prueba",
    "telefono": "912345678",
    "direccion": "Calle Central 123",
    "rol": "VETERINARIO"
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/expedientes/1"
    },
    "mascota": {
      "href": "http://localhost:8080/api/mascotas/9"
    },
    "historial-mascota": {
      "href": "http://localhost:8080/api/expedientes/mascota/9"
    },
    "citas-mascota": {
      "href": "http://localhost:8080/api/citas/mascota/9"
    }
  }
}
"""))),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador con formato numérico inválido",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Solicitud mal formada",
  "path": "/api/expedientes/1"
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Se requiere un token de acceso",
  "path": "/api/expedientes/1"
}
"""))),
        @ApiResponse(
                responseCode = "403",
                description = "El usuario no tiene rol VETERINARIO ni ADMIN",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos para este recurso",
  "path": "/api/expedientes/1"
}
"""))),
        // La consulta inexistente conserva la respuesta real sin cuerpo.
        @ApiResponse(
                responseCode = "404",
                description = "Expediente no encontrado",
                content = @Content),
        @ApiResponse(
                responseCode = "406",
                description = "Accept no admite el formato HAL del recurso",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 406,
  "error": "Not Acceptable",
  "message": "Formato de respuesta no admitido. Revisa el encabezado Accept",
  "path": "/api/expedientes/1"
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Error interno del servidor",
  "path": "/api/expedientes/1"
}
""")))
    })
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ExpedienteMedico>> obtenerRegistroPorId(
            @Parameter(
                            description = "Identificador del expediente médico",
                            example = "1",
                            required = true)
                    @PathVariable
                    Long id) {

        // Conservamos la búsqueda del servicio y los permisos clínicos.
        return expedienteMedicoService
                .obtenerRegistroPorId(id)

                // Añadimos los enlaces según el rol del solicitante.
                .map(expedienteMedicoModelAssembler::toModel)

                // Un expediente inexistente mantiene el 404 sin cuerpo.
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(
            summary = "Consultar el historial médico de una mascota",
            description =
                    "CLIENTE solo consulta el historial de sus mascotas. "
                            + "VETERINARIO y ADMIN pueden consultar cualquier historial. "
                            + "Devuelve una colección HAL con enlaces. "
                            + "El personal recibe self en cada expediente; CLIENTE no, "
                            + "porque no tiene permiso para la consulta individual. "
                            + "La colección siempre conserva su propio enlace self. "
                            + "Si no hay registros, puede omitir _embedded.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Historial con enlaces según los permisos",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Historial consultado por CLIENTE",
                                                description =
                                                        "Datos clínicos y relaciones abreviados."
                                                                + " Para VETERINARIO y ADMIN, cada"
                                                                + " expediente añade self hacia"
                                                                + " /api/expedientes/{id}.",
                                                value =
                                                        """
{
  "_embedded": {
    "expedientes": [
      {
        "id": 2,
        "descripcion": "Control general semana ocho",
        "diagnostico": "Paciente estable",
        "tratamiento": "Mantener controles preventivos",
        "_links": {
          "mascota": {
            "href": "http://localhost:8080/api/mascotas/9"
          },
          "historial-mascota": {
            "href": "http://localhost:8080/api/expedientes/mascota/9"
          },
          "citas-mascota": {
            "href": "http://localhost:8080/api/citas/mascota/9"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/expedientes/mascota/9"
    },
    "mascota": {
      "href": "http://localhost:8080/api/mascotas/9"
    }
  }
}
"""))),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador con formato numérico inválido",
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
                description = "CLIENTE intenta consultar una mascota ajena o inexistente",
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
    @PreAuthorize(
            "hasAnyAuthority('VETERINARIO','ADMIN') or @propiedad.esDuenoDeMascota(#mascotaId,"
                    + " authentication)")
    @GetMapping(value = "/mascota/{mascotaId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<ExpedienteMedico>>> listarRegistrosPorMascota(
            @Parameter(
                            description = "Identificador de la mascota cuyo historial se consulta",
                            example = "9",
                            required = true)
                    @PathVariable
                    Long mascotaId) {

        // Conservamos la búsqueda y la autorización por propiedad.
        List<ExpedienteMedico> registros =
                expedienteMedicoService.listarRegistrosPorMascota(mascotaId);

        // El ensamblador adapta los enlaces de cada registro al rol del solicitante.
        List<EntityModel<ExpedienteMedico>> modelos =
                registros.stream().map(expedienteMedicoModelAssembler::toModel).toList();

        CollectionModel<EntityModel<ExpedienteMedico>> coleccion =
                CollectionModel.of(
                        modelos,

                        // Permite volver a consultar el historial completo.
                        linkTo(
                                        methodOn(ExpedienteMedicoController.class)
                                                .listarRegistrosPorMascota(mascotaId))
                                .withSelfRel(),

                        // Permite navegar a la mascota del historial.
                        linkTo(methodOn(MascotaController.class).obtenerMascotaPorId(mascotaId))
                                .withRel("mascota"));

        return ResponseEntity.ok(coleccion);
    }

    @Operation(
            summary = "Eliminar un registro del expediente médico",
            description =
                    "Eliminación física exclusiva de ADMIN. Devuelve 204 sin cuerpo ni enlaces. La"
                            + " operación actual usa deleteById y no informa 404 si el ID ya está"
                            + " ausente.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "404",
                description = "El recurso que se intenta eliminar no existe",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        // Una respuesta 204 no debe incluir JSON ni enlaces HATEOAS.
        @ApiResponse(
                responseCode = "204",
                description = "Eliminación procesada, sin cuerpo",
                content = @Content),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador con formato numérico inválido",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Solicitud mal formada",
  "path": "/api/expedientes/3"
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Se requiere un token de acceso",
  "path": "/api/expedientes/3"
}
"""))),
        @ApiResponse(
                responseCode = "403",
                description = "El usuario no tiene rol ADMIN",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos para este recurso",
  "path": "/api/expedientes/3"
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Error interno del servidor",
  "path": "/api/expedientes/3"
}
""")))
    })
    @PreAuthorize("hasAuthority('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarRegistro(
            @Parameter(
                            description = "Identificador del registro clínico que se eliminará",
                            example = "3",
                            required = true)
                    @PathVariable
                    Long id) {
        expedienteMedicoService.eliminarRegistro(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Consultar todos los expedientes médicos",
            description =
                    "Listado general reservado a VETERINARIO y ADMIN. Cada registro incluye enlaces"
                        + " de consulta y la colección conserva self. Sin resultados puede omitir"
                        + " _embedded. CLIENTE debe consultar el historial de su mascota.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección general de expedientes con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con expedientes",
                                            description =
                                                    "IDs ilustrativos y relaciones abreviadas.",
                                            value =
                                                    """
{
  "_embedded": {
    "expedientes": [
      {
        "id": 2,
        "fecha": "2026-12-10T14:13:31",
        "descripcion": "Control general semana ocho",
        "diagnostico": "Paciente estable",
        "tratamiento": "Mantener controles preventivos",
        "mascota": {
          "id": 9,
          "nombre": "Lunita",
          "especie": "Canino",
          "raza": "Mestizo",
          "fechaNacimiento": "2020-05-10",
          "sexo": "Hembra"
        },
        "veterinario": {
          "id": 4,
          "email": "veterinario@example.com",
          "nombre": "Usuario",
          "apellido": "Prueba",
          "telefono": "912345678",
          "direccion": "Calle Central 123",
          "rol": "VETERINARIO"
        },
        "_links": {
          "self": {
            "href": "http://localhost:8080/api/expedientes/2"
          },
          "mascota": {
            "href": "http://localhost:8080/api/mascotas/9"
          },
          "historial-mascota": {
            "href": "http://localhost:8080/api/expedientes/mascota/9"
          },
          "citas-mascota": {
            "href": "http://localhost:8080/api/citas/mascota/9"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/expedientes"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin expedientes",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/expedientes"
    }
  }
}
""")
                                })),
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Se requiere un token de acceso",
  "path": "/api/expedientes"
}
"""))),
        @ApiResponse(
                responseCode = "403",
                description = "El usuario no tiene rol VETERINARIO ni ADMIN",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class),
                                examples =
                                        @ExampleObject(
                                                value =
                                                        """
{
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 403,
  "error": "Forbidden",
  "message": "No tiene permisos para este recurso",
  "path": "/api/expedientes"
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 406,
  "error": "Not Acceptable",
  "message": "Formato de respuesta no admitido. Revisa el encabezado Accept",
  "path": "/api/expedientes"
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
  "timestamp": "2026-12-10T10:00:00Z",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Error interno del servidor",
  "path": "/api/expedientes"
}
""")))
    })
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @GetMapping(produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<ExpedienteMedico>>>
            listarTodosLosRegistros() {
        // Solo el personal autorizado puede consultar el conjunto de registros clínicos.
        List<EntityModel<ExpedienteMedico>> modelos =
                expedienteMedicoService.listarTodosLosRegistros().stream()
                        .map(expedienteMedicoModelAssembler::toModel)
                        .toList();
        // Conservamos un destino navegable incluso cuando la colección esté vacía.
        CollectionModel<EntityModel<ExpedienteMedico>> coleccion =
                CollectionModel.of(
                        modelos,
                        linkTo(methodOn(ExpedienteMedicoController.class).listarTodosLosRegistros())
                                .withSelfRel());
        return ResponseEntity.ok(coleccion);
    }

    @Operation(
            summary = "Actualizar el contenido de un registro clínico",
            description =
                    "Disponible para VETERINARIO y ADMIN. "
                            + "Reemplaza descripción, diagnóstico y tratamiento. "
                            + "Conserva la fecha original, la mascota y el veterinario "
                            + "asignado. Los tres campos clínicos son obligatorios.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Registro actualizado con enlaces de navegación",
                useReturnTypeSchema = true,
                content = @Content(mediaType = "application/hal+json")),
        @ApiResponse(
                responseCode = "400",
                description = "Identificador o contenido clínico inválido",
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
                description = "El usuario no tiene rol VETERINARIO ni ADMIN",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Expediente no encontrado",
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
                responseCode = "415",
                description = "El cuerpo no utiliza application/json",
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
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @PutMapping(
            value = "/{id}",
            consumes = "application/json",
            produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<ExpedienteMedico>> actualizarRegistro(
            @Parameter(
                            description = "Identificador del registro clínico",
                            example = "2",
                            required = true)
                    @PathVariable
                    Long id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                            description =
                                    "Contenido clínico completo que reemplazará "
                                            + "los tres campos actuales",
                            required = true,
                            content =
                                    @Content(
                                            mediaType = "application/json",
                                            schema =
                                                    @Schema(
                                                            implementation =
                                                                    ExpedienteActualizacionRequest
                                                                            .class),
                                            examples =
                                                    @ExampleObject(
                                                            value =
                                                                    """
{
  "descripcion": "Control de seguimiento",
  "diagnostico": "Paciente estable",
  "tratamiento": "Mantener controles preventivos"
}
""")))
                    @Valid
                    @RequestBody
                    ExpedienteActualizacionRequest solicitud) {
        ExpedienteMedico actualizado = expedienteMedicoService.actualizarRegistro(id, solicitud);

        // Reutilizamos el ensamblador para conservar la navegación HAL.
        return ResponseEntity.ok(expedienteMedicoModelAssembler.toModel(actualizado));
    }
}
