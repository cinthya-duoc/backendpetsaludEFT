package com.petsalud.backendpetsalud.controller;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.dto.ErrorResponse;
import com.petsalud.backendpetsalud.entity.Producto;
import com.petsalud.backendpetsalud.hateoas.ProductoModelAssembler;
import com.petsalud.backendpetsalud.service.ProductoService;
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

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.hateoas.CollectionModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/productos")
// Agrupa las operaciones de productos en Swagger y declara el uso de JWT.
// Los permisos por rol se definen en SecurityConfig; aquí solo se documentan.
@Tag(name = "Productos", description = "Catálogo, inventario y precios de productos de la clínica")
@SecurityRequirement(name = "bearerAuth")
public class ProductoController {

    @Autowired private ProductoService productoService;

    @Autowired private ProductoModelAssembler productoModelAssembler;

    // Cada elemento conserva sus enlaces y cada colección tiene su propia ruta.
    private CollectionModel<EntityModel<Producto>> coleccion(
            List<Producto> productos, org.springframework.hateoas.Link self) {
        return CollectionModel.of(
                productos.stream().map(productoModelAssembler::toModel).toList(), self);
    }

    @Operation(
            summary = "Registrar un producto",
            description =
                    "Solo ADMIN puede registrar productos. Nombre, precio y categoría son"
                        + " obligatorios. Las existencias se registran por sucursal. El nombre no"
                        + " puede repetirse: si ya existe, se responde 400. El precio debe ser"
                        + " mayor a 0. El catálogo no recibe ni publica stock global.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "201",
                headers =
                        @io.swagger.v3.oas.annotations.headers.Header(
                                name = "Location",
                                description = "URL del recurso creado",
                                schema = @Schema(type = "string", format = "uri")),
                description = "Producto con enlaces de navegación",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con enlaces",
                                            value =
                                                    """
{
  "id": 1,
  "nombre": "Alimento Premium Perro Adulto",
  "descripcion": "Saco de 15 kg para perros adultos",
  "precio": 45990.0,
  "categoria": "Alimentos",
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/productos/1"
    },
    "productos": {
      "href": "http://localhost:8080/api/productos"
    },
    "categoria": {
      "href": "http://localhost:8080/api/productos/categoria?categoria=Alimentos"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Datos inválidos, cuerpo ausente o mal formado, "
                                + "o ya existe un producto con el mismo nombre",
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
    @PostMapping(produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Producto>> agregarProducto(
            // Esta anotación describe el body en Swagger.
            // Se escribe con su nombre completo para no confundirla
            // con @RequestBody de Spring, que es la que recibe el JSON.
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                            description =
                                    "Datos del nuevo producto. No se envía el id: "
                                            + "lo genera la base de datos.",
                            required = true,
                            content =
                                    @Content(
                                            mediaType = "application/json",
                                            schema = @Schema(implementation = Producto.class),
                                            examples =
                                                    @ExampleObject(
                                                            name = "Nuevo producto",
                                                            value =
                                                                    """
{
  "nombre": "Alimento Premium Perro Adulto",
  "descripcion": "Saco de 15 kg para perros adultos",
  "precio": 45990.0,
  "categoria": "Alimentos"
}
""")))
                    @Valid
                    @RequestBody
                    Producto producto) {

        // El servicio valida que el nombre no esté repetido antes de guardar.
        Producto nuevoProducto = productoService.agregarProducto(producto);
        // La creación informa el recurso nuevo mediante 201 y Location.
        return ResponseEntity.created(
                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo(
                                        org.springframework.hateoas.server.mvc.WebMvcLinkBuilder
                                                .methodOn(ProductoController.class)
                                                .obtenerProductoPorId(nuevoProducto.getId()))
                                .toUri())
                .body(productoModelAssembler.toModel(nuevoProducto));
    }

    @Operation(
            summary = "Consultar un producto por su identificador",
            description =
                    "Disponible para cualquier usuario autenticado "
                            + "(CLIENTE, VETERINARIO o ADMIN). "
                            + "Si el producto no existe, responde 404 sin cuerpo.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Producto con enlaces de navegación",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con enlaces",
                                            value =
                                                    """
{
  "id": 1,
  "nombre": "Alimento Premium Perro Adulto",
  "descripcion": "Saco de 15 kg para perros adultos",
  "precio": 45990.0,
  "categoria": "Alimentos",
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/productos/1"
    },
    "productos": {
      "href": "http://localhost:8080/api/productos"
    },
    "categoria": {
      "href": "http://localhost:8080/api/productos/categoria?categoria=Alimentos"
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
                responseCode = "404",
                description = "Producto no encontrado",
                // El controlador devuelve esta respuesta sin cuerpo.
                content = @Content),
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
    @GetMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Producto>> obtenerProductoPorId(
            @Parameter(
                            description = "Identificador del producto que se desea consultar",
                            example = "1",
                            required = true)
                    @PathVariable
                    Long id) {

        // Si existe responde 200 con el producto; si no, 404 sin cuerpo.
        return productoService
                .obtenerProductoPorId(id)
                .map(productoModelAssembler::toModel)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(
            summary = "Actualizar un producto",
            description =
                    "Solo ADMIN puede actualizar productos. Reemplaza nombre, descripción, precio y"
                        + " categoría. No modifica existencias por sucursal. No es una"
                        + " actualización parcial: la descripción omitida queda en null. Si el"
                        + " producto no existe, el servicio responde 400 con el mensaje \"Producto"
                        + " no encontrado\".")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Producto con enlaces de navegación",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con enlaces",
                                            value =
                                                    """
{
  "id": 1,
  "nombre": "Alimento Premium Perro Adulto",
  "descripcion": "Saco de 15 kg para perros adultos",
  "precio": 45990.0,
  "categoria": "Alimentos",
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/productos/1"
    },
    "productos": {
      "href": "http://localhost:8080/api/productos"
    },
    "categoria": {
      "href": "http://localhost:8080/api/productos/categoria?categoria=Alimentos"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "400",
                description =
                        "Datos inválidos, cuerpo ausente o mal formado, "
                                + "identificador mal formado o producto no encontrado",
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
    @PutMapping(value = "/{id}", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<EntityModel<Producto>> actualizarProducto(
            @Parameter(
                            description = "Identificador del producto que se actualizará",
                            example = "1",
                            required = true)
                    @PathVariable
                    Long id,

            // Describe el JSON en Swagger; @RequestBody de Spring recibe los datos.
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                            description =
                                    "Datos completos del producto. "
                                            + "Envía todos los valores que quieras conservar.",
                            required = true,
                            content =
                                    @Content(
                                            mediaType = "application/json",
                                            schema = @Schema(implementation = Producto.class),
                                            examples =
                                                    @ExampleObject(
                                                            name = "Datos actualizados",
                                                            value =
                                                                    """
{
  "nombre": "Alimento Premium Perro Adulto",
  "descripcion": "Saco de 15 kg para perros adultos",
  "precio": 42990.0,
  "categoria": "Alimentos"
}
""")))
                    @Valid
                    @RequestBody
                    Producto producto) {

        // El servicio busca el producto y reemplaza sus campos editables.
        Producto productoActualizado = productoService.actualizarProducto(id, producto);
        return ResponseEntity.ok(productoModelAssembler.toModel(productoActualizado));
    }

    @Operation(
            summary = "Eliminar un producto",
            description =
                    "Solo ADMIN puede eliminar productos. "
                            + "Es una eliminación definitiva, no una desactivación. "
                            + "Si el identificador no existe, la operación también responde 204.")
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
                        "Error interno inesperado, por ejemplo, una restricción de integridad si el"
                                + " producto tiene ventas asociadas",
                content =
                        @Content(
                                mediaType = "application/json",
                                schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarProducto(
            @Parameter(
                            description = "Identificador del producto que se eliminará",
                            example = "1",
                            required = true)
                    @PathVariable
                    Long id) {

        // Se conserva la eliminación implementada por el servicio.
        productoService.eliminarProducto(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Listar todos los productos",
            description =
                    "Disponible para cualquier usuario autenticado. Si no hay productos"
                            + " registrados, devuelve una colección HAL vacía con enlace self.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección de productos con enlaces; puede estar vacía",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con enlaces",
                                            value =
                                                    """
{
  "_embedded": {
    "productos": [
      {
        "id": 1,
        "nombre": "Alimento Premium Perro Adulto",
        "descripcion": "Saco de 15 kg para perros adultos",
        "precio": 45990.0,
        "categoria": "Alimentos",
        "_links": {
          "self": {
            "href": "http://localhost:8080/api/productos/1"
          },
          "productos": {
            "href": "http://localhost:8080/api/productos"
          },
          "categoria": {
            "href": "http://localhost:8080/api/productos/categoria?categoria=Alimentos"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/productos"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin coincidencias",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/productos"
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
    @GetMapping(produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<Producto>>> listarProductos() {
        // Devuelve el catálogo completo.
        List<Producto> productos = productoService.listarProductos();
        return ResponseEntity.ok(
                coleccion(
                        productos,
                        linkTo(methodOn(ProductoController.class).listarProductos())
                                .withSelfRel()));
    }

    @Operation(
            summary = "Listar productos por categoría",
            description =
                    "Disponible para cualquier usuario autenticado. La categoría es obligatoria, de"
                        + " máximo 50 caracteres, y solo admite letras separadas por espacio o"
                        + " guion. Si no hay coincidencias, devuelve una colección HAL vacía con"
                        + " enlace self.")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección de productos con enlaces; puede estar vacía",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con enlaces",
                                            value =
                                                    """
{
  "_embedded": {
    "productos": [
      {
        "id": 1,
        "nombre": "Alimento Premium Perro Adulto",
        "descripcion": "Saco de 15 kg para perros adultos",
        "precio": 45990.0,
        "categoria": "Alimentos",
        "_links": {
          "self": {
            "href": "http://localhost:8080/api/productos/1"
          },
          "productos": {
            "href": "http://localhost:8080/api/productos"
          },
          "categoria": {
            "href": "http://localhost:8080/api/productos/categoria?categoria=Alimentos"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/productos/categoria?categoria=Alimentos"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin coincidencias",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/productos/categoria?categoria=Alimentos"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "400",
                description = "Falta la categoría o contiene números o símbolos",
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
    @GetMapping(value = "/categoria", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<Producto>>> listarProductosPorCategoria(
            @Parameter(
                            description = "Nombre de la categoría (solo letras)",
                            example = "Alimentos",
                            required = true)
                    // Condición para agregar la categoría solo puede tener letras
                    @RequestParam
                    @Size(max = 50)
                    @Pattern(regexp = Patrones.NOMBRE, message = "Solo puede contener letras")
                    String categoria) {

        // Filtra el catálogo por la categoría recibida.
        List<Producto> productos = productoService.listarProductosPorCategoria(categoria);
        return ResponseEntity.ok(
                coleccion(
                        productos,
                        linkTo(
                                        methodOn(ProductoController.class)
                                                .listarProductosPorCategoria(categoria))
                                .withSelfRel()));
    }

    @Operation(
            summary = "Listar productos con stock bajo",
            description =
                    "Solo ADMIN puede consultar este reporte de inventario. Devuelve productos con"
                        + " al menos un inventario de sucursal estrictamente menor a la cantidad"
                        + " indicada (rango permitido: 0 a 100000).")
    @ApiResponses({
        @ApiResponse(
                responseCode = "200",
                description = "Colección de productos con enlaces; puede estar vacía",
                useReturnTypeSchema = true,
                content =
                        @Content(
                                mediaType = "application/hal+json",
                                examples = {
                                    @ExampleObject(
                                            name = "Con enlaces",
                                            value =
                                                    """
{
  "_embedded": {
    "productos": [
      {
        "id": 1,
        "nombre": "Alimento Premium Perro Adulto",
        "descripcion": "Saco de 15 kg para perros adultos",
        "precio": 45990.0,
        "categoria": "Alimentos",
        "_links": {
          "self": {
            "href": "http://localhost:8080/api/productos/1"
          },
          "productos": {
            "href": "http://localhost:8080/api/productos"
          },
          "categoria": {
            "href": "http://localhost:8080/api/productos/categoria?categoria=Alimentos"
          }
        }
      }
    ]
  },
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/productos/stock-bajo?cantidad=10"
    }
  }
}
"""),
                                    @ExampleObject(
                                            name = "Sin coincidencias",
                                            value =
                                                    """
{
  "_links": {
    "self": {
      "href": "http://localhost:8080/api/productos/stock-bajo?cantidad=10"
    }
  }
}
""")
                                })),
        @ApiResponse(
                responseCode = "400",
                description = "Falta la cantidad, no es numérica, es negativa o supera 100000",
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
    @GetMapping(value = "/stock-bajo", produces = MediaTypes.HAL_JSON_VALUE)
    public ResponseEntity<CollectionModel<EntityModel<Producto>>> listarProductosConStockBajo(
            @Parameter(
                            description =
                                    "Umbral aplicado a cada inventario por sucursal; cada producto"
                                            + " aparece una vez",
                            example = "10",
                            required = true)
                    // Rango de stock permitido: 0 a 100000
                    @RequestParam
                    @Min(value = 0, message = "No puede ser negativo")
                    @Max(value = 100000, message = "Fuera de rango")
                    Integer cantidad) {

        // Detecta productos bajos en alguna sede; el detalle se consulta por sucursal.
        List<Producto> productos = productoService.listarProductosConStockBajo(cantidad);
        return ResponseEntity.ok(
                coleccion(
                        productos,
                        linkTo(
                                        methodOn(ProductoController.class)
                                                .listarProductosConStockBajo(cantidad))
                                .withSelfRel()));
    }
}
