package com.petsalud.backendpetsalud.hateoas;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

import com.petsalud.backendpetsalud.controller.CitaController;
import com.petsalud.backendpetsalud.controller.ExpedienteMedicoController;
import com.petsalud.backendpetsalud.controller.MascotaController;
import com.petsalud.backendpetsalud.entity.ExpedienteMedico;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Añade enlaces acordes con los permisos del solicitante. Los destinos conservan sus controles de
 * autenticación y propiedad.
 */
@Component
public class ExpedienteMedicoModelAssembler
        implements RepresentationModelAssembler<ExpedienteMedico, EntityModel<ExpedienteMedico>> {

    @Override
    public EntityModel<ExpedienteMedico> toModel(ExpedienteMedico expediente) {
        EntityModel<ExpedienteMedico> modelo = EntityModel.of(expediente);
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();

        // CLIENTE consulta el historial de su mascota, pero no el expediente por ID.
        boolean esPersonal =
                autenticacion != null
                        && autenticacion.getAuthorities().stream()
                                .anyMatch(
                                        permiso ->
                                                permiso.getAuthority().equals("VETERINARIO")
                                                        || permiso.getAuthority().equals("ADMIN"));

        if (esPersonal && expediente.getId() != null) {
            modelo.add(
                    linkTo(
                                    methodOn(ExpedienteMedicoController.class)
                                            .obtenerRegistroPorId(expediente.getId()))
                            .withSelfRel());
        }

        // Evita enlaces incompletos cuando la mascota o su identificador están ausentes.
        if (expediente.getMascota() != null && expediente.getMascota().getId() != null) {
            Long mascotaId = expediente.getMascota().getId();
            modelo.add(
                    linkTo(methodOn(MascotaController.class).obtenerMascotaPorId(mascotaId))
                            .withRel("mascota"),
                    linkTo(
                                    methodOn(ExpedienteMedicoController.class)
                                            .listarRegistrosPorMascota(mascotaId))
                            .withRel("historial-mascota"),
                    linkTo(methodOn(CitaController.class).listarCitasPorMascota(mascotaId))
                            .withRel("citas-mascota"));
        }
        return modelo;
    }
}
