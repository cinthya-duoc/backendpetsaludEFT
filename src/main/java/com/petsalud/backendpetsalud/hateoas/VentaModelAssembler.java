package com.petsalud.backendpetsalud.hateoas;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.controller.ProductoController;
import com.petsalud.backendpetsalud.controller.SucursalController;
import com.petsalud.backendpetsalud.controller.VentaController;
import com.petsalud.backendpetsalud.entity.Producto;
import com.petsalud.backendpetsalud.entity.Venta;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Añade enlaces de consulta sin modificar precios, inventario ni asociaciones. Los destinos
 * conservan sus controles de autenticación y propiedad.
 */
@Component
public class VentaModelAssembler
        implements RepresentationModelAssembler<Venta, EntityModel<Venta>> {

    @Override
    public EntityModel<Venta> toModel(Venta venta) {
        EntityModel<Venta> modelo =
                EntityModel.of(
                        venta,
                        linkTo(methodOn(VentaController.class).obtenerVentaPorId(venta.getId()))
                                .withSelfRel());

        // El titular puede consultar sus compras; el personal conserva los permisos existentes.
        if (venta.getUsuario() != null && venta.getUsuario().getId() != null) {
            modelo.add(
                    linkTo(
                                    methodOn(VentaController.class)
                                            .listarVentasPorUsuario(venta.getUsuario().getId()))
                            .withRel("ventas-usuario"));
        }

        /*
         * Las nuevas ventas identifican la sucursal donde se realizaron.
         * El enlace permite consultar esa sede, conservando sus permisos.
         *
         * Las ventas históricas pueden no tener sucursal; en ese caso
         * no publicamos un enlace cuyo destino desconocemos.
         */
        if (venta.getSucursal() != null && venta.getSucursal().getId() != null) {

            modelo.add(
                    linkTo(
                                    methodOn(SucursalController.class)
                                            .obtenerSucursalPorId(venta.getSucursal().getId()))
                            .withRel("sucursal"));
        }

        // Solo publicamos enlaces a productos identificados y asociados a esta venta.
        if (venta.getProductos() != null) {
            for (Producto producto : venta.getProductos()) {
                if (producto != null && producto.getId() != null) {
                    modelo.add(
                            linkTo(
                                            methodOn(ProductoController.class)
                                                    .obtenerProductoPorId(producto.getId()))
                                    .withRel("productos"));
                }
            }
        }

        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        boolean esAdmin =
                autenticacion != null
                        && autenticacion.getAuthorities().stream()
                                .anyMatch(permiso -> permiso.getAuthority().equals("ADMIN"));

        // Evita ofrecer a CLIENTE o VETERINARIO un listado reservado a ADMIN.
        if (esAdmin) {
            modelo.add(
                    linkTo(methodOn(VentaController.class).listarTodasLasVentas())
                            .withRel("ventas"));
        }
        return modelo;
    }
}
