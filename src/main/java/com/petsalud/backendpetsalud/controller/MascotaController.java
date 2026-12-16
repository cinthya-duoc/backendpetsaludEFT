package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.entity.Mascota;
import com.petsalud.backendpetsalud.hateoas.MascotaModelAssembler;
import com.petsalud.backendpetsalud.service.MascotaService;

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
@RequestMapping("/api/mascotas")
// Agrupa las operaciones y declara el uso de JWT en la documentación.
@Tag(name = "Mascotas", description = "Registro y gestión de mascotas")
@SecurityRequirement(name = "bearerAuth")
public class MascotaController {

    @Autowired private MascotaService mascotaService;
    @Autowired private MascotaModelAssembler mascotaModelAssembler;

    @Operation(
            summary = "Registrar una mascota",
            description =
                    "CLIENTE solo puede registrar mascotas a su nombre. "
                            + "VETERINARIO y ADMIN pueden registrarlas para otros usuarios. "
                            + "El propietario se identifica en la ruta y debe existir. "
                            + "Nombre y especie son obligatorios.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "201",
                headers =
                        @io.swagger.v3.oas.annotations.headers.Header(
                                name = "Location",
                                description = "URL del recurso creado",
                                schema = @Schema(type = "string", format = "uri")),
                description = "Mascota registrada con enlaces de navegación",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Mascota registrada con HATEOAS",
                                                value =
                                                        """
{
  "id": 10,
  "nombre": "Luna",
  "especie": "Canino",
  "raza": "Mestizo",
  "fechaNacimiento": "2020-05-10",
  "sexo": "Hembra",
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/mascotas/10"
    },
    "citas": {
      "href": "http://localhost:8080/api/citas/mascota/10"
    },
    "expedientes": {
      "href": "http://localhost:8080/api/expedientes/mascota/10"
    }
  }
}
"""))),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Datos inválidos, cuerpo ausente o mal formado, "
                                + "identificador mal formado o propietario inexistente",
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
                description = "El cliente intenta registrar para otra persona",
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
            "hasAnyAuthority('VETERINARIO','ADMIN') or @propiedad.esUsuario(#propietarioId,"
                    + " authentication)")
    @PostMapping(value = "/propietario/{propietarioId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Mascota>> registrarMascota(
            @Parameter(
                            description = "Identificador del propietario registrado",
                            example = "3",
                            required = true)
                    @PathVariable
                    Long propietarioId,

            // Esta anotación describe el body en Swagger.
            // Escribimos el nombre completo para evitar confundirla
            // con @RequestBody de Spring, que recibe el JSON.
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                            description =
                                    "Datos de la mascota. "
                                            + "La fecha de nacimiento no puede ser futura. "
                                            + "Si se indica sexo, debe ser Macho o Hembra.",
                            required = true,
                            content =
                                    @Content(
                                            mediaType = "application/json",
                                            schema = @Schema(implementation = Mascota.class),
                                            examples =
                                                    @ExampleObject(
                                                            name = "Nueva mascota",
                                                            value =
                                                                    """
{
  "nombre": "Luna",
  "especie": "Canino",
  "raza": "Mestizo",
  "fechaNacimiento": "2020-05-10",
  "sexo": "Hembra"
}
""")))
                    @Valid
                    @RequestBody
                    Mascota mascota) {

        // El servicio asigna el propietario indicado en la ruta.
        Mascota nuevaMascota = mascotaService.registrarMascota(mascota, propietarioId);
        // La mascota creada incluye enlaces para consultarla y navegar a sus recursos.
        // La creación informa el recurso nuevo mediante 201 y Location.
        return ResponseEntity.created(
                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder
                                                .methodOn(MascotaController.class)
                                                .obtenerMascotaPorId(nuevaMascota.getId()))
                                .toUri())
                .body(mascotaModelAssembler.toModel(nuevaMascota));
    }

    @Operation(
            summary = "Consultar una mascota por su identificador",
            description =
                    "CLIENTE solo puede consultar sus mascotas. "
                            + "VETERINARIO y ADMIN pueden consultar cualquier mascota. "
                            + "Para el cliente, una mascota ajena o inexistente produce 403. "
                            + "Para el personal autorizado, una mascota inexistente produce 404.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Mascota registrada con enlaces de navegación",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Mascota registrada con HATEOAS",
                                                description =
                                                        "El ID lo asigna el servidor. Los enlaces"
                                                                + " se generan usando ese"
                                                                + " identificador.",
                                                value =
                                                        """
{
  "id": 10,
  "nombre": "Luna",
  "especie": "Canino",
  "raza": "Mestizo",
  "fechaNacimiento": "2020-05-10",
  "sexo": "Hembra",
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/mascotas/10"
    },
    "citas": {
      "href": "http://localhost:8080/api/citas/mascota/10"
    },
    "expedientes": {
      "href": "http://localhost:8080/api/expedientes/mascota/10"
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
                description = "La mascota es ajena o inexistente para el cliente",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(
                responseCode = "404",
                description = "Mascota no encontrada para el personal autorizado",
                // El controlador devuelve esta respuesta sin cuerpo.
                content = @Content),
        @ApiResponse(
                responseCode = "500",
                description = "Error interno inesperado",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize(
            "hasAnyAuthority('VETERINARIO','ADMIN') or @propiedad.esDuenoDeMascota(#id,"
                    + " authentication)")
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Mascota>> obtenerMascotaPorId(
            @Parameter(
                            description = "Identificador de la mascota que se desea consultar",
                            example = "2",
                            required = true)
                    @PathVariable
                    Long id) {

        // Consultamos el recurso con el servicio existente.
        return mascotaService
                .obtenerMascotaPorId(id)

                // Añadimos los enlaces self, citas y expedientes.
                .map(mascotaModelAssembler::toModel)

                // Conservamos 200 para el recurso encontrado y 404 sin cuerpo
                // cuando no existe, después de superar la autorización.
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(
            summary = "Actualizar los datos de una mascota",
            description =
                    "CLIENTE solo puede actualizar sus mascotas. "
                            + "VETERINARIO y ADMIN pueden actualizar cualquier mascota. "
                            + "Modifica nombre, especie, raza, fecha de nacimiento y sexo. "
                            + "Conserva el propietario, las citas y los expedientes. "
                            + "Nombre y especie son obligatorios. "
                            + "Los campos opcionales omitidos se asignan como null; "
                            + "no es una actualización parcial.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Mascota actualizada con enlaces de navegación",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples =
                                        @ExampleObject(
                                                name = "Mascota actualizada con HATEOAS",
                                                value =
                                                        """
{
  "id": 10,
  "nombre": "Lunita",
  "especie": "Canino",
  "raza": "Mestizo",
  "fechaNacimiento": "2020-05-10",
  "sexo": "Hembra",
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/mascotas/10"
    },
    "citas": {
      "href": "http://localhost:8080/api/citas/mascota/10"
    },
    "expedientes": {
      "href": "http://localhost:8080/api/expedientes/mascota/10"
    }
  }
}
"""))),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Datos inválidos, cuerpo ausente o mal formado, "
                                + "identificador mal formado o mascota no encontrada "
                                + "después de superar la autorización",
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
            "hasAnyAuthority('VETERINARIO','ADMIN') or @propiedad.esDuenoDeMascota(#id,"
                    + " authentication)")
    @PutMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Mascota>> actualizarMascota(
            @Parameter(
                            description = "Identificador de la mascota que se actualizará",
                            example = "2",
                            required = true)
                    @PathVariable
                    Long id,

            // Describe el JSON; @RequestBody de Spring recibe sus datos.
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                            description =
                                    "Datos editables de la mascota. "
                                            + "Envía todos los valores que quieras conservar. "
                                            + "La fecha de nacimiento no puede ser futura. "
                                            + "Si se indica sexo, debe ser Macho o Hembra.",
                            required = true,
                            content =
                                    @Content(
                                            mediaType = "application/json",
                                            schema = @Schema(implementation = Mascota.class),
                                            examples =
                                                    @ExampleObject(
                                                            name = "Datos actualizados",
                                                            value =
                                                                    """
{
  "nombre": "Lunita",
  "especie": "Canino",
  "raza": "Mestizo",
  "fechaNacimiento": "2020-05-10",
  "sexo": "Hembra"
}
""")))
                    @Valid
                    @RequestBody
                    Mascota mascota) {

        // El servicio actualiza los campos editables del registro existente.
        Mascota mascotaActualizada = mascotaService.actualizarMascota(id, mascota);
        // Devolvemos los datos actualizados junto con sus enlaces de navegación.
        return ResponseEntity.ok(mascotaModelAssembler.toModel(mascotaActualizada));
    }

    @Operation(
            summary = "Eliminar una mascota",
            description =
                    "Solo ADMIN puede eliminar una mascota. "
                            + "La eliminación también puede eliminar sus citas y "
                            + "expedientes médicos asociados, debido a las relaciones "
                            + "JPA configuradas con CascadeType.ALL. "
                            + "No es una desactivación ni conserva esos registros.")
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
                // Un 204 no devuelve un objeto JSON.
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
    public ResponseEntity<Void> eliminarMascota(
            @Parameter(
                            description = "Identificador de la mascota que se eliminará",
                            example = "2",
                            required = true)
                    @PathVariable
                    Long id) {

        // Conservamos la eliminación implementada por el servicio.
        mascotaService.eliminarMascota(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Consultar las mascotas de un propietario",
            description =
                    "CLIENTE solo puede consultar las mascotas asociadas a su propio identificador."
                        + " VETERINARIO y ADMIN pueden consultar las de otros usuarios. Devuelve"
                        + " una colección HAL con enlaces. Si no hay mascotas, conserva el enlace"
                        + " self y puede omitir _embedded. El servicio no comprueba previamente que"
                        + " el propietario exista.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección de mascotas con enlaces de navegación",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con mascotas",
                                            value =
                                                    """
{
  "_embedded": {
    "mascotas": [
      {
        "id": 2,
        "nombre": "Luna",
        "especie": "Canino",
        "raza": "Mestizo",
        "fechaNacimiento": "2020-05-10",
        "sexo": "Hembra",
        "_links": {
          "self": {
            "href": "http://localhost:8080/api/mascotas/2"
          },
          "citas": {
            "href": "http://localhost:8080/api/citas/mascota/2"
          },
          "expedientes": {
            "href": "http://localhost:8080/api/expedientes/mascota/2"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/mascotas/propietario/3"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin mascotas",
                                            description = "Conserva el enlace de la colección.",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/mascotas/propietario/3"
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
                description = "El cliente intenta consultar las mascotas " + "de otro usuario",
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
            "hasAnyAuthority('VETERINARIO','ADMIN') or @propiedad.esUsuario(#propietarioId,"
                    + " authentication)")
    @GetMapping(value = "/propietario/{propietarioId}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<Mascota>>> listarMascotasPorPropietario(
            @Parameter(
                            description =
                                    "Identificador del propietario cuyas mascotas se consultan",
                            example = "3",
                            required = true)
                    @PathVariable
                    Long propietarioId) {

        // Recuperamos las mascotas con el servicio existente.
        List<Mascota> mascotas = mascotaService.listarMascotasPorPropietario(propietarioId);

        // Cada mascota conserva sus enlaces self, citas y expedientes.
        List<EntityModel<Mascota>> modelos =
                mascotas.stream().map(mascotaModelAssembler::toModel).toList();

        // El enlace self de la colección permite repetir esta consulta.
        CollectionModel<EntityModel<Mascota>> coleccion =
                CollectionModel.of(
                        modelos,
                        linkTo(
                                        methodOn(MascotaController.class)
                                                .listarMascotasPorPropietario(propietarioId))
                                .withSelfRel());

        return ResponseEntity.ok(coleccion);
    }
}
