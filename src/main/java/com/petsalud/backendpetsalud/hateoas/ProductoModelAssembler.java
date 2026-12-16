package com.petsalud.backendpetsalud.hateoas;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.*;

import com.petsalud.backendpetsalud.controller.ProductoController;
import com.petsalud.backendpetsalud.entity.Producto;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.stereotype.Component;

/** Navegación de lectura disponible para cualquier usuario autenticado. */
@Component
public class ProductoModelAssembler
        implements RepresentationModelAssembler<Producto, EntityModel<Producto>> {
    @Override
    public EntityModel<Producto> toModel(Producto producto) {
        var modelo =
                EntityModel.of(
                        producto,
                        linkTo(
                                        methodOn(ProductoController.class)
                                                .obtenerProductoPorId(producto.getId()))
                                .withSelfRel(),
                        linkTo(methodOn(ProductoController.class).listarProductos())
                                .withRel("productos"));
        // No publica el reporte administrativo como enlace para todos los roles.
        if (producto.getCategoria() != null && !producto.getCategoria().isBlank()) {
            modelo.add(
                    linkTo(
                                    methodOn(ProductoController.class)
                                            .listarProductosPorCategoria(producto.getCategoria()))
                            .withRel("categoria"));
        }
        return modelo;
    }
}
