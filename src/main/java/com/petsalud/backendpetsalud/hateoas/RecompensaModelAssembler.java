package com.petsalud.backendpetsalud.hateoas;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.afford;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.controller.RecompensaController;
import com.petsalud.backendpetsalud.controller.UsuarioController;
import com.petsalud.backendpetsalud.entity.Recompensa;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.stereotype.Component;

/**
 * Añade enlaces de consulta sin modificar puntos ni asociaciones. Los destinos conservan sus
 * controles de autenticación y propiedad.
 */
@Component
public class RecompensaModelAssembler
        implements RepresentationModelAssembler<Recompensa, EntityModel<Recompensa>> {

    @Override
    public EntityModel<Recompensa> toModel(Recompensa recompensa) {
        EntityModel<Recompensa> modelo =
                EntityModel.of(
                        recompensa,
                        linkTo(
                                        methodOn(RecompensaController.class)
                                                .obtenerRecompensaPorId(recompensa.getId()))
                                .withSelfRel());
        // HAL-FORMS publica el POST y su cuerpo cuando existe saldo para canjear.
        if (recompensa.getId() != null && recompensa.getPuntos() != null && recompensa.getPuntos() > 0) {
            var self = modelo.getRequiredLink("self");
            modelo.removeLinks();
            modelo.add(self.andAffordance(afford(methodOn(RecompensaController.class)
                    .canjearPuntos(recompensa.getId(), null))));
        }

        // Evita publicar rutas incompletas si el titular o su ID están ausentes.
        if (recompensa.getUsuario() != null && recompensa.getUsuario().getId() != null) {
            Long usuarioId = recompensa.getUsuario().getId();
            modelo.add(
                    linkTo(
                                    methodOn(RecompensaController.class)
                                            .listarRecompensasPorUsuario(usuarioId))
                            .withRel("recompensas-usuario"),
                    linkTo(methodOn(UsuarioController.class).obtenerUsuarioPorId(usuarioId))
                            .withRel("usuario"));
        }
        // Descubre la operación mediante POST con body {"puntos": cantidad}; no es un GET.
        if (recompensa.getId() != null
                && recompensa.getPuntos() != null
                && recompensa.getPuntos() > 0) {
            modelo.add(
                    linkTo(
                                    methodOn(RecompensaController.class)
                                            .canjearPuntos(recompensa.getId(), null))
                            .withRel("canjear"));
        }
        return modelo;
    }
}
