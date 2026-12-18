package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.entity.Cita;
import com.petsalud.backendpetsalud.hateoas.CitaModelAssembler;
import com.petsalud.backendpetsalud.service.CitaService;
import com.petsalud.backendpetsalud.validation.Patrones;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/citas")
// Agrupa las operaciones en Swagger y declara que necesitan un JWT.
@Tag(name = "Citas", description = "Programación y gestión de citas veterinarias")
@SecurityRequirement(name = "bearerAuth")
public class CitaController {

    @Autowired private CitaService citaService;
    @Autowired private CitaModelAssembler citaModelAssembler;

    // Documentación del contrato; las reglas de seguridad siguen siendo reales.
    @Operation(
            summary = "Agendar una cita",
            description =
                    "Crea una cita con estado Agendada. "
                            + "CLIENTE solo puede agendar para sus mascotas. "
                            + "VETERINARIO y ADMIN pueden agendar para otras mascotas. "
                            + "El profesional asignado debe tener rol VETERINARIO. "
                            + "Los datos se envían como parámetros de consulta, sin body.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "201",
                headers =
                        @io.swagger.v3.oas.annotations.headers.Header(
                                name = "Location",
                                description = "URL del recurso creado",
                                schema = @Schema(type = "string", format = "uri")),
                description = "Cita creada con enlaces de navegación",
                // El esquema se obtiene del retorno EntityModel<Cita>.
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Cita agendada con HATEOAS",
                                                description =
                                                        "IDs ilustrativos y relaciones abreviadas;"
                                                                + " los enlaces reales usan los"
                                                                + " identificadores del recurso.",
                                                value =
                                                        """
{
  "id": 5,
  "fechaHora": "2027-02-10T10:30:00",
  "estado": "Agendada",
  "motivo": "Control HATEOAS semana ocho",
  "mascota": {
    "id": 9,
    "nombre": "Lunita HATEOAS"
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
      "href": "http://localhost:8080/api/citas/5"
    },
    "mascota": {
      "href": "http://localhost:8080/api/mascotas/9"
    },
    "citas-mascota": {
      "href": "http://localhost:8080/api/citas/mascota/9"
    },
    "expedientes-mascota": {
      "href": "http://localhost:8080/api/expedientes/mascota/9"
    }
  }
}
"""))),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Parámetros inválidos, fecha pasada, "
                                + "referencias inexistentes, profesional sin el rol "
                                + "requerido o mismo veterinario con horario ocupado",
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
                description = "Acceso denegado por permisos o propiedad",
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
    @PostMapping(produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Cita>> agendarCita(
            @Parameter(
                            description = "Identificador de la mascota que recibirá atención",
                            example = "2",
                            required = true)
                    @RequestParam
                    Long mascotaId,
            @Parameter(
                            description = "Identificador de una cuenta con rol VETERINARIO",
                            example = "4",
                            required = true)
                    @RequestParam
                    Long veterinarioId,
            @Parameter(
                            description =
                                    "Fecha y hora local sin zona horaria, "
                                            + "en formato ISO. No puede estar en el pasado",
                            example = "2027-01-20T10:00:00",
                            required = true)
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    @FutureOrPresent(message = "La cita no puede ser en el pasado")
                    LocalDateTime fechaHora,
            @Parameter(
                            description =
                                    "Motivo obligatorio, máximo 200 caracteres "
                                            + "y sujeto a la validación de texto permitido",
                            example = "Control general",
                            required = true)
                    @RequestParam
                    @NotBlank
                    @Size(min = 1, max = 200)
                    @Pattern(
                            regexp = Patrones.TEXTO_SEGURO,
                            message = "Contiene caracteres no permitidos")
                    String motivo) {

        // Se conserva la lógica original: la documentación no cambia el servicio.
        Cita nuevaCita = citaService.agendarCita(mascotaId, veterinarioId, fechaHora, motivo);
        // Añadimos enlaces al recurso creado, conservando la lógica de agendamiento.
        // La creación informa el recurso nuevo mediante 201 y Location.
        return ResponseEntity.created(
                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder
                                                .methodOn(CitaController.class)
                                                .obtenerCitaPorId(nuevaCita.getId()))
                                .toUri())
                .body(citaModelAssembler.toModel(nuevaCita));
    }

    @Operation(
            summary = "Consultar una cita por su identificador",
            description =
                    "CLIENTE solo puede consultar citas de sus mascotas. "
                            + "VETERINARIO y ADMIN pueden consultar cualquier cita. "
                            + "Para un cliente, una cita inexistente o ajena produce 403. "
                            + "Para el personal autorizado, una cita inexistente produce 404.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Cita encontrada con enlaces de navegación",
                // Usa el esquema del retorno EntityModel<Cita>.
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Cita con enlaces HATEOAS",
                                                description =
                                                        "Ejemplo abreviado de las relaciones"
                                                            + " mascota y veterinario. Los enlaces"
                                                            + " se generan con los identificadores"
                                                            + " reales y requieren autorización.",
                                                value =
                                                        """
{
  "id": 3,
  "fechaHora": "2027-01-20T10:00:00",
  "estado": "Agendada",
  "motivo": "Control general",
  "mascota": {
    "id": 9,
    "nombre": "Lunita HATEOAS"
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
      "href": "http://localhost:8080/api/citas/3"
    },
    "mascota": {
      "href": "http://localhost:8080/api/mascotas/9"
    },
    "citas-mascota": {
      "href": "http://localhost:8080/api/citas/mascota/9"
    },
    "expedientes-mascota": {
      "href": "http://localhost:8080/api/expedientes/mascota/9"
    }
  }
}
"""))),
        @ApiResponse(
                responseCode = "400",
                description = "El identificador no tiene un formato numérico válido",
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
                description = "La cita es ajena o inexistente para el cliente",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Cita no encontrada para el personal autorizado",
                content = @Content(mediaType = "application/json",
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
            "hasAnyAuthority('VETERINARIO','ADMIN') or @propiedad.esDuenoDeCita(#id,"
                    + " authentication)")
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Cita>> obtenerCitaPorId(
            @Parameter(
                            description = "Identificador de la cita que se desea consultar",
                            example = "3",
                            required = true)
                    @PathVariable
                    Long id) {

        // Recuperamos la cita con el servicio existente.
        return citaService
                .obtenerCitaPorId(id)

                // Añadimos los enlaces de consulta de la cita y su mascota.
                .map(citaModelAssembler::toModel)

                // El manejador global produce un 404 JSON uniforme para personal autorizado.
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new com.petsalud.backendpetsalud.exception.RecursoNoEncontradoException("Cita no encontrada"));
    }

    @Operation(
            summary = "Cambiar el estado de una cita",
            description =
                    "Permite a VETERINARIO y ADMIN cambiar el estado "
                            + "a Agendada, Cancelada o Completada. "
                            + "El estado se envía como parámetro de consulta, sin body. "
                            + "Cambiar a Cancelada conserva el registro de la cita.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Estado actualizado con enlaces de navegación",
                // El esquema se obtiene del retorno EntityModel<Cita>.
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Cita completada con HATEOAS",
                                                description =
                                                        "IDs ilustrativos y relaciones abreviadas;"
                                                                + " los enlaces reales usan los"
                                                                + " identificadores del recurso.",
                                                value =
                                                        """
{
  "id": 5,
  "fechaHora": "2027-02-10T10:30:00",
  "estado": "Completada",
  "motivo": "Control HATEOAS semana ocho",
  "mascota": {
    "id": 9,
    "nombre": "Lunita HATEOAS"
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
      "href": "http://localhost:8080/api/citas/5"
    },
    "mascota": {
      "href": "http://localhost:8080/api/mascotas/9"
    },
    "citas-mascota": {
      "href": "http://localhost:8080/api/citas/mascota/9"
    },
    "expedientes-mascota": {
      "href": "http://localhost:8080/api/expedientes/mascota/9"
    }
  }
}
"""))),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Estado no permitido, parámetro ausente, "
                                + "identificador mal formado o cita inexistente",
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
                responseCode = "500",
                description = "Error interno inesperado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @PutMapping(value = "/{id}/estado", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Cita>> actualizarEstadoCita(
            @Parameter(
                            description = "Identificador de la cita que se actualizará",
                            example = "10",
                            required = true)
                    @PathVariable
                    Long id,
            @Parameter(
                            description = "Nuevo estado; distingue mayúsculas y minúsculas",
                            required = true,
                            example = "Completada",
                            schema =
                                    @Schema(
                                            type = "string",
                                            allowableValues = {
                                                "Agendada",
                                                "Cancelada",
                                                "Completada"
                                            }))
                    @RequestParam
                    @Pattern(
                            regexp = "^(Agendada|Cancelada|Completada)$",
                            message = "Estado inválido: use Agendada, Cancelada o Completada")
                    String estado) {

        // Se mantiene la validación y actualización del servicio existente.
        Cita citaActualizada = citaService.actualizarEstadoCita(id, estado);
        // Incluimos los enlaces de consulta junto al nuevo estado de la cita.
        return ResponseEntity.ok(citaModelAssembler.toModel(citaActualizada));
    }

    @Operation(
            summary = "Eliminar una cita",
            description =
                    "Solo ADMIN puede eliminar el registro de una cita. "
                            + "Esta operación no cambia el estado a Cancelada. "
                            + "Para conservar el historial, utiliza el cambio de estado.")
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
                description = "Eliminación procesada, sin contenido de respuesta",
                content = @Content),
        @ApiResponse(
                responseCode = "400",
                description = "El identificador no tiene un formato numérico válido",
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
                responseCode = "500",
                description =
                        "Error interno inesperado, por ejemplo, "
                                + "una restricción de integridad al eliminar",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarCita(
            @Parameter(
                            description = "Identificador de la cita que se eliminará",
                            example = "10",
                            required = true)
                    @PathVariable
                    Long id) {

        // Se conserva la eliminación física implementada por el servicio.
        citaService.eliminarCita(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Consultar las citas de una mascota",
            description =
                    "CLIENTE solo puede consultar las citas de sus mascotas. "
                            + "VETERINARIO y ADMIN pueden consultar las de cualquier mascota. "
                            + "Devuelve una colección HAL con enlaces. "
                            + "Si no hay citas, conserva los enlaces y puede omitir _embedded. "
                            + "Para el cliente, una mascota ajena o inexistente produce 403.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección de citas con enlaces de navegación",
                // El esquema se obtiene de CollectionModel<EntityModel<Cita>>.
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con citas",
                                            description =
                                                    "Relaciones mascota y veterinario abreviadas."
                                                        + " Los enlaces usan los IDs del recurso.",
                                            value =
                                                    """
{
  "_embedded": {
    "citas": [
      {
        "id": 5,
        "fechaHora": "2027-02-10T10:30:00",
        "estado": "Agendada",
        "motivo": "Control HATEOAS semana ocho",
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
            "href": "http://localhost:8080/api/citas/5"
          },
          "mascota": {
            "href": "http://localhost:8080/api/mascotas/9"
          },
          "citas-mascota": {
            "href": "http://localhost:8080/api/citas/mascota/9"
          },
          "expedientes-mascota": {
            "href": "http://localhost:8080/api/expedientes/mascota/9"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/citas/mascota/9"
    },
    "mascota": {
      "href": "http://localhost:8080/api/mascotas/9"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin citas",
                                            description =
                                                    "La colección vacía conserva sus enlaces y"
                                                            + " puede omitir _embedded.",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/citas/mascota/9"
    },
    "mascota": {
      "href": "http://localhost:8080/api/mascotas/9"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "400",
                description = "El identificador no tiene un formato numérico válido",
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
                description = "La mascota es ajena o inexistente para el cliente",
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
    public ResponseEntity<CollectionModel<EntityModel<Cita>>> listarCitasPorMascota(
            @Parameter(
                            description = "Identificador de la mascota cuyas citas se consultan",
                            example = "9",
                            required = true)
                    @PathVariable
                    Long mascotaId) {

        // Conservamos la consulta y los controles de propiedad existentes.
        List<Cita> citas = citaService.listarCitasPorMascota(mascotaId);

        // Cada cita recibe sus enlaces individuales y relacionados.
        List<EntityModel<Cita>> modelos = citas.stream().map(citaModelAssembler::toModel).toList();

        // La colección permite repetir la consulta y volver a la mascota.
        CollectionModel<EntityModel<Cita>> coleccion =
                CollectionModel.of(
                        modelos,
                        linkTo(methodOn(CitaController.class).listarCitasPorMascota(mascotaId))
                                .withSelfRel(),
                        linkTo(methodOn(MascotaController.class).obtenerMascotaPorId(mascotaId))
                                .withRel("mascota"));

        return ResponseEntity.ok(coleccion);
    }

    @Operation(
            summary = "Consultar las citas de un veterinario",
            description =
                    "Disponible para VETERINARIO y ADMIN. "
                            + "Devuelve las citas asociadas al identificador indicado. "
                            + "El servicio actual no verifica previamente que el usuario "
                            + "exista ni que tenga rol VETERINARIO; "
                            + "si no encuentra citas, devuelve una lista vacía.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección de citas del intervalo con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con citas",
                                            description =
                                                    "Datos de la cita abreviados. self conserva los"
                                                            + " límites consultados.",
                                            value =
                                                    """
{
  "_embedded": {
    "citas": [
      {
        "id": 6,
        "fechaHora": "2027-02-11T11:30:00",
        "estado": "Completada",
        "_links": {
          "self": {
            "href": "http://localhost:8080/api/citas/6"
          },
          "mascota": {
            "href": "http://localhost:8080/api/mascotas/9"
          },
          "citas-mascota": {
            "href": "http://localhost:8080/api/citas/mascota/9"
          },
          "expedientes-mascota": {
            "href": "http://localhost:8080/api/expedientes/mascota/9"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/citas/entre-fechas?inicio=2027-02-11T00:00:00&fin=2027-02-11T23:59:59"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin citas",
                                            description = "La colección vacía conserva self.",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/citas/entre-fechas?inicio=2027-02-11T00:00:00&fin=2027-02-11T23:59:59"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "400",
                description = "El identificador no tiene un formato numérico válido",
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
                responseCode = "500",
                description = "Error interno inesperado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @GetMapping(value = "/veterinario/{veterinarioId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<Cita>>> listarCitasPorVeterinario(
            @Parameter(
                            description = "Identificador del veterinario cuyas citas se consultan",
                            example = "4",
                            required = true)
                    @PathVariable
                    Long veterinarioId) {

        // Conservamos el filtro por veterinario del servicio.
        List<Cita> citas = citaService.listarCitasPorVeterinario(veterinarioId);

        // Cada cita incorpora sus enlaces mediante el mismo ensamblador.
        List<EntityModel<Cita>> modelos = citas.stream().map(citaModelAssembler::toModel).toList();

        // self conserva el identificador utilizado para consultar la colección.
        CollectionModel<EntityModel<Cita>> coleccion =
                CollectionModel.of(
                        modelos,
                        linkTo(
                                        methodOn(CitaController.class)
                                                .listarCitasPorVeterinario(veterinarioId))
                                .withSelfRel());

        return ResponseEntity.ok(coleccion);
    }

    @Operation(
            summary = "Consultar citas entre dos fechas",
            description =
                    "Disponible para VETERINARIO y ADMIN. Devuelve las citas comprendidas entre"
                        + " inicio y fin, incluyendo ambos límites. Las fechas se envían como"
                        + " parámetros de consulta en formato ISO, sin zona horaria. Devuelve una"
                        + " colección HAL con enlaces; sin citas conserva self y puede omitir"
                        + " _embedded. Actualmente no se valida que inicio sea anterior a fin.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección de citas del intervalo con enlaces",
                // Documenta el esquema real de CollectionModel<EntityModel<Cita>>.
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con citas",
                                            description =
                                                    "Relaciones abreviadas. self conserva las"
                                                            + " fechas utilizadas en la consulta.",
                                            value =
                                                    """
{
  "_embedded": {
    "citas": [
      {
        "id": 6,
        "fechaHora": "2027-02-11T11:30:00",
        "estado": "Completada",
        "motivo": "Control registro HATEOAS",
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
            "href": "http://localhost:8080/api/citas/6"
          },
          "mascota": {
            "href": "http://localhost:8080/api/mascotas/9"
          },
          "citas-mascota": {
            "href": "http://localhost:8080/api/citas/mascota/9"
          },
          "expedientes-mascota": {
            "href": "http://localhost:8080/api/expedientes/mascota/9"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/citas/entre-fechas?inicio=2027-02-11T00:00:00&fin=2027-02-11T23:59:59"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin citas",
                                            description =
                                                    "La colección vacía conserva self y puede"
                                                            + " omitir _embedded.",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/citas/entre-fechas?inicio=2027-02-11T00:00:00&fin=2027-02-11T23:59:59"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "400",
                description = "Fecha con formato inválido o parámetro obligatorio ausente",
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
                responseCode = "500",
                description = "Error interno inesperado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('VETERINARIO','ADMIN')")
    @GetMapping(value = "/entre-fechas", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<Cita>>> listarCitasEntreFechas(
            @Parameter(
                            description = "Inicio del intervalo, incluido",
                            example = "2027-02-11T00:00:00",
                            required = true)
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    LocalDateTime inicio,
            @Parameter(
                            description = "Fin del intervalo, incluido",
                            example = "2027-02-11T23:59:59",
                            required = true)
                    @RequestParam
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    LocalDateTime fin) {

        // Conservamos la consulta del servicio con ambos límites.
        List<Cita> citas = citaService.listarCitasEntreFechas(inicio, fin);

        // Cada resultado incluye los enlaces individuales de la cita.
        List<EntityModel<Cita>> modelos = citas.stream().map(citaModelAssembler::toModel).toList();

        // self conserva el intervalo utilizado para consultar la colección.
        CollectionModel<EntityModel<Cita>> coleccion =
                CollectionModel.of(
                        modelos,
                        linkTo(methodOn(CitaController.class).listarCitasEntreFechas(inicio, fin))
                                .withSelfRel());

        return ResponseEntity.ok(coleccion);
    }

    @Operation(
            summary = "Consultar todas las citas",
            description =
                    "Listado general reservado a VETERINARIO y ADMIN. Devuelve una colección HAL"
                        + " con enlaces en cada cita y self para el listado. Una colección vacía"
                        + " conserva self y puede omitir _embedded. CLIENTE debe utilizar las"
                        + " consultas de sus propias mascotas.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección general de citas con enlaces",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con citas",
                                            description = "Datos de cita abreviados.",
                                            value =
                                                    """
{
  "_embedded": {
    "citas": [
      {
        "id": 6,
        "estado": "Completada",
        "_links": {
          "self": {
            "href": "http://localhost:8080/api/citas/6"
          },
          "mascota": {
            "href": "http://localhost:8080/api/mascotas/9"
          },
          "citas-mascota": {
            "href": "http://localhost:8080/api/citas/mascota/9"
          },
          "expedientes-mascota": {
            "href": "http://localhost:8080/api/expedientes/mascota/9"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/citas"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin citas",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/citas"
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
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "403",
                description = "El usuario no tiene rol VETERINARIO ni ADMIN",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "406",
                description = "Accept no admite el formato HAL del recurso",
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
    @GetMapping(produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<Cita>>> listarTodasLasCitas() {
        // El acceso al conjunto completo requiere un rol clínico o administrativo.
        List<EntityModel<Cita>> modelos =
                citaService.listarTodasLasCitas().stream()
                        .map(citaModelAssembler::toModel)
                        .toList();

        // Los enlaces individuales y de colección se generan desde los controladores.
        CollectionModel<EntityModel<Cita>> coleccion =
                CollectionModel.of(
                        modelos,
                        linkTo(methodOn(CitaController.class).listarTodasLasCitas()).withSelfRel());
        return ResponseEntity.ok(coleccion);
    }
}
